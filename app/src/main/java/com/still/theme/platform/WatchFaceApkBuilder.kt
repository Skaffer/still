package com.still.theme.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.android.apksig.ApkSigner
import com.android.apksig.KeyConfig
import com.google.android.wearable.watchface.validator.client.DwfValidatorFactory
import com.still.theme.core.model.MinimalPalettes
import com.still.theme.core.model.WallpaperSpec
import com.still.theme.core.model.WatchClockStyle
import com.still.theme.engine.wallpaper.OffscreenWallpaperRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.cos
import kotlin.math.sin

data class BuiltWatchFace(
    val apkFile: File,
    val validationToken: String,
    val sizeBytes: Long,
)

/**
 * Builds, signs (with dedicated push-only watch_push.p12), and cryptographically validates
 * a live-rendered Watch Face Format (WFF v2) APK for Wear OS 6+ Watch Face Push.
 */
object WatchFaceApkBuilder {
    const val TEMPLATE_ASSET = "dawnward_watch_template.apk"
    const val PUSH_KEYSTORE_ASSET = "watch_push.p12"
    private const val PUSH_KEY_ALIAS = "watchpush"
    private const val PUSH_KEY_PASSWORD = "dawnward-push-key"
    private const val DEFAULT_ACCENT_HEX = "#FFE8B986"
    private const val DEFAULT_INK_HEX = "#FFF5F3EE"
    private const val WATCH_SIZE = 450

    /**
     * Pure helper (unit-tested) that injects the user's active palette accent/ink and clock
     * defaults into the plain UTF-8 res/raw/watchface.xml from :wear-template.
     */
    fun patchWatchFaceXml(
        templateXml: String,
        accentHex: String,
        inkHex: String,
        clockStyle: WatchClockStyle,
        showSeconds: Boolean,
    ): String {
        val clockDefault = if (clockStyle == WatchClockStyle.DIGITAL) "digital" else "analog"
        val secondsDefault = if (showSeconds) "TRUE" else "FALSE"
        val clockMeta = if (clockStyle == WatchClockStyle.DIGITAL) "DIGITAL" else "ANALOG"

        return templateXml
            .replace(
                "<Metadata key=\"CLOCK_TYPE\" value=\"ANALOG\" />",
                "<Metadata key=\"CLOCK_TYPE\" value=\"$clockMeta\" />",
            )
            .replace(
                Regex("""(id="clock_style"[\s\S]*?defaultValue=")(analog|digital)(")"""),
                "$1$clockDefault$3",
            )
            .replace(
                Regex("""(id="show_seconds"[\s\S]*?defaultValue=")(TRUE|FALSE)(")"""),
                "$1$secondsDefault$3",
            )
            .replace(DEFAULT_ACCENT_HEX, accentHex)
            .replace(DEFAULT_INK_HEX, inkHex)
    }

    /**
     * Pure helper (unit-tested) that swaps selected entries inside an unsigned template APK
     * while stripping META-INF signature entries and keeping STORED entries uncompressed.
     */
    fun patchApkBytes(
        templateStream: InputStream,
        outFile: File,
        replacements: Map<String, ByteArray>,
        xmlPatcher: ((String) -> String)? = null,
    ) {
        val seen = HashSet<String>()
        ZipInputStream(templateStream.buffered()).use { zis ->
            ZipOutputStream(FileOutputStream(outFile).buffered()).use { zos ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (!name.startsWith("META-INF/", ignoreCase = true) && !entry.isDirectory) {
                        val rawBytes = zis.readBytes()
                        val matchedReplacement = replacements[name] ?: replacements.entries.firstOrNull { (key, _) ->
                            val fileName = key.substringAfterLast('/')
                            name.endsWith("/$fileName")
                        }?.value
                        val data = when {
                            matchedReplacement != null -> matchedReplacement
                            name == "res/raw/watchface.xml" && xmlPatcher != null ->
                                xmlPatcher(rawBytes.toString(Charsets.UTF_8)).toByteArray(Charsets.UTF_8)
                            else -> rawBytes
                        }
                        val keepStored = entry.method == ZipEntry.STORED || name == "resources.arsc"
                        writeZipEntry(zos, name, data, keepStored)
                        seen.add(name)
                        if (matchedReplacement != null) {
                            replacements.entries.firstOrNull { (key, _) ->
                                name == key || name.endsWith("/${key.substringAfterLast('/')}")
                            }?.let { seen.add(it.key) }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
                // Guarantee any replacement missing from template wasn't silently dropped
                for ((name, data) in replacements) {
                    if (name !in seen) {
                        writeZipEntry(zos, name, data, stored = false)
                    }
                }
            }
        }
    }

    private fun writeZipEntry(
        zos: ZipOutputStream,
        name: String,
        data: ByteArray,
        stored: Boolean,
    ) {
        val outEntry = ZipEntry(name).apply {
            if (stored) {
                method = ZipEntry.STORED
                size = data.size.toLong()
                compressedSize = data.size.toLong()
                crc = CRC32().apply { update(data) }.value
            } else {
                method = ZipEntry.DEFLATED
            }
            time = 0L
        }
        zos.putNextEntry(outEntry)
        zos.write(data)
        zos.closeEntry()
    }

    suspend fun buildAndValidate(
        context: Context,
        wallpaperSpec: WallpaperSpec,
        dayPhase: Float,
        clockStyle: WatchClockStyle,
        showSeconds: Boolean,
        bgDim: Float,
    ): Result<BuiltWatchFace> = withContext(Dispatchers.IO) {
        runCatching {
            val palette = MinimalPalettes.byId(wallpaperSpec.paletteId)
            val accentArgb = (0xFF000000L or palette.accentHex).toInt()
            val inkArgb = if (palette.isDark) 0xFFF5F3EE.toInt() else 0xFF181816.toInt()
            val accentHex = String.format("#%08X", accentArgb)
            val inkHex = String.format("#%08X", inkArgb)

            // 1. Render exact shader artwork at 450x450 with circular mask, radial legibility scrim & dimming
            val bgBitmap = renderCircularBackground(wallpaperSpec, dayPhase, bgDim.coerceIn(0f, 0.45f), palette.isDark)
            val previewBitmap = renderWatchPreview(bgBitmap, accentArgb, inkArgb, clockStyle, showSeconds)

            val bgPng = bitmapToPng(bgBitmap)
            val previewPng = bitmapToPng(previewBitmap)
            previewBitmap.recycle()
            bgBitmap.recycle()

            // 2. Patch pre-compiled WFF v2 template APK
            val cacheDir = File(context.cacheDir, "watch_push").apply { mkdirs() }
            val unsignedApk = File(cacheDir, "dawnward_sync_unsigned.apk")
            val signedApk = File(cacheDir, "dawnward_sync_signed.apk")
            if (unsignedApk.exists()) unsignedApk.delete()
            if (signedApk.exists()) signedApk.delete()

            context.assets.open(TEMPLATE_ASSET).use { templateIn ->
                patchApkBytes(
                    templateStream = templateIn,
                    outFile = unsignedApk,
                    replacements = mapOf(
                        "res/drawable/bg_sync.png" to bgPng,
                        "res/drawable/watch_preview.png" to previewPng,
                    ),
                    xmlPatcher = { xml ->
                        patchWatchFaceXml(xml, accentHex, inkHex, clockStyle, showSeconds)
                    },
                )
            }

            // 3. Sign with dedicated push-only PKCS#12 key (separate from Play release keystore)
            signApk(context, unsignedApk, signedApk)
            unsignedApk.delete()

            // 4. Validate with Google's Watch Face Validator & obtain cryptographic token
            val validator = DwfValidatorFactory.create()
            val result = validator.validate(signedApk, context.packageName)
            val failures = result.failures()
            if (failures.isNotEmpty()) {
                val summary = failures.joinToString("; ") { "${it.name()}: ${it.failureMessage()}" }
                error("Watch face validation failed: $summary")
            }
            val token = result.validationToken()
            check(!token.isNullOrBlank()) { "Validator returned an empty validation token." }

            BuiltWatchFace(
                apkFile = signedApk,
                validationToken = token,
                sizeBytes = signedApk.length(),
            )
        }
    }

    private fun signApk(context: Context, inputApk: File, outputApk: File) {
        context.assets.open(PUSH_KEYSTORE_ASSET).use { stream ->
            signApkWithStream(stream, inputApk, outputApk)
        }
    }

    internal fun signApkWithStream(keystoreStream: InputStream, inputApk: File, outputApk: File) {
        val ks = KeyStore.getInstance("PKCS12")
        ks.load(keystoreStream, PUSH_KEY_PASSWORD.toCharArray())
        val privateKey = ks.getKey(PUSH_KEY_ALIAS, PUSH_KEY_PASSWORD.toCharArray()) as PrivateKey
        val certs = ks.getCertificateChain(PUSH_KEY_ALIAS)
            ?.map { it as X509Certificate }
            ?.takeIf { it.isNotEmpty() }
            ?: error("Missing certificate chain in $PUSH_KEYSTORE_ASSET")

        val signerConfig = ApkSigner.SignerConfig.Builder(
            PUSH_KEY_ALIAS,
            KeyConfig.Jca(privateKey),
            certs,
        ).build()
        ApkSigner.Builder(listOf(signerConfig))
            .setInputApk(inputApk)
            .setOutputApk(outputApk)
            .setMinSdkVersion(34)
            .setV1SigningEnabled(false)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(true)
            .build()
            .sign()
    }

    private fun renderCircularBackground(
        spec: WallpaperSpec,
        dayPhase: Float,
        dim: Float,
        isDarkPalette: Boolean,
    ): Bitmap {
        val rendered = OffscreenWallpaperRenderer.renderToBitmap(spec, WATCH_SIZE, WATCH_SIZE, dayPhase)
        val out = Bitmap.createBitmap(WATCH_SIZE, WATCH_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.BLACK)

        val cx = WATCH_SIZE / 2f
        val cy = WATCH_SIZE / 2f
        val radius = WATCH_SIZE / 2f
        val clip = Path().apply {
            addCircle(cx, cy, radius, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clip)
        canvas.drawBitmap(rendered, 0f, 0f, null)
        rendered.recycle()

        val dimAlpha = (dim * 255f).toInt().coerceIn(0, 180)
        if (dimAlpha > 0) {
            canvas.drawColor(Color.argb(dimAlpha, 0, 0, 0))
        }

        // Soft radial legibility scrim: subtle center cushion behind time + smooth outer rim vignette
        // so bright wallpapers never wash out the clock or curved edge complications.
        val scrimRgb = if (isDarkPalette) Color.BLACK else Color.rgb(245, 241, 232)
        val rimAlpha = if (isDarkPalette) 128 else 96
        val centerAlpha = if (isDarkPalette) 46 else 36
        val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx,
                cy,
                radius,
                intArrayOf(
                    Color.argb(centerAlpha, Color.red(scrimRgb), Color.green(scrimRgb), Color.blue(scrimRgb)),
                    Color.argb(0, Color.red(scrimRgb), Color.green(scrimRgb), Color.blue(scrimRgb)),
                    Color.argb(0, Color.red(scrimRgb), Color.green(scrimRgb), Color.blue(scrimRgb)),
                    Color.argb(rimAlpha, Color.red(scrimRgb), Color.green(scrimRgb), Color.blue(scrimRgb)),
                ),
                floatArrayOf(0f, 0.44f, 0.68f, 1.0f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(cx, cy, radius, scrimPaint)

        canvas.restore()
        return out
    }

    private fun renderWatchPreview(
        bg: Bitmap,
        accentArgb: Int,
        inkArgb: Int,
        clockStyle: WatchClockStyle,
        showSeconds: Boolean,
    ): Bitmap {
        val out = bg.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val cx = WATCH_SIZE / 2f
        val cy = WATCH_SIZE / 2f

        // Mirrored inline rim gauges at r = 204 (21px inset, matches WFF v2 slots 101 & 102)
        val rimInset = 21f
        val rimRect = RectF(rimInset, rimInset, WATCH_SIZE - rimInset, WATCH_SIZE - rimInset)
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 5.5f
            strokeCap = Paint.Cap.ROUND
            color = Color.argb(68, Color.red(inkArgb), Color.green(inkArgb), Color.blue(inkArgb))
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 5.5f
            strokeCap = Paint.Cap.ROUND
            color = accentArgb
        }
        // Left bar (WFF 265..309 -> Android 175..219, fills upward clockwise)
        canvas.drawArc(rimRect, 175f, 44f, false, trackPaint)
        canvas.drawArc(rimRect, 175f, 40f, false, fillPaint)
        // Right bar (WFF 95..51 -> Android 5..-39, fills upward counter-clockwise)
        canvas.drawArc(rimRect, 5f, -44f, false, trackPaint)
        canvas.drawArc(rimRect, 5f, -28f, false, fillPaint)

        // Flat architectural top date header (Slot 100)
        val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(225, Color.red(inkArgb), Color.green(inkArgb), Color.blue(inkArgb))
            textSize = 24f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        }
        canvas.drawText("Dec 31", cx, 74f, datePaint)

        // Inline curved edge numbers along r = 204 (left 224..258 END, right 102..136 START)
        val leftTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, Color.red(inkArgb), Color.green(inkArgb), Color.blue(inkArgb))
            textSize = 22f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        }
        val rightTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, Color.red(inkArgb), Color.green(inkArgb), Color.blue(inkArgb))
            textSize = 22f
            textAlign = Paint.Align.LEFT
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        }
        val leftTextPath = Path().apply { addArc(rimRect, 134f, 34f) }
        val rightTextPath = Path().apply { addArc(rimRect, 12f, 34f) }
        canvas.drawTextOnPath("98%", leftTextPath, 0f, 7f, leftTextPaint)
        canvas.drawTextOnPath("5.8k", rightTextPath, 0f, 7f, rightTextPaint)

        if (clockStyle == WatchClockStyle.DIGITAL) {
            val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkArgb
                textSize = 102f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            }
            canvas.drawText("10:09", cx, 200f, timePaint)
            if (showSeconds) {
                val secPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accentArgb
                    textSize = 26f
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                }
                canvas.drawText("32", cx, 256f, secPaint)
            }
        } else {
            val handPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkArgb
                strokeCap = Paint.Cap.ROUND
            }
            val hrA = Math.toRadians(10.15 * 30.0 - 90.0)
            val minA = Math.toRadians(9.0 * 6.0 - 90.0)
            handPaint.strokeWidth = 6f
            canvas.drawLine(cx, cy, cx + (cos(hrA) * 98).toFloat(), cy + (sin(hrA) * 98).toFloat(), handPaint)
            handPaint.strokeWidth = 3.5f
            canvas.drawLine(cx, cy, cx + (cos(minA) * 148).toFloat(), cy + (sin(minA) * 148).toFloat(), handPaint)
            if (showSeconds) {
                val secA = Math.toRadians(32.0 * 6.0 - 90.0)
                val secPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accentArgb
                    strokeWidth = 2f
                    strokeCap = Paint.Cap.ROUND
                }
                canvas.drawLine(
                    cx - (cos(secA) * 26).toFloat(),
                    cy - (sin(secA) * 26).toFloat(),
                    cx + (cos(secA) * 165).toFloat(),
                    cy + (sin(secA) * 165).toFloat(),
                    secPaint,
                )
            }
            canvas.drawCircle(cx, cy, 7f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = inkArgb })
        }

        // Gently curved bottom rim complication (upright left-to-right along 6 o'clock)
        val bottomPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(225, Color.red(inkArgb), Color.green(inkArgb), Color.blue(inkArgb))
            textSize = 23f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        }
        val bottomPath = Path().apply { addArc(rimRect, 124f, -68f) }
        canvas.drawTextOnPath("4°", bottomPath, 0f, -6f, bottomPaint)
        return out
    }

    private fun bitmapToPng(bitmap: Bitmap): ByteArray {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 95, baos)
        return baos.toByteArray()
    }
}

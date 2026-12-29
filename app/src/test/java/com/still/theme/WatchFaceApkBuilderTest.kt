package com.still.theme

import com.android.apksig.ApkVerifier
import com.still.theme.core.model.WatchClockStyle
import com.still.theme.platform.WatchFaceApkBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

class WatchFaceApkBuilderTest {

    @Test
    fun patchWatchFaceXmlUpdatesPaletteClockAndSecondsWhilePreservingSlots() {
        val sampleXml = File("../wear-template/src/main/res/raw/watchface.xml").readText()
        val patched = WatchFaceApkBuilder.patchWatchFaceXml(
            templateXml = sampleXml,
            accentHex = "#FFBDD1F0",
            inkHex = "#FF181816",
            clockStyle = WatchClockStyle.DIGITAL,
            showSeconds = false,
        )

        assertTrue(patched.contains("""<Metadata key="CLOCK_TYPE" value="DIGITAL" />"""))
        assertTrue(patched.contains("""id="clock_style""""))
        assertTrue(patched.contains("""defaultValue="digital""""))
        assertTrue(patched.contains("""defaultValue="FALSE""""))
        assertTrue(patched.contains("#FFBDD1F0"))
        assertTrue(patched.contains("#FF181816"))
        assertFalse(patched.contains("#FFE8B986"))
        assertFalse(patched.contains("#FFF5F3EE"))
        // All 4 complication slots & SYNC_TO_DEVICE digital clock must remain intact
        assertTrue(patched.contains("""slotId="100""""))
        assertTrue(patched.contains("""slotId="101""""))
        assertTrue(patched.contains("""slotId="102""""))
        assertTrue(patched.contains("""slotId="103""""))
        assertTrue(patched.contains("""hourFormat="SYNC_TO_DEVICE""""))
    }

    @Test
    fun patchApkBytesStripsMetaInfAndKeepsZeroDex() {
        val templateFile = File("../wear-template/build/outputs/apk/release/wear-template-release-unsigned.apk")
        if (!templateFile.exists()) return
        val outApk = File.createTempFile("dawnward_test_patched", ".apk")
        try {
            val dummyBg = byteArrayOf(1, 2, 3, 4)
            templateFile.inputStream().use { stream ->
                WatchFaceApkBuilder.patchApkBytes(
                    templateStream = stream,
                    outFile = outApk,
                    replacements = mapOf("res/drawable/bg_sync.png" to dummyBg),
                    xmlPatcher = { xml ->
                        WatchFaceApkBuilder.patchWatchFaceXml(
                            templateXml = xml,
                            accentHex = "#FFA8D4DE",
                            inkHex = "#FFF5F3EE",
                            clockStyle = WatchClockStyle.ANALOG,
                            showSeconds = true,
                        )
                    },
                )
            }

            ZipFile(outApk).use { zip ->
                val entries = zip.entries().toList()
                assertTrue(entries.none { it.name.startsWith("META-INF/") })
                assertTrue(entries.none { it.name.endsWith(".dex") })
                val bgEntry = entries.first { it.name == "res/drawable/bg_sync.png" }
                val bgBytes = zip.getInputStream(bgEntry).readBytes()
                assertEquals(dummyBg.toList(), bgBytes.toList())
                val xmlBytes = zip.getInputStream(zip.getEntry("res/raw/watchface.xml")).readBytes().toString(Charsets.UTF_8)
                assertTrue(xmlBytes.contains("#FFA8D4DE"))
                val arsc = zip.getEntry("resources.arsc")
                if (arsc != null) {
                    assertEquals(java.util.zip.ZipEntry.STORED, arsc.method)
                }
            }
        } finally {
            outApk.delete()
        }
    }

    @Test
    fun signedPatchedTemplatePassesGoogleDwfValidator() {
        val templateFile = File("../wear-template/build/outputs/apk/release/wear-template-release-unsigned.apk")
        val keystoreFile = File("src/main/assets/watch_push.p12")
        val bgPngFile = File("../wear-template/src/main/res/drawable/bg_sync.png")
        val previewPngFile = File("../wear-template/src/main/res/drawable/watch_preview.png")
        val cliClasspath = System.getProperty("dwf.validator.cli.classpath")
        assertTrue("Template APK missing — run :wear-template:assembleRelease first", templateFile.exists())
        assertTrue("Push keystore missing", keystoreFile.exists())
        assertTrue("dwf.validator.cli.classpath system property missing", !cliClasspath.isNullOrBlank())

        val realBg = bgPngFile.readBytes()
        val realPreview = previewPngFile.readBytes()

        val configs = listOf(
            Triple("analog", WatchClockStyle.ANALOG, "#FFE8B986"),
            Triple("digital", WatchClockStyle.DIGITAL, "#FFBDD1F0"),
        )

        val javaBin = File(System.getProperty("java.home"), "bin/java").absolutePath
        for ((label, clockStyle, accentHex) in configs) {
            val unsignedApk = File.createTempFile("dawnward_test_${label}_unsigned", ".apk")
            val signedApk = File.createTempFile("dawnward_test_${label}_signed", ".apk")
            try {
                templateFile.inputStream().use { stream ->
                    WatchFaceApkBuilder.patchApkBytes(
                        templateStream = stream,
                        outFile = unsignedApk,
                        replacements = mapOf(
                            "res/drawable/bg_sync.png" to realBg,
                            "res/drawable/watch_preview.png" to realPreview,
                        ),
                        xmlPatcher = { xml ->
                            WatchFaceApkBuilder.patchWatchFaceXml(
                                templateXml = xml,
                                accentHex = accentHex,
                                inkHex = "#FFF5F3EE",
                                clockStyle = clockStyle,
                                showSeconds = true,
                            )
                        },
                    )
                }

                keystoreFile.inputStream().use { ks ->
                    WatchFaceApkBuilder.signApkWithStream(ks, unsignedApk, signedApk)
                }

                val sigResult = ApkVerifier.Builder(signedApk)
                    .setMinCheckedPlatformVersion(24)
                    .setMaxCheckedPlatformVersion(34)
                    .build()
                    .verify()
                assertTrue("[$label] APK signature verification failed: ${sigResult.errors}", sigResult.isVerified)
                assertTrue("[$label] Expected APK v2 signature", sigResult.isVerifiedUsingV2Scheme)
                assertTrue("[$label] Expected APK v3 signature", sigResult.isVerifiedUsingV3Scheme)
                assertTrue("[$label] Unexpected APK signature errors: ${sigResult.errors}", sigResult.errors.isEmpty())

                val process = ProcessBuilder(
                    javaBin,
                    "-cp",
                    cliClasspath,
                    "com.google.android.wearable.watchface.validator.cli.DwfValidation",
                    "--apk_path",
                    signedApk.absolutePath,
                    "--package_name",
                    "ca.sonnenwind.dawnward",
                )
                    .redirectErrorStream(true)
                    .start()
                val output = process.inputStream.bufferedReader().use { it.readText() }
                val exitCode = process.waitFor()
                println("[$label] DWF CLI exit=$exitCode\n$output")

                assertEquals("[$label] DWF CLI failed (exit $exitCode):\n$output", 0, exitCode)
                assertTrue("[$label] Expected 'Validation is successful' in DWF CLI output:\n$output", output.contains("Validation is successful"))
                assertTrue("[$label] Expected 'No failing checks detected' in DWF CLI output:\n$output", output.contains("No failing checks detected"))
                val tokenMatch = Regex("""(?i)generated token:\s*(\S+)""").find(output)
                assertTrue(
                    "[$label] Expected non-blank validation token in DWF CLI output:\n$output",
                    tokenMatch != null && tokenMatch.groupValues[1].isNotBlank(),
                )
            } finally {
                unsignedApk.delete()
                signedApk.delete()
            }
        }
    }
}

package com.still.theme.platform

import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import com.still.theme.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

@Serializable
private data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String,
    val name: String? = null,
    val body: String? = null,
    val assets: List<GitHubAssetDto> = emptyList(),
)

@Serializable
private data class GitHubAssetDto(
    val name: String,
    @SerialName("browser_download_url") val downloadUrl: String,
    val size: Long = 0L,
)

data class UpdateInfo(
    val versionTag: String,
    val semVer: SemVer,
    val releaseNotes: String,
    val apkName: String,
    val apkUrl: String,
    val apkSizeBytes: Long,
    val checksumUrl: String?,
)

sealed interface UpdateCheckResult {
    data class Available(val info: UpdateInfo) : UpdateCheckResult
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
    data object NotConfigured : UpdateCheckResult
}

sealed interface DownloadState {
    data class Downloading(val progress: Float, val bytesRead: Long, val totalBytes: Long) : DownloadState
    data object Verifying : DownloadState
    data class ReadyToInstall(val apkFile: File, val verifiedChecksum: Boolean) : DownloadState
    data object NeedsInstallPermission : DownloadState
    data class Error(val message: String) : DownloadState
}

class UpdateManager(
    private val context: Context,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build(),
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkForUpdate(owner: String, repo: String): UpdateCheckResult = withContext(Dispatchers.IO) {
        if (owner.isBlank() || repo.isBlank() || owner == "your-github-username") {
            return@withContext UpdateCheckResult.NotConfigured
        }

        val url = "https://api.github.com/repos/$owner/$repo/releases/latest"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Still-Android/${BuildConfig.VERSION_NAME}")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    return@withContext UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
                }
                if (!response.isSuccessful) {
                    return@withContext UpdateCheckResult.Error("GitHub API error (${response.code})")
                }
                val body = response.body?.string().orEmpty()
                val release = json.decodeFromString<GitHubReleaseDto>(body)
                val remoteVer = SemVer.parse(release.tagName)
                    ?: return@withContext UpdateCheckResult.Error("Invalid release tag: ${release.tagName}")
                val localVer = SemVer.parse(BuildConfig.VERSION_NAME) ?: SemVer(0, 1, 0)

                if (remoteVer <= localVer) {
                    return@withContext UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
                }

                val apkAsset = release.assets.firstOrNull {
                    it.name.endsWith(".apk", ignoreCase = true) && !it.name.contains("wear", ignoreCase = true)
                } ?: return@withContext UpdateCheckResult.Error("Release ${release.tagName} has no phone APK asset.")
                val checksumAsset = release.assets.firstOrNull {
                    it.name.equals("checksums.txt", ignoreCase = true) ||
                        it.name.endsWith(".sha256", ignoreCase = true)
                }

                UpdateCheckResult.Available(
                    UpdateInfo(
                        versionTag = release.tagName,
                        semVer = remoteVer,
                        releaseNotes = release.body?.trim().orEmpty().ifBlank { "Bug fixes and refinements." },
                        apkName = apkAsset.name,
                        apkUrl = apkAsset.downloadUrl,
                        apkSizeBytes = apkAsset.size,
                        checksumUrl = checksumAsset?.downloadUrl,
                    )
                )
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.message ?: "Unable to reach GitHub Releases")
        }
    }

    suspend fun fetchLatestWearApkInfo(owner: String, repo: String): Result<UpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            require(owner.isNotBlank() && repo.isNotBlank() && owner != "your-github-username") {
                "Configure GitHub owner/repo in Settings first."
            }
            val url = "https://api.github.com/repos/$owner/$repo/releases/latest"
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Dawnward-Android/${BuildConfig.VERSION_NAME}")
                .build()
            client.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "GitHub API error (${response.code})" }
                val body = response.body?.string().orEmpty()
                val release = json.decodeFromString<GitHubReleaseDto>(body)
                val wearAsset = release.assets.firstOrNull {
                    it.name.endsWith(".apk", ignoreCase = true) && it.name.contains("wear", ignoreCase = true)
                } ?: error("Release ${release.tagName} has no Wear OS APK yet.")
                val checksumAsset = release.assets.firstOrNull {
                    it.name.equals("checksums.txt", ignoreCase = true) ||
                        it.name.endsWith(".sha256", ignoreCase = true)
                }
                UpdateInfo(
                    versionTag = release.tagName,
                    semVer = SemVer.parse(release.tagName) ?: SemVer(0, 5, 0),
                    releaseNotes = release.body?.trim().orEmpty(),
                    apkName = wearAsset.name,
                    apkUrl = wearAsset.downloadUrl,
                    apkSizeBytes = wearAsset.size,
                    checksumUrl = checksumAsset?.downloadUrl,
                )
            }
        }
    }

    fun downloadWearApkToShareCache(info: UpdateInfo): Flow<DownloadState> = flow {
        try {
            val shareDir = File(context.cacheDir, "share").apply { mkdirs() }
            val apkFile = File(shareDir, info.apkName)
            val request = Request.Builder()
                .url(info.apkUrl)
                .header("User-Agent", "Dawnward-Android/${BuildConfig.VERSION_NAME}")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    emit(DownloadState.Error("Download failed (${response.code})"))
                    return@flow
                }
                val body = response.body ?: run {
                    emit(DownloadState.Error("Empty download body"))
                    return@flow
                }
                val total = if (body.contentLength() > 0L) body.contentLength() else info.apkSizeBytes
                var bytesRead = 0L
                val buffer = ByteArray(16 * 1024)
                body.byteStream().use { input ->
                    apkFile.outputStream().use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            bytesRead += read
                            val prog = if (total > 0L) (bytesRead.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                            emit(DownloadState.Downloading(prog, bytesRead, total))
                        }
                    }
                }
            }
            emit(DownloadState.Verifying)
            var verified = false
            if (info.checksumUrl != null) {
                val expected = fetchExpectedSha256(info.checksumUrl, info.apkName)
                if (expected != null) {
                    val actual = sha256Hex(apkFile)
                    if (!actual.equals(expected, ignoreCase = true)) {
                        apkFile.delete()
                        emit(DownloadState.Error("SHA-256 verification failed."))
                        return@flow
                    }
                    verified = true
                }
            }
            emit(DownloadState.ReadyToInstall(apkFile, verified))
        } catch (e: Exception) {
            emit(DownloadState.Error(e.message ?: "Download error"))
        }
    }.flowOn(Dispatchers.IO)

    fun saveFileToDocuments(apkFile: File, displayName: String): Result<String> = runCatching {
        val resolver = context.contentResolver
        val relPath = "${Environment.DIRECTORY_DOCUMENTS}/Dawnward"
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

        // Remove any previous copy with the exact same name so we don't pile up duplicates
        runCatching {
            resolver.delete(
                collection,
                "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
                arrayOf(displayName, "$relPath/"),
            )
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/vnd.android.package-archive")
            put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values)
            ?: error("Could not create file in Documents/Dawnward")
        resolver.openOutputStream(uri)?.use { out ->
            FileInputStream(apkFile).use { input ->
                input.copyTo(out)
            }
        } ?: error("Could not write APK to Documents/Dawnward")

        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        "Documents/Dawnward/$displayName"
    }

    fun downloadAndVerify(info: UpdateInfo): Flow<DownloadState> = flow {
        try {
            val cacheDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val apkFile = File(cacheDir, info.apkName)

            val request = Request.Builder()
                .url(info.apkUrl)
                .header("User-Agent", "Dawnward-Android/${BuildConfig.VERSION_NAME}")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    emit(DownloadState.Error("Download failed (${response.code})"))
                    return@flow
                }
                val body = response.body ?: run {
                    emit(DownloadState.Error("Empty download body"))
                    return@flow
                }
                val total = if (body.contentLength() > 0L) body.contentLength() else info.apkSizeBytes
                var bytesRead = 0L
                val buffer = ByteArray(16 * 1024)
                body.byteStream().use { input ->
                    apkFile.outputStream().use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            bytesRead += read
                            val prog = if (total > 0L) (bytesRead.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                            emit(DownloadState.Downloading(prog, bytesRead, total))
                        }
                    }
                }
            }

            emit(DownloadState.Verifying)
            var checksumOk = false
            if (info.checksumUrl != null) {
                val expectedHash = fetchExpectedSha256(info.checksumUrl, info.apkName)
                if (expectedHash != null) {
                    val actualHash = sha256Hex(apkFile)
                    if (!actualHash.equals(expectedHash, ignoreCase = true)) {
                        apkFile.delete()
                        emit(DownloadState.Error("SHA-256 verification failed. Update discarded."))
                        return@flow
                    }
                    checksumOk = true
                }
            }

            if (!context.packageManager.canRequestPackageInstalls()) {
                emit(DownloadState.NeedsInstallPermission)
            } else {
                emit(DownloadState.ReadyToInstall(apkFile, checksumOk))
            }
        } catch (e: Exception) {
            emit(DownloadState.Error(e.message ?: "Download error"))
        }
    }.flowOn(Dispatchers.IO)

    fun openInstallPermissionSettings() {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun installApkViaSession(apkFile: File): Result<Unit> = runCatching {
        require(apkFile.exists()) { "APK file missing" }
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setSize(apkFile.length())
        params.setAppPackageName(context.packageName)

        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite("still_update", 0L, apkFile.length()).use { out ->
                FileInputStream(apkFile).use { input ->
                    input.copyTo(out)
                }
                session.fsync(out)
            }
            val receiverIntent = Intent(context, PackageInstallerReceiver::class.java).apply {
                action = PackageInstallerReceiver.ACTION_INSTALL_STATUS
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                sessionId,
                receiverIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            session.commit(pendingIntent.intentSender)
        }
    }

    private fun fetchExpectedSha256(checksumUrl: String, apkName: String): String? {
        val request = Request.Builder()
            .url(checksumUrl)
            .header("User-Agent", "Still-Android/${BuildConfig.VERSION_NAME}")
            .build()
        return runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val text = response.body?.string().orEmpty()
                parseSha256FromChecksums(text, apkName)
            }
        }.getOrNull()
    }

    companion object {
        fun parseSha256FromChecksums(checksumsText: String, targetFileName: String): String? {
            val lines = checksumsText.lines().map { it.trim() }.filter { it.isNotEmpty() }
            for (line in lines) {
                val parts = line.split(Regex("\\s+"))
                if (parts.size >= 2 && parts[0].length == 64) {
                    val filePart = parts.last().removePrefix("*")
                    if (filePart.equals(targetFileName, ignoreCase = true)) {
                        return parts[0]
                    }
                } else if (parts.size == 1 && parts[0].length == 64) {
                    return parts[0]
                }
            }
            return null
        }

        fun sha256Hex(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    digest.update(buf, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}

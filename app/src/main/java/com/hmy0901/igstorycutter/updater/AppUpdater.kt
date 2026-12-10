package com.hmy0901.igstorycutter.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class ReleaseInfo(
    val tagName: String,
    val version: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val release: ReleaseInfo) : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

sealed interface InstallOutcome {
    data object Launched : InstallOutcome
    data class NeedsInstallPermission(val settingsIntent: Intent) : InstallOutcome
}

object AppUpdater {

    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/hmy0901/IGStoryCutter/releases/latest"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    /**
     * Compares two SemVer strings (e.g. "v1.0.1" vs "1.0.0").
     * Returns > 0 if v1 > v2, < 0 if v1 < v2, 0 if equal.
     */
    fun compareSemVer(v1: String, v2: String): Int {
        val parts1 = normalizeVersion(v1)
        val parts2 = normalizeVersion(v2)
        val maxLen = maxOf(parts1.size, parts2.size)
        for (i in 0 until maxLen) {
            val p1 = parts1.getOrElse(i) { 0 }
            val p2 = parts2.getOrElse(i) { 0 }
            if (p1 != p2) return p1.compareTo(p2)
        }
        return 0
    }

    private fun normalizeVersion(version: String): List<Int> {
        return version.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
            .split('.')
            .map { it.toIntOrNull() ?: 0 }
    }

    suspend fun checkForUpdate(currentVersion: String): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(LATEST_RELEASE_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "IGStoryCutter-Android")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext UpdateCheckResult.Error("GitHub API 回應錯誤 (${response.code})")
                }
                val body = response.body?.string()
                    ?: return@withContext UpdateCheckResult.Error("無法讀取版本資訊")

                val json = JSONObject(body)
                val tagName = json.optString("tag_name").trim()
                if (tagName.isEmpty()) {
                    return@withContext UpdateCheckResult.UpToDate
                }

                val remoteVersion = tagName.removePrefix("v").removePrefix("V")
                if (compareSemVer(remoteVersion, currentVersion) <= 0) {
                    return@withContext UpdateCheckResult.UpToDate
                }

                val assets = json.optJSONArray("assets")
                var apkUrl = ""
                var apkName = "IGStoryCutter-$tagName.apk"
                var apkSize = 0L

                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        val name = asset.optString("name")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url")
                            apkName = name
                            apkSize = asset.optLong("size", 0L)
                            break
                        }
                    }
                }

                if (apkUrl.isBlank()) {
                    return@withContext UpdateCheckResult.Error("最新版本 $tagName 尚未包含 APK 檔案")
                }

                val releaseNotes = json.optString("body").ifBlank { "無更新說明" }
                UpdateCheckResult.UpdateAvailable(
                    ReleaseInfo(
                        tagName = tagName,
                        version = remoteVersion,
                        releaseNotes = releaseNotes,
                        apkDownloadUrl = apkUrl,
                        apkFileName = apkName,
                        apkSizeBytes = apkSize
                    )
                )
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.message ?: "檢查更新失敗")
        }
    }

    suspend fun downloadApk(
        context: Context,
        release: ReleaseInfo,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Clean old cached APKs
        updatesDir.listFiles()?.forEach { it.delete() }

        val apkName = if (release.apkFileName.endsWith(".apk", ignoreCase = true)) {
            release.apkFileName
        } else {
            "${release.apkFileName}.apk"
        }
        val targetFile = File(updatesDir, apkName)
        val request = Request.Builder()
            .url(release.apkDownloadUrl)
            .header("Accept", "application/vnd.android.package-archive")
            .header("User-Agent", "IGStoryCutter-Android")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("下載 APK 失敗 (${response.code})")
            }
            val body = response.body ?: throw IllegalStateException("下載內容為空")
            val totalBytes = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes

            body.byteStream().use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(8192)
                    var downloaded = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0L) {
                            onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                    output.flush()
                }
            }
        }
        onProgress(1f)
        targetFile
    }

    fun installApk(context: Context, apkFile: File): InstallOutcome {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return InstallOutcome.NeedsInstallPermission(settingsIntent)
        }

        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        return InstallOutcome.Launched
    }
}

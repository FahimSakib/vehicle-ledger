package com.fahim.vehicleledger.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.fahim.vehicleledger.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseNotes: String,
    val isPrerelease: Boolean,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val htmlUrl: String
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val currentVersion: String) : UpdateState
    data class Available(val release: ReleaseInfo) : UpdateState
    data class Downloading(val release: ReleaseInfo, val progress: Float) : UpdateState
    data class ReadyToInstall(val release: ReleaseInfo, val apkFile: File) : UpdateState
    data class PermissionRequired(val release: ReleaseInfo, val apkFile: File) : UpdateState
    data class Error(val message: String) : UpdateState
}

/**
 * Manual, zero-background-service GitHub Releases updater.
 * Uses only Android built-in HttpURLConnection + org.json + FileProvider (~0 KB dependency cost).
 */
class UpdateChecker(private val context: Context) {

    private val updatesDir: File
        get() = File(context.cacheDir, "updates").apply { mkdirs() }

    suspend fun checkForUpdate(): UpdateState = withContext(Dispatchers.IO) {
        try {
            cleanOldApks()
            val endpoint = "https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases?per_page=10"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "VehicleLedger/${BuildConfig.VERSION_NAME}")
            }

            val code = conn.responseCode
            if (code == 404) {
                conn.disconnect()
                return@withContext UpdateState.UpToDate(BuildConfig.VERSION_NAME)
            }
            if (code !in 200..299) {
                conn.disconnect()
                return@withContext UpdateState.Error("HTTP $code")
            }

            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val releases = JSONArray(body)
            var newest: ReleaseInfo? = null

            for (i in 0 until releases.length()) {
                val obj = releases.getJSONObject(i)
                if (obj.optBoolean("draft", false)) continue

                val tag = obj.optString("tag_name", "").trim()
                if (tag.isEmpty()) continue
                val version = tag.removePrefix("v").removePrefix("V")

                val assets = obj.optJSONArray("assets") ?: continue
                var apkUrl: String? = null
                var apkSize = 0L
                for (j in 0 until assets.length()) {
                    val asset = assets.getJSONObject(j)
                    val assetName = asset.optString("name", "")
                    if (assetName.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url", "")
                        apkSize = asset.optLong("size", 0L)
                        break
                    }
                }
                if (apkUrl.isNullOrBlank()) continue

                val candidate = ReleaseInfo(
                    tagName = tag,
                    versionName = version,
                    releaseNotes = obj.optString("body", "").trim(),
                    isPrerelease = obj.optBoolean("prerelease", false),
                    apkDownloadUrl = apkUrl,
                    apkSizeBytes = apkSize,
                    htmlUrl = obj.optString("html_url", "")
                )

                if (newest == null || compareVersions(candidate.versionName, newest.versionName) > 0) {
                    newest = candidate
                }
            }

            if (newest != null && compareVersions(newest.versionName, BuildConfig.VERSION_NAME) > 0) {
                UpdateState.Available(newest)
            } else {
                UpdateState.UpToDate(BuildConfig.VERSION_NAME)
            }
        } catch (e: Exception) {
            UpdateState.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun downloadApk(
        release: ReleaseInfo,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val safeName = release.tagName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val destFile = File(updatesDir, "vehicle-ledger-$safeName.apk")
        if (destFile.exists()) destFile.delete()

        var url = URL(release.apkDownloadUrl)
        var conn: HttpURLConnection
        var redirects = 0
        while (true) {
            conn = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "VehicleLedger/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308) && redirects < 5) {
                val next = conn.getHeaderField("Location") ?: break
                conn.disconnect()
                url = URL(next)
                redirects++
            } else {
                break
            }
        }

        if (conn.responseCode !in 200..299) {
            val code = conn.responseCode
            conn.disconnect()
            throw IllegalStateException("Download failed (HTTP $code)")
        }

        val total = conn.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes
        conn.inputStream.use { input ->
            FileOutputStream(destFile).use { output ->
                val buffer = ByteArray(16 * 1024)
                var downloaded = 0L
                var read = input.read(buffer)
                while (read >= 0) {
                    output.write(buffer, 0, read)
                    downloaded += read
                    if (total > 0L) {
                        onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                    }
                    read = input.read(buffer)
                }
            }
        }
        conn.disconnect()

        if (!destFile.exists() || destFile.length() == 0L) {
            throw IllegalStateException("Downloaded APK is empty")
        }
        destFile
    }

    fun canInstallPackages(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun launchInstaller(apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun cleanOldApks() {
        updatesDir.listFiles()?.forEach { file ->
            if (file.name.endsWith(".apk")) file.delete()
        }
    }

    /**
     * Compares numeric semver segments like "0.0.2" vs "0.0.1" (strips suffixes like "-beta").
     */
    internal fun compareVersions(a: String, b: String): Int {
        val aParts = a.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val bParts = b.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(aParts.size, bParts.size)
        for (i in 0 until maxLen) {
            val av = aParts.getOrElse(i) { 0 }
            val bv = bParts.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }
}

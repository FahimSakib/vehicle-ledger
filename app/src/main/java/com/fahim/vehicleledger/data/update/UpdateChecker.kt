package com.fahim.vehicleledger.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.Html
import android.util.Xml
import androidx.core.content.FileProvider
import com.fahim.vehicleledger.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder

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
 * Uses GitHub's public releases.atom feed first to avoid unauthenticated api.github.com
 * HTTP 403 rate limits on shared mobile carrier IPs, with API fallback only if needed.
 */
class UpdateChecker(private val context: Context) {

    private val updatesDir: File
        get() = File(context.cacheDir, "updates").apply { mkdirs() }

    suspend fun checkForUpdate(): UpdateState = withContext(Dispatchers.IO) {
        try {
            cleanOldApks()

            // Primary: Atom feed (no 60 req/hr API limit on mobile CGNAT IPs)
            val atomCandidate = fetchNewestFromAtomFeed()
            if (atomCandidate != null) {
                return@withContext if (compareVersions(atomCandidate.versionName, BuildConfig.VERSION_NAME) > 0) {
                    val resolved = resolveApkAsset(atomCandidate)
                    if (resolved != null) {
                        UpdateState.Available(resolved)
                    } else {
                        UpdateState.UpToDate(BuildConfig.VERSION_NAME)
                    }
                } else {
                    UpdateState.UpToDate(BuildConfig.VERSION_NAME)
                }
            }

            // Fallback: REST API (only hit if Atom feed returned empty/unreadable)
            fetchFromRestApi()
        } catch (e: Exception) {
            UpdateState.Error(e.localizedMessage ?: "Network error")
        }
    }

    private fun fetchNewestFromAtomFeed(): ReleaseInfo? {
        val feedUrl = "https://github.com/${BuildConfig.GITHUB_REPO}/releases.atom"
        val conn = (URL(feedUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/atom+xml, application/xml, text/xml")
            setRequestProperty("User-Agent", "VehicleLedger/${BuildConfig.VERSION_NAME}")
        }

        val code = conn.responseCode
        if (code == 404) {
            conn.disconnect()
            return null
        }
        if (code !in 200..299) {
            conn.disconnect()
            throw IllegalStateException("Feed HTTP $code")
        }

        var newest: ReleaseInfo? = null
        conn.inputStream.use { stream ->
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(stream, "UTF-8")

            var inEntry = false
            var tagName = ""
            var title = ""
            var content = ""
            var href = ""

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        val name = parser.name
                        if (name == "entry") {
                            inEntry = true
                            title = ""
                            content = ""
                            href = ""
                        } else if (inEntry) {
                            tagName = name
                            if (name == "link") {
                                val rel = parser.getAttributeValue(null, "rel")
                                if (rel == null || rel == "alternate") {
                                    href = parser.getAttributeValue(null, "href").orEmpty()
                                }
                            }
                        }
                    }

                    XmlPullParser.TEXT -> {
                        if (inEntry) {
                            when (tagName) {
                                "title" -> title += parser.text
                                "content" -> content += parser.text
                            }
                        }
                    }

                    XmlPullParser.END_TAG -> {
                        val name = parser.name
                        if (name == tagName) tagName = ""
                        if (name == "entry" && inEntry) {
                            inEntry = false
                            val rawTag = href.substringAfter("/releases/tag/", "").substringBefore("?").substringBefore("#")
                            if (rawTag.isNotBlank()) {
                                val decodedTag = runCatching { URLDecoder.decode(rawTag, "UTF-8") }.getOrDefault(rawTag)
                                val ver = decodedTag.removePrefix("v").removePrefix("V")
                                val plainNotes = Html.fromHtml(content.trim(), Html.FROM_HTML_MODE_COMPACT)
                                    .toString()
                                    .replace(Regex("\\n{3,}"), "\n\n")
                                    .trim()
                                val isPre = ver.startsWith("0.") ||
                                    title.contains("beta", ignoreCase = true) ||
                                    ver.contains("beta", ignoreCase = true) ||
                                    ver.contains("alpha", ignoreCase = true) ||
                                    ver.contains("rc", ignoreCase = true)

                                val candidate = ReleaseInfo(
                                    tagName = decodedTag,
                                    versionName = ver,
                                    releaseNotes = plainNotes,
                                    isPrerelease = isPre,
                                    apkDownloadUrl = "https://github.com/${BuildConfig.GITHUB_REPO}/releases/download/$decodedTag/vehicle-ledger-$decodedTag.apk",
                                    apkSizeBytes = 0L,
                                    htmlUrl = href
                                )
                                if (newest == null || compareVersions(candidate.versionName, newest.versionName) > 0) {
                                    newest = candidate
                                }
                            }
                        }
                    }
                }
                eventType = parser.next()
            }
        }
        conn.disconnect()
        return newest
    }

    private fun resolveApkAsset(release: ReleaseInfo): ReleaseInfo? {
        // 1) Try standard deterministic asset URL (no API rate limit)
        val candidates = listOf(
            release.apkDownloadUrl,
            "https://github.com/${BuildConfig.GITHUB_REPO}/releases/download/${release.tagName}/vehicle-ledger-v${release.versionName}.apk"
        ).distinct()

        for (candidateUrl in candidates) {
            val size = probeAssetSize(candidateUrl)
            if (size >= 0L) {
                return release.copy(apkDownloadUrl = candidateUrl, apkSizeBytes = size)
            }
        }

        // 2) Fallback: query single release tag API only if filename didn't match standard pattern
        return try {
            val apiUrl = "https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases/tags/${release.tagName}"
            val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "VehicleLedger/${BuildConfig.VERSION_NAME}")
            }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return null
            }
            val obj = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            conn.disconnect()
            val assets = obj.optJSONArray("assets") ?: return null
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                if (asset.optString("name", "").endsWith(".apk", ignoreCase = true)) {
                    return release.copy(
                        apkDownloadUrl = asset.optString("browser_download_url", ""),
                        apkSizeBytes = asset.optLong("size", 0L),
                        isPrerelease = obj.optBoolean("prerelease", release.isPrerelease)
                    )
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Returns Content-Length (>= 0) if asset exists, or -1 if missing/unreachable.
     */
    private fun probeAssetSize(urlString: String): Long {
        return try {
            var url = URL(urlString)
            var redirects = 0
            while (true) {
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "HEAD"
                    instanceFollowRedirects = false
                    connectTimeout = 8_000
                    readTimeout = 8_000
                    setRequestProperty("User-Agent", "VehicleLedger/${BuildConfig.VERSION_NAME}")
                }
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308) && redirects < 5) {
                    val next = conn.getHeaderField("Location")
                    conn.disconnect()
                    if (next.isNullOrBlank()) return -1L
                    url = URL(next)
                    redirects++
                } else {
                    val len = conn.contentLengthLong
                    conn.disconnect()
                    return if (code in 200..299) len.coerceAtLeast(0L) else -1L
                }
            }
            -1L
        } catch (_: Exception) {
            -1L
        }
    }

    private fun fetchFromRestApi(): UpdateState {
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
            return UpdateState.UpToDate(BuildConfig.VERSION_NAME)
        }
        if (code !in 200..299) {
            conn.disconnect()
            return UpdateState.Error("HTTP $code")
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
                if (asset.optString("name", "").endsWith(".apk", ignoreCase = true)) {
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
        return if (newest != null && compareVersions(newest.versionName, BuildConfig.VERSION_NAME) > 0) {
            UpdateState.Available(newest)
        } else {
            UpdateState.UpToDate(BuildConfig.VERSION_NAME)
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

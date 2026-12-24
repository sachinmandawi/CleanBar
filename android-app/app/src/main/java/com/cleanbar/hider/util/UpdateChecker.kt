package com.cleanbar.hider.util

import android.content.Context
import com.cleanbar.hider.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipFile

object UpdateChecker {

    val CURRENT_VERSION: String get() = BuildConfig.VERSION_NAME
    private const val GITHUB_API_URL = "https://api.github.com/repos/sachinmandawi/CleanBar/releases/latest"

    data class UpdateResult(
        val hasUpdate: Boolean,
        val latestVersion: String,
        val downloadUrl: String,
        val releaseNotes: String = ""
    )

    suspend fun checkForUpdates(currentVersion: String = CURRENT_VERSION): Result<UpdateResult> = withContext(Dispatchers.IO) {
        try {
            val url = URL(GITHUB_API_URL)
            var connection: HttpURLConnection? = null
            try {
                connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/vnd.github.v3+json")
                    setRequestProperty("User-Agent", "CleanBar-Android-App")
                    connectTimeout = 8000
                    readTimeout = 8000
                }

                val responseCode = connection.responseCode
                if (responseCode == 200) {
                    val responseText = connection.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(responseText)

                    val rawTag = json.optString("tag_name", "").trim()
                    val latestVer = rawTag.removePrefix("v").removePrefix("V")
                    val releaseUrl = json.optString("html_url", "https://github.com/sachinmandawi/CleanBar/releases/latest")
                    val notes = json.optString("body", "")

                    // Find .apk asset url if available, otherwise fallback to release webpage
                    var downloadUrl = releaseUrl
                    val assets = json.optJSONArray("assets")
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.getJSONObject(i)
                            val name = asset.optString("name", "")
                            if (name.endsWith(".apk", ignoreCase = true)) {
                                downloadUrl = asset.optString("browser_download_url", releaseUrl)
                                break
                            }
                        }
                    }

                    val isNewer = isNewerVersion(latestVer, currentVersion)
                    Result.success(
                        UpdateResult(
                            hasUpdate = isNewer,
                            latestVersion = if (rawTag.isNotEmpty()) rawTag else "v$latestVer",
                            downloadUrl = downloadUrl,
                            releaseNotes = notes
                        )
                    )
                } else {
                    Result.failure(Exception("Server returned HTTP $responseCode"))
                }
            } finally {
                connection?.disconnect()
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun formatReleaseNotes(raw: String): String {
        if (raw.isBlank()) return ""
        fun clean(s: String): String = s
            .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
            .replace(Regex("__(.+?)__"), "$1")
            .replace(Regex("`(.+?)`"), "$1")
            .replace(Regex("\\[(.+?)\\]\\((.+?)\\)"), "$1")
            .trim()
        val lines = raw.replace("\r\n", "\n").trim().lines()
        val out = mutableListOf<String>()
        var firstHeadingDone = false
        for (line in lines) {
            val t = line.trim()
            when {
                t.isEmpty() -> { if (out.isNotEmpty() && out.last().isNotEmpty()) out.add("") }
                t.startsWith("### ") -> out.add("🔹 " + clean(t.removePrefix("### ")))
                t.startsWith("## ") -> {
                    val title = clean(t.removePrefix("## "))
                    out.add((if (!firstHeadingDone) "✨ " else "🛠 ") + title)
                    firstHeadingDone = true
                }
                t.startsWith("# ") -> out.add("🎉 " + clean(t.removePrefix("# ")))
                t.startsWith("- ") || t.startsWith("* ") -> out.add("• " + clean(t.drop(2).trimStart()))
                Regex("^\\d+\\.\\s+").containsMatchIn(t) -> out.add("• " + clean(t.replaceFirst(Regex("^\\d+\\.\\s+"), "")))
                else -> out.add(clean(t))
            }
        }
        return out.joinToString("\n").trim()
    }

    suspend fun getReleaseNotes(version: String = CURRENT_VERSION): Result<String> = withContext(Dispatchers.IO) {
        try {
            val tag = version.removePrefix("v").removePrefix("V")
            val url = URL("https://api.github.com/repos/sachinmandawi/CleanBar/releases/tags/v$tag")
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github.v3+json")
                setRequestProperty("User-Agent", "CleanBar-Android-App")
                connectTimeout = 8000
                readTimeout = 8000
            }
            try {
                val code = connection.responseCode
                if (code == 200) {
                    val body = connection.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(body)
                    Result.success(json.optString("body", "").trim())
                } else {
                    Result.failure(Exception("Server returned HTTP $code"))
                }
            } finally {
                connection.disconnect()
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Downloads the release APK into cache/updates and reports progress
     * fractions (0f..1f) whenever the server sends a content length.
     * Cancelling the calling coroutine aborts the download.
     */
    suspend fun downloadUpdate(
        context: Context,
        downloadUrl: String,
        onProgress: (Float) -> Unit
    ): Result<File> = downloadUpdateWithProgress(context, downloadUrl) { done, total ->
        if (total > 0L) onProgress((done.toFloat() / total.toFloat()).coerceIn(0f, 1f))
    }

    internal fun isValidDownloadedApk(
        file: File,
        downloadedBytes: Long,
        expectedTotalBytes: Long,
        contentEncoding: String?
    ): Boolean {
        if (downloadedBytes <= 0L || !file.exists() || !file.isFile) return false
        if (file.length() != downloadedBytes) return false
        val isIdentityEncoding = contentEncoding.isNullOrBlank() ||
            contentEncoding.equals("identity", ignoreCase = true)
        if (expectedTotalBytes > 0L && isIdentityEncoding && downloadedBytes != expectedTotalBytes) {
            return false
        }
        return try {
            ZipFile(file).use { zip -> zip.getEntry("AndroidManifest.xml") != null }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Downloads the release APK into cache/updates and reports throttled byte progress
     * on the main thread. Writes to a temp file, validates APK integrity, and deletes
     * partial files on error or cancellation.
     */
    suspend fun downloadUpdateWithProgress(
        context: Context,
        downloadUrl: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val outFile = File(dir, "cleanbar-update.apk")
        val tempFile = File(dir, "cleanbar-update.apk.part")
        try {
            var currentUrl = downloadUrl
            if (!currentUrl.startsWith("https://", ignoreCase = true)) {
                return@withContext Result.failure(IllegalArgumentException("Only HTTPS update downloads are allowed"))
            }
            var redirectCount = 0
            while (redirectCount < 5) {
                val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/vnd.android.package-archive")
                    setRequestProperty("User-Agent", "CleanBar-Android-App")
                    connectTimeout = 15000
                    readTimeout = 30000
                    instanceFollowRedirects = false
                }
                connection = conn
                val code = conn.responseCode
                if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                    code == HttpURLConnection.HTTP_MOVED_TEMP ||
                    code == HttpURLConnection.HTTP_SEE_OTHER ||
                    code == 307 || code == 308
                ) {
                    val nextUrl = conn.getHeaderField("Location")
                    conn.disconnect()
                    connection = null
                    if (nextUrl.isNullOrBlank()) {
                        return@withContext Result.failure(Exception("Invalid redirect URL"))
                    }
                    val resolved = URL(URL(currentUrl), nextUrl).toString()
                    if (!resolved.startsWith("https://", ignoreCase = true)) {
                        return@withContext Result.failure(SecurityException("Refusing non-HTTPS redirect"))
                    }
                    currentUrl = resolved
                    redirectCount++
                } else {
                    break
                }
            }

            val finalConn = connection ?: return@withContext Result.failure(Exception("Too many redirects"))
            val responseCode = finalConn.responseCode
            if (responseCode !in 200..299) {
                return@withContext Result.failure(Exception("Server returned HTTP $responseCode"))
            }

            val total = finalConn.contentLengthLong
            val encoding = finalConn.contentEncoding
            var downloaded = 0L
            var lastReportAt = 0L
            finalConn.inputStream.use { input ->
                tempFile.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        if (!isActive) throw CancellationException("Download cancelled")
                        if (read == 0) continue
                        out.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastReportAt >= 80L) {
                            lastReportAt = now
                            val bytesSoFar = downloaded
                            withContext(Dispatchers.Main) {
                                onProgress(bytesSoFar, total)
                            }
                        }
                    }
                }
            }
            if (!isValidDownloadedApk(tempFile, downloaded, total, encoding)) {
                tempFile.delete()
                return@withContext Result.failure(Exception("Downloaded update package is incomplete or corrupted"))
            }
            if (outFile.exists()) outFile.delete()
            if (!tempFile.renameTo(outFile)) {
                tempFile.copyTo(outFile, overwrite = true)
                tempFile.delete()
            }
            val finalTotal = if (total > 0L) total else downloaded
            withContext(Dispatchers.Main) {
                onProgress(downloaded, finalTotal)
            }
            Result.success(outFile)
        } catch (e: CancellationException) {
            tempFile.delete()
            throw e
        } catch (e: Exception) {
            tempFile.delete()
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Launches the system package installer for a downloaded update APK.
     * Requires REQUEST_INSTALL_PACKAGES (declared in the manifest); if the user
     * has not granted "Install unknown apps", Android shows its own settings prompt.
     */
    fun installDownloadedApk(context: Context, apkFile: File): Result<Unit> {
        return try {
            val uri = androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Result.success(Unit)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    internal fun isNewerVersion(latest: String, current: String): Boolean {
        if (latest.isEmpty()) return false
        val lParts = latest.removePrefix("v").removePrefix("V")
            .split(".").mapNotNull { it.substringBefore("-").toIntOrNull() }
        val cParts = current.removePrefix("v").removePrefix("V")
            .split(".").mapNotNull { it.substringBefore("-").toIntOrNull() }

        val maxLen = maxOf(lParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val l = lParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (l > c) return true
            if (l < c) return false
        }
        return false
    }
}

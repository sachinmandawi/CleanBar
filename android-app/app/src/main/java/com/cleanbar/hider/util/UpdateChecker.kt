package com.cleanbar.hider.util

import android.content.Context
import com.cleanbar.hider.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.ZipFile

object UpdateChecker {

    val CURRENT_VERSION: String get() = BuildConfig.VERSION_NAME
    private const val GITHUB_API_URL = "https://api.github.com/repos/sachinmandawi/CleanBar/releases/latest"
    const val RELEASES_FALLBACK_URL = "https://github.com/sachinmandawi/CleanBar/releases/latest"
    private val downloadMutex = Mutex()

    data class UpdateResult(
        val hasUpdate: Boolean,
        val latestVersion: String,
        val downloadUrl: String,
        val releaseNotes: String = "",
        val htmlUrl: String = RELEASES_FALLBACK_URL
    )

    private fun safeHttpsOrFallback(raw: String?, fallback: String): String {
        val trimmed = raw?.trim().orEmpty()
        return if (trimmed.startsWith("https://", ignoreCase = true)) trimmed else fallback
    }

    suspend fun checkForUpdates(currentVersion: String = CURRENT_VERSION): Result<UpdateResult> = withContext(Dispatchers.IO) {
        val connRef = AtomicReference<HttpURLConnection?>(null)
        val cancelHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
            if (cause != null) {
                try {
                    connRef.get()?.disconnect()
                } catch (_: Throwable) {
                }
            }
        }
        try {
            val url = URL(GITHUB_API_URL)
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github.v3+json")
                setRequestProperty("User-Agent", "CleanBar-Android-App")
                connectTimeout = 8000
                readTimeout = 8000
            }
            connRef.set(connection)

            val responseCode = connection.responseCode
            if (responseCode == 200) {
                val responseText = connection.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(responseText)

                val rawTag = json.optString("tag_name", "").trim()
                val latestVer = rawTag.removePrefix("v").removePrefix("V")
                val releaseUrl = safeHttpsOrFallback(json.optString("html_url", ""), RELEASES_FALLBACK_URL)
                val notes = json.optString("body", "")

                var downloadUrl = releaseUrl
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        val name = asset.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            downloadUrl = safeHttpsOrFallback(asset.optString("browser_download_url", ""), releaseUrl)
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
                        releaseNotes = notes,
                        htmlUrl = releaseUrl
                    )
                )
            } else {
                Result.failure(Exception("Server returned HTTP $responseCode"))
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            cancelHandle?.dispose()
            try {
                connRef.get()?.disconnect()
            } catch (_: Throwable) {
            }
        }
    }

    private suspend fun fetchReleaseNotesByTag(tagName: String): Result<String> = withContext(Dispatchers.IO) {
        val connRef = AtomicReference<HttpURLConnection?>(null)
        val cancelHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
            if (cause != null) {
                try {
                    connRef.get()?.disconnect()
                } catch (_: Throwable) {
                }
            }
        }
        try {
            val url = URL("https://api.github.com/repos/sachinmandawi/CleanBar/releases/tags/$tagName")
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github.v3+json")
                setRequestProperty("User-Agent", "CleanBar-Android-App")
                connectTimeout = 8000
                readTimeout = 8000
            }
            connRef.set(connection)
            val code = connection.responseCode
            if (code == 200) {
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                Result.success(json.optString("body", "").trim())
            } else {
                Result.failure(Exception("HTTP $code"))
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            cancelHandle?.dispose()
            try {
                connRef.get()?.disconnect()
            } catch (_: Throwable) {
            }
        }
    }

    suspend fun getReleaseNotes(version: String = CURRENT_VERSION): Result<String> {
        val clean = version.removePrefix("v").removePrefix("V")
        val withV = fetchReleaseNotesByTag("v$clean")
        if (withV.isSuccess) return withV
        if (withV.exceptionOrNull()?.message == "HTTP 404") {
            return fetchReleaseNotesByTag(clean)
        }
        return withV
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
     * on the main thread. Serialized with a mutex and written to a unique temp file.
     */
    suspend fun downloadUpdateWithProgress(
        context: Context,
        downloadUrl: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        downloadMutex.withLock {
            val connRef = AtomicReference<HttpURLConnection?>(null)
            val cancelHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
                if (cause != null) {
                    try {
                        connRef.get()?.disconnect()
                    } catch (_: Throwable) {
                    }
                }
            }
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val outFile = File(dir, "cleanbar-update.apk")
            val tempFile = File.createTempFile("cleanbar-update-", ".part", dir)
            try {
                var currentUrl = downloadUrl.trim()
                if (!currentUrl.startsWith("https://", ignoreCase = true)) {
                    tempFile.delete()
                    return@withLock Result.failure(IllegalArgumentException("Only HTTPS update downloads are allowed"))
                }
                var redirectCount = 0
                while (redirectCount < 5) {
                    if (!isActive) throw CancellationException("Download cancelled")
                    val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        setRequestProperty("Accept", "application/vnd.android.package-archive")
                        setRequestProperty("User-Agent", "CleanBar-Android-App")
                        connectTimeout = 15000
                        readTimeout = 30000
                        instanceFollowRedirects = false
                    }
                    connRef.set(conn)
                    val code = conn.responseCode
                    if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                        code == HttpURLConnection.HTTP_MOVED_TEMP ||
                        code == HttpURLConnection.HTTP_SEE_OTHER ||
                        code == 307 || code == 308
                    ) {
                        val nextUrl = conn.getHeaderField("Location")
                        conn.disconnect()
                        connRef.set(null)
                        if (nextUrl.isNullOrBlank()) {
                            tempFile.delete()
                            return@withLock Result.failure(Exception("Invalid redirect URL"))
                        }
                        val resolved = URL(URL(currentUrl), nextUrl).toString()
                        if (!resolved.startsWith("https://", ignoreCase = true)) {
                            tempFile.delete()
                            return@withLock Result.failure(SecurityException("Refusing non-HTTPS redirect"))
                        }
                        currentUrl = resolved
                        redirectCount++
                    } else {
                        break
                    }
                }

                val finalConn = connRef.get() ?: run {
                    tempFile.delete()
                    return@withLock Result.failure(Exception("Too many redirects"))
                }
                val responseCode = finalConn.responseCode
                if (responseCode !in 200..299) {
                    tempFile.delete()
                    return@withLock Result.failure(Exception("Server returned HTTP $responseCode"))
                }

                val total = finalConn.contentLengthLong
                val encoding = finalConn.contentEncoding
                var downloaded = 0L
                var lastReportAt = 0L
                finalConn.inputStream.use { input ->
                    tempFile.outputStream().use { out ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            if (!isActive) throw CancellationException("Download cancelled")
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
                    return@withLock Result.failure(Exception("Downloaded update package is incomplete or corrupted"))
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
                cancelHandle?.dispose()
                try {
                    connRef.get()?.disconnect()
                } catch (_: Throwable) {
                }
            }
        }
    }

    /**
     * Launches the system package installer for a downloaded update APK.
     */
    fun installDownloadedApk(context: Context, apkFile: File): Result<Unit> {
        if (!apkFile.exists() || !apkFile.isFile) {
            return Result.failure(IllegalStateException("Update file no longer exists. Please download again."))
        }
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
            .split(".").mapNotNull { it.substringBefore("-").substringBefore("+").toIntOrNull() }
        val cParts = current.removePrefix("v").removePrefix("V")
            .split(".").mapNotNull { it.substringBefore("-").substringBefore("+").toIntOrNull() }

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

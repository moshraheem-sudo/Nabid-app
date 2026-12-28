package com.nabd.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.nabd.app.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.coroutines.coroutineContext

data class AppUpdateInfo(
    val versionName: String,
    val title: String,
    val notes: String,
    val downloadUrl: String,
    val fileName: String,
    val expectedSizeBytes: Long,
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

sealed interface UpdateDownloadResult {
    data class Success(val apkFile: File) : UpdateDownloadResult
    data class Error(val message: String) : UpdateDownloadResult
}

sealed interface InstallLaunchResult {
    data object Launched : InstallLaunchResult
    data object PermissionRequired : InstallLaunchResult
    data class Error(val message: String) : InstallLaunchResult
}

object AppUpdater {
    private const val REPO_OWNER = "moshraheem-sudo"
    private const val REPO_NAME = "Nabid-app"
    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"
    private const val ALL_RELEASES_URL =
        "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases?per_page=10"
    private const val MAX_REDIRECTS = 6
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 25_000
    private const val MIN_VALID_APK_BYTES = 100_000L

    fun currentVersionName(): String = BuildConfig.VERSION_NAME

    suspend fun checkForUpdate(
        currentVersion: String = currentVersionName(),
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val latestResult = fetchJson(LATEST_RELEASE_URL)
            val candidateObj: JSONObject? = when {
                latestResult.first == HttpURLConnection.HTTP_OK && latestResult.second != null -> {
                    val obj = JSONObject(latestResult.second!!)
                    if (extractApkAsset(obj) != null) obj else null
                }
                else -> null
            } ?: run {
                // Fallback: inspect recent published releases in case the latest tag has no APK asset yet
                val listResult = fetchJson(ALL_RELEASES_URL)
                if (listResult.first == HttpURLConnection.HTTP_OK && listResult.second != null) {
                    val arr = JSONArray(listResult.second!!)
                    selectBestRelease(arr)
                } else {
                    if (latestResult.first == HttpURLConnection.HTTP_NOT_FOUND ||
                        listResult.first == HttpURLConnection.HTTP_NOT_FOUND
                    ) {
                        return@withContext UpdateCheckResult.UpToDate(currentVersion)
                    }
                    return@withContext UpdateCheckResult.Error(
                        "تعذر الاتصال بخادم التحديثات حالياً. تحقق من اتصال الإنترنت وحاول مجدداً.",
                    )
                }
            }

            if (candidateObj == null) {
                return@withContext UpdateCheckResult.UpToDate(currentVersion)
            }

            val rawTag = candidateObj.optString("tag_name").ifBlank { candidateObj.optString("name") }
            val cleanVersion = normalizeVersion(rawTag)
            if (cleanVersion.isBlank() || !isVersionNewer(cleanVersion, currentVersion)) {
                return@withContext UpdateCheckResult.UpToDate(currentVersion)
            }

            val asset = extractApkAsset(candidateObj)
                ?: return@withContext UpdateCheckResult.UpToDate(currentVersion)

            val downloadUrl = asset.optString("browser_download_url")
            if (!downloadUrl.startsWith("https://")) {
                return@withContext UpdateCheckResult.Error("رابط التحديث غير صالح حالياً.")
            }

            val sanitizedNotes = sanitizeNotes(candidateObj.optString("body"))
            val rawTitle = candidateObj.optString("name").trim()
            val sanitizedTitle = if (rawTitle.contains("github", ignoreCase = true) || rawTitle.isBlank()) {
                "الإصدار $cleanVersion"
            } else {
                rawTitle
            }

            UpdateCheckResult.UpdateAvailable(
                AppUpdateInfo(
                    versionName = cleanVersion,
                    title = sanitizedTitle,
                    notes = sanitizedNotes,
                    downloadUrl = downloadUrl,
                    fileName = asset.optString("name").ifBlank { "nabd-$cleanVersion.apk" },
                    expectedSizeBytes = asset.optLong("size", 0L).coerceAtLeast(0L),
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            UpdateCheckResult.Error(
                "تعذر التحقق من التحديثات حالياً. تأكد من اتصالك بالإنترنت وحاول مرة أخرى.",
            )
        }
    }

    suspend fun downloadUpdate(
        context: Context,
        info: AppUpdateInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): UpdateDownloadResult = withContext(Dispatchers.IO) {
        if (!info.downloadUrl.startsWith("https://")) {
            return@withContext UpdateDownloadResult.Error("رابط تنزيل التحديث غير آمن.")
        }
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Remove stale APKs to keep storage clean
        updatesDir.listFiles()?.forEach { old ->
            if (old.isFile && old.name.endsWith(".tmp")) runCatching { old.delete() }
        }
        val tmpFile = File(updatesDir, "nabd-update.apk.tmp")
        val finalFile = File(updatesDir, "nabd-update.apk")
        var connection: HttpURLConnection? = null

        try {
            connection = openFollowingRedirects(info.downloadUrl, accept = "application/octet-stream")
            val code = connection.responseCode
            if (code !in 200..299) {
                return@withContext UpdateDownloadResult.Error(
                    "تعذر تنزيل التحديث حالياً (رمز $code). حاول مرة أخرى لاحقاً.",
                )
            }

            val headerTotal = connection.contentLengthLong
            val totalBytes = when {
                headerTotal > 0L -> headerTotal
                info.expectedSizeBytes > 0L -> info.expectedSizeBytes
                else -> -1L
            }

            var downloaded = 0L
            var lastEmitMs = 0L
            onProgress(0L, totalBytes)

            connection.inputStream.use { input ->
                FileOutputStream(tmpFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmitMs >= 80L || (totalBytes > 0L && downloaded >= totalBytes)) {
                            lastEmitMs = now
                            onProgress(downloaded, totalBytes)
                        }
                    }
                    output.flush()
                }
            }

            onProgress(downloaded, if (totalBytes > 0L) totalBytes else downloaded)

            if (!isValidApkFile(tmpFile)) {
                runCatching { tmpFile.delete() }
                return@withContext UpdateDownloadResult.Error(
                    "اكتمل التنزيل لكن الملف غير مكتمل أو تالف. يرجى إعادة المحاولة.",
                )
            }

            if (finalFile.exists()) finalFile.delete()
            if (!tmpFile.renameTo(finalFile)) {
                tmpFile.copyTo(finalFile, overwrite = true)
                tmpFile.delete()
            }

            UpdateDownloadResult.Success(finalFile)
        } catch (e: CancellationException) {
            runCatching { tmpFile.delete() }
            throw e
        } catch (_: Exception) {
            runCatching { tmpFile.delete() }
            UpdateDownloadResult.Error(
                "انقطع تنزيل التحديث. تحقق من الإنترنت وأعد المحاولة.",
            )
        } finally {
            connection?.disconnect()
        }
    }

    fun installApk(context: Context, apkFile: File): InstallLaunchResult {
        if (!apkFile.isFile || apkFile.length() < MIN_VALID_APK_BYTES) {
            return InstallLaunchResult.Error("ملف التحديث غير موجود. يرجى تنزيله مرة أخرى.")
        }
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !context.packageManager.canRequestPackageInstalls()
            ) {
                val permIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(permIntent)
                return InstallLaunchResult.PermissionRequired
            }

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile,
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(installIntent)
            InstallLaunchResult.Launched
        } catch (_: Exception) {
            InstallLaunchResult.Error("تعذر فتح مثبت التطبيق على هذا الجهاز.")
        }
    }

    fun formatBytesMb(bytes: Long): String {
        if (bytes <= 0L) return "0.0"
        return String.format(Locale.US, "%.1f", bytes.toDouble() / (1024.0 * 1024.0))
    }

    fun normalizeVersion(raw: String): String {
        val trimmed = raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .trim()
        val match = Regex("""\d+(?:\.\d+)*""").find(trimmed)
        return match?.value.orEmpty()
    }

    fun parseVersionParts(version: String): List<Int> {
        val normalized = normalizeVersion(version)
        if (normalized.isBlank()) return emptyList()
        return normalized.split('.').map { it.toIntOrNull() ?: 0 }
    }

    fun isVersionNewer(remoteVersion: String, localVersion: String): Boolean {
        val remoteParts = parseVersionParts(remoteVersion)
        val localParts = parseVersionParts(localVersion)
        if (remoteParts.isEmpty()) return false
        if (localParts.isEmpty()) return true
        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r != l) return r > l
        }
        return false
    }

    private fun selectBestRelease(arr: JSONArray): JSONObject? {
        var bestObj: JSONObject? = null
        var bestVersion = ""
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (obj.optBoolean("draft", false)) continue
            if (extractApkAsset(obj) == null) continue
            val ver = normalizeVersion(obj.optString("tag_name").ifBlank { obj.optString("name") })
            if (ver.isBlank()) continue
            if (bestObj == null || isVersionNewer(ver, bestVersion)) {
                bestObj = obj
                bestVersion = ver
            }
        }
        return bestObj
    }

    private fun extractApkAsset(releaseObj: JSONObject): JSONObject? {
        val assets = releaseObj.optJSONArray("assets") ?: return null
        val apkAssets = mutableListOf<JSONObject>()
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name").lowercase(Locale.ROOT)
            val url = asset.optString("browser_download_url")
            if (name.endsWith(".apk") && url.startsWith("https://")) {
                apkAssets.add(asset)
            }
        }
        return apkAssets.firstOrNull {
            val n = it.optString("name").lowercase(Locale.ROOT)
            n.contains("nabd") || n.contains("nabid")
        } ?: apkAssets.firstOrNull()
    }

    private fun sanitizeNotes(raw: String): String {
        if (raw.isBlank()) return ""
        return raw.lineSequence()
            .filterNot { line ->
                line.contains("github", ignoreCase = true) ||
                    line.contains("http://", ignoreCase = true) ||
                    line.contains("https://", ignoreCase = true)
            }
            .joinToString("\n")
            .trim()
            .take(500)
    }

    private fun isValidApkFile(file: File): Boolean {
        if (!file.isFile || file.length() < MIN_VALID_APK_BYTES) return false
        return runCatching {
            FileInputStream(file).use { input ->
                val b0 = input.read()
                val b1 = input.read()
                b0 == 0x50 && b1 == 0x4B // ZIP / APK magic header "PK"
            }
        }.getOrDefault(false)
    }

    private fun fetchJson(urlString: String): Pair<Int, String?> {
        var conn: HttpURLConnection? = null
        return try {
            conn = openFollowingRedirects(urlString, accept = "application/vnd.github+json")
            val code = conn.responseCode
            val body = if (code == HttpURLConnection.HTTP_OK) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                null
            }
            code to body
        } finally {
            conn?.disconnect()
        }
    }

    private fun openFollowingRedirects(initialUrl: String, accept: String): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(MAX_REDIRECTS) {
            require(currentUrl.startsWith("https://")) { "Insecure redirect blocked" }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", accept)
                setRequestProperty("User-Agent", "NabdApp/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    error("Empty redirect location")
                }
                currentUrl = if (location.startsWith("https://")) {
                    location
                } else {
                    URL(URL(currentUrl), location).toString()
                }
            } else {
                return conn
            }
        }
        error("Too many redirects")
    }
}

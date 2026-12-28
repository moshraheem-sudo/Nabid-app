package com.nabd.app.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Coordinates deletion of local cached video files and optional remote cloud storage objects.
 *
 * Note: Firebase Storage buckets must be enabled manually in the Firebase Console
 * (outside the automatic Firestore/Auth setup). When a video stores an authenticated
 * HTTPS delete URL or Storage REST endpoint, this helper cleans it up safely.
 */
object CloudMediaStorage {
    private const val TAG = "CloudMediaStorage"

    suspend fun deleteVideoMedia(
        video: VideoItem,
        videosDir: File,
        bearerToken: String? = null,
    ): Boolean = withContext(Dispatchers.IO) {
        var localDeleted = true
        if (video.sourceType == SourceType.FILE) {
            val file = if (video.localFileName.isNotBlank()) {
                File(videosDir, video.localFileName)
            } else {
                File(video.source)
            }
            if (file.exists()) {
                localDeleted = runCatching { file.delete() }.getOrDefault(false)
            }
        }

        if (video.storagePath.startsWith("https://")) {
            runCatching {
                val conn = URL(video.storagePath).openConnection() as HttpURLConnection
                conn.requestMethod = "DELETE"
                conn.connectTimeout = 10_000
                conn.readTimeout = 10_000
                if (!bearerToken.isNullOrBlank()) {
                    conn.setRequestProperty("Authorization", "Bearer $bearerToken")
                }
                val code = conn.responseCode
                conn.disconnect()
                if (code !in 200..299 && code != 404) {
                    Log.w(TAG, "Remote storage delete returned HTTP $code for ${video.id}")
                }
            }.onFailure { t ->
                Log.w(TAG, "Remote storage delete skipped/failed for ${video.id}", t)
            }
        }
        localDeleted
    }
}

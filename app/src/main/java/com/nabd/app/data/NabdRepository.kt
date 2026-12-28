package com.nabd.app.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Local device cache for downloaded video states, local published video files,
 * guest auto-scroll preference, and bundled demo catalog.
 * Authentication and cloud data live exclusively in NabdFirebaseRepository (Google Sign-In + Firestore).
 */
class NabdRepository(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    val videosDir: File = File(appContext.filesDir, "videos")

    private val _downloads = MutableStateFlow(loadDownloadStates())
    val downloads: StateFlow<Map<String, DownloadState>> = _downloads.asStateFlow()

    private val _localVideos = MutableStateFlow(loadUserVideos())
    val localVideos: StateFlow<List<VideoItem>> = _localVideos.asStateFlow()

    private val _localAutoScroll = MutableStateFlow(prefs.getBoolean(KEY_AUTO_SCROLL, false))
    val localAutoScroll: StateFlow<Boolean> = _localAutoScroll.asStateFlow()

    private val _languagePref = MutableStateFlow(prefs.getString(KEY_APP_LANGUAGE, "system") ?: "system")
    val languagePref: StateFlow<String> = _languagePref.asStateFlow()

    private val _themePref = MutableStateFlow(prefs.getString(KEY_APP_THEME, "obsidian") ?: "obsidian")
    val themePref: StateFlow<String> = _themePref.asStateFlow()

    private val _globalMuted = MutableStateFlow(prefs.getBoolean(KEY_GLOBAL_MUTE, false))
    val globalMuted: StateFlow<Boolean> = _globalMuted.asStateFlow()

    private val _localStories = MutableStateFlow(loadLocalStories())
    val localStories: StateFlow<List<StoryItem>> = _localStories.asStateFlow()

    fun setLocalAutoScroll(enabled: Boolean) {
        _localAutoScroll.value = enabled
        prefs.edit().putBoolean(KEY_AUTO_SCROLL, enabled).apply()
    }

    fun setLanguagePref(code: String) {
        _languagePref.value = code
        prefs.edit().putString(KEY_APP_LANGUAGE, code).apply()
    }

    fun setThemePref(modeKey: String) {
        _themePref.value = modeKey
        prefs.edit().putString(KEY_APP_THEME, modeKey).apply()
    }

    fun setGlobalMuted(muted: Boolean) {
        _globalMuted.value = muted
        prefs.edit().putBoolean(KEY_GLOBAL_MUTE, muted).apply()
    }

    @Synchronized
    fun addLocalStory(story: StoryItem) {
        val now = System.currentTimeMillis()
        val normalized = story.copy(
            localFileName = if (story.sourceType == SourceType.FILE && story.source.isNotBlank()) {
                File(story.source).name
            } else story.localFileName,
        )
        val next = (listOf(normalized) + _localStories.value.filterNot { it.id == normalized.id })
            .filterNot { it.isExpired(now) }
            .take(60)
        _localStories.value = next
        persistLocalStories(next)
    }

    @Synchronized
    fun removeLocalStory(storyId: String) {
        val target = _localStories.value.firstOrNull { it.id == storyId }
        if (target != null) {
            if (target.sourceType == SourceType.FILE && target.source.isNotBlank()) {
                runCatching { File(target.source).delete() }
            }
            if (target.audioFileName.isNotBlank()) {
                runCatching { File(videosDir, target.audioFileName).delete() }
            }
        }
        val next = _localStories.value.filterNot { it.id == storyId }
        _localStories.value = next
        persistLocalStories(next)
    }

    @Synchronized
    fun pruneExpiredLocalStories() {
        val now = System.currentTimeMillis()
        val kept = _localStories.value.filterNot { item ->
            val exp = item.isExpired(now)
            if (exp) {
                if (item.sourceType == SourceType.FILE && item.source.isNotBlank()) {
                    runCatching { File(item.source).delete() }
                }
                if (item.audioFileName.isNotBlank()) {
                    runCatching { File(videosDir, item.audioFileName).delete() }
                }
            }
            exp
        }
        if (kept.size != _localStories.value.size) {
            _localStories.value = kept
            persistLocalStories(kept)
        }
    }

    @Synchronized
    fun addUserVideo(video: VideoItem) {
        val normalized = video.copy(
            localFileName = if (video.sourceType == SourceType.FILE) File(video.source).name else video.localFileName,
        )
        val next = listOf(normalized) + _localVideos.value.filterNot { it.id == normalized.id }
        _localVideos.value = next
        persistUserVideos(next)
    }

    @Synchronized
    fun updateLocalVideo(
        videoId: String,
        title: String,
        description: String,
        hashtags: List<String>,
        mentions: List<String>,
    ) {
        val next = _localVideos.value.map { item ->
            if (item.id == videoId) {
                item.copy(
                    title = title,
                    description = description,
                    hashtags = hashtags,
                    mentions = mentions,
                )
            } else item
        }
        _localVideos.value = next
        persistUserVideos(next)
    }

    @Synchronized
    fun updateLocalSeriesMeta(
        videoId: String,
        seriesId: String,
        seriesTitle: String,
        partIndex: Int,
        totalParts: Int,
        isSeriesHead: Boolean,
    ) {
        val next = _localVideos.value.map { item ->
            if (item.id == videoId) {
                item.copy(
                    seriesId = seriesId,
                    seriesTitle = seriesTitle,
                    partIndex = partIndex.coerceAtLeast(1),
                    totalParts = totalParts.coerceAtLeast(1),
                    isSeriesHead = isSeriesHead,
                )
            } else item
        }
        _localVideos.value = next
        persistUserVideos(next)
    }

    @Synchronized
    fun removeLocalVideo(videoId: String) {
        val target = _localVideos.value.firstOrNull { it.id == videoId }
        if (target != null) {
            if (target.sourceType == SourceType.FILE) runCatching { File(target.source).delete() }
            if (target.audioFileName.isNotBlank()) runCatching { File(videosDir, target.audioFileName).delete() }
        }
        val next = _localVideos.value.filterNot { it.id == videoId }
        _localVideos.value = next
        persistUserVideos(next)
    }

    @Synchronized
    fun clearUserLocalData(userId: String) {
        val remaining = _localVideos.value.filterNot { item ->
            val owned = item.authorId == userId
            if (owned) {
                if (item.sourceType == SourceType.FILE) runCatching { File(item.source).delete() }
                if (item.audioFileName.isNotBlank()) runCatching { File(videosDir, item.audioFileName).delete() }
            }
            owned
        }
        _localVideos.value = remaining
        persistUserVideos(remaining)

        val remainingStories = _localStories.value.filterNot { item ->
            val owned = item.ownerId == userId
            if (owned) {
                if (item.sourceType == SourceType.FILE && item.source.isNotBlank()) {
                    runCatching { File(item.source).delete() }
                }
                if (item.audioFileName.isNotBlank()) {
                    runCatching { File(videosDir, item.audioFileName).delete() }
                }
            }
            owned
        }
        _localStories.value = remainingStories
        persistLocalStories(remainingStories)
    }

    @Synchronized
    fun markDownloadStarted(id: String) {
        val next = _downloads.value + (id to DownloadState.InProgress(-1f))
        _downloads.value = next
        persistDownloadStates(next)
    }

    @Synchronized
    fun markDownloadProgress(id: String, progress: Float) {
        val current = _downloads.value
        if (current[id] is DownloadState.InProgress) {
            _downloads.value = current + (id to DownloadState.InProgress(progress))
        }
    }

    @Synchronized
    fun markDownloadDone(id: String, displayName: String, mediaUri: String = "") {
        val next = _downloads.value + (id to DownloadState.Done(displayName, mediaUri))
        _downloads.value = next
        persistDownloadStates(next)
    }

    @Synchronized
    fun markDownloadFailed(id: String, message: String) {
        val next = _downloads.value + (id to DownloadState.Failed(message))
        _downloads.value = next
        persistDownloadStates(next)
    }

    fun profileFor(
        authorId: String,
        fallbackName: String? = null,
        fallbackUsername: String? = null,
        publicProfiles: Map<String, AuthorProfile> = emptyMap(),
    ): AuthorProfile {
        if (authorId == OFFICIAL_ID) return OFFICIAL_PROFILE
        publicProfiles[authorId]?.let { return it }
        return AuthorProfile(
            id = authorId,
            displayName = fallbackName?.takeIf { it.isNotBlank() && it != "أنت" } ?: "عضو نبض",
            username = fallbackUsername?.takeIf { it.isNotBlank() } ?: "member",
            bio = "",
            createdAt = 0L,
        )
    }

    private fun persistUserVideos(videos: List<VideoItem>) {
        val array = JSONArray()
        videos.forEach { item ->
            val tags = JSONArray().apply { item.hashtags.forEach { put(it) } }
            val ments = JSONArray().apply { item.mentions.forEach { put(it) } }
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("description", item.description)
                    .put("hashtags", tags)
                    .put("mentions", ments)
                    .put("authorId", item.authorId)
                    .put("author", item.author)
                    .put("authorUsername", item.authorUsername)
                    .put("mediaType", item.mediaType)
                    .put("fileName", item.localFileName.ifBlank { File(item.source).name })
                    .put("audioFileName", item.audioFileName)
                    .put("audioTitle", item.audioTitle)
                    .put("audioMimeType", item.audioMimeType)
                    .put("mimeType", item.mimeType)
                    .put("createdAt", item.createdAt)
                    .put("seriesId", item.seriesId)
                    .put("seriesTitle", item.seriesTitle)
                    .put("partIndex", item.partIndex)
                    .put("totalParts", item.totalParts)
                    .put("isSeriesHead", item.isSeriesHead)
                    .put("durationMs", item.durationMs),
            )
        }
        prefs.edit().putString(KEY_USER_VIDEOS, array.toString()).apply()
    }

    private fun loadUserVideos(): List<VideoItem> {
        val raw = prefs.getString(KEY_USER_VIDEOS, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            val result = ArrayList<VideoItem>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val authorId = obj.optString("authorId", "")
                val fileName = obj.optString("fileName")
                if (id.isBlank() || fileName.isBlank() || id.startsWith("demo_") || authorId == OFFICIAL_ID) continue
                val file = File(videosDir, fileName)
                if (!file.isFile || file.length() <= 0L) continue
                val tagsJson = obj.optJSONArray("hashtags")
                val tags = buildList {
                    if (tagsJson != null) {
                        for (t in 0 until tagsJson.length()) {
                            tagsJson.optString(t).takeIf { it.isNotBlank() }?.let { add(it) }
                        }
                    }
                }
                val mentsJson = obj.optJSONArray("mentions")
                val ments = buildList {
                    if (mentsJson != null) {
                        for (m in 0 until mentsJson.length()) {
                            mentsJson.optString(m).takeIf { it.isNotBlank() }?.let { add(it) }
                        }
                    }
                }
                val audioFile = obj.optString("audioFileName")
                val resolvedAudioPath = if (audioFile.isNotBlank()) {
                    File(videosDir, audioFile).takeIf { it.isFile && it.length() > 0L }?.absolutePath.orEmpty()
                } else ""
                result += VideoItem(
                    id = id,
                    title = obj.optString("title", "منشور"),
                    description = obj.optString("description", ""),
                    hashtags = tags,
                    mentions = ments,
                    author = obj.optString("author", "عضو نبض"),
                    authorUsername = obj.optString("authorUsername", "member"),
                    authorId = obj.optString("authorId", ""),
                    mediaType = obj.optString("mediaType", "VIDEO"),
                    sourceType = SourceType.FILE,
                    source = file.absolutePath,
                    localFileName = fileName,
                    audioSourceType = if (resolvedAudioPath.isNotBlank()) "FILE" else "",
                    audioSource = resolvedAudioPath,
                    audioFileName = if (resolvedAudioPath.isNotBlank()) audioFile else "",
                    audioTitle = obj.optString("audioTitle", ""),
                    audioMimeType = obj.optString("audioMimeType", ""),
                    baseLikes = 0,
                    mimeType = obj.optString("mimeType", "video/mp4"),
                    createdAt = obj.optLong("createdAt", 0L),
                    seriesId = obj.optString("seriesId", ""),
                    seriesTitle = obj.optString("seriesTitle", ""),
                    partIndex = obj.optInt("partIndex", 1).coerceAtLeast(1),
                    totalParts = obj.optInt("totalParts", 1).coerceAtLeast(1),
                    isSeriesHead = obj.optBoolean("isSeriesHead", true),
                    durationMs = obj.optLong("durationMs", 0L),
                )
            }
            result
        } catch (t: Throwable) {
            Log.w(TAG, "Could not read local videos", t)
            emptyList()
        }
    }

    private fun loadDownloadStates(): Map<String, DownloadState> {
        val raw = prefs.getString(KEY_DOWNLOADS, null) ?: return emptyMap()
        return try {
            val root = JSONObject(raw)
            val result = LinkedHashMap<String, DownloadState>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val obj = root.optJSONObject(id) ?: continue
                when (obj.optString("state")) {
                    "done" -> result[id] = DownloadState.Done(
                        displayName = obj.optString("displayName", "فيديو"),
                        mediaUri = obj.optString("mediaUri", ""),
                    )
                    "failed" -> result[id] = DownloadState.Failed(
                        obj.optString("message", "تعذر حفظ الفيديو."),
                    )
                }
            }
            result
        } catch (t: Throwable) {
            Log.w(TAG, "Could not read download states", t)
            emptyMap()
        }
    }

    private fun persistDownloadStates(states: Map<String, DownloadState>) {
        val root = JSONObject()
        states.forEach { (id, state) ->
            val obj = when (state) {
                is DownloadState.Done -> JSONObject()
                    .put("state", "done")
                    .put("displayName", state.displayName)
                    .put("mediaUri", state.mediaUri)
                is DownloadState.Failed -> JSONObject()
                    .put("state", "failed")
                    .put("message", state.message)
                else -> null
            }
            if (obj != null) root.put(id, obj)
        }
        prefs.edit().putString(KEY_DOWNLOADS, root.toString()).apply()
    }

    private fun persistLocalStories(stories: List<StoryItem>) {
        val array = JSONArray()
        stories.forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("ownerId", item.ownerId)
                    .put("authorName", item.authorName)
                    .put("authorUsername", item.authorUsername)
                    .put("authorPhotoUrl", item.authorPhotoUrl)
                    .put("mediaType", item.mediaType)
                    .put("fileName", item.localFileName.ifBlank { if (item.source.isNotBlank()) File(item.source).name else "" })
                    .put("inlineDataUri", item.inlineDataUri)
                    .put("audioFileName", item.audioFileName)
                    .put("audioTitle", item.audioTitle)
                    .put("audioMimeType", item.audioMimeType)
                    .put("mimeType", item.mimeType)
                    .put("caption", item.caption)
                    .put("createdAt", item.createdAt)
                    .put("expiresAtMs", item.expiresAtMs),
            )
        }
        prefs.edit().putString(KEY_LOCAL_STORIES, array.toString()).apply()
    }

    private fun loadLocalStories(): List<StoryItem> {
        val raw = prefs.getString(KEY_LOCAL_STORIES, null) ?: return emptyList()
        val now = System.currentTimeMillis()
        return try {
            val array = JSONArray(raw)
            val result = ArrayList<StoryItem>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val ownerId = obj.optString("ownerId")
                val expiresAt = obj.optLong("expiresAtMs", 0L)
                val fileName = obj.optString("fileName")
                val inlineUri = obj.optString("inlineDataUri")
                if (id.isBlank() || ownerId.isBlank() || (expiresAt in 1L..now)) continue
                val file = if (fileName.isNotBlank()) File(videosDir, fileName) else null
                val hasFile = file != null && file.isFile && file.length() > 0L
                if (!hasFile && inlineUri.isBlank()) continue
                val audioFile = obj.optString("audioFileName")
                val resolvedAudioPath = if (audioFile.isNotBlank()) {
                    File(videosDir, audioFile).takeIf { it.isFile && it.length() > 0L }?.absolutePath.orEmpty()
                } else ""
                result += StoryItem(
                    id = id,
                    ownerId = ownerId,
                    authorName = obj.optString("authorName", "عضو نبض"),
                    authorUsername = obj.optString("authorUsername", "member"),
                    authorPhotoUrl = obj.optString("authorPhotoUrl", ""),
                    mediaType = obj.optString("mediaType", "PHOTO"),
                    sourceType = SourceType.FILE,
                    source = if (hasFile && file != null) file.absolutePath else "",
                    localFileName = if (hasFile) fileName else "",
                    inlineDataUri = inlineUri,
                    audioSourceType = if (resolvedAudioPath.isNotBlank()) "FILE" else "",
                    audioSource = resolvedAudioPath,
                    audioFileName = if (resolvedAudioPath.isNotBlank()) audioFile else "",
                    audioTitle = obj.optString("audioTitle", ""),
                    audioMimeType = obj.optString("audioMimeType", ""),
                    mimeType = obj.optString("mimeType", "image/jpeg"),
                    caption = obj.optString("caption", ""),
                    createdAt = obj.optLong("createdAt", 0L),
                    expiresAtMs = expiresAt,
                )
            }
            result
        } catch (t: Throwable) {
            Log.w(TAG, "Could not read local stories", t)
            emptyList()
        }
    }

    companion object {
        private const val TAG = "NabdRepository"
        private const val PREFS_NAME = "nabd_store"
        private const val KEY_USER_VIDEOS = "user_videos"
        private const val KEY_LOCAL_STORIES = "local_stories"
        private const val KEY_DOWNLOADS = "download_states"
        private const val KEY_AUTO_SCROLL = "auto_scroll_enabled"
        private const val KEY_GLOBAL_MUTE = "global_video_mute"
        private const val KEY_APP_LANGUAGE = "app_language"
        private const val KEY_APP_THEME = "app_theme"

        const val MAX_COMMENT_LENGTH = 300
        const val OFFICIAL_ID = "nabd_official"
        const val OFFICIAL_USERNAME = "nabd"

        val OFFICIAL_PROFILE = AuthorProfile(
            id = OFFICIAL_ID,
            displayName = "نبض",
            username = OFFICIAL_USERNAME,
            bio = "الحساب الرسمي لتطبيق نبض. مقاطع مختارة من أجمل اللحظات.",
            createdAt = java.util.GregorianCalendar(2026, java.util.Calendar.DECEMBER, 28, 12, 0, 0).timeInMillis,
            isOfficial = true,
        )

        val DEMO_VIDEOS: List<VideoItem> = emptyList()
    }
}

package com.nabd.app.data

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class SavedPostDraft(
    val id: String,
    val mediaPath: String,
    val isPhoto: Boolean,
    val description: String = "",
    val hashtags: List<String> = emptyList(),
    val mentions: List<String> = emptyList(),
    val coverTimeMs: Long = 0L,
    val musicPath: String = "",
    val musicTitle: String = "",
    val audioMixModeName: String = AudioMixMode.ORIGINAL.name,
    val filterName: String = EditorFilter.NONE.name,
    val createdAt: Long = System.currentTimeMillis(),
) {
    fun toMediaEditConfig(): MediaEditConfig {
        val musicUri = musicPath.takeIf { it.isNotBlank() && File(it).isFile }?.let { Uri.fromFile(File(it)) }
        val mix = AudioMixMode.entries.firstOrNull { it.name == audioMixModeName } ?: AudioMixMode.ORIGINAL
        val filter = EditorFilter.entries.firstOrNull { it.name == filterName } ?: EditorFilter.NONE
        return MediaEditConfig(
            filter = filter,
            coverTimeMs = coverTimeMs,
            musicUri = musicUri,
            musicTitle = musicTitle,
            audioMixMode = mix,
        )
    }
}

object DraftsStorage {
    private const val PREFS_NAME = "nabd_drafts_v1"
    private const val KEY_LIST = "drafts_json"

    private fun draftsDir(context: Context): File =
        File(context.filesDir, "nabd_drafts").apply { mkdirs() }

    fun loadDrafts(context: Context): List<SavedPostDraft> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LIST, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val mediaPath = obj.optString("mediaPath")
                    if (id.isBlank() || mediaPath.isBlank() || !File(mediaPath).isFile) continue
                    val tagsArr = obj.optJSONArray("hashtags") ?: JSONArray()
                    val mentionsArr = obj.optJSONArray("mentions") ?: JSONArray()
                    val tags = (0 until tagsArr.length()).mapNotNull { tagsArr.optString(it).takeIf { t -> t.isNotBlank() } }
                    val mentions = (0 until mentionsArr.length()).mapNotNull { mentionsArr.optString(it).takeIf { m -> m.isNotBlank() } }
                    add(
                        SavedPostDraft(
                            id = id,
                            mediaPath = mediaPath,
                            isPhoto = obj.optBoolean("isPhoto", false),
                            description = obj.optString("description", ""),
                            hashtags = tags,
                            mentions = mentions,
                            coverTimeMs = obj.optLong("coverTimeMs", 0L),
                            musicPath = obj.optString("musicPath", ""),
                            musicTitle = obj.optString("musicTitle", ""),
                            audioMixModeName = obj.optString("audioMixModeName", AudioMixMode.ORIGINAL.name),
                            filterName = obj.optString("filterName", EditorFilter.NONE.name),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        ),
                    )
                }
            }.sortedByDescending { it.createdAt }
        }.getOrDefault(emptyList())
    }

    fun saveDraft(
        context: Context,
        mediaUri: Uri,
        isPhoto: Boolean,
        meta: PostDraftMeta,
        editConfig: MediaEditConfig,
        existingDraftId: String? = null,
    ): Result<SavedPostDraft> = runCatching {
        val id = existingDraftId?.takeIf { it.isNotBlank() } ?: "draft_${UUID.randomUUID()}"
        val dir = draftsDir(context)
        val ext = if (isPhoto) "jpg" else "mp4"
        val destMedia = File(dir, "${id}_media.$ext")

        // Copy media locally if not already pointing to this draft file
        val srcPath = if (mediaUri.scheme == "file") mediaUri.path else null
        if (srcPath == null || File(srcPath).canonicalPath != destMedia.canonicalPath) {
            copyUriToFile(context, mediaUri, destMedia)
        }
        require(destMedia.isFile && destMedia.length() > 0L) { "تعذر حفظ ملف المسودة محلياً." }

        var musicPath = ""
        val mUri = editConfig.musicUri
        if (mUri != null) {
            val destMusic = File(dir, "${id}_music.m4a")
            val mSrcPath = if (mUri.scheme == "file") mUri.path else null
            if (mSrcPath != null && File(mSrcPath).canonicalPath == destMusic.canonicalPath && destMusic.isFile) {
                musicPath = destMusic.absolutePath
            } else {
                val copied = runCatching {
                    copyUriToFile(context, mUri, destMusic)
                    destMusic.isFile && destMusic.length() > 0L
                }.getOrDefault(false)
                if (copied) musicPath = destMusic.absolutePath
            }
        }

        val draft = SavedPostDraft(
            id = id,
            mediaPath = destMedia.absolutePath,
            isPhoto = isPhoto,
            description = meta.description.trim().take(400),
            hashtags = meta.hashtags.distinct().take(15),
            mentions = meta.mentions.distinct().take(10),
            coverTimeMs = editConfig.coverTimeMs.coerceAtLeast(0L),
            musicPath = musicPath,
            musicTitle = editConfig.musicTitle.trim().take(80),
            audioMixModeName = editConfig.audioMixMode.name,
            filterName = editConfig.filter.name,
            createdAt = System.currentTimeMillis(),
        )

        val current = loadDrafts(context).filterNot { it.id == id }
        val updated = (listOf(draft) + current).take(25)
        persistList(context, updated)
        draft
    }

    fun deleteDraft(context: Context, draftId: String): List<SavedPostDraft> {
        val current = loadDrafts(context)
        val removed = current.firstOrNull { it.id == draftId }
        if (removed != null) {
            runCatching { File(removed.mediaPath).delete() }
            if (removed.musicPath.isNotBlank()) runCatching { File(removed.musicPath).delete() }
        }
        val remaining = current.filterNot { it.id == draftId }
        persistList(context, remaining)
        return remaining
    }

    private fun persistList(context: Context, list: List<SavedPostDraft>) {
        val arr = JSONArray()
        list.forEach { d ->
            arr.put(
                JSONObject().apply {
                    put("id", d.id)
                    put("mediaPath", d.mediaPath)
                    put("isPhoto", d.isPhoto)
                    put("description", d.description)
                    put("hashtags", JSONArray(d.hashtags))
                    put("mentions", JSONArray(d.mentions))
                    put("coverTimeMs", d.coverTimeMs)
                    put("musicPath", d.musicPath)
                    put("musicTitle", d.musicTitle)
                    put("audioMixModeName", d.audioMixModeName)
                    put("filterName", d.filterName)
                    put("createdAt", d.createdAt)
                },
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LIST, arr.toString())
            .apply()
    }

    private fun copyUriToFile(context: Context, uri: Uri, target: File) {
        if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
            File(uri.path!!).inputStream().use { input ->
                FileOutputStream(target).use { output -> input.copyTo(output) }
            }
        } else {
            val stream = context.contentResolver.openInputStream(uri)
                ?: error("تعذر قراءة الملف المختار.")
            stream.use { input ->
                FileOutputStream(target).use { output -> input.copyTo(output) }
            }
        }
    }
}

package com.nabd.app.data

import android.content.ContentResolver
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import android.util.Log
import android.webkit.MimeTypeMap
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID

sealed interface ImportResult {
    data class Success(
        val item: VideoItem,
        val compressionSummary: String? = null,
    ) : ImportResult

    data class MultiSuccess(
        val items: List<VideoItem>,
        val seriesId: String,
    ) : ImportResult

    data class TooLong(val durationMs: Long) : ImportResult

    data class Failure(val message: String) : ImportResult
}

sealed interface StoryImportResult {
    data class Success(val story: StoryItem) : StoryImportResult
    data class Failure(val message: String) : StoryImportResult
}

data class PostDraftMeta(
    val title: String,
    val description: String = "",
    val hashtags: List<String> = emptyList(),
    val mentions: List<String> = emptyList(),
)

object PostTextParser {
    private val HASHTAG_REGEX = Regex("#([\\p{L}\\p{N}_]{1,30})")
    private val MENTION_REGEX = Regex("@([a-zA-Z0-9._]{2,20})")

    fun extractHashtags(vararg texts: String): List<String> {
        val set = LinkedHashSet<String>()
        texts.forEach { text ->
            HASHTAG_REGEX.findAll(text).forEach { match ->
                val tag = match.groupValues[1].lowercase().trim()
                if (tag.isNotBlank()) set.add(tag)
            }
        }
        return set.take(15).toList()
    }

    fun extractMentions(vararg texts: String): List<String> {
        val set = LinkedHashSet<String>()
        texts.forEach { text ->
            MENTION_REGEX.findAll(text).forEach { match ->
                val handle = match.groupValues[1].lowercase().trim()
                if (handle.isNotBlank()) set.add(handle)
            }
        }
        return set.take(10).toList()
    }

    fun normalizeHashtagInput(raw: String): List<String> {
        val set = LinkedHashSet<String>()
        raw.split(Regex("[\\s,،#]+")).forEach { part ->
            val clean = part.trim().filter { it.isLetterOrDigit() || it == '_' }.lowercase()
            if (clean.length in 1..30) set.add(clean)
        }
        return set.take(15).toList()
    }
}

class VideoImporter(
    private val context: Context,
    private val repository: NabdRepository,
) {
    suspend fun importVideo(
        uri: Uri,
        meta: PostDraftMeta,
        account: Account,
        seriesId: String = "",
        seriesTitle: String = "",
        partIndex: Int = 1,
        totalParts: Int = 1,
        isSeriesHead: Boolean = true,
        editConfig: MediaEditConfig? = null,
        onStatus: (String) -> Unit = {},
    ): ImportResult {
        if (meta.description.trim().isEmpty()) {
            return ImportResult.Failure("يرجى إضافة وصف للفيديو قبل النشر.")
        }
        val textSafety = ContentSafetyFilter.checkText(
            meta.title,
            meta.description,
            meta.hashtags.joinToString(" "),
            editConfig?.textOverlay?.text.orEmpty(),
        )
        if (!textSafety.allowed) {
            return ImportResult.Failure(textSafety.reason ?: "تم رفض المحتوى تلقائياً لمخالفته سياسة الأمان.")
        }
        var tempFile: File? = null
        var rawFile: File? = null
        var compressedFile: File? = null
        try {
            val resolver = context.contentResolver
            val mime = resolveVideoMime(uri, resolver)
                ?: return ImportResult.Failure("الملف المختار ليس فيديو.")
            val dir = repository.videosDir
            if (!dir.exists() && !dir.mkdirs()) {
                return ImportResult.Failure("تعذر تجهيز مساحة النشر.")
            }
            val id = "user_${UUID.randomUUID()}"
            val ext = extensionFor(uri, resolver, mime)
            rawFile = File(dir, "$id.$ext")
            tempFile = File(dir, "$id.tmp")

            val knownSize = querySize(uri, resolver)
            if (knownSize != null && knownSize > 0L) {
                val free = runCatching { StatFs(dir.absolutePath).availableBytes }.getOrDefault(Long.MAX_VALUE)
                if (free < knownSize + MIN_FREE_BYTES) {
                    return ImportResult.Failure("لا توجد مساحة كافية لنشر الفيديو.")
                }
            }

            onStatus("جارٍ تجهيز الفيديو…")
            val source = resolver.openInputStream(uri)
                ?: return ImportResult.Failure("تعذر فتح الفيديو المختار.")
            source.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    var copied = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        output.write(buffer, 0, read)
                        copied += read
                    }
                    output.flush()
                    output.fd.sync()
                    if (copied <= 0L) return ImportResult.Failure("ملف الفيديو فارغ.")
                }
            }
            if (!tempFile.renameTo(rawFile)) {
                return ImportResult.Failure("تعذر حفظ الفيديو.")
            }
            tempFile = null

            val validation = validateVideo(rawFile)
            if (validation != null) {
                rawFile.delete()
                return validation
            }

            val visualSafety = ContentSafetyFilter.checkVideoUri(context, Uri.fromFile(rawFile))
            if (!visualSafety.allowed) {
                rawFile.delete()
                return ImportResult.Failure(visualSafety.reason ?: "تم رفض الفيديو تلقائياً لمخالفته سياسة الأمان.")
            }

            // Apply visual/audio edits (filters, text overlay, voiceover/music) or compress > 10 MB
            var finalFile = rawFile
            var finalMime = mime
            var summary: String? = null
            if (editConfig != null && editConfig.hasAnyEdits) {
                onStatus("جارٍ تجهيز التصميم والمؤثرات…")
                val editedOut = File(dir, "${id}_e.mp4")
                compressedFile = editedOut
                val exportedOk = MediaCompressor.exportEditedVideo(
                    context = context,
                    sourceUri = Uri.fromFile(rawFile),
                    config = editConfig,
                    outputFile = editedOut,
                )
                if (exportedOk && editedOut.isFile && editedOut.length() > 0L) {
                    val origBytes = rawFile.length()
                    runCatching { rawFile.delete() }
                    finalFile = editedOut
                    compressedFile = null
                    rawFile = null
                    finalMime = "video/mp4"
                    if (origBytes > editedOut.length() + 128 * 1024) {
                        summary = "تم ضغط الفيديو من ${MediaCompressor.formatMb(origBytes)} إلى ${MediaCompressor.formatMb(editedOut.length())}"
                    }
                } else {
                    runCatching { editedOut.delete() }
                    compressedFile = null
                }
            }
            if (finalFile.length() > MediaCompressor.VIDEO_COMPRESSION_THRESHOLD_BYTES) {
                val origText = MediaCompressor.formatMb(finalFile.length())
                onStatus("جارٍ ضغط الفيديو ($origText ← أقل من 10 MB)…")
                val targetOut = File(dir, "${id}_c.mp4")
                compressedFile = targetOut
                val stats = MediaCompressor.compressVideoToTargetSize(context, finalFile, targetOut)
                if (stats.wasCompressed && targetOut.isFile && targetOut.length() > 0L) {
                    runCatching { finalFile.delete() }
                    finalFile = targetOut
                    compressedFile = null
                    rawFile = null
                    finalMime = "video/mp4"
                    summary = "تم ضغط الفيديو من ${MediaCompressor.formatMb(stats.originalBytes)} إلى ${MediaCompressor.formatMb(stats.compressedBytes)}"
                } else {
                    runCatching { targetOut.delete() }
                    compressedFile = null
                }
            }

            val allTags = (meta.hashtags + PostTextParser.extractHashtags(meta.title, meta.description)).distinct().take(15)
            val allMentions = (meta.mentions + PostTextParser.extractMentions(meta.title, meta.description)).distinct().take(10)
            val title = meta.title.trim().take(MAX_TITLE_LENGTH).ifBlank { "فيديوي" }

            val videoDurationMs = readFileDurationMs(finalFile)
            val item = VideoItem(
                id = id,
                title = title,
                description = meta.description.trim().take(MAX_DESC_LENGTH),
                hashtags = allTags,
                mentions = allMentions,
                author = account.displayName,
                authorUsername = account.username,
                authorId = account.id,
                mediaType = "VIDEO",
                sourceType = SourceType.FILE,
                source = finalFile.absolutePath,
                localFileName = finalFile.name,
                baseLikes = 0,
                mimeType = finalMime,
                createdAt = System.currentTimeMillis(),
                seriesId = seriesId,
                seriesTitle = seriesTitle,
                partIndex = partIndex.coerceAtLeast(1),
                totalParts = totalParts.coerceAtLeast(1),
                isSeriesHead = if (seriesId.isNotBlank()) isSeriesHead && partIndex == 1 else true,
                durationMs = videoDurationMs,
            )
            repository.addUserVideo(item)
            rawFile = null
            return ImportResult.Success(item, summary)
        } catch (e: SecurityException) {
            return ImportResult.Failure("تعذر الوصول إلى الفيديو المختار. أعد المحاولة.")
        } catch (e: IOException) {
            return ImportResult.Failure("تعذر نسخ الفيديو. تحقق من المساحة المتاحة.")
        } catch (t: Throwable) {
            Log.w(TAG, "Could not publish video", t)
            return ImportResult.Failure("تعذر نشر الفيديو. حاول مرة أخرى.")
        } finally {
            runCatching { tempFile?.delete() }
            runCatching { compressedFile?.delete() }
            runCatching { if (rawFile != null && rawFile.exists()) rawFile.delete() }
        }
    }

    /**
     * Automatically splits a long video (> 5 min) into [segmentRanges] (each <= 5 min),
     * trims & compresses every segment targeting <= ~9.2 MB, and links them as one series
     * where ONLY Part 1 has isSeriesHead = true.
     */
    suspend fun importLongVideoSplit(
        uri: Uri,
        meta: PostDraftMeta,
        account: Account,
        totalDurationMs: Long,
        partCount: Int,
        onStatus: (String) -> Unit = {},
    ): ImportResult {
        if (meta.description.trim().isEmpty()) {
            return ImportResult.Failure("يرجى إضافة وصف للفيديو قبل النشر.")
        }
        val textSafety = ContentSafetyFilter.checkText(
            meta.title,
            meta.description,
            meta.hashtags.joinToString(" "),
        )
        if (!textSafety.allowed) {
            return ImportResult.Failure(textSafety.reason ?: "تم رفض المحتوى تلقائياً لمخالفته سياسة الأمان.")
        }
        val visualSafety = ContentSafetyFilter.checkVideoUri(context, uri)
        if (!visualSafety.allowed) {
            return ImportResult.Failure(visualSafety.reason ?: "تم رفض الفيديو تلقائياً لمخالفته سياسة الأمان.")
        }
        val createdFiles = ArrayList<File>()
        try {
            val dir = repository.videosDir
            if (!dir.exists() && !dir.mkdirs()) {
                return ImportResult.Failure("تعذر تجهيز مساحة النشر.")
            }
            val safeTotal = totalDurationMs.coerceAtLeast(1_000L)
            val safeParts = partCount.coerceIn(2, MAX_SERIES_PARTS)
            val stepMs = ((safeTotal + safeParts - 1) / safeParts)
                .coerceAtMost(MAX_VIDEO_DURATION_MS)
            val ranges = ArrayList<Pair<Long, Long>>()
            var cursor = 0L
            while (cursor < safeTotal && ranges.size < MAX_SERIES_PARTS) {
                val end = (cursor + stepMs).coerceAtMost(safeTotal)
                if (end - cursor >= 1_000L || ranges.isEmpty()) {
                    ranges.add(cursor to end)
                }
                cursor = end
            }
            if (ranges.isEmpty()) {
                return ImportResult.Failure("تعذر قراءة مدة الفيديو للتقسيم.")
            }

            val seriesId = "series_${UUID.randomUUID()}"
            val baseTitle = meta.title.trim().take(MAX_TITLE_LENGTH - 12).ifBlank { "سلسلة" }
            val allTags = (meta.hashtags + PostTextParser.extractHashtags(meta.title, meta.description)).distinct().take(15)
            val allMentions = (meta.mentions + PostTextParser.extractMentions(meta.title, meta.description)).distinct().take(10)
            val baseDesc = meta.description.trim().take(MAX_DESC_LENGTH - 24)
            val totalParts = ranges.size
            val baseCreatedAt = System.currentTimeMillis()
            val results = ArrayList<VideoItem>(totalParts)

            for ((index, range) in ranges.withIndex()) {
                val partNum = index + 1
                val (startMs, endMs) = range
                onStatus("جارٍ قص وضغط الجزء $partNum من $totalParts…")
                val id = "user_${UUID.randomUUID()}"
                val outFile = File(dir, "${id}_p${partNum}.mp4")
                val ok = MediaCompressor.trimAndCompressVideoSegment(
                    context = context,
                    sourceUri = uri,
                    outputFile = outFile,
                    startMs = startMs,
                    endMs = endMs,
                )
                if (!ok || !outFile.isFile || outFile.length() <= 0L) {
                    createdFiles.forEach { runCatching { it.delete() } }
                    results.forEach { repository.removeLocalVideo(it.id) }
                    return ImportResult.Failure("تعذر قص الجزء $partNum من الفيديو. جرّب تقسيمه إلى أجزاء أقل.")
                }
                createdFiles.add(outFile)
                val segDuration = readFileDurationMs(outFile).takeIf { it > 0L } ?: (endMs - startMs)
                val item = VideoItem(
                    id = id,
                    title = "$baseTitle - ج$partNum".take(MAX_TITLE_LENGTH),
                    description = if (baseDesc.isNotBlank()) "$baseDesc ($partNum/$totalParts)" else "الجزء $partNum من $totalParts",
                    hashtags = allTags,
                    mentions = allMentions,
                    author = account.displayName,
                    authorUsername = account.username,
                    authorId = account.id,
                    mediaType = "VIDEO",
                    sourceType = SourceType.FILE,
                    source = outFile.absolutePath,
                    localFileName = outFile.name,
                    baseLikes = 0,
                    mimeType = "video/mp4",
                    // Part 1 gets newest timestamp; subsequent parts step back slightly so order is clean
                    createdAt = baseCreatedAt - index * 10L,
                    seriesId = seriesId,
                    seriesTitle = baseTitle,
                    partIndex = partNum,
                    totalParts = totalParts,
                    isSeriesHead = partNum == 1,
                    durationMs = segDuration,
                )
                repository.addUserVideo(item)
                results.add(item)
            }
            return ImportResult.MultiSuccess(items = results, seriesId = seriesId)
        } catch (t: Throwable) {
            Log.w(TAG, "Could not split video", t)
            createdFiles.forEach { runCatching { it.delete() } }
            return ImportResult.Failure("حدث خطأ أثناء تقسيم الفيديو الطويل.")
        }
    }

    fun importPhotoWithMusic(
        imageUri: Uri,
        audioUri: Uri?,
        audioTitleInput: String,
        meta: PostDraftMeta,
        account: Account,
        editConfig: MediaEditConfig? = null,
        onStatus: (String) -> Unit = {},
    ): ImportResult {
        val textSafety = ContentSafetyFilter.checkText(
            meta.title,
            meta.description,
            meta.hashtags.joinToString(" "),
            editConfig?.textOverlay?.text.orEmpty(),
        )
        if (!textSafety.allowed) {
            return ImportResult.Failure(textSafety.reason ?: "تم رفض المحتوى تلقائياً لمخالفته سياسة الأمان.")
        }
        val imageSafety = ContentSafetyFilter.checkImageUri(context, imageUri)
        if (!imageSafety.allowed) {
            return ImportResult.Failure(imageSafety.reason ?: "تم رفض الصورة تلقائياً لمخالفتها سياسة الأمان.")
        }
        var finalImage: File? = null
        var finalAudio: File? = null
        try {
            val resolver = context.contentResolver
            val dir = repository.videosDir
            if (!dir.exists() && !dir.mkdirs()) {
                return ImportResult.Failure("تعذر تجهيز مساحة النشر.")
            }
            val id = "photo_${UUID.randomUUID()}"
            val knownSize = querySize(imageUri, resolver) ?: 0L
            onStatus(if (editConfig?.hasVisualEdits == true) "جارٍ تجهيز التصميم والمؤثرات…" else "جارٍ ضغط الصورة مع الحفاظ على الجودة…")
            finalImage = File(dir, "$id.jpg")
            val stats = if (editConfig != null && editConfig.hasVisualEdits) {
                MediaCompressor.exportEditedPhoto(context, imageUri, editConfig, finalImage, knownSize)
            } else {
                MediaCompressor.compressImageToJpeg(context, imageUri, finalImage, knownSize)
            }
            val summary = if (stats.wasCompressed) {
                "تم ضغط الصورة من ${MediaCompressor.formatMb(stats.originalBytes)} إلى ${MediaCompressor.formatMb(stats.compressedBytes)}"
            } else null

            var audioFileName = ""
            var audioPath = ""
            var audioMime = ""
            var audioSourceType = ""
            var audioTitle = ""

            if (audioUri != null) {
                onStatus("جارٍ إرفاق الموسيقى…")
                val rawAudioMime = resolver.getType(audioUri)?.substringBefore(';')?.trim()?.lowercase()
                audioMime = rawAudioMime?.takeIf { it.startsWith("audio/") } ?: "audio/mpeg"
                val audioExt = MimeTypeMap.getSingleton().getExtensionFromMimeType(audioMime)
                    ?.lowercase()?.takeIf { it.isNotBlank() } ?: "mp3"
                audioFileName = "audio_$id.$audioExt"
                finalAudio = File(dir, audioFileName)
                val input = resolver.openInputStream(audioUri)
                if (input != null) {
                    input.use { src ->
                        FileOutputStream(finalAudio).use { out ->
                            val buf = ByteArray(BUFFER_SIZE)
                            var copied = 0L
                            while (true) {
                                val r = src.read(buf)
                                if (r < 0) break
                                if (r == 0) continue
                                out.write(buf, 0, r)
                                copied += r
                            }
                            out.flush()
                            out.fd.sync()
                            if (copied <= 0L) throw IOException("ملف الصوت فارغ")
                        }
                    }
                    audioPath = finalAudio.absolutePath
                    audioSourceType = "FILE"
                    audioTitle = audioTitleInput.trim().take(60)
                        .ifBlank { queryDisplayName(audioUri, resolver)?.substringBeforeLast('.')?.take(60).orEmpty() }
                        .ifBlank { "موسيقى مرفقة" }
                } else {
                    runCatching { finalAudio.delete() }
                    finalAudio = null
                }
            }

            val allTags = (meta.hashtags + PostTextParser.extractHashtags(meta.title, meta.description)).distinct().take(15)
            val allMentions = (meta.mentions + PostTextParser.extractMentions(meta.title, meta.description)).distinct().take(10)
            val title = meta.title.trim().take(MAX_TITLE_LENGTH).ifBlank { "صورتي" }

            val item = VideoItem(
                id = id,
                title = title,
                description = meta.description.trim().take(MAX_DESC_LENGTH),
                hashtags = allTags,
                mentions = allMentions,
                author = account.displayName,
                authorUsername = account.username,
                authorId = account.id,
                mediaType = "PHOTO",
                sourceType = SourceType.FILE,
                source = finalImage.absolutePath,
                localFileName = finalImage.name,
                audioSourceType = audioSourceType,
                audioSource = audioPath,
                audioFileName = audioFileName,
                audioTitle = audioTitle,
                audioMimeType = audioMime,
                baseLikes = 0,
                mimeType = "image/jpeg",
                createdAt = System.currentTimeMillis(),
            )
            repository.addUserVideo(item)
            finalImage = null
            finalAudio = null
            return ImportResult.Success(item, summary)
        } catch (t: Throwable) {
            Log.w(TAG, "Could not publish photo", t)
            return ImportResult.Failure("تعذر نشر الصورة. تأكد من صحة الملف وحاول مرة أخرى.")
        } finally {
            runCatching { if (finalImage != null && finalImage.exists()) finalImage.delete() }
            runCatching { if (finalAudio != null && finalAudio.exists()) finalAudio.delete() }
        }
    }

    suspend fun importStory(
        mediaUri: Uri,
        isPhoto: Boolean,
        account: Account,
        caption: String = "",
        editConfig: MediaEditConfig? = null,
        onStatus: (String) -> Unit = {},
    ): StoryImportResult {
        val textSafety = ContentSafetyFilter.checkText(
            caption,
            editConfig?.textOverlay?.text.orEmpty(),
        )
        if (!textSafety.allowed) {
            return StoryImportResult.Failure(textSafety.reason ?: "تم رفض المحتوى تلقائياً لمخالفته سياسة الأمان.")
        }
        val dir = repository.videosDir
        if (!dir.exists() && !dir.mkdirs()) {
            return StoryImportResult.Failure("تعذر تجهيز مساحة النشر.")
        }
        val id = "story_${UUID.randomUUID()}"
        val now = System.currentTimeMillis()
        val expiresAt = now + STORY_LIFETIME_MS
        val resolver = context.contentResolver

        if (isPhoto) {
            val imageSafety = ContentSafetyFilter.checkImageUri(context, mediaUri)
            if (!imageSafety.allowed) {
                return StoryImportResult.Failure(imageSafety.reason ?: "تم رفض الصورة تلقائياً لمخالفتها سياسة الأمان.")
            }
            var finalImage: File? = null
            var finalAudio: File? = null
            return try {
                onStatus("جارٍ تجهيز القصة…")
                val knownSize = querySize(mediaUri, resolver) ?: 0L
                finalImage = File(dir, "$id.jpg")
                if (editConfig != null && editConfig.hasVisualEdits) {
                    MediaCompressor.exportEditedPhoto(context, mediaUri, editConfig, finalImage, knownSize)
                } else {
                    MediaCompressor.compressImageToJpeg(context, mediaUri, finalImage, knownSize)
                }

                // Build compact inline data URI so friends on other devices see photo stories immediately
                val inlineDataUri = runCatching {
                    val bytes = MediaCompressor.compressImageForChat(context, Uri.fromFile(finalImage)).bytes
                    if (bytes.size <= 240_000) {
                        "data:image/jpeg;base64," + android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                    } else ""
                }.getOrDefault("")

                var audioFileName = ""
                var audioPath = ""
                var audioMime = ""
                var audioSourceType = ""
                var audioTitle = ""
                val extraAudioUri = editConfig?.voiceoverUri ?: editConfig?.musicUri
                val shouldAttachAudio = extraAudioUri != null && (editConfig?.audioMixMode != AudioMixMode.ORIGINAL)
                if (shouldAttachAudio && extraAudioUri != null) {
                    onStatus("جارٍ إرفاق الصوت بالقصة…")
                    val rawAudioMime = resolver.getType(extraAudioUri)?.substringBefore(';')?.trim()?.lowercase()
                    audioMime = rawAudioMime?.takeIf { it.startsWith("audio/") } ?: "audio/m4a"
                    val audioExt = MimeTypeMap.getSingleton().getExtensionFromMimeType(audioMime)
                        ?.lowercase()?.takeIf { it.isNotBlank() } ?: "m4a"
                    audioFileName = "audio_$id.$audioExt"
                    finalAudio = File(dir, audioFileName)
                    val input = resolver.openInputStream(extraAudioUri)
                    if (input != null) {
                        input.use { src ->
                            FileOutputStream(finalAudio).use { out -> src.copyTo(out) }
                        }
                        if (finalAudio.length() > 0L) {
                            audioPath = finalAudio.absolutePath
                            audioSourceType = "FILE"
                            audioTitle = editConfig?.musicTitle?.trim()?.take(60).orEmpty()
                                .ifBlank { "صوت مرفق" }
                        } else {
                            runCatching { finalAudio.delete() }
                            finalAudio = null
                        }
                    } else {
                        runCatching { finalAudio.delete() }
                        finalAudio = null
                    }
                }

                val story = StoryItem(
                    id = id,
                    ownerId = account.id,
                    authorName = account.displayName,
                    authorUsername = account.username,
                    authorPhotoUrl = account.photoUrl,
                    mediaType = "PHOTO",
                    sourceType = SourceType.FILE,
                    source = finalImage.absolutePath,
                    localFileName = finalImage.name,
                    inlineDataUri = inlineDataUri,
                    audioSourceType = audioSourceType,
                    audioSource = audioPath,
                    audioFileName = audioFileName,
                    audioTitle = audioTitle,
                    audioMimeType = audioMime,
                    mimeType = "image/jpeg",
                    caption = caption.trim().take(200),
                    createdAt = now,
                    expiresAtMs = expiresAt,
                )
                repository.addLocalStory(story)
                finalImage = null
                finalAudio = null
                StoryImportResult.Success(story)
            } catch (t: Throwable) {
                Log.w(TAG, "Could not publish photo story", t)
                StoryImportResult.Failure("تعذر نشر القصة. حاول مرة أخرى.")
            } finally {
                runCatching { if (finalImage != null && finalImage.exists()) finalImage.delete() }
                runCatching { if (finalAudio != null && finalAudio.exists()) finalAudio.delete() }
            }
        } else {
            var tempFile: File? = null
            var rawFile: File? = null
            var editedFile: File? = null
            return try {
                onStatus("جارٍ تجهيز قصة الفيديو…")
                val mime = resolveVideoMime(mediaUri, resolver) ?: "video/mp4"
                val ext = extensionFor(mediaUri, resolver, mime)
                rawFile = File(dir, "$id.$ext")
                tempFile = File(dir, "$id.tmp")
                val source = resolver.openInputStream(mediaUri)
                    ?: return StoryImportResult.Failure("تعذر فتح الفيديو المختار.")
                source.use { input ->
                    FileOutputStream(tempFile).use { output -> input.copyTo(output) }
                }
                if (!tempFile.renameTo(rawFile)) {
                    return StoryImportResult.Failure("تعذر حفظ قصة الفيديو.")
                }
                tempFile = null

                val visualSafety = ContentSafetyFilter.checkVideoUri(context, Uri.fromFile(rawFile))
                if (!visualSafety.allowed) {
                    rawFile.delete()
                    return StoryImportResult.Failure(visualSafety.reason ?: "تم رفض الفيديو لمخالفته سياسة الأمان.")
                }

                var finalFile = rawFile
                var finalMime = mime
                val durationMs = readFileDurationMs(rawFile)
                val needsTrim = durationMs > 60_000L
                if (editConfig != null && editConfig.hasAnyEdits) {
                    onStatus("جارٍ دمج الصوت والمؤثرات…")
                    val out = File(dir, "${id}_e.mp4")
                    editedFile = out
                    val ok = MediaCompressor.exportEditedVideo(
                        context = context,
                        sourceUri = Uri.fromFile(rawFile),
                        config = editConfig,
                        outputFile = out,
                        targetBytes = 6_000_000L,
                    )
                    if (ok && out.isFile && out.length() > 0L) {
                        runCatching { rawFile.delete() }
                        finalFile = out
                        rawFile = null
                        editedFile = null
                        finalMime = "video/mp4"
                    } else {
                        runCatching { out.delete() }
                        editedFile = null
                    }
                } else if (needsTrim || finalFile.length() > MediaCompressor.VIDEO_COMPRESSION_THRESHOLD_BYTES) {
                    onStatus("جارٍ ضغط قصة الفيديو…")
                    val out = File(dir, "${id}_c.mp4")
                    editedFile = out
                    val ok = MediaCompressor.trimAndCompressVideoSegment(
                        context = context,
                        sourceUri = Uri.fromFile(finalFile),
                        outputFile = out,
                        startMs = 0L,
                        endMs = durationMs.coerceIn(1_000L, 60_000L),
                    )
                    if (ok && out.isFile && out.length() > 0L) {
                        runCatching { finalFile.delete() }
                        finalFile = out
                        rawFile = null
                        editedFile = null
                        finalMime = "video/mp4"
                    } else {
                        runCatching { out.delete() }
                        editedFile = null
                    }
                }

                val story = StoryItem(
                    id = id,
                    ownerId = account.id,
                    authorName = account.displayName,
                    authorUsername = account.username,
                    authorPhotoUrl = account.photoUrl,
                    mediaType = "VIDEO",
                    sourceType = SourceType.FILE,
                    source = finalFile.absolutePath,
                    localFileName = finalFile.name,
                    mimeType = finalMime,
                    caption = caption.trim().take(200),
                    createdAt = now,
                    expiresAtMs = expiresAt,
                )
                repository.addLocalStory(story)
                rawFile = null
                StoryImportResult.Success(story)
            } catch (t: Throwable) {
                Log.w(TAG, "Could not publish video story", t)
                StoryImportResult.Failure("تعذر نشر قصة الفيديو. حاول مرة أخرى.")
            } finally {
                runCatching { tempFile?.delete() }
                runCatching { editedFile?.delete() }
                runCatching { if (rawFile != null && rawFile.exists()) rawFile.delete() }
            }
        }
    }

    private fun resolveVideoMime(uri: Uri, resolver: ContentResolver): String? {
        val raw = resolver.getType(uri)?.substringBefore(';')?.trim()?.lowercase()
        if (raw != null && raw.startsWith("video/")) return raw
        if (raw != null && raw != "application/octet-stream" && raw != "binary/octet-stream") return null
        val name = queryDisplayName(uri, resolver) ?: uri.lastPathSegment.orEmpty()
        val ext = name.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.takeIf { it.startsWith("video/") }
    }

    private fun extensionFor(uri: Uri, resolver: ContentResolver, mime: String): String {
        MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)?.lowercase()?.takeIf { it.isNotBlank() }?.let { return it }
        val fromName = queryDisplayName(uri, resolver).orEmpty().substringAfterLast('.', "").lowercase()
        if (fromName.length in 2..5 && fromName.all { it.isLetterOrDigit() }) return fromName
        return "mp4"
    }

    private fun querySize(uri: Uri, resolver: ContentResolver): Long? = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val index = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (index >= 0 && !cursor.isNull(index)) cursor.getLong(index) else null
        }
    }.getOrNull()

    private fun queryDisplayName(uri: Uri, resolver: ContentResolver): String? = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && !cursor.isNull(index)) cursor.getString(index) else null
        }
    }.getOrNull()

    private fun validateVideo(file: File): ImportResult? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes"
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            when {
                !hasVideo || duration <= 0L -> ImportResult.Failure("تعذر قراءة الفيديو. اختر ملف فيديو صالحاً.")
                duration > MAX_VIDEO_DURATION_MS -> ImportResult.TooLong(duration)
                else -> null
            }
        } catch (_: Throwable) {
            ImportResult.Failure("تعذر قراءة الفيديو. اختر ملف فيديو صالحاً.")
        } finally {
            runCatching { retriever.release() }
        }
    }

    companion object {
        private const val TAG = "VideoImporter"
        private const val BUFFER_SIZE = 64 * 1024
        private const val MAX_TITLE_LENGTH = 80
        private const val MAX_DESC_LENGTH = 400
        private const val MIN_FREE_BYTES = 16L * 1024 * 1024
        const val MAX_VIDEO_DURATION_MS = 5L * 60L * 1000L
        const val MAX_SERIES_PARTS = 50

        fun readFileDurationMs(file: File): Long {
            val retriever = MediaMetadataRetriever()
            return try {
                retriever.setDataSource(file.absolutePath)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            } catch (_: Throwable) {
                0L
            } finally {
                runCatching { retriever.release() }
            }
        }

        fun readVideoDurationMs(context: Context, uri: Uri): Long {
            val retriever = MediaMetadataRetriever()
            return try {
                retriever.setDataSource(context, uri)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            } catch (_: Throwable) {
                0L
            } finally {
                runCatching { retriever.release() }
            }
        }

        fun formatDuration(ms: Long): String {
            val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
            val minutes = totalSeconds / 60L
            val seconds = totalSeconds % 60L
            return String.format(java.util.Locale.US, "%d:%02d", minutes, seconds)
        }
    }
}

package com.nabd.app.data

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Base64
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer

data class ExtractedAudio(
    val dataUri: String,
    val mimeType: String,
    val durationMs: Long,
    val sizeBytes: Int,
)

object AudioExtractor {
    // Keep binary <= ~440 KB so base64 data URI stays comfortably below ~600 KB (Firestore 1 MiB doc cap)
    const val MAX_AUDIO_BINARY_BYTES = 440_000
    const val MAX_DATA_URI_CHARS = 640_000
    const val MAX_DURATION_US = 60_000_000L // up to 60 seconds

    fun soundsCacheDir(context: Context): File =
        File(context.filesDir, "nabd_sounds").apply { mkdirs() }

    /**
     * Extracts a compact MP4/AAC audio clip from a VideoItem (video post or photo-with-music post)
     * and encodes it as a Firestore-safe `data:audio/mp4;base64,...` URI.
     */
    fun extractAudioFromVideo(
        context: Context,
        item: VideoItem,
    ): Result<ExtractedAudio> {
        var tempDownload: File? = null
        var tempMuxed: File? = null
        return try {
            val useDirectAudioFile = item.isPhoto && item.hasMusic
            val sourcePathOrRemote: Pair<String?, Boolean> = when {
                useDirectAudioFile && item.audioSourceType == "REMOTE" -> item.audioSource to true
                useDirectAudioFile && item.audioSource.isNotBlank() -> item.audioSource to false
                item.sourceType == SourceType.REMOTE -> item.source to true
                item.sourceType == SourceType.FILE -> item.source to false
                item.sourceType == SourceType.ASSET -> null to false
                else -> null to false
            }

            val extractor = MediaExtractor()
            try {
                when {
                    !useDirectAudioFile && item.sourceType == SourceType.ASSET -> {
                        val afd = context.assets.openFd(item.source)
                        afd.use {
                            extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length)
                        }
                    }
                    sourcePathOrRemote.second && !sourcePathOrRemote.first.isNullOrBlank() -> {
                        val remoteFile = downloadToTemp(context, sourcePathOrRemote.first!!)
                            ?: return Result.failure(IllegalStateException("تعذر تنزيل الوسائط لاستخراج الصوت."))
                        tempDownload = remoteFile
                        extractor.setDataSource(remoteFile.absolutePath)
                    }
                    !sourcePathOrRemote.first.isNullOrBlank() -> {
                        val local = File(sourcePathOrRemote.first!!)
                        if (!local.isFile || local.length() <= 0L) {
                            return Result.failure(IllegalStateException("ملف الفيديو غير متوفر محلياً لاستخراج الصوت."))
                        }
                        // If a direct photo audio file is already tiny enough, upload directly
                        if (useDirectAudioFile && local.length() <= MAX_AUDIO_BINARY_BYTES) {
                            val bytes = local.readBytes()
                            val mime = item.audioMimeType.ifBlank { guessAudioMime(local.name) }
                            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                            val uri = "data:$mime;base64,$b64"
                            if (uri.length <= MAX_DATA_URI_CHARS) {
                                return Result.success(
                                    ExtractedAudio(
                                        dataUri = uri,
                                        mimeType = mime,
                                        durationMs = item.durationMs,
                                        sizeBytes = bytes.size,
                                    ),
                                )
                            }
                        }
                        extractor.setDataSource(local.absolutePath)
                    }
                    else -> {
                        return Result.failure(IllegalStateException("لا يوجد مسار صوتي قابل للحفظ في هذا المنشور."))
                    }
                }

                var audioTrackIndex = -1
                var audioFormat: MediaFormat? = null
                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("audio/")) {
                        audioTrackIndex = i
                        audioFormat = format
                        break
                    }
                }
                if (audioTrackIndex < 0 || audioFormat == null) {
                    return Result.failure(IllegalStateException("هذا الفيديو لا يحتوي على مسار صوتي."))
                }

                val trackMime = audioFormat.getString(MediaFormat.KEY_MIME).orEmpty()
                val muxable = trackMime.contains("mp4a", ignoreCase = true) ||
                    trackMime.contains("aac", ignoreCase = true) ||
                    trackMime.contains("amr", ignoreCase = true)

                val outFile = File(context.cacheDir, "sound_extract_${System.currentTimeMillis()}.m4a")
                tempMuxed = outFile

                if (muxable) {
                    val durMs = muxAudioTrackBounded(
                        extractor = extractor,
                        audioTrackIndex = audioTrackIndex,
                        audioFormat = audioFormat,
                        outFile = outFile,
                    )
                    if (!outFile.isFile || outFile.length() <= 512L) {
                        return Result.failure(IllegalStateException("تعذر استخراج مقطع صوتي صالح."))
                    }
                    val bytes = outFile.readBytes()
                    if (bytes.size > MAX_AUDIO_BINARY_BYTES) {
                        return Result.failure(IllegalStateException("حجم الصوت كبير جداً حتى بعد القص."))
                    }
                    val dataUri = "data:audio/mp4;base64,${Base64.encodeToString(bytes, Base64.NO_WRAP)}"
                    if (dataUri.length > MAX_DATA_URI_CHARS) {
                        return Result.failure(IllegalStateException("حجم الصوت يتجاوز الحد المسموح للرفع السحابي."))
                    }
                    Result.success(
                        ExtractedAudio(
                            dataUri = dataUri,
                            mimeType = "audio/mp4",
                            durationMs = durMs,
                            sizeBytes = bytes.size,
                        ),
                    )
                } else {
                    // Fallback for MP3/OGG attached directly if small enough
                    val fallbackSource = tempDownload ?: sourcePathOrRemote.first?.let(::File)
                    if (fallbackSource != null && fallbackSource.isFile && fallbackSource.length() in 512L..MAX_AUDIO_BINARY_BYTES.toLong()) {
                        val bytes = fallbackSource.readBytes()
                        val mime = guessAudioMime(fallbackSource.name)
                        val dataUri = "data:$mime;base64,${Base64.encodeToString(bytes, Base64.NO_WRAP)}"
                        if (dataUri.length <= MAX_DATA_URI_CHARS) {
                            return Result.success(
                                ExtractedAudio(
                                    dataUri = dataUri,
                                    mimeType = mime,
                                    durationMs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                                        (audioFormat.getLong(MediaFormat.KEY_DURATION) / 1000L).coerceAtLeast(0L)
                                    } else item.durationMs,
                                    sizeBytes = bytes.size,
                                ),
                            )
                        }
                    }
                    Result.failure(IllegalStateException("صيغة الصوت غير مدعومة للاستخراج السحابي (يدعم AAC/MP4/MP3 الصغير)."))
                }
            } finally {
                runCatching { extractor.release() }
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { tempDownload?.delete() }
            runCatching { tempMuxed?.delete() }
        }
    }

    private fun muxAudioTrackBounded(
        extractor: MediaExtractor,
        audioTrackIndex: Int,
        audioFormat: MediaFormat,
        outFile: File,
    ): Long {
        extractor.selectTrack(audioTrackIndex)
        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerStarted = false
        var lastPtsUs = 0L
        var bytesWritten = 0
        // Leave room for MP4 container header/moov atom overhead (~18 KB)
        val sampleBudgetBytes = MAX_AUDIO_BINARY_BYTES - 24_000
        try {
            val muxTrackIndex = muxer.addTrack(audioFormat)
            muxer.start()
            muxerStarted = true

            val bufferSize = maxOf(
                if (audioFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                    audioFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
                } else 64 * 1024,
                64 * 1024,
            )
            val buffer = ByteBuffer.allocate(bufferSize)
            val info = MediaCodec.BufferInfo()
            var startPtsUs = -1L

            while (true) {
                info.offset = 0
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                val rawPts = extractor.sampleTime
                if (startPtsUs < 0L) startPtsUs = rawPts.coerceAtLeast(0L)
                val relPts = (rawPts - startPtsUs).coerceAtLeast(0L)
                if (relPts > MAX_DURATION_US) break
                if (bytesWritten + sampleSize > sampleBudgetBytes && bytesWritten > 16_000) break

                info.size = sampleSize
                info.presentationTimeUs = relPts
                val flags = extractor.sampleFlags
                info.flags = if ((flags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else 0
                muxer.writeSampleData(muxTrackIndex, buffer, info)
                bytesWritten += sampleSize
                lastPtsUs = relPts
                if (!extractor.advance()) break
            }
        } finally {
            if (muxerStarted) {
                runCatching { muxer.stop() }
            }
            runCatching { muxer.release() }
        }
        return (lastPtsUs / 1000L).coerceAtLeast(0L)
    }

    /**
     * Decodes a cloud SoundItem's base64 data URI into a local cached `.m4a` file for instant preview & mixing.
     */
    fun materializeSoundFile(context: Context, sound: SoundItem): File? {
        if (sound.audioDataUri.isBlank() || !sound.audioDataUri.startsWith("data:audio/")) return null
        val ext = when {
            sound.mimeType.contains("mpeg", ignoreCase = true) || sound.audioDataUri.startsWith("data:audio/mpeg") -> "mp3"
            sound.mimeType.contains("ogg", ignoreCase = true) || sound.audioDataUri.startsWith("data:audio/ogg") -> "ogg"
            else -> "m4a"
        }
        val safeId = sound.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(64)
        val outFile = File(soundsCacheDir(context), "$safeId.$ext")
        if (outFile.isFile && outFile.length() > 512L) return outFile
        return runCatching {
            val base64Part = sound.audioDataUri.substringAfter("base64,", "")
            if (base64Part.isBlank()) return null
            val bytes = Base64.decode(base64Part, Base64.DEFAULT)
            if (bytes.size <= 256) return null
            FileOutputStream(outFile).use { it.write(bytes) }
            outFile
        }.getOrNull()
    }

    private fun downloadToTemp(context: Context, urlString: String): File? {
        if (!urlString.startsWith("http://") && !urlString.startsWith("https://")) return null
        val target = File(context.cacheDir, "sound_dl_${System.currentTimeMillis()}.tmp")
        return runCatching {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 20_000
                instanceFollowRedirects = true
            }
            conn.inputStream.use { input ->
                FileOutputStream(target).use { output ->
                    val buf = ByteArray(16 * 1024)
                    var total = 0L
                    // Cap remote temp download at 15 MB to avoid excessive memory/disk use
                    while (total < 15L * 1024L * 1024L) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                        total += read
                    }
                }
            }
            target.takeIf { it.isFile && it.length() > 512L }
        }.onFailure {
            runCatching { target.delete() }
        }.getOrNull()
    }

    private fun guessAudioMime(name: String): String {
        val lower = name.lowercase()
        return when {
            lower.endsWith(".mp3") -> "audio/mpeg"
            lower.endsWith(".ogg") || lower.endsWith(".opus") -> "audio/ogg"
            lower.endsWith(".wav") -> "audio/wav"
            else -> "audio/mp4"
        }
    }
}

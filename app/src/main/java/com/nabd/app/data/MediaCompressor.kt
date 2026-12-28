package com.nabd.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.TransformationRequest
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.google.common.collect.ImmutableList
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.coroutines.resume

enum class EditorFilter(val key: String) {
    NONE("none"),
    VIVID("vivid"),
    WARM("warm"),
    COOL("cool"),
    BW("bw"),
    CINEMA("cinema");

    /** Returns a 4x5 row-major Android ColorMatrix for live Compose previews & Bitmap export. */
    fun toColorMatrixValues(): FloatArray = when (this) {
        NONE -> floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
        VIVID -> {
            val m = ColorMatrix().apply { setSaturation(1.42f) }
            val c = ColorMatrix(
                floatArrayOf(
                    1.08f, 0f, 0f, 0f, 4f,
                    0f, 1.08f, 0f, 0f, 2f,
                    0f, 0f, 1.08f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f,
                ),
            )
            m.postConcat(c)
            m.array
        }
        WARM -> floatArrayOf(
            1.14f, 0f, 0f, 0f, 12f,
            0f, 1.04f, 0f, 0f, 4f,
            0f, 0f, 0.86f, 0f, -8f,
            0f, 0f, 0f, 1f, 0f,
        )
        COOL -> floatArrayOf(
            0.90f, 0f, 0f, 0f, -6f,
            0f, 1.02f, 0f, 0f, 2f,
            0f, 0f, 1.16f, 0f, 10f,
            0f, 0f, 0f, 1f, 0f,
        )
        BW -> ColorMatrix().apply { setSaturation(0f) }.array
        CINEMA -> {
            val m = ColorMatrix().apply { setSaturation(0.88f) }
            val c = ColorMatrix(
                floatArrayOf(
                    1.12f, 0f, 0f, 0f, -8f,
                    0f, 1.06f, 0f, 0f, -6f,
                    0f, 0f, 0.96f, 0f, 6f,
                    0f, 0f, 0f, 1f, 0f,
                ),
            )
            m.postConcat(c)
            m.array
        }
    }
}

enum class AudioMixMode {
    ORIGINAL,
    MIX,
    REPLACE,
}

data class TextOverlaySpec(
    val text: String,
    val colorInt: Int = Color.WHITE,
    val yFraction: Float = 0.45f,
)

data class MediaEditConfig(
    val filter: EditorFilter = EditorFilter.NONE,
    val textOverlay: TextOverlaySpec? = null,
    val voiceoverUri: Uri? = null,
    val musicUri: Uri? = null,
    val musicTitle: String = "",
    val audioMixMode: AudioMixMode = AudioMixMode.ORIGINAL,
    val originalVolume: Float = 1f,
    val extraAudioVolume: Float = 1f,
    val coverTimeMs: Long = 0L,
    val fitInside: Boolean = false,
    val offsetYFraction: Float = 0f,
) {
    val hasVisualEdits: Boolean
        get() = filter != EditorFilter.NONE || !textOverlay?.text.isNullOrBlank() || fitInside

    val hasExtraAudio: Boolean
        get() = voiceoverUri != null || musicUri != null

    val effectiveOriginalVolume: Float
        get() = if (hasExtraAudio && audioMixMode == AudioMixMode.REPLACE) {
            0f
        } else {
            originalVolume.coerceIn(0f, 1f)
        }

    val effectiveExtraVolume: Float
        get() = if (!hasExtraAudio || audioMixMode == AudioMixMode.ORIGINAL) {
            0f
        } else {
            extraAudioVolume.coerceIn(0f, 1f)
        }

    val hasAudioEdits: Boolean
        get() = effectiveOriginalVolume < 0.99f || (hasExtraAudio && effectiveExtraVolume > 0.01f)

    val hasAnyEdits: Boolean
        get() = hasVisualEdits || hasAudioEdits
}

@androidx.annotation.OptIn(UnstableApi::class)
private class GainAudioProcessor(private val gain: Float) : BaseAudioProcessor() {
    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val out = replaceOutputBuffer(remaining)
        out.order(ByteOrder.nativeOrder())
        val view = inputBuffer.slice().order(ByteOrder.nativeOrder())
        val clampedGain = gain.coerceIn(0f, 2f)
        val sampleCount = remaining / 2
        for (i in 0 until sampleCount) {
            val sample = view.getShort(i * 2)
            val scaled = (sample * clampedGain).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
            out.putShort(scaled)
        }
        inputBuffer.position(inputBuffer.limit())
        out.flip()
    }
}

data class CompressionStats(
    val originalBytes: Long,
    val compressedBytes: Long,
    val wasCompressed: Boolean,
)

data class ChatCompressedImage(
    val bytes: ByteArray,
    val originalBytes: Long,
    val compressedBytes: Long,
    val wasCompressed: Boolean,
)

object MediaCompressor {
    private const val TAG = "MediaCompressor"
    const val VIDEO_COMPRESSION_THRESHOLD_BYTES = 10L * 1024 * 1024 // 10 MB
    const val VIDEO_TARGET_BYTES = 9_200_000L // ~9.2 MB safe margin under 10 MB
    private const val MAX_IMAGE_DIMENSION = 1440
    private const val TARGET_IMAGE_BYTES = 1_200_000L // ~1.2 MB

    fun formatMb(bytes: Long): String {
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return if (mb >= 10.0) {
            String.format(Locale.US, "%.0f MB", mb)
        } else {
            String.format(Locale.US, "%.1f MB", mb)
        }
    }

    /**
     * Compresses an image with EXIF orientation preservation, max edge 1440px,
     * and adaptive JPEG quality targeting <= 1.2 MB while preserving sharpness.
     */
    fun compressImageToJpeg(
        context: Context,
        sourceUri: Uri,
        outputFile: File,
        originalSizeHint: Long = 0L,
    ): CompressionStats {
        val resolver = context.contentResolver
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(sourceUri)?.use { input ->
            BitmapFactory.decodeStream(input, null, boundsOptions)
        }
        val rawW = boundsOptions.outWidth.coerceAtLeast(1)
        val rawH = boundsOptions.outHeight.coerceAtLeast(1)
        var sampleSize = 1
        while (maxOf(rawW / sampleSize, rawH / sampleSize) > MAX_IMAGE_DIMENSION * 2) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(sourceUri)?.use { input ->
            BitmapFactory.decodeStream(input, null, decodeOptions)
        } ?: throw IllegalStateException("تعذر قراءة الصورة المختارة.")

        val rotation = readExifRotation(context, sourceUri)
        val oriented = rotateIfNeeded(decoded, rotation)
        val scaled = scaleDownIfNeeded(oriented, MAX_IMAGE_DIMENSION)

        var quality = 88
        val buffer = ByteArrayOutputStream()
        while (quality >= 58) {
            buffer.reset()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, buffer)
            if (buffer.size() <= TARGET_IMAGE_BYTES) break
            quality -= 6
        }

        FileOutputStream(outputFile).use { out ->
            out.write(buffer.toByteArray())
            out.flush()
            out.fd.sync()
        }

        if (scaled !== decoded) runCatching { scaled.recycle() }
        if (oriented !== decoded && oriented !== scaled) runCatching { oriented.recycle() }
        runCatching { decoded.recycle() }

        val finalSize = outputFile.length()
        val orig = if (originalSizeHint > 0L) originalSizeHint else finalSize
        return CompressionStats(
            originalBytes = orig,
            compressedBytes = finalSize,
            wasCompressed = orig > finalSize + 64 * 1024,
        )
    }

    /**
     * Compresses any chat photo (explicitly compressing photos > 5 MB or large sizes)
     * down to <= [targetMaxBytes] JPEG bytes while preserving EXIF orientation,
     * so AES-256-GCM encrypted payload + Base64 fits cleanly in Cloud Firestore.
     */
    fun compressImageForChat(
        context: Context,
        sourceUri: Uri,
        targetMaxBytes: Long = 240_000L,
    ): ChatCompressedImage {
        val resolver = context.contentResolver
        val originalSize = runCatching {
            resolver.query(sourceUri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(android.provider.OpenableColumns.SIZE)
                    if (idx >= 0 && !c.isNull(idx)) c.getLong(idx) else 0L
                } else 0L
            } ?: 0L
        }.getOrDefault(0L)

        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(sourceUri)?.use { input ->
            BitmapFactory.decodeStream(input, null, boundsOptions)
        }
        val rawW = boundsOptions.outWidth.coerceAtLeast(1)
        val rawH = boundsOptions.outHeight.coerceAtLeast(1)
        var sampleSize = 1
        while (maxOf(rawW / sampleSize, rawH / sampleSize) > 2048) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(sourceUri)?.use { input ->
            BitmapFactory.decodeStream(input, null, decodeOptions)
        } ?: throw IllegalStateException("تعذر قراءة الصورة المختارة.")

        val rotation = readExifRotation(context, sourceUri)
        val oriented = rotateIfNeeded(decoded, rotation)
        if (oriented !== decoded) runCatching { decoded.recycle() }

        val buffer = ByteArrayOutputStream()
        var current = scaleDownIfNeeded(oriented, 1280)
        if (current !== oriented) runCatching { oriented.recycle() }

        val dimSteps = listOf(1280, 1024, 840, 680)
        var found = false
        for (maxDim in dimSteps) {
            val working = if (maxOf(current.width, current.height) > maxDim) {
                scaleDownIfNeeded(current, maxDim).also {
                    if (it !== current) runCatching { current.recycle() }
                    current = it
                }
            } else current

            var quality = 84
            while (quality >= 42) {
                buffer.reset()
                working.compress(Bitmap.CompressFormat.JPEG, quality, buffer)
                if (buffer.size() <= targetMaxBytes) {
                    found = true
                    break
                }
                quality -= 7
            }
            if (found) break
        }

        runCatching { current.recycle() }
        val resultBytes = buffer.toByteArray()
        val origBytes = if (originalSize > 0L) originalSize else resultBytes.size.toLong()
        return ChatCompressedImage(
            bytes = resultBytes,
            originalBytes = origBytes,
            compressedBytes = resultBytes.size.toLong(),
            wasCompressed = origBytes > 5L * 1024 * 1024 || origBytes > resultBytes.size + 32 * 1024,
        )
    }

    /**
     * Compresses any video larger than 10 MB down to <= ~9.2 MB (e.g. 20MB / 30MB+ -> <=10MB)
     * using Media3 Transformer with bitrate targeting and 720p downscaling when needed.
     */
    @androidx.annotation.OptIn(UnstableApi::class)
    suspend fun compressVideoToTargetSize(
        context: Context,
        inputFile: File,
        outputFile: File,
        targetBytes: Long = VIDEO_TARGET_BYTES,
    ): CompressionStats {
        val originalBytes = inputFile.length()
        if (originalBytes <= VIDEO_COMPRESSION_THRESHOLD_BYTES) {
            return CompressionStats(originalBytes, originalBytes, wasCompressed = false)
        }

        val meta = readVideoMetadata(inputFile)
        val durationSec = (meta.durationMs / 1000.0).coerceAtLeast(1.0)
        val audioBitrateBps = 96_000
        val totalBitrateBps = ((targetBytes * 8.0) / durationSec).toLong()
        val targetVideoBitrate = (totalBitrateBps - audioBitrateBps)
            .coerceIn(320_000L, 4_500_000L)
            .toInt()
        val shouldScaleTo720p = meta.shortEdge > 720 || originalBytes > 18L * 1024 * 1024

        val succeeded = withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                runCatching { outputFile.delete() }
                val videoEffects = buildList<Effect> {
                    if (shouldScaleTo720p) {
                        add(Presentation.createForHeight(720))
                    }
                }
                val editedMediaItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(inputFile)))
                    .setEffects(Effects(emptyList(), videoEffects))
                    .build()

                val videoSettings = VideoEncoderSettings.Builder()
                    .setBitrate(targetVideoBitrate)
                    .build()

                val encoderFactory = DefaultEncoderFactory.Builder(context.applicationContext)
                    .setRequestedVideoEncoderSettings(videoSettings)
                    .setEnableFallback(true)
                    .build()

                val transformationRequest = TransformationRequest.Builder()
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .build()

                val transformer = Transformer.Builder(context.applicationContext)
                    .setLooper(Looper.getMainLooper())
                    .setTransformationRequest(transformationRequest)
                    .setEncoderFactory(encoderFactory)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (cont.isActive) cont.resume(true)
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException,
                        ) {
                            Log.w(TAG, "Video compression failed", exportException)
                            if (cont.isActive) cont.resume(false)
                        }
                    })
                    .build()

                cont.invokeOnCancellation {
                    Handler(Looper.getMainLooper()).post {
                        runCatching { transformer.cancel() }
                    }
                }
                transformer.start(editedMediaItem, outputFile.absolutePath)
            }
        }

        val outBytes = outputFile.length()
        return if (succeeded && outputFile.isFile && outBytes in 1L until originalBytes) {
            CompressionStats(
                originalBytes = originalBytes,
                compressedBytes = outBytes,
                wasCompressed = true,
            )
        } else {
            runCatching { outputFile.delete() }
            CompressionStats(
                originalBytes = originalBytes,
                compressedBytes = originalBytes,
                wasCompressed = false,
            )
        }
    }

    /**
     * Trims a [startMs..endMs] slice from [sourceUri] and compresses it to H.264/AAC MP4
     * targeting <= ~9.2 MB so each split part plays smoothly and uploads fast.
     */
    @androidx.annotation.OptIn(UnstableApi::class)
    suspend fun trimAndCompressVideoSegment(
        context: Context,
        sourceUri: Uri,
        outputFile: File,
        startMs: Long,
        endMs: Long,
        targetBytes: Long = VIDEO_TARGET_BYTES,
    ): Boolean {
        val segDurationSec = ((endMs - startMs) / 1000.0).coerceAtLeast(1.0)
        val audioBitrateBps = 96_000
        val totalBitrateBps = ((targetBytes * 8.0) / segDurationSec).toLong()
        val targetVideoBitrate = (totalBitrateBps - audioBitrateBps)
            .coerceIn(280_000L, 3_500_000L)
            .toInt()

        return withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                runCatching { outputFile.delete() }
                val clippedItem = MediaItem.Builder()
                    .setUri(sourceUri)
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(startMs.coerceAtLeast(0L))
                            .setEndPositionMs(endMs.coerceAtLeast(startMs + 500L))
                            .build(),
                    )
                    .build()

                val editedMediaItem = EditedMediaItem.Builder(clippedItem)
                    .setEffects(Effects(emptyList(), listOf<Effect>(Presentation.createForHeight(720))))
                    .build()

                val videoSettings = VideoEncoderSettings.Builder()
                    .setBitrate(targetVideoBitrate)
                    .build()

                val encoderFactory = DefaultEncoderFactory.Builder(context.applicationContext)
                    .setRequestedVideoEncoderSettings(videoSettings)
                    .setEnableFallback(true)
                    .build()

                val transformationRequest = TransformationRequest.Builder()
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .build()

                val transformer = Transformer.Builder(context.applicationContext)
                    .setLooper(Looper.getMainLooper())
                    .setTransformationRequest(transformationRequest)
                    .setEncoderFactory(encoderFactory)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (cont.isActive) cont.resume(outputFile.isFile && outputFile.length() > 0L)
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException,
                        ) {
                            Log.w(TAG, "Segment trim failed ($startMs..$endMs)", exportException)
                            if (cont.isActive) cont.resume(false)
                        }
                    })
                    .build()

                cont.invokeOnCancellation {
                    Handler(Looper.getMainLooper()).post {
                        runCatching { transformer.cancel() }
                    }
                }
                transformer.start(editedMediaItem, outputFile.absolutePath)
            }
        }
    }

    /** Extracts a single video frame bitmap at [timeMs] (scaled down for crisp cover picker preview). */
    fun extractVideoFrame(
        context: Context,
        uri: Uri,
        timeMs: Long,
        maxDim: Int = 720,
    ): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val safeUs = (timeMs.coerceAtLeast(0L)) * 1_000L
            val frame = retriever.getFrameAtTime(safeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return null
            val scaled = scaleDownIfNeeded(frame, maxDim)
            if (scaled !== frame) runCatching { frame.recycle() }
            scaled
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Applies [EditorFilter] ColorMatrix + optional styled [TextOverlaySpec] + EXIF orientation
     * and compresses the edited photo to JPEG targeting <= 1.2 MB.
     */
    fun exportEditedPhoto(
        context: Context,
        sourceUri: Uri,
        config: MediaEditConfig,
        outputFile: File,
        originalSizeHint: Long = 0L,
    ): CompressionStats {
        if (!config.hasVisualEdits) {
            return compressImageToJpeg(context, sourceUri, outputFile, originalSizeHint)
        }
        val resolver = context.contentResolver
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(sourceUri)?.use { input ->
            BitmapFactory.decodeStream(input, null, boundsOptions)
        }
        val rawW = boundsOptions.outWidth.coerceAtLeast(1)
        val rawH = boundsOptions.outHeight.coerceAtLeast(1)
        var sampleSize = 1
        while (maxOf(rawW / sampleSize, rawH / sampleSize) > MAX_IMAGE_DIMENSION * 2) {
            sampleSize *= 2
        }
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(sourceUri)?.use { input ->
            BitmapFactory.decodeStream(input, null, decodeOptions)
        } ?: throw IllegalStateException("تعذر قراءة الصورة المختارة.")

        val rotation = readExifRotation(context, sourceUri)
        val oriented = rotateIfNeeded(decoded, rotation)
        if (oriented !== decoded) runCatching { decoded.recycle() }
        val scaled = scaleDownIfNeeded(oriented, MAX_IMAGE_DIMENSION)
        if (scaled !== oriented) runCatching { oriented.recycle() }

        val resultBitmap = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(resultBitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (config.filter != EditorFilter.NONE) {
            paint.colorFilter = ColorMatrixColorFilter(ColorMatrix(config.filter.toColorMatrixValues()))
        }
        canvas.drawBitmap(scaled, 0f, 0f, paint)
        runCatching { scaled.recycle() }

        config.textOverlay?.takeIf { it.text.isNotBlank() }?.let { overlay ->
            drawTextOverlayOnCanvas(canvas, resultBitmap.width, resultBitmap.height, overlay)
        }

        var quality = 88
        val buffer = ByteArrayOutputStream()
        while (quality >= 58) {
            buffer.reset()
            resultBitmap.compress(Bitmap.CompressFormat.JPEG, quality, buffer)
            if (buffer.size() <= TARGET_IMAGE_BYTES) break
            quality -= 6
        }
        runCatching { resultBitmap.recycle() }

        FileOutputStream(outputFile).use { out ->
            out.write(buffer.toByteArray())
            out.flush()
            out.fd.sync()
        }
        val finalSize = outputFile.length()
        val orig = if (originalSizeHint > 0L) originalSizeHint else finalSize
        return CompressionStats(
            originalBytes = orig,
            compressedBytes = finalSize,
            wasCompressed = orig > finalSize + 64 * 1024,
        )
    }

    /**
     * Bakes [EditorFilter], optional [TextOverlaySpec], and optional voiceover/music audio track
     * onto [sourceUri] using Media3 Transformer targeting <= ~9.2 MB H.264/AAC MP4.
     */
    @androidx.annotation.OptIn(UnstableApi::class)
    suspend fun exportEditedVideo(
        context: Context,
        sourceUri: Uri,
        config: MediaEditConfig,
        outputFile: File,
        targetBytes: Long = VIDEO_TARGET_BYTES,
    ): Boolean {
        val videoMeta = readVideoMetadataFromUri(context, sourceUri)
        val durationSec = (videoMeta.durationMs / 1000.0).coerceAtLeast(1.0)
        val audioBitrateBps = 96_000
        val totalBitrateBps = ((targetBytes * 8.0) / durationSec).toLong()
        val targetVideoBitrate = (totalBitrateBps - audioBitrateBps)
            .coerceIn(320_000L, 4_200_000L)
            .toInt()
        val overlayBitmap = config.textOverlay?.takeIf { it.text.isNotBlank() }?.let { spec ->
            renderTextOverlayBitmap(720, 1280, spec)
        }

        val succeeded = withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                runCatching { outputFile.delete() }
                val videoEffects = buildList<Effect> {
                    if (config.fitInside) {
                        add(Presentation.createForWidthAndHeight(720, 1280, Presentation.LAYOUT_SCALE_TO_FIT))
                    } else {
                        add(Presentation.createForHeight(720))
                    }
                    addAll(buildFilterEffects(config.filter))
                    if (overlayBitmap != null) {
                        add(
                            OverlayEffect(
                                listOf<androidx.media3.effect.TextureOverlay>(
                                    BitmapOverlay.createStaticBitmapOverlay(overlayBitmap),
                                ),
                            ),
                        )
                    }
                }

                val extraAudioUri = config.voiceoverUri ?: config.musicUri
                val origVol = config.effectiveOriginalVolume
                val extraVol = config.effectiveExtraVolume
                val removeOriginalAudio = origVol <= 0.01f
                val includeExtraAudio = extraAudioUri != null && extraVol > 0.01f

                val baseAudioProcessors = if (!removeOriginalAudio && origVol < 0.99f) {
                    listOf<AudioProcessor>(GainAudioProcessor(origVol))
                } else {
                    emptyList()
                }

                val baseVideoItem = EditedMediaItem.Builder(MediaItem.fromUri(sourceUri))
                    .setRemoveAudio(removeOriginalAudio)
                    .setEffects(Effects(baseAudioProcessors, videoEffects))
                    .build()

                val videoSettings = VideoEncoderSettings.Builder()
                    .setBitrate(targetVideoBitrate)
                    .build()

                val encoderFactory = DefaultEncoderFactory.Builder(context.applicationContext)
                    .setRequestedVideoEncoderSettings(videoSettings)
                    .setEnableFallback(true)
                    .build()

                val transformationRequest = TransformationRequest.Builder()
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .build()

                val transformer = Transformer.Builder(context.applicationContext)
                    .setLooper(Looper.getMainLooper())
                    .setTransformationRequest(transformationRequest)
                    .setEncoderFactory(encoderFactory)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (cont.isActive) cont.resume(outputFile.isFile && outputFile.length() > 0L)
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException,
                        ) {
                            Log.w(TAG, "Edited video export failed", exportException)
                            if (cont.isActive) cont.resume(false)
                        }
                    })
                    .build()

                cont.invokeOnCancellation {
                    Handler(Looper.getMainLooper()).post {
                        runCatching { transformer.cancel() }
                    }
                }

                if (includeExtraAudio && extraAudioUri != null) {
                    val audioClipped = MediaItem.Builder()
                        .setUri(extraAudioUri)
                        .setClippingConfiguration(
                            MediaItem.ClippingConfiguration.Builder()
                                .setStartPositionMs(0L)
                                .setEndPositionMs(videoMeta.durationMs.coerceAtLeast(1_000L))
                                .build(),
                        )
                        .build()
                    val extraAudioProcessors = if (extraVol < 0.99f) {
                        listOf<AudioProcessor>(GainAudioProcessor(extraVol))
                    } else {
                        emptyList()
                    }
                    val audioEdited = EditedMediaItem.Builder(audioClipped)
                        .setRemoveVideo(true)
                        .setEffects(Effects(extraAudioProcessors, emptyList()))
                        .build()
                    val composition = Composition.Builder(
                        listOf(
                            EditedMediaItemSequence(listOf(baseVideoItem)),
                            EditedMediaItemSequence(listOf(audioEdited)),
                        ),
                    ).build()
                    transformer.start(composition, outputFile.absolutePath)
                } else {
                    transformer.start(baseVideoItem, outputFile.absolutePath)
                }
            }
        }
        runCatching { overlayBitmap?.recycle() }
        return succeeded && outputFile.isFile && outputFile.length() > 0L
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private fun buildFilterEffects(filter: EditorFilter): List<Effect> = when (filter) {
        EditorFilter.NONE -> emptyList()
        EditorFilter.VIVID -> listOf(
            HslAdjustment.Builder().adjustSaturation(38f).build(),
            Contrast(0.14f),
        )
        EditorFilter.WARM -> listOf(
            RgbAdjustment.Builder().setRedScale(1.14f).setGreenScale(1.04f).setBlueScale(0.86f).build(),
        )
        EditorFilter.COOL -> listOf(
            RgbAdjustment.Builder().setRedScale(0.88f).setGreenScale(1.02f).setBlueScale(1.16f).build(),
        )
        EditorFilter.BW -> listOf(
            HslAdjustment.Builder().adjustSaturation(-100f).build(),
            Contrast(0.08f),
        )
        EditorFilter.CINEMA -> listOf(
            HslAdjustment.Builder().adjustSaturation(-16f).build(),
            Contrast(0.22f),
            RgbAdjustment.Builder().setRedScale(1.08f).setGreenScale(1.03f).setBlueScale(0.92f).build(),
        )
    }

    private fun renderTextOverlayBitmap(width: Int, height: Int, spec: TextOverlaySpec): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawTextOverlayOnCanvas(canvas, width, height, spec)
        return bmp
    }

    private fun drawTextOverlayOnCanvas(
        canvas: Canvas,
        width: Int,
        height: Int,
        spec: TextOverlaySpec,
    ) {
        val text = spec.text.trim()
        if (text.isEmpty()) return
        val maxTextWidth = (width * 0.84f).toInt().coerceAtLeast(100)
        val textSizePx = (width * 0.068f).coerceIn(28f, 92f)
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = spec.colorInt
            textSize = textSizePx
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(textSizePx * 0.16f, 0f, textSizePx * 0.06f, Color.argb(190, 0, 0, 0))
        }
        val layout = StaticLayout.Builder
            .obtain(text, 0, text.length, textPaint, maxTextWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setIncludePad(true)
            .build()
        val x = (width - layout.width) / 2f
        val centerY = (spec.yFraction.coerceIn(0.14f, 0.86f)) * height
        val y = (centerY - layout.height / 2f).coerceIn(16f, (height - layout.height - 16f).coerceAtLeast(16f))

        // Subtle pill backdrop for crisp legibility on bright frames
        val padH = textSizePx * 0.42f
        val padV = textSizePx * 0.24f
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (Color.luminance(spec.colorInt) > 0.4f) {
                Color.argb(128, 0, 0, 0)
            } else {
                Color.argb(190, 255, 255, 255)
            }
        }
        var maxLineW = 0f
        for (i in 0 until layout.lineCount) {
            maxLineW = maxOf(maxLineW, layout.getLineWidth(i))
        }
        val rectLeft = (width - maxLineW) / 2f - padH
        val rectRight = (width + maxLineW) / 2f + padH
        canvas.drawRoundRect(
            rectLeft,
            y - padV,
            rectRight,
            y + layout.height + padV,
            textSizePx * 0.35f,
            textSizePx * 0.35f,
            bgPaint,
        )
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun readVideoMetadataFromUri(context: Context, uri: Uri): VideoMeta {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 10_000L
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 720
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 1280
            VideoMeta(duration.coerceAtLeast(1_000L), minOf(w, h))
        } catch (_: Throwable) {
            VideoMeta(10_000L, 720)
        } finally {
            runCatching { retriever.release() }
        }
    }

    private data class VideoMeta(val durationMs: Long, val shortEdge: Int)

    private fun readVideoMetadata(file: File): VideoMeta {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 10_000L
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 720
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 1280
            VideoMeta(duration.coerceAtLeast(1_000L), minOf(w, h))
        } catch (_: Throwable) {
            VideoMeta(10_000L, 720)
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun readExifRotation(context: Context, uri: Uri): Int = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            when (ExifInterface(input).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } ?: 0
    }.getOrDefault(0)

    private fun rotateIfNeeded(bitmap: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return bitmap
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        val w = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val h = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }
}

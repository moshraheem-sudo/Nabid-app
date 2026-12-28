package com.nabd.app.download

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.TransformationRequest
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.nabd.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.min

/**
 * Burns a TikTok-style Nabd watermark (@username + Nabd logo) continuously onto the bottom
 * of downloaded videos and prepends/appends crisp Nabd intro and outro bumper cards.
 */
object VideoWatermarkProcessor {
    private const val TAG = "VideoWatermark"
    private const val INTRO_DURATION_MS = 1_100L
    private const val OUTRO_DURATION_MS = 1_600L

    private data class VideoGeometry(
        val width: Int,
        val height: Int,
        val hasAudio: Boolean,
        val durationMs: Long,
    )

    suspend fun exportBrandedVideo(
        context: Context,
        inputFile: File,
        outputFile: File,
        authorUsername: String,
        authorDisplayName: String,
        onProgress: (Float) -> Unit = {},
    ): Boolean = withContext(Dispatchers.IO) {
        val handle = normalizeHandle(authorUsername, authorDisplayName)
        val geo = readVideoGeometry(inputFile)
        val workDir = File(context.cacheDir, "watermark_tmp").apply { mkdirs() }
        val token = System.nanoTime().toString(16)
        val introPng = File(workDir, "intro_$token.png")
        val outroPng = File(workDir, "outro_$token.png")
        var overlayBitmap: Bitmap? = null

        try {
            val logoBitmap = BitmapFactory.decodeResource(context.resources, R.drawable.nabd_audio_logo)
            val introBitmap = createBumperBitmap(
                width = geo.width,
                height = geo.height,
                logo = logoBitmap,
                handle = handle,
                isOutro = false,
            )
            savePng(introBitmap, introPng)
            introBitmap.recycle()

            val outroBitmap = createBumperBitmap(
                width = geo.width,
                height = geo.height,
                logo = logoBitmap,
                handle = handle,
                isOutro = true,
            )
            savePng(outroBitmap, outroPng)
            outroBitmap.recycle()

            overlayBitmap = createWatermarkOverlayBitmap(
                width = geo.width,
                height = geo.height,
                logo = logoBitmap,
                handle = handle,
            )
            runCatching { logoBitmap?.recycle() }

            onProgress(0.08f)

            // Tier 1: Full TikTok-style composition: Intro bumper + Watermarked video + Outro bumper
            val fullSuccess = runCompositionExport(
                context = context,
                introPng = introPng,
                mainVideo = inputFile,
                outroPng = outroPng,
                outputFile = outputFile,
                outW = geo.width,
                outH = geo.height,
                hasAudio = geo.hasAudio,
                overlayBitmap = overlayBitmap,
                onProgress = onProgress,
            )
            if (fullSuccess && outputFile.isFile && outputFile.length() > 1024L) {
                onProgress(1f)
                return@withContext true
            }

            // Tier 2 fallback: Overlay bottom watermark continuously on the main clip
            runCatching { outputFile.delete() }
            val overlayOnlySuccess = runSingleClipWatermarkExport(
                context = context,
                mainVideo = inputFile,
                outputFile = outputFile,
                outW = geo.width,
                outH = geo.height,
                overlayBitmap = overlayBitmap,
                onProgress = onProgress,
            )
            if (overlayOnlySuccess && outputFile.isFile && outputFile.length() > 1024L) {
                onProgress(1f)
                return@withContext true
            }

            runCatching { outputFile.delete() }
            false
        } catch (t: Throwable) {
            Log.w(TAG, "Branded export error", t)
            runCatching { outputFile.delete() }
            false
        } finally {
            runCatching { overlayBitmap?.recycle() }
            runCatching { introPng.delete() }
            runCatching { outroPng.delete() }
        }
    }

    /**
     * Stamps a clean bottom Nabd logo + @username pill onto downloaded photos.
     */
    fun stampPhotoWatermark(
        context: Context,
        inputFile: File,
        outputFile: File,
        authorUsername: String,
        authorDisplayName: String,
    ): Boolean = runCatching {
        val handle = normalizeHandle(authorUsername, authorDisplayName)
        val raw = BitmapFactory.decodeFile(inputFile.absolutePath) ?: return false
        val rotation = readExifRotation(inputFile)
        val base = if (rotation != 0) {
            val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also {
                if (it !== raw) raw.recycle()
            }
        } else {
            raw
        }
        val mutable = if (base.isMutable) base else base.copy(Bitmap.Config.ARGB_8888, true).also {
            base.recycle()
        }
        val logo = BitmapFactory.decodeResource(context.resources, R.drawable.nabd_audio_logo)
        val canvas = Canvas(mutable)
        drawWatermarkPill(
            canvas = canvas,
            frameWidth = mutable.width,
            frameHeight = mutable.height,
            logo = logo,
            handle = handle,
        )
        runCatching { logo?.recycle() }
        FileOutputStream(outputFile).use { out ->
            mutable.compress(Bitmap.CompressFormat.JPEG, 92, out)
            out.flush()
        }
        mutable.recycle()
        outputFile.isFile && outputFile.length() > 0L
    }.getOrDefault(false)

    @androidx.annotation.OptIn(UnstableApi::class)
    private suspend fun runCompositionExport(
        context: Context,
        introPng: File,
        mainVideo: File,
        outroPng: File,
        outputFile: File,
        outW: Int,
        outH: Int,
        hasAudio: Boolean,
        overlayBitmap: Bitmap,
        onProgress: (Float) -> Unit,
    ): Boolean = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            runCatching { outputFile.delete() }
            val introItem = EditedMediaItem.Builder(
                MediaItem.Builder()
                    .setUri(Uri.fromFile(introPng))
                    .setImageDurationMs(INTRO_DURATION_MS)
                    .build(),
            ).setFrameRate(30).build()

            val mainEffects = Effects(
                emptyList(),
                listOf<Effect>(
                    Presentation.createForWidthAndHeight(outW, outH, Presentation.LAYOUT_SCALE_TO_FIT),
                    OverlayEffect(listOf(BitmapOverlay.createStaticBitmapOverlay(overlayBitmap))),
                ),
            )
            val mainItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(mainVideo)))
                .setEffects(mainEffects)
                .build()

            val outroItem = EditedMediaItem.Builder(
                MediaItem.Builder()
                    .setUri(Uri.fromFile(outroPng))
                    .setImageDurationMs(OUTRO_DURATION_MS)
                    .build(),
            ).setFrameRate(30).build()

            val sequence = EditedMediaItemSequence(listOf(introItem, mainItem, outroItem))
            val composition = Composition.Builder(sequence)
                .experimentalSetForceAudioTrack(hasAudio)
                .build()

            val encoderFactory = DefaultEncoderFactory.Builder(context.applicationContext)
                .setRequestedVideoEncoderSettings(
                    VideoEncoderSettings.Builder().setBitrate(2_400_000).build(),
                )
                .setEnableFallback(true)
                .build()

            val request = TransformationRequest.Builder()
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .build()

            var finished = false
            val transformer = Transformer.Builder(context.applicationContext)
                .setLooper(Looper.getMainLooper())
                .setTransformationRequest(request)
                .setEncoderFactory(encoderFactory)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(c: Composition, result: ExportResult) {
                        finished = true
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onError(c: Composition, result: ExportResult, e: ExportException) {
                        finished = true
                        Log.w(TAG, "Composition watermark failed, trying fallback", e)
                        if (cont.isActive) cont.resume(false)
                    }
                })
                .build()

            val progressJob = launch {
                val holder = ProgressHolder()
                while (isActive && !finished) {
                    val state = runCatching { transformer.getProgress(holder) }.getOrDefault(Transformer.PROGRESS_STATE_NOT_STARTED)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress(0.08f + (holder.progress.coerceIn(0, 100) / 100f) * 0.9f)
                    }
                    delay(180L)
                }
            }

            cont.invokeOnCancellation {
                progressJob.cancel()
                Handler(Looper.getMainLooper()).post { runCatching { transformer.cancel() } }
            }

            transformer.start(composition, outputFile.absolutePath)
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private suspend fun runSingleClipWatermarkExport(
        context: Context,
        mainVideo: File,
        outputFile: File,
        outW: Int,
        outH: Int,
        overlayBitmap: Bitmap,
        onProgress: (Float) -> Unit,
    ): Boolean = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            runCatching { outputFile.delete() }
            val mainItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(mainVideo)))
                .setEffects(
                    Effects(
                        emptyList(),
                        listOf<Effect>(
                            Presentation.createForWidthAndHeight(outW, outH, Presentation.LAYOUT_SCALE_TO_FIT),
                            OverlayEffect(listOf(BitmapOverlay.createStaticBitmapOverlay(overlayBitmap))),
                        ),
                    ),
                )
                .build()

            val encoderFactory = DefaultEncoderFactory.Builder(context.applicationContext)
                .setRequestedVideoEncoderSettings(
                    VideoEncoderSettings.Builder().setBitrate(2_200_000).build(),
                )
                .setEnableFallback(true)
                .build()

            val request = TransformationRequest.Builder()
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .build()

            var finished = false
            val transformer = Transformer.Builder(context.applicationContext)
                .setLooper(Looper.getMainLooper())
                .setTransformationRequest(request)
                .setEncoderFactory(encoderFactory)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(c: Composition, result: ExportResult) {
                        finished = true
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onError(c: Composition, result: ExportResult, e: ExportException) {
                        finished = true
                        Log.w(TAG, "Single clip watermark failed", e)
                        if (cont.isActive) cont.resume(false)
                    }
                })
                .build()

            val progressJob = launch {
                val holder = ProgressHolder()
                while (isActive && !finished) {
                    val state = runCatching { transformer.getProgress(holder) }.getOrDefault(Transformer.PROGRESS_STATE_NOT_STARTED)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress(0.15f + (holder.progress.coerceIn(0, 100) / 100f) * 0.85f)
                    }
                    delay(180L)
                }
            }

            cont.invokeOnCancellation {
                progressJob.cancel()
                Handler(Looper.getMainLooper()).post { runCatching { transformer.cancel() } }
            }

            transformer.start(mainItem, outputFile.absolutePath)
        }
    }

    private fun createWatermarkOverlayBitmap(
        width: Int,
        height: Int,
        logo: Bitmap?,
        handle: String,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawWatermarkPill(canvas, width, height, logo, handle)
        return bmp
    }

    private fun drawWatermarkPill(
        canvas: Canvas,
        frameWidth: Int,
        frameHeight: Int,
        logo: Bitmap?,
        handle: String,
    ) {
        val unit = min(frameWidth, frameHeight).toFloat()
        val logoSize = (unit * 0.056f).coerceIn(28f, 64f)
        val textSize = (unit * 0.036f).coerceIn(18f, 40f)
        val padH = logoSize * 0.55f
        val padV = logoSize * 0.30f
        val gap = logoSize * 0.35f

        val brandText = "نبض"
        val userText = "@$handle"

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            this.textSize = textSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(4f, 0f, 1.5f, Color.argb(180, 0, 0, 0))
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 59, 92) // NabdCoral
        }
        val userPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(235, 255, 255, 255)
            this.textSize = textSize * 0.92f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(4f, 0f, 1.5f, Color.argb(180, 0, 0, 0))
        }

        val brandW = brandPaint.measureText(brandText)
        val userW = userPaint.measureText(userText)
        val dotDiameter = textSize * 0.32f
        val maxContentWidth = frameWidth * 0.86f
        val rawPillW = padH * 2f + logoSize + gap + brandW + gap * 0.7f + dotDiameter + gap * 0.7f + userW
        val pillW = min(rawPillW, maxContentWidth)
        val pillH = logoSize + padV * 2f

        val bottomMargin = max(frameHeight * 0.042f, unit * 0.045f)
        val left = (frameWidth - pillW) / 2f
        val bottom = frameHeight - bottomMargin
        val top = bottom - pillH
        val rect = RectF(left, top, left + pillW, bottom)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(145, 10, 10, 15)
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(1.2f, unit * 0.002f)
            color = Color.argb(56, 255, 255, 255)
        }
        val radius = pillH / 2f
        canvas.drawRoundRect(rect, radius, radius, bgPaint)
        canvas.drawRoundRect(rect, radius, radius, borderPaint)

        var x = left + padH
        val cy = rect.centerY()
        if (logo != null) {
            val logoRect = RectF(x, cy - logoSize / 2f, x + logoSize, cy + logoSize / 2f)
            val corner = logoSize * 0.28f
            val saveCount = canvas.save()
            val clipPath = Path().apply { addRoundRect(logoRect, corner, corner, Path.Direction.CW) }
            canvas.clipPath(clipPath)
            canvas.drawBitmap(logo, null, logoRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            canvas.restoreToCount(saveCount)
            x += logoSize + gap
        }

        val brandBaseline = cy - (brandPaint.descent() + brandPaint.ascent()) / 2f
        canvas.drawText(brandText, x, brandBaseline, brandPaint)
        x += brandW + gap * 0.7f

        canvas.drawCircle(x + dotDiameter / 2f, cy, dotDiameter / 2f, dotPaint)
        x += dotDiameter + gap * 0.7f

        val userBaseline = cy - (userPaint.descent() + userPaint.ascent()) / 2f
        val maxUserW = (rect.right - padH - x).coerceAtLeast(24f)
        val trimmedUser = trimTextToFit(userText, userPaint, maxUserW)
        canvas.drawText(trimmedUser, x, userBaseline, userPaint)
    }

    private fun createBumperBitmap(
        width: Int,
        height: Int,
        logo: Bitmap?,
        handle: String,
        isOutro: Boolean,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val unit = min(width, height).toFloat()

        // Deep Obsidian + Crimson atmospheric radial backdrop
        val bgPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(Color.rgb(7, 7, 11), Color.rgb(16, 10, 20), Color.rgb(5, 5, 8)),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                width * 0.5f,
                height * 0.44f,
                unit * 0.55f,
                Color.argb(if (isOutro) 88 else 72, 255, 59, 92),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(width * 0.5f, height * 0.44f, unit * 0.55f, glowPaint)

        val centerX = width * 0.5f
        val centerY = height * 0.44f
        val logoSize = unit * if (isOutro) 0.24f else 0.22f

        // Halo ring around logo
        val ringRect = RectF(
            centerX - logoSize * 0.62f,
            centerY - logoSize * 0.62f,
            centerX + logoSize * 0.62f,
            centerY + logoSize * 0.62f,
        )
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(2.5f, unit * 0.0045f)
            color = Color.argb(115, 255, 59, 92)
        }
        canvas.drawRoundRect(ringRect, logoSize * 0.34f, logoSize * 0.34f, ringPaint)

        if (logo != null) {
            val logoRect = RectF(
                centerX - logoSize / 2f,
                centerY - logoSize / 2f,
                centerX + logoSize / 2f,
                centerY + logoSize / 2f,
            )
            val corner = logoSize * 0.26f
            val saveCount = canvas.save()
            val clipPath = Path().apply { addRoundRect(logoRect, corner, corner, Path.Direction.CW) }
            canvas.clipPath(clipPath)
            canvas.drawBitmap(logo, null, logoRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            canvas.restoreToCount(saveCount)
        }

        // Brand title "نبض" + coral dot
        val titleSize = unit * 0.095f
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = titleSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val titleY = centerY + logoSize * 0.62f + titleSize * 1.15f
        canvas.drawText("نبض", centerX, titleY, titlePaint)

        val dotX = centerX + titlePaint.measureText("نبض") * 0.64f
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 59, 92) }
        canvas.drawCircle(dotX, titleY - titleSize * 0.28f, titleSize * 0.11f, dotPaint)

        // Creator handle pill
        val handleText = "@$handle"
        val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = unit * 0.044f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val pillPadH = unit * 0.055f
        val pillW = min(handlePaint.measureText(handleText) + pillPadH * 2f, width * 0.84f)
        val pillH = unit * 0.088f
        val pillTop = titleY + unit * 0.05f
        val pillRect = RectF(centerX - pillW / 2f, pillTop, centerX + pillW / 2f, pillTop + pillH)
        canvas.drawRoundRect(
            pillRect,
            pillH / 2f,
            pillH / 2f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(42, 255, 255, 255) },
        )
        canvas.drawRoundRect(
            pillRect,
            pillH / 2f,
            pillH / 2f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.6f
                color = Color.argb(65, 255, 255, 255)
            },
        )
        val handleBaseline = pillRect.centerY() - (handlePaint.descent() + handlePaint.ascent()) / 2f
        canvas.drawText(trimTextToFit(handleText, handlePaint, pillW - pillPadH), centerX, handleBaseline, handlePaint)

        if (isOutro) {
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(175, 210, 214, 224)
                textSize = unit * 0.032f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("منصة نبض للفيديوهات القصيرة", centerX, pillRect.bottom + unit * 0.068f, subPaint)
        }

        return bmp
    }

    private fun trimTextToFit(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 3 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }

    private fun normalizeHandle(username: String, displayName: String): String {
        val raw = username.trim().removePrefix("@").ifBlank {
            displayName.trim().lowercase().replace(Regex("[^a-z0-9._]"), "")
        }
        return raw.ifBlank { "nabd" }.take(28)
    }

    private fun savePng(bitmap: Bitmap, file: File) {
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.flush()
        }
    }

    private fun readExifRotation(file: File): Int = runCatching {
        when (ExifInterface(file.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    }.getOrDefault(0)

    private fun readVideoGeometry(file: File): VideoGeometry {
        val retriever = MediaMetadataRetriever()
        var rawW = 720
        var rawH = 1280
        var rotation = 0
        var duration = 5_000L
        try {
            retriever.setDataSource(file.absolutePath)
            rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 720
            rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1280
            rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 5_000L
        } catch (_: Throwable) {
        } finally {
            runCatching { retriever.release() }
        }

        val orientedW = if (rotation == 90 || rotation == 270) rawH else rawW
        val orientedH = if (rotation == 90 || rotation == 270) rawW else rawH
        val (outW, outH) = fitEvenResolution(orientedW.coerceAtLeast(360), orientedH.coerceAtLeast(360))

        var hasAudio = false
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    hasAudio = true
                    break
                }
            }
        } catch (_: Throwable) {
        } finally {
            runCatching { extractor.release() }
        }

        return VideoGeometry(width = outW, height = outH, hasAudio = hasAudio, durationMs = duration.coerceAtLeast(1_000L))
    }

    private fun fitEvenResolution(w: Int, h: Int): Pair<Int, Int> {
        val shortEdge = min(w, h).toFloat()
        val longEdge = max(w, h).toFloat()
        val scale = minOf(1f, 720f / shortEdge, 1280f / longEdge)
        val outW = (((w * scale).toInt() / 16) * 16).coerceIn(368, 1280)
        val outH = (((h * scale).toInt() / 16) * 16).coerceIn(368, 1280)
        return outW to outH
    }
}

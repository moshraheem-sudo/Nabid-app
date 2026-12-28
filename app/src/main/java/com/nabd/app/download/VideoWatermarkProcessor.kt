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
import androidx.media3.effect.OverlaySettings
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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

/**
 * Burns a crisp moving corner-to-corner Nabd watermark (logo + "نبض" + account name + @username)
 * onto downloaded videos while preserving native resolution, frame rate, and high bitrate quality,
 * and stamps a clean high-quality corner watermark on downloaded photos.
 */
object VideoWatermarkProcessor {
    private const val TAG = "VideoWatermark"
    private const val INTRO_DURATION_MS = 1_100L
    private const val OUTRO_DURATION_MS = 1_600L

    private const val LEG_DURATION_US = 2_600_000L
    private const val DWELL_DURATION_US = 1_500_000L
    private const val CORNER_COUNT = 4

    private data class VideoGeometry(
        val width: Int,
        val height: Int,
        val hasAudio: Boolean,
        val durationMs: Long,
        val targetBitrate: Int,
        val fps: Int,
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
        val cleanName = authorDisplayName.trim().take(28)
        val geo = readVideoGeometry(inputFile)
        val workDir = File(context.cacheDir, "watermark_tmp").apply { mkdirs() }
        val token = System.nanoTime().toString(16)
        val introPng = File(workDir, "intro_$token.png")
        val outroPng = File(workDir, "outro_$token.png")
        var pillBitmap: Bitmap? = null

        try {
            val logoBitmap = BitmapFactory.decodeResource(context.resources, R.drawable.nabd_audio_logo)
            val introBitmap = createBumperBitmap(
                width = geo.width,
                height = geo.height,
                logo = logoBitmap,
                displayName = cleanName,
                handle = handle,
                isOutro = false,
            )
            savePng(introBitmap, introPng)
            introBitmap.recycle()

            val outroBitmap = createBumperBitmap(
                width = geo.width,
                height = geo.height,
                logo = logoBitmap,
                displayName = cleanName,
                handle = handle,
                isOutro = true,
            )
            savePng(outroBitmap, outroPng)
            outroBitmap.recycle()

            pillBitmap = createCompactWatermarkPillBitmap(
                frameWidth = geo.width,
                frameHeight = geo.height,
                logo = logoBitmap,
                displayName = cleanName,
                handle = handle,
            )
            runCatching { logoBitmap?.recycle() }

            onProgress(0.08f)

            // Tier 1: Full composition with intro/outro bumpers + moving corner watermark at full native quality
            val fullSuccess = runCompositionExport(
                context = context,
                introPng = introPng,
                mainVideo = inputFile,
                outroPng = outroPng,
                outputFile = outputFile,
                geo = geo,
                pillBitmap = pillBitmap,
                onProgress = onProgress,
            )
            if (fullSuccess && outputFile.isFile && outputFile.length() > 1024L) {
                onProgress(1f)
                return@withContext true
            }

            // Tier 2 fallback: Moving corner watermark directly on the main clip at full native quality
            runCatching { outputFile.delete() }
            val overlayOnlySuccess = runSingleClipWatermarkExport(
                context = context,
                mainVideo = inputFile,
                outputFile = outputFile,
                geo = geo,
                pillBitmap = pillBitmap,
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
            runCatching { pillBitmap?.recycle() }
            runCatching { introPng.delete() }
            runCatching { outroPng.delete() }
        }
    }

    /**
     * Stamps a sharp, full-resolution corner Nabd logo + account name + @username pill onto photos
     * with near-lossless compression (JPEG 98, native unscaled dimensions).
     */
    fun stampPhotoWatermark(
        context: Context,
        inputFile: File,
        outputFile: File,
        authorUsername: String,
        authorDisplayName: String,
    ): Boolean = runCatching {
        val handle = normalizeHandle(authorUsername, authorDisplayName)
        val cleanName = authorDisplayName.trim().take(28)
        val decodeOpts = BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeFile(inputFile.absolutePath, decodeOpts) ?: return false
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
        val pill = createCompactWatermarkPillBitmap(
            frameWidth = mutable.width,
            frameHeight = mutable.height,
            logo = logo,
            displayName = cleanName,
            handle = handle,
        )
        runCatching { logo?.recycle() }

        val canvas = Canvas(mutable)
        val margin = max(mutable.width, mutable.height) * 0.032f
        val left = (mutable.width - pill.width - margin).coerceAtLeast(margin * 0.5f)
        val top = (mutable.height - pill.height - margin).coerceAtLeast(margin * 0.5f)
        canvas.drawBitmap(pill, left, top, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        pill.recycle()

        FileOutputStream(outputFile).use { out ->
            mutable.compress(Bitmap.CompressFormat.JPEG, 98, out)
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
        geo: VideoGeometry,
        pillBitmap: Bitmap,
        onProgress: (Float) -> Unit,
    ): Boolean = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            runCatching { outputFile.delete() }
            val introItem = EditedMediaItem.Builder(
                MediaItem.Builder()
                    .setUri(Uri.fromFile(introPng))
                    .setImageDurationMs(INTRO_DURATION_MS)
                    .build(),
            ).setFrameRate(geo.fps).build()

            val mainOverlay = MovingCornerBitmapOverlay(
                pillBitmap = pillBitmap,
                frameWidth = geo.width,
                frameHeight = geo.height,
            )
            val mainEffects = Effects(
                emptyList(),
                listOf<Effect>(
                    Presentation.createForWidthAndHeight(geo.width, geo.height, Presentation.LAYOUT_SCALE_TO_FIT),
                    OverlayEffect(listOf(mainOverlay)),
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
            ).setFrameRate(geo.fps).build()

            val sequence = EditedMediaItemSequence(listOf(introItem, mainItem, outroItem))
            val composition = Composition.Builder(sequence)
                .experimentalSetForceAudioTrack(geo.hasAudio)
                .build()

            val encoderFactory = DefaultEncoderFactory.Builder(context.applicationContext)
                .setRequestedVideoEncoderSettings(
                    VideoEncoderSettings.Builder().setBitrate(geo.targetBitrate).build(),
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
        geo: VideoGeometry,
        pillBitmap: Bitmap,
        onProgress: (Float) -> Unit,
    ): Boolean = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            runCatching { outputFile.delete() }
            val overlay = MovingCornerBitmapOverlay(
                pillBitmap = pillBitmap,
                frameWidth = geo.width,
                frameHeight = geo.height,
            )
            val mainItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(mainVideo)))
                .setEffects(
                    Effects(
                        emptyList(),
                        listOf<Effect>(
                            Presentation.createForWidthAndHeight(geo.width, geo.height, Presentation.LAYOUT_SCALE_TO_FIT),
                            OverlayEffect(listOf(overlay)),
                        ),
                    ),
                )
                .build()

            val encoderFactory = DefaultEncoderFactory.Builder(context.applicationContext)
                .setRequestedVideoEncoderSettings(
                    VideoEncoderSettings.Builder().setBitrate(geo.targetBitrate).build(),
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

    @androidx.annotation.OptIn(UnstableApi::class)
    private class MovingCornerBitmapOverlay(
        private val pillBitmap: Bitmap,
        private val frameWidth: Int,
        private val frameHeight: Int,
    ) : BitmapOverlay() {
        override fun getBitmap(presentationTimeUs: Long): Bitmap = pillBitmap

        override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
            val (anchorX, anchorY) = computeCornerAnchor(
                presentationTimeUs = presentationTimeUs,
                pillWidth = pillBitmap.width,
                pillHeight = pillBitmap.height,
                frameWidth = frameWidth,
                frameHeight = frameHeight,
            )
            return OverlaySettings.Builder()
                .setOverlayFrameAnchor(0f, 0f)
                .setBackgroundFrameAnchor(anchorX, anchorY)
                .setAlphaScale(0.94f)
                .build()
        }
    }

    /**
     * Smoothly glides the watermark center across 4 corners in NDC [-1..1] without clipping:
     * Top-Left -> Bottom-Right -> Top-Right -> Bottom-Left -> repeat.
     */
    internal fun computeCornerAnchor(
        presentationTimeUs: Long,
        pillWidth: Int,
        pillHeight: Int,
        frameWidth: Int,
        frameHeight: Int,
    ): Pair<Float, Float> {
        val safeW = frameWidth.coerceAtLeast(1).toFloat()
        val safeH = frameHeight.coerceAtLeast(1).toFloat()
        val halfW = (pillWidth.toFloat() / safeW).coerceIn(0.05f, 0.45f)
        val halfH = (pillHeight.toFloat() / safeH).coerceIn(0.03f, 0.35f)
        val marginX = 0.06f
        val marginY = 0.08f

        val leftX = (-1f + halfW + marginX).coerceAtMost(0f)
        val rightX = (1f - halfW - marginX).coerceAtLeast(0f)
        val topY = (1f - halfH - marginY).coerceAtLeast(0f)
        val bottomY = (-1f + halfH + marginY).coerceAtMost(0f)

        val cornersX = floatArrayOf(leftX, rightX, rightX, leftX)
        val cornersY = floatArrayOf(topY, bottomY, topY, bottomY)

        val totalCycleUs = LEG_DURATION_US * CORNER_COUNT
        val cyclePos = (presentationTimeUs.coerceAtLeast(0L)) % totalCycleUs
        val legIdx = ((cyclePos / LEG_DURATION_US).toInt()).coerceIn(0, CORNER_COUNT - 1)
        val nextIdx = (legIdx + 1) % CORNER_COUNT
        val inLegUs = cyclePos % LEG_DURATION_US

        if (inLegUs <= DWELL_DURATION_US) {
            return cornersX[legIdx] to cornersY[legIdx]
        }

        val moveSpan = (LEG_DURATION_US - DWELL_DURATION_US).coerceAtLeast(1L).toFloat()
        val rawT = ((inLegUs - DWELL_DURATION_US).toFloat() / moveSpan).coerceIn(0f, 1f)
        // Cosine ease-in-out for silky corner-to-corner glide
        val smoothT = (0.5f - 0.5f * cos(rawT * PI.toFloat()))
        val x = cornersX[legIdx] + (cornersX[nextIdx] - cornersX[legIdx]) * smoothT
        val y = cornersY[legIdx] + (cornersY[nextIdx] - cornersY[legIdx]) * smoothT
        return x.coerceIn(-1f, 1f) to y.coerceIn(-1f, 1f)
    }

    /**
     * Renders a compact, high-contrast glass pill containing:
     * Nabd logo + "نبض" + creator account display name + @username.
     */
    private fun createCompactWatermarkPillBitmap(
        frameWidth: Int,
        frameHeight: Int,
        logo: Bitmap?,
        displayName: String,
        handle: String,
    ): Bitmap {
        val unit = min(frameWidth, frameHeight).toFloat()
        val logoSize = (unit * 0.056f).coerceIn(30f, 76f)
        val topTextSize = (unit * 0.028f).coerceIn(15f, 38f)
        val subTextSize = (unit * 0.024f).coerceIn(13f, 32f)
        val padH = logoSize * 0.44f
        val padV = logoSize * 0.24f
        val gap = logoSize * 0.34f
        val lineGap = topTextSize * 0.24f

        val brandText = "نبض"
        val cleanDisplay = displayName.trim().takeIf {
            it.isNotBlank() && !it.equals(handle, ignoreCase = true)
        }
        val userText = "@$handle"

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = topTextSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(3.5f, 0f, 1.2f, Color.argb(190, 0, 0, 0))
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 59, 92)
        }
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(245, 255, 255, 255)
            textSize = topTextSize * 0.94f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(3.5f, 0f, 1.2f, Color.argb(190, 0, 0, 0))
        }
        val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, 235, 238, 245)
            textSize = subTextSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(3.5f, 0f, 1.2f, Color.argb(190, 0, 0, 0))
        }

        val maxPillWidth = frameWidth * 0.56f
        val maxTextAreaW = (maxPillWidth - padH * 2f - logoSize - gap).coerceAtLeast(90f)

        val brandW = brandPaint.measureText(brandText)
        val dotRadius = topTextSize * 0.14f
        val dotGap = topTextSize * 0.30f

        val line1Text: String
        val line1ExtraW: Float
        if (cleanDisplay != null) {
            val availNameW = (maxTextAreaW - brandW - dotGap * 2f - dotRadius * 2f).coerceAtLeast(32f)
            line1Text = trimTextToFit(cleanDisplay, namePaint, availNameW)
            line1ExtraW = dotGap * 2f + dotRadius * 2f + namePaint.measureText(line1Text)
        } else {
            line1Text = ""
            line1ExtraW = 0f
        }
        val line1Width = brandW + line1ExtraW
        val fittedHandle = trimTextToFit(userText, handlePaint, maxTextAreaW)
        val line2Width = handlePaint.measureText(fittedHandle)
        val textColWidth = max(line1Width, line2Width).coerceAtMost(maxTextAreaW)

        val contentHeight = max(logoSize, topTextSize + lineGap + subTextSize)
        val pillW = (padH * 2f + logoSize + gap + textColWidth).toInt().coerceAtLeast(120)
        val pillH = (contentHeight + padV * 2f).toInt().coerceAtLeast(48)

        val bmp = Bitmap.createBitmap(pillW, pillH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val rect = RectF(1.5f, 1.5f, pillW - 1.5f, pillH - 1.5f)
        val cornerRadius = pillH * 0.38f
        canvas.drawRoundRect(
            rect,
            cornerRadius,
            cornerRadius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(165, 10, 10, 16) },
        )
        canvas.drawRoundRect(
            rect,
            cornerRadius,
            cornerRadius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(1.4f, unit * 0.002f)
                color = Color.argb(72, 255, 255, 255)
            },
        )

        var x = padH
        val cy = pillH / 2f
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

        val totalTextH = topTextSize + lineGap + subTextSize
        val textTop = cy - totalTextH / 2f
        val line1CenterY = textTop + topTextSize * 0.5f
        val line1Baseline = line1CenterY - (brandPaint.descent() + brandPaint.ascent()) / 2f

        canvas.drawText(brandText, x, line1Baseline, brandPaint)
        if (line1Text.isNotBlank()) {
            var line1X = x + brandW + dotGap
            canvas.drawCircle(line1X + dotRadius, line1CenterY, dotRadius, dotPaint)
            line1X += dotRadius * 2f + dotGap
            canvas.drawText(line1Text, line1X, line1Baseline, namePaint)
        }

        val line2CenterY = textTop + topTextSize + lineGap + subTextSize * 0.5f
        val line2Baseline = line2CenterY - (handlePaint.descent() + handlePaint.ascent()) / 2f
        canvas.drawText(fittedHandle, x, line2Baseline, handlePaint)

        return bmp
    }

    private fun createBumperBitmap(
        width: Int,
        height: Int,
        logo: Bitmap?,
        displayName: String,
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
                height * 0.42f,
                unit * 0.55f,
                Color.argb(if (isOutro) 88 else 72, 255, 59, 92),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(width * 0.5f, height * 0.42f, unit * 0.55f, glowPaint)

        val centerX = width * 0.5f
        val centerY = height * 0.42f
        val logoSize = unit * if (isOutro) 0.24f else 0.22f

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

        val cleanDisplay = displayName.trim().takeIf {
            it.isNotBlank() && !it.equals(handle, ignoreCase = true)
        }
        var pillTop = titleY + unit * 0.05f
        if (cleanDisplay != null) {
            val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(235, 255, 255, 255)
                textSize = unit * 0.044f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val nameY = titleY + unit * 0.068f
            canvas.drawText(trimTextToFit(cleanDisplay, namePaint, width * 0.82f), centerX, nameY, namePaint)
            pillTop = nameY + unit * 0.042f
        }

        // Creator handle pill
        val handleText = "@$handle"
        val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = unit * 0.042f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val pillPadH = unit * 0.055f
        val pillW = min(handlePaint.measureText(handleText) + pillPadH * 2f, width * 0.84f)
        val pillH = unit * 0.084f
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
        var rawW = 1080
        var rawH = 1920
        var rotation = 0
        var duration = 5_000L
        var sourceBitrate = 0
        var sourceFps = 0
        try {
            retriever.setDataSource(file.absolutePath)
            rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 1080
            rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1920
            rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 5_000L
            sourceBitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() ?: 0
            sourceFps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
                ?.toFloatOrNull()?.toInt() ?: 0
        } catch (_: Throwable) {
        } finally {
            runCatching { retriever.release() }
        }

        val orientedW = if (rotation == 90 || rotation == 270) rawH else rawW
        val orientedH = if (rotation == 90 || rotation == 270) rawW else rawH
        val (outW, outH) = fitNativeEvenResolution(orientedW.coerceAtLeast(360), orientedH.coerceAtLeast(360))

        var hasAudio = false
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    hasAudio = true
                } else if (mime.startsWith("video/") && sourceFps <= 0) {
                    if (format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                        sourceFps = format.getInteger(MediaFormat.KEY_FRAME_RATE)
                    }
                }
            }
        } catch (_: Throwable) {
        } finally {
            runCatching { extractor.release() }
        }

        val estimatedBitrate = if (sourceBitrate > 0) {
            sourceBitrate
        } else if (duration > 500L && file.length() > 0L) {
            ((file.length() * 8_000L) / duration).toInt()
        } else {
            0
        }
        val longEdge = max(outW, outH)
        val resFloorBitrate = when {
            longEdge >= 1900 -> 8_500_000
            longEdge >= 1260 -> 5_500_000
            else -> 3_800_000
        }
        val targetBitrate = max(
            (estimatedBitrate * 1.15f).toInt(),
            resFloorBitrate,
        ).coerceIn(3_800_000, 18_000_000)

        return VideoGeometry(
            width = outW,
            height = outH,
            hasAudio = hasAudio,
            durationMs = duration.coerceAtLeast(1_000L),
            targetBitrate = targetBitrate,
            fps = sourceFps.takeIf { it in 24..60 } ?: 30,
        )
    }

    /**
     * Preserves 100% of native video resolution (up to 2160px on long edge) and only rounds
     * to even pixel dimensions so encoders keep source clarity intact without 720p downscaling.
     */
    internal fun fitNativeEvenResolution(w: Int, h: Int): Pair<Int, Int> {
        val longEdge = max(w, h).toFloat().coerceAtLeast(1f)
        val scale = minOf(1f, 2160f / longEdge)
        val outW = (((w * scale).toInt() / 2) * 2).coerceIn(360, 2160)
        val outH = (((h * scale).toInt() / 2) * 2).coerceIn(360, 2160)
        return outW to outH
    }
}

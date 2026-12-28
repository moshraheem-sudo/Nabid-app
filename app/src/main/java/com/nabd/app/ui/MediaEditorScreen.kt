package com.nabd.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrix
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FilterVintage
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.nabd.app.data.AudioMixMode
import com.nabd.app.data.EditorFilter
import com.nabd.app.data.MediaCompressor
import com.nabd.app.data.MediaEditConfig
import com.nabd.app.data.SoundItem
import com.nabd.app.data.TextOverlaySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

private enum class EditorActiveTool {
    NONE,
    FILTERS,
    VOICEOVER,
    MUSIC,
}

private val TEXT_OVERLAY_SWATCHES = listOf(
    Color.White,
    Color(0xFF111216),
    Color(0xFFFF3B6B),
    Color(0xFFFFD54F),
    Color(0xFF34D399),
    Color(0xFF60A5FA),
)

@OptIn(UnstableApi::class)
@Composable
fun MediaEditorScreen(
    mediaUri: Uri,
    isPhoto: Boolean,
    initialConfig: MediaEditConfig = MediaEditConfig(),
    cloudSounds: List<SoundItem> = emptyList(),
    onPickMusic: () -> Unit,
    onSelectCloudSound: (uri: Uri, title: String, soundId: String) -> Unit = { _, _, _ -> },
    onClearMusic: () -> Unit,
    onCancel: () -> Unit,
    onNext: (MediaEditConfig) -> Unit,
    onQuickStory: (MediaEditConfig) -> Unit = onNext,
    modifier: Modifier = Modifier,
) {
    val s = LocalNabdStrings.current
    val context = LocalContext.current
    BackHandler { onCancel() }

    var selectedFilter by remember(mediaUri) { mutableStateOf(initialConfig.filter) }
    var textValue by remember(mediaUri) { mutableStateOf(initialConfig.textOverlay?.text.orEmpty()) }
    var textColorInt by remember(mediaUri) { mutableIntStateOf(initialConfig.textOverlay?.colorInt ?: AndroidColor.WHITE) }
    var textYFraction by remember(mediaUri) { mutableFloatStateOf(initialConfig.textOverlay?.yFraction ?: 0.45f) }
    var voiceoverUri by remember(mediaUri) { mutableStateOf(initialConfig.voiceoverUri) }
    var audioMixMode by remember(mediaUri) { mutableStateOf(initialConfig.audioMixMode) }
    var originalVolume by remember(mediaUri) { mutableFloatStateOf(initialConfig.originalVolume) }
    var extraAudioVolume by remember(mediaUri) { mutableFloatStateOf(initialConfig.extraAudioVolume) }
    var fitInside by remember(mediaUri) { mutableStateOf(initialConfig.fitInside) }
    var videoOffsetY by remember(mediaUri) { mutableFloatStateOf(initialConfig.offsetYFraction) }

    // Music comes from parent picker state in initialConfig
    val musicUri = initialConfig.musicUri
    val musicTitle = initialConfig.musicTitle
    val activeExtraAudioUri = voiceoverUri ?: musicUri

    var activeTool by remember { mutableStateOf(EditorActiveTool.NONE) }
    var showTextDialog by remember { mutableStateOf(false) }
    var showSoundsPicker by remember { mutableStateOf(false) }

    // Voiceover mic recording state
    var isRecording by remember { mutableStateOf(false) }
    var recordElapsedSec by remember { mutableLongStateOf(0L) }
    var recorderRef by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordingFile by remember { mutableStateOf<File?>(null) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    // Video preview frame thumbnail for filter chips (small, crisp)
    var filterPreviewBmp by remember(mediaUri, isPhoto) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(mediaUri, isPhoto) {
        if (!isPhoto) {
            val bmp = withContext(Dispatchers.IO) {
                MediaCompressor.extractVideoFrame(context, mediaUri, 500L, maxDim = 240)
            }
            filterPreviewBmp = bmp
        }
    }

    // Live ExoPlayer preview for video
    val exoPlayer = remember(mediaUri, isPhoto) {
        if (isPhoto) null
        else runCatching {
            ExoPlayer.Builder(context.applicationContext).build().apply {
                setMediaItem(MediaItem.fromUri(mediaUri))
                repeatMode = Player.REPEAT_MODE_ALL
                playWhenReady = true
                prepare()
            }
        }.getOrNull()
    }
    DisposableEffect(exoPlayer) {
        onDispose {
            runCatching { exoPlayer?.release() }
        }
    }

    // Secondary ExoPlayer for live preview of attached music or recorded voiceover
    val extraAudioPlayer = remember(activeExtraAudioUri) {
        activeExtraAudioUri?.let { uri ->
            runCatching {
                ExoPlayer.Builder(context.applicationContext).build().apply {
                    setMediaItem(MediaItem.fromUri(uri))
                    repeatMode = Player.REPEAT_MODE_ALL
                    playWhenReady = true
                    prepare()
                }
            }.getOrNull()
        }
    }
    DisposableEffect(extraAudioPlayer) {
        onDispose {
            runCatching { extraAudioPlayer?.release() }
        }
    }

    // Sync live preview volumes & avoid speaker bleed while recording voiceover
    LaunchedEffect(exoPlayer, originalVolume, audioMixMode, activeExtraAudioUri, isRecording) {
        val targetVol = when {
            isRecording -> 0f
            activeExtraAudioUri != null && audioMixMode == AudioMixMode.REPLACE -> 0f
            else -> originalVolume.coerceIn(0f, 1f)
        }
        exoPlayer?.volume = targetVol
    }
    LaunchedEffect(extraAudioPlayer, extraAudioVolume, audioMixMode, activeExtraAudioUri, isRecording) {
        val targetVol = when {
            isRecording -> 0f
            activeExtraAudioUri == null -> 0f
            audioMixMode == AudioMixMode.ORIGINAL -> 0f
            else -> extraAudioVolume.coerceIn(0f, 1f)
        }
        extraAudioPlayer?.volume = targetVol
        extraAudioPlayer?.playWhenReady = !isRecording && targetVol > 0.01f
    }

    fun applyMixMode(mode: AudioMixMode) {
        audioMixMode = mode
        when (mode) {
            AudioMixMode.ORIGINAL -> {
                if (originalVolume <= 0.01f) originalVolume = 1f
                extraAudioVolume = 0f
            }
            AudioMixMode.MIX -> {
                if (originalVolume <= 0.01f) originalVolume = 0.6f
                if (extraAudioVolume <= 0.01f) extraAudioVolume = 1f
            }
            AudioMixMode.REPLACE -> {
                originalVolume = 0f
                if (extraAudioVolume <= 0.01f) extraAudioVolume = 1f
            }
        }
    }

    // Clean up recorder on leave
    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                recorderRef?.stop()
                recorderRef?.release()
            }
            recorderRef = null
        }
    }

    // Recording timer
    LaunchedEffect(isRecording) {
        if (!isRecording) {
            recordElapsedSec = 0L
            return@LaunchedEffect
        }
        val startedAt = SystemClock.elapsedRealtime()
        while (isRecording) {
            recordElapsedSec = ((SystemClock.elapsedRealtime() - startedAt) / 1000L).coerceAtLeast(0L)
            if (recordElapsedSec >= 60L) {
                // Auto stop at 60s
                runCatching {
                    recorderRef?.stop()
                    recorderRef?.release()
                }
                recorderRef = null
                isRecording = false
                recordingFile?.takeIf { it.isFile && it.length() > 512L }?.let { file ->
                    voiceoverUri = Uri.fromFile(file)
                    if (audioMixMode == AudioMixMode.ORIGINAL) audioMixMode = AudioMixMode.MIX
                }
                break
            }
            delay(250L)
        }
    }

    fun startVoiceoverRecording() {
        runCatching {
            val outDir = File(context.cacheDir, "nabd_voiceovers").apply { mkdirs() }
            val outFile = File(outDir, "vo_${System.currentTimeMillis()}.m4a")
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(64_000)
                setAudioSamplingRate(22_050)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }
            recordingFile = outFile
            recorderRef = recorder
            isRecording = true
            statusBanner = null
        }.onFailure {
            statusBanner = s.voiceNoteSendError
            runCatching { recorderRef?.release() }
            recorderRef = null
            isRecording = false
        }
    }

    fun stopVoiceoverRecording() {
        val active = recorderRef
        val file = recordingFile
        recorderRef = null
        isRecording = false
        runCatching {
            active?.stop()
            active?.release()
        }.onSuccess {
            if (file != null && file.isFile && file.length() > 512L) {
                voiceoverUri = Uri.fromFile(file)
                if (audioMixMode == AudioMixMode.ORIGINAL) {
                    applyMixMode(AudioMixMode.MIX)
                } else if (extraAudioVolume <= 0.01f) {
                    extraAudioVolume = 1f
                }
            } else {
                runCatching { file?.delete() }
                statusBanner = s.voiceNoteTooShort
            }
        }.onFailure {
            runCatching { active?.release() }
            runCatching { file?.delete() }
            statusBanner = s.voiceNoteTooShort
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) startVoiceoverRecording()
        else statusBanner = s.voiceNotePermissionNeeded
    }

    fun buildCurrentConfig(): MediaEditConfig = MediaEditConfig(
        filter = selectedFilter,
        textOverlay = textValue.trim().takeIf { it.isNotEmpty() }?.let {
            TextOverlaySpec(
                text = it,
                colorInt = textColorInt,
                yFraction = textYFraction,
            )
        },
        voiceoverUri = voiceoverUri,
        musicUri = musicUri,
        musicTitle = musicTitle,
        audioMixMode = if (voiceoverUri != null || musicUri != null) audioMixMode else AudioMixMode.ORIGINAL,
        originalVolume = originalVolume.coerceIn(0f, 1f),
        extraAudioVolume = extraAudioVolume.coerceIn(0f, 1f),
        coverTimeMs = initialConfig.coverTimeMs,
        fitInside = fitInside,
        offsetYFraction = videoOffsetY,
    )

    val activeColorFilter = remember(selectedFilter) {
        if (selectedFilter == EditorFilter.NONE) null
        else ColorFilter.colorMatrix(ComposeColorMatrix(selectedFilter.toColorMatrixValues()))
    }

    val activeTrackLabel = when {
        voiceoverUri != null -> s.editorVoiceover
        musicUri != null -> musicTitle.ifBlank { s.attachedMusic }
        else -> null
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("media_editor_screen"),
    ) {
        // Main media canvas with subtle rounded framing like CapCut/TikTok
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF0E0F14)),
            ) {
                val canvasHeightPx = with(LocalDensity.current) { maxHeight.toPx().coerceAtLeast(1f) }

                // Media Preview with Fit/Fill framing & vertical repositioning
                if (isPhoto) {
                    AsyncImage(
                        model = mediaUri,
                        contentDescription = null,
                        contentScale = if (fitInside) ContentScale.Fit else ContentScale.Crop,
                        colorFilter = activeColorFilter,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationY = videoOffsetY * canvasHeightPx * 0.25f
                            }
                            .pointerInput(canvasHeightPx, fitInside) {
                                detectVerticalDragGestures { _, drag ->
                                    videoOffsetY = (videoOffsetY + drag / (canvasHeightPx * 0.25f))
                                        .coerceIn(-1f, 1f)
                                }
                            },
                    )
                } else if (exoPlayer != null) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                player = exoPlayer
                                useController = false
                                resizeMode = if (fitInside) {
                                    AspectRatioFrameLayout.RESIZE_MODE_FIT
                                } else {
                                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                }
                                layoutParams = FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                            }
                        },
                        update = { pv ->
                            if (pv.player !== exoPlayer) pv.player = exoPlayer
                            val targetResize = if (fitInside) {
                                AspectRatioFrameLayout.RESIZE_MODE_FIT
                            } else {
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            }
                            if (pv.resizeMode != targetResize) pv.resizeMode = targetResize
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationY = videoOffsetY * canvasHeightPx * 0.25f
                            }
                            .pointerInput(canvasHeightPx) {
                                detectVerticalDragGestures { _, drag ->
                                    videoOffsetY = (videoOffsetY + drag / (canvasHeightPx * 0.25f))
                                        .coerceIn(-1f, 1f)
                                }
                            },
                    )
                    // Lightweight visual filter preview tint overlay for live ExoPlayer feedback
                    if (selectedFilter != EditorFilter.NONE) {
                        val tintColor = when (selectedFilter) {
                            EditorFilter.VIVID -> Color(0x1AFF70A6)
                            EditorFilter.WARM -> Color(0x28FFA726)
                            EditorFilter.COOL -> Color(0x2829B6F6)
                            EditorFilter.BW -> Color(0x88333333)
                            EditorFilter.CINEMA -> Color(0x2E1A237E)
                            EditorFilter.NONE -> Color.Transparent
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(tintColor),
                        )
                    }
                } else {
                    Box(Modifier.fillMaxSize().background(Color(0xFF151722)))
                }

                // Subtle top scrim for icon legibility
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0x88000000), Color.Transparent),
                            ),
                        ),
                )

                // Draggable Aa Text Overlay
                if (textValue.isNotBlank()) {
                    val textColor = Color(textColorInt)
                    val bgColor = if (textColor.red * 0.299f + textColor.green * 0.587f + textColor.blue * 0.114f > 0.45f) {
                        Color(0x90000000)
                    } else {
                        Color(0xCCFFFFFF)
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset {
                                IntOffset(0, (textYFraction * canvasHeightPx).roundToInt())
                            }
                            .pointerInput(canvasHeightPx) {
                                detectVerticalDragGestures { _, dragAmount ->
                                    textYFraction = (textYFraction + dragAmount / canvasHeightPx)
                                        .coerceIn(0.14f, 0.78f)
                                }
                            }
                            .clip(RoundedCornerShape(12.dp))
                            .background(bgColor)
                            .clickable { showTextDialog = true }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("editor_text_overlay_preview"),
                    ) {
                        Text(
                            text = textValue,
                            color = textColor,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                // Top Header Bar inside canvas: Close, Audio Pill, Forward arrow
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0x66000000))
                            .testTag("editor_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = s.close,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    // Active Music / Voiceover Pill
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0x88151722),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { showSoundsPicker = true }
                            .testTag("editor_audio_pill"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (activeTrackLabel != null) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = s.editorRemoveAudio,
                                    tint = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable {
                                            if (voiceoverUri != null) {
                                                voiceoverUri = null
                                            } else {
                                                onClearMusic()
                                            }
                                        },
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = activeTrackLabel,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.width(6.dp))
                            } else {
                                Text(
                                    text = s.editorMusic,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            Icon(
                                imageVector = if (voiceoverUri != null) Icons.Rounded.Mic else Icons.Rounded.MusicNote,
                                contentDescription = s.editorMusic,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    IconButton(
                        onClick = { onNext(buildCurrentConfig()) },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0x66000000))
                            .testTag("editor_top_next_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = s.editorNext,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                // Vertical Side Toolbar (Filters, Text Aa, Voiceover, Music)
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    EditorToolIcon(
                        active = activeTool == EditorActiveTool.FILTERS || selectedFilter != EditorFilter.NONE,
                        label = s.editorFilters,
                        testTag = "editor_tool_filters",
                        onClick = {
                            activeTool = if (activeTool == EditorActiveTool.FILTERS) EditorActiveTool.NONE else EditorActiveTool.FILTERS
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FilterVintage,
                            contentDescription = s.editorFilters,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    EditorToolIcon(
                        active = textValue.isNotBlank(),
                        label = s.editorText,
                        testTag = "editor_tool_text",
                        onClick = { showTextDialog = true },
                    ) {
                        Text(
                            text = "Aa",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }

                    EditorToolIcon(
                        active = fitInside || kotlin.math.abs(videoOffsetY) > 0.02f,
                        label = if (fitInside) "احتواء" else "إطار",
                        testTag = "editor_tool_frame",
                        onClick = {
                            if (fitInside && kotlin.math.abs(videoOffsetY) > 0.02f) {
                                videoOffsetY = 0f
                            } else {
                                fitInside = !fitInside
                                if (fitInside) videoOffsetY = 0f
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AspectRatio,
                            contentDescription = "تعديل إطار الفيديو",
                            tint = Color.White,
                            modifier = Modifier.size(23.dp),
                        )
                    }

                    EditorToolIcon(
                        active = activeTool == EditorActiveTool.VOICEOVER || voiceoverUri != null || isRecording,
                        label = s.editorVoiceover,
                        testTag = "editor_tool_voiceover",
                        onClick = {
                            activeTool = if (activeTool == EditorActiveTool.VOICEOVER) EditorActiveTool.NONE else EditorActiveTool.VOICEOVER
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = s.editorVoiceover,
                            tint = if (isRecording) NabdCoral else Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    EditorToolIcon(
                        active = activeTool == EditorActiveTool.MUSIC || musicUri != null,
                        label = s.editorMusic,
                        testTag = "editor_tool_music",
                        onClick = {
                            if (musicUri == null) showSoundsPicker = true
                            activeTool = if (activeTool == EditorActiveTool.MUSIC) EditorActiveTool.NONE else EditorActiveTool.MUSIC
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = s.editorMusic,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }

                // Bottom Tool Panel inside preview canvas (Filters / Voiceover / Audio Mix)
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    statusBanner?.let { banner ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xCC991B1B),
                            modifier = Modifier.padding(bottom = 8.dp),
                        ) {
                            Text(
                                text = banner,
                                color = Color.White,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = activeTool == EditorActiveTool.FILTERS,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        val filters = remember { EditorFilter.entries }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xCC0D0E14),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("editor_filters_strip"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                filters.forEach { filter ->
                                    val selected = filter == selectedFilter
                                    val label = when (filter) {
                                        EditorFilter.NONE -> s.editorFilterNormal
                                        EditorFilter.VIVID -> s.editorFilterVivid
                                        EditorFilter.WARM -> s.editorFilterWarm
                                        EditorFilter.COOL -> s.editorFilterCool
                                        EditorFilter.BW -> s.editorFilterBw
                                        EditorFilter.CINEMA -> s.editorFilterCinema
                                    }
                                    val chipFilter = remember(filter) {
                                        if (filter == EditorFilter.NONE) null
                                        else ColorFilter.colorMatrix(ComposeColorMatrix(filter.toColorMatrixValues()))
                                    }
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clickable { selectedFilter = filter }
                                            .testTag("editor_filter_${filter.key}"),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(54.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .border(
                                                    width = if (selected) 2.5.dp else 1.dp,
                                                    color = if (selected) NabdCoral else Color.White.copy(alpha = 0.25f),
                                                    shape = RoundedCornerShape(12.dp),
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            when {
                                                isPhoto -> AsyncImage(
                                                    model = mediaUri,
                                                    contentDescription = label,
                                                    contentScale = ContentScale.Crop,
                                                    colorFilter = chipFilter,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                                filterPreviewBmp != null -> Image(
                                                    bitmap = filterPreviewBmp!!.asImageBitmap(),
                                                    contentDescription = label,
                                                    contentScale = ContentScale.Crop,
                                                    colorFilter = chipFilter,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                                else -> Icon(
                                                    imageVector = Icons.Rounded.AutoAwesome,
                                                    contentDescription = label,
                                                    tint = Color.White,
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = label,
                                            color = if (selected) NabdCoral else Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = activeTool == EditorActiveTool.VOICEOVER,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xCC0D0E14),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("editor_voiceover_panel"),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = if (isRecording) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                                            contentDescription = null,
                                            tint = if (isRecording) NabdCoral else Color.White,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        val timeLabel = String.format(Locale.US, "%d:%02d", recordElapsedSec / 60, recordElapsedSec % 60)
                                        Text(
                                            text = when {
                                                isRecording -> s.voiceNoteRecording(timeLabel)
                                                voiceoverUri != null -> s.editorVoiceover
                                                else -> s.editorVoiceoverHeading
                                            },
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (voiceoverUri != null && !isRecording) {
                                            IconButton(
                                                onClick = {
                                                    voiceoverUri = null
                                                    if (musicUri == null) {
                                                        audioMixMode = AudioMixMode.ORIGINAL
                                                        if (originalVolume <= 0.01f) originalVolume = 1f
                                                    }
                                                },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0x33FFFFFF)),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = s.editorRemoveAudio,
                                                    tint = Color.White,
                                                )
                                            }
                                        }
                                        Button(
                                            onClick = {
                                                if (isRecording) {
                                                    stopVoiceoverRecording()
                                                } else {
                                                    val granted = ContextCompat.checkSelfPermission(
                                                        context,
                                                        Manifest.permission.RECORD_AUDIO,
                                                    ) == PackageManager.PERMISSION_GRANTED
                                                    if (granted) startVoiceoverRecording()
                                                    else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                }
                                            },
                                            shape = RoundedCornerShape(999.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = NabdCoral,
                                                contentColor = Color.White,
                                            ),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("editor_voiceover_record_button"),
                                        ) {
                                            Icon(
                                                imageVector = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = if (isRecording) s.editorRecordStop else s.editorRecordStart,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                }

                                if (!isPhoto) {
                                    AudioMixerControls(
                                        hasExtraAudio = activeExtraAudioUri != null,
                                        selectedMode = audioMixMode,
                                        originalVolume = originalVolume,
                                        extraVolume = extraAudioVolume,
                                        onSelectMode = { applyMixMode(it) },
                                        onOriginalVolumeChange = { v ->
                                            originalVolume = v
                                            if (activeExtraAudioUri != null && v > 0.02f && audioMixMode == AudioMixMode.REPLACE) {
                                                audioMixMode = AudioMixMode.MIX
                                            }
                                        },
                                        onExtraVolumeChange = { v ->
                                            extraAudioVolume = v
                                            if (v > 0.02f && audioMixMode == AudioMixMode.ORIGINAL) {
                                                audioMixMode = if (originalVolume <= 0.02f) AudioMixMode.REPLACE else AudioMixMode.MIX
                                            } else if (v <= 0.02f && originalVolume > 0.02f) {
                                                audioMixMode = AudioMixMode.ORIGINAL
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = activeTool == EditorActiveTool.MUSIC && musicUri != null,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xCC0D0E14),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("editor_music_panel"),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = musicTitle.ifBlank { s.attachedMusic },
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(
                                        onClick = { showSoundsPicker = true },
                                        modifier = Modifier.testTag("editor_change_music_button"),
                                    ) {
                                        Text("تغيير", color = Color.White, fontWeight = FontWeight.SemiBold)
                                    }
                                    TextButton(onClick = {
                                        onClearMusic()
                                        if (voiceoverUri == null) {
                                            audioMixMode = AudioMixMode.ORIGINAL
                                            if (originalVolume <= 0.01f) originalVolume = 1f
                                        }
                                    }) {
                                        Text(s.editorRemoveAudio, color = NabdCoral, fontWeight = FontWeight.Bold)
                                    }
                                }
                                if (!isPhoto) {
                                    AudioMixerControls(
                                        hasExtraAudio = activeExtraAudioUri != null,
                                        selectedMode = audioMixMode,
                                        originalVolume = originalVolume,
                                        extraVolume = extraAudioVolume,
                                        onSelectMode = { applyMixMode(it) },
                                        onOriginalVolumeChange = { v ->
                                            originalVolume = v
                                            if (activeExtraAudioUri != null && v > 0.02f && audioMixMode == AudioMixMode.REPLACE) {
                                                audioMixMode = AudioMixMode.MIX
                                            }
                                        },
                                        onExtraVolumeChange = { v ->
                                            extraAudioVolume = v
                                            if (v > 0.02f && audioMixMode == AudioMixMode.ORIGINAL) {
                                                audioMixMode = if (originalVolume <= 0.02f) AudioMixMode.REPLACE else AudioMixMode.MIX
                                            } else if (v <= 0.02f && originalVolume > 0.02f) {
                                                audioMixMode = AudioMixMode.ORIGINAL
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Action Bar matching TikTok/CapCut layout: "قصتك" + coral "التالي"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .clickable { onQuickStory(buildCurrentConfig()) }
                        .testTag("editor_story_button"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(listOf(Color(0xFF22D3EE), NabdCoral)),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("ن", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = s.editorYourStory,
                            color = Color(0xFF111216),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                Button(
                    onClick = { onNext(buildCurrentConfig()) },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NabdCoral,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("editor_next_button"),
                ) {
                    Text(
                        text = s.editorNext,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }

    // Text Overlay Editor Dialog
    if (showTextDialog) {
        var draftText by remember { mutableStateOf(textValue) }
        var draftColor by remember { mutableIntStateOf(textColorInt) }
        var draftY by remember { mutableFloatStateOf(textYFraction) }
        AlertDialog(
            onDismissRequest = { showTextDialog = false },
            containerColor = Color(0xFF181A24),
            title = {
                Text(s.editorText, color = Color.White, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = draftText,
                        onValueChange = { if (it.length <= 80) draftText = it },
                        placeholder = { Text(s.editorAddTextHint, color = Color.White.copy(alpha = 0.55f)) },
                        singleLine = false,
                        maxLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = NabdCoral,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_text_dialog_input"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        TEXT_OVERLAY_SWATCHES.forEach { swatch ->
                            val argb = swatch.toArgb()
                            val selected = argb == draftColor
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) NabdCoral else Color.White.copy(alpha = 0.35f),
                                        shape = CircleShape,
                                    )
                                    .clickable { draftColor = argb },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = if (swatch == Color.White || swatch == Color(0xFFFFD54F)) Color.Black else Color.White,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }

                    Slider(
                        value = draftY,
                        onValueChange = { draftY = it },
                        valueRange = 0.14f..0.78f,
                        colors = SliderDefaults.colors(
                            thumbColor = NabdCoral,
                            activeTrackColor = NabdCoral,
                        ),
                    )
                }
            },
            dismissButton = {
                if (textValue.isNotBlank()) {
                    TextButton(
                        onClick = {
                            textValue = ""
                            showTextDialog = false
                        },
                    ) {
                        Text(s.editorClearText, color = Color(0xFFFCA5A5))
                    }
                } else {
                    TextButton(onClick = { showTextDialog = false }) {
                        Text(s.cancel, color = Color.White.copy(alpha = 0.8f))
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        textValue = draftText.trim()
                        textColorInt = draftColor
                        textYFraction = draftY
                        showTextDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NabdCoral, contentColor = Color.White),
                    modifier = Modifier.testTag("editor_text_dialog_done"),
                ) {
                    Text(s.done)
                }
            },
        )
    }

    if (showSoundsPicker) {
        CloudSoundsPickerSheet(
            sounds = cloudSounds,
            onPickDeviceAudio = onPickMusic,
            onSelectCloudSound = { uri, title, soundId ->
                onSelectCloudSound(uri, title, soundId)
                if (audioMixMode == AudioMixMode.ORIGINAL) {
                    applyMixMode(if (isPhoto || originalVolume <= 0.02f) AudioMixMode.REPLACE else AudioMixMode.MIX)
                }
                activeTool = EditorActiveTool.MUSIC
            },
            onDismiss = { showSoundsPicker = false },
        )
    }
}

@Composable
private fun EditorToolIcon(
    active: Boolean,
    label: String,
    testTag: String,
    onClick: () -> Unit,
    iconContent: @Composable () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(if (active) NabdCoral.copy(alpha = 0.88f) else Color(0x66000000)),
            contentAlignment = Alignment.Center,
        ) {
            iconContent()
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun AudioMixerControls(
    hasExtraAudio: Boolean,
    selectedMode: AudioMixMode,
    originalVolume: Float,
    extraVolume: Float,
    onSelectMode: (AudioMixMode) -> Unit,
    onOriginalVolumeChange: (Float) -> Unit,
    onExtraVolumeChange: (Float) -> Unit,
) {
    val s = LocalNabdStrings.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("editor_audio_mixer"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (hasExtraAudio) {
            AudioMixModeRow(
                selected = selectedMode,
                onSelect = onSelectMode,
            )
        }
        VolumeTrackRow(
            label = s.editorOriginalVolumeLabel,
            volume = originalVolume,
            mutedTag = "editor_original_mute_button",
            sliderTag = "editor_original_volume_slider",
            onVolumeChange = onOriginalVolumeChange,
            onToggleMute = { onOriginalVolumeChange(if (originalVolume <= 0.02f) 1f else 0f) },
        )
        if (hasExtraAudio) {
            VolumeTrackRow(
                label = s.editorAddedVolumeLabel,
                volume = extraVolume,
                mutedTag = "editor_extra_mute_button",
                sliderTag = "editor_extra_volume_slider",
                onVolumeChange = onExtraVolumeChange,
                onToggleMute = { onExtraVolumeChange(if (extraVolume <= 0.02f) 1f else 0f) },
            )
        }
    }
}

@Composable
private fun VolumeTrackRow(
    label: String,
    volume: Float,
    mutedTag: String,
    sliderTag: String,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
) {
    val s = LocalNabdStrings.current
    val isMuted = volume <= 0.02f
    val percent = (volume.coerceIn(0f, 1f) * 100f).toInt()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onToggleMute,
            modifier = Modifier
                .size(48.dp)
                .testTag(mutedTag),
        ) {
            Icon(
                imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = if (isMuted) s.editorUnmuteTrackDesc else s.editorMuteTrackDesc,
                tint = if (isMuted) NabdCoral else Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (isMuted) s.editorOriginalMutedBadge else "$percent%",
                    color = if (isMuted) NabdCoral else Color.White.copy(alpha = 0.78f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Slider(
                value = volume.coerceIn(0f, 1f),
                onValueChange = onVolumeChange,
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = if (isMuted) Color.Gray else NabdCoral,
                    activeTrackColor = if (isMuted) Color.Gray else NabdCoral,
                    inactiveTrackColor = Color.White.copy(alpha = 0.22f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .testTag(sliderTag),
            )
        }
    }
}

@Composable
private fun AudioMixModeRow(
    selected: AudioMixMode,
    onSelect: (AudioMixMode) -> Unit,
) {
    val s = LocalNabdStrings.current
    val options = listOf(
        AudioMixMode.ORIGINAL to s.editorAudioOriginal,
        AudioMixMode.MIX to s.editorAudioMix,
        AudioMixMode.REPLACE to s.editorAudioReplace,
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (mode, label) ->
            val isSelected = selected == mode
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isSelected) NabdCoral else Color(0x33FFFFFF),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clickable { onSelect(mode) }
                    .testTag("editor_mix_mode_${mode.name.lowercase()}"),
            ) {
                Text(
                    text = label,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
        }
    }
}


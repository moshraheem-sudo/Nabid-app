package com.nabd.app.ui

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.nabd.app.data.SourceType
import com.nabd.app.data.StoryItem
import java.io.File

@OptIn(UnstableApi::class)
@Composable
fun StoryViewerDialog(
    stories: List<StoryItem>,
    currentUserId: String,
    authorPhotoFallback: String,
    globalMuted: Boolean,
    onToggleGlobalMute: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onAddStoryClick: () -> Unit,
    onDeleteStory: (StoryItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val s = LocalNabdStrings.current
    val context = LocalContext.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    if (stories.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    var currentIndex by remember(stories.firstOrNull()?.ownerId) { mutableIntStateOf(0) }
    val safeIndex = currentIndex.coerceIn(0, stories.lastIndex)
    val story = stories[safeIndex]
    val isOwner = story.ownerId == currentUserId
    var isPaused by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val progress = remember(story.id) { Animatable(0f) }

    // Advance photo story timer (7s) or video story playback progress
    val videoPlayer = remember(story.id, story.isPhoto) {
        if (!story.isPhoto) {
            story.playbackUri()?.let { uri ->
                ExoPlayer.Builder(context).build().apply {
                    setMediaItem(MediaItem.fromUri(uri))
                    repeatMode = Player.REPEAT_MODE_OFF
                    volume = if (globalMuted) 0f else 1f
                    prepare()
                    playWhenReady = true
                }
            }
        } else null
    }

    val photoAudioPlayer = remember(story.id, story.audioSource) {
        if (story.isPhoto && story.hasMusic) {
            story.audioPlaybackUri()?.let { uri ->
                ExoPlayer.Builder(context).build().apply {
                    setMediaItem(MediaItem.fromUri(uri))
                    repeatMode = Player.REPEAT_MODE_ONE
                    volume = if (globalMuted) 0f else 1f
                    prepare()
                    playWhenReady = true
                }
            }
        } else null
    }

    LaunchedEffect(videoPlayer, globalMuted) {
        videoPlayer?.volume = if (globalMuted) 0f else 1f
    }
    LaunchedEffect(photoAudioPlayer, globalMuted) {
        photoAudioPlayer?.volume = if (globalMuted) 0f else 1f
    }
    LaunchedEffect(videoPlayer, isPaused, showDeleteConfirm) {
        videoPlayer?.playWhenReady = !isPaused && !showDeleteConfirm
    }
    LaunchedEffect(photoAudioPlayer, isPaused, showDeleteConfirm) {
        photoAudioPlayer?.playWhenReady = !isPaused && !showDeleteConfirm
    }

    DisposableEffect(videoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    if (safeIndex < stories.lastIndex) {
                        currentIndex = safeIndex + 1
                    } else {
                        onDismiss()
                    }
                }
            }
        }
        videoPlayer?.addListener(listener)
        onDispose {
            videoPlayer?.removeListener(listener)
            videoPlayer?.release()
        }
    }
    DisposableEffect(photoAudioPlayer) {
        onDispose { photoAudioPlayer?.release() }
    }

    // Drive progress bar smoothly for photo stories
    LaunchedEffect(story.id, isPaused, showDeleteConfirm) {
        if (story.isPhoto && !isPaused && !showDeleteConfirm) {
            val remaining = (1f - progress.value).coerceAtLeast(0.01f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = (remaining * 7000f).toInt().coerceAtLeast(100),
                    easing = LinearEasing,
                ),
            )
            if (safeIndex < stories.lastIndex) {
                currentIndex = safeIndex + 1
            } else {
                onDismiss()
            }
        }
    }

    // Poll video progress
    LaunchedEffect(videoPlayer, story.id, isPaused, showDeleteConfirm) {
        if (videoPlayer != null && !isPaused && !showDeleteConfirm) {
            while (true) {
                val dur = videoPlayer.duration
                if (dur > 0L) {
                    progress.snapTo((videoPlayer.currentPosition.toFloat() / dur.toFloat()).coerceIn(0f, 1f))
                }
                kotlinx.coroutines.delay(60L)
            }
        }
    }

    BackHandler(onBack = onDismiss)

    val inlineBitmap = remember(story.id, story.inlineDataUri) {
        if (story.inlineDataUri.startsWith("data:image/")) {
            runCatching {
                val b64 = story.inlineDataUri.substringAfter("base64,", "")
                if (b64.isBlank()) null else {
                    val bytes = Base64.decode(b64, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                }
            }.getOrNull()
        } else null
    }

    val remainingLabel = remember(story.expiresAtMs, s) {
        val diffMs = (story.expiresAtMs - System.currentTimeMillis()).coerceAtLeast(0L)
        val hours = (diffMs / (60 * 60 * 1000L)).toInt()
        val mins = ((diffMs / (60 * 1000L)) % 60).toInt()
        when {
            hours >= 1 -> s.storyHoursLeft(hours)
            mins >= 1 -> s.storyMinutesLeft(mins)
            else -> s.storyJustNow
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .testTag("story_viewer_dialog"),
        ) {
            // Story media layer
            if (story.isPhoto) {
                val localFile = story.source.takeIf { story.sourceType == SourceType.FILE && it.isNotBlank() }?.let { File(it) }
                when {
                    localFile != null && localFile.isFile -> {
                        AsyncImage(
                            model = localFile,
                            contentDescription = story.caption.ifBlank { story.authorName },
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    story.sourceType == SourceType.REMOTE && story.source.isNotBlank() -> {
                        AsyncImage(
                            model = story.source,
                            contentDescription = story.caption.ifBlank { story.authorName },
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    inlineBitmap != null -> {
                        Image(
                            bitmap = inlineBitmap,
                            contentDescription = story.caption.ifBlank { story.authorName },
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            } else if (videoPlayer != null) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            player = videoPlayer
                        }
                    },
                    update = { view ->
                        if (view.player !== videoPlayer) view.player = videoPlayer
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Tap zones (left/right navigation + hold-to-pause)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(safeIndex, stories.size, isRtl) {
                        detectTapGestures(
                            onPress = {
                                isPaused = true
                                tryAwaitRelease()
                                isPaused = false
                            },
                            onTap = { offset ->
                                val isStartSide = if (isRtl) offset.x > size.width * 0.65f else offset.x < size.width * 0.35f
                                if (isStartSide) {
                                    if (safeIndex > 0) currentIndex = safeIndex - 1
                                } else {
                                    if (safeIndex < stories.lastIndex) {
                                        currentIndex = safeIndex + 1
                                    } else {
                                        onDismiss()
                                    }
                                }
                            },
                        )
                    },
            )

            // Top gradient + segmented progress + header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent),
                        ),
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    stories.forEachIndexed { idx, _ ->
                        val frac = when {
                            idx < safeIndex -> 1f
                            idx == safeIndex -> progress.value
                            else -> 0f
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color.White.copy(alpha = 0.3f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(frac.coerceIn(0f, 1f))
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Color.White),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(24.dp))
                            .clickable {
                                onDismiss()
                                onOpenProfile(story.ownerId)
                            }
                            .padding(end = 8.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NabdAvatar(
                            displayName = story.authorName,
                            photoUrl = story.authorPhotoUrl.ifBlank { authorPhotoFallback },
                            size = 38.dp,
                            hasStoryRing = true,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = story.authorName,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = remainingLabel,
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 11.sp,
                                maxLines = 1,
                            )
                        }
                    }

                    IconButton(
                        onClick = onToggleGlobalMute,
                        modifier = Modifier.testTag("story_mute_button"),
                    ) {
                        Icon(
                            imageVector = if (globalMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = if (globalMuted) s.globalMuteOnLabel else s.globalMuteOffLabel,
                            tint = Color.White,
                        )
                    }

                    if (isOwner) {
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.testTag("story_delete_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = s.storyDeleteDesc,
                                tint = Color.White,
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("story_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = s.close,
                            tint = Color.White,
                        )
                    }
                }
            }

            // Bottom gradient + caption / audio badge / quick add story button
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
                        ),
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (story.hasMusic || story.audioTitle.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.White.copy(alpha = 0.16f))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = NabdCoral,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = story.audioTitle.ifBlank { s.storyAudioBadge },
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (story.caption.isNotBlank()) {
                    Text(
                        text = story.caption,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (isOwner) {
                    Surface(
                        onClick = {
                            onDismiss()
                            onAddStoryClick()
                        },
                        shape = RoundedCornerShape(24.dp),
                        color = NabdCoral,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("story_add_more_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                            Text(s.storyAddAction, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = NabdSurface,
            title = { Text(s.storyDeleteConfirmTitle, color = NabdText, fontWeight = FontWeight.Bold) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteStory(story)
                        if (stories.size <= 1) {
                            onDismiss()
                        } else if (safeIndex >= stories.lastIndex) {
                            currentIndex = (safeIndex - 1).coerceAtLeast(0)
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = NabdCoral),
                ) {
                    Text(s.delete, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(s.cancel, color = NabdMuted)
                }
            },
        )
    }
}

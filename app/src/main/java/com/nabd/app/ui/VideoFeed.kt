package com.nabd.app.ui

import android.graphics.Color as AndroidColor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.nabd.app.R
import com.nabd.app.data.AuthorProfile
import com.nabd.app.data.DownloadState
import com.nabd.app.data.NabdRepository
import com.nabd.app.data.NabdVideoCache
import com.nabd.app.data.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val softShadow = Shadow(
    color = Color.Black.copy(alpha = 0.65f),
    offset = Offset(0f, 1.5f),
    blurRadius = 8f,
)

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun VideoFeedScreen(
    items: List<VideoItem>,
    pagerState: PagerState,
    likedIds: Set<String>,
    savedIds: Set<String>,
    repostIds: Set<String>,
    downloads: Map<String, DownloadState>,
    autoScrollEnabled: Boolean,
    globalMuted: Boolean = false,
    onToggleGlobalMute: () -> Unit = {},
    playbackSpeed: Float = 1f,
    onPlaybackSpeedChange: (Float) -> Unit = {},
    likeCountFor: (VideoItem) -> Int,
    commentCountFor: (VideoItem) -> Int,
    profileFor: (VideoItem) -> AuthorProfile,
    activeStoryAuthorIds: Set<String> = emptySet(),
    onAuthorStoryClick: (VideoItem) -> Unit = {},
    onAddStoryClick: () -> Unit = {},
    canManageVideo: (VideoItem) -> Boolean = { false },
    showAddButton: Boolean = true,
    isRefreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    seriesCountFor: (VideoItem) -> Int = { it.totalParts },
    onSeriesNextClick: ((VideoItem) -> Unit)? = null,
    onSeriesPlayAllClick: ((VideoItem) -> Unit)? = null,
    onAppendPartClick: ((VideoItem) -> Unit)? = null,
    onAddClick: () -> Unit = {},
    onLikeClick: (VideoItem) -> Unit,
    onSaveClick: (VideoItem) -> Unit,
    onRepostClick: (VideoItem) -> Unit,
    onShareClick: (VideoItem) -> Unit = {},
    onSaveSoundClick: (VideoItem) -> Unit = {},
    onDownloadClick: (VideoItem) -> Unit,
    onToggleAutoScroll: () -> Unit = {},
    onEditVideoClick: (VideoItem) -> Unit = {},
    onDeleteVideoClick: (VideoItem) -> Unit = {},
    onReportVideoClick: (VideoItem) -> Unit = {},
    onBlockAuthorClick: (VideoItem) -> Unit = {},
    onAuthorClick: (VideoItem) -> Unit,
    followingIds: Set<String> = emptySet(),
    currentUserId: String? = null,
    onFollowClick: ((VideoItem) -> Unit)? = null,
    onHashtagClick: (String) -> Unit = {},
    onMentionClick: (String) -> Unit = {},
    onCommentClick: (VideoItem) -> Unit,
    header: (@Composable () -> Unit)? = null,
    emptyContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val s = LocalNabdStrings.current
    val scope = rememberCoroutineScope()

    var localSpeed by remember { mutableStateOf(playbackSpeed) }
    LaunchedEffect(playbackSpeed) { localSpeed = playbackSpeed }

    val player = remember {
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(1_000, 15_000, 120, 350)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        val builder = ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
        runCatching {
            DefaultMediaSourceFactory(NabdVideoCache.dataSourceFactory(context))
        }.onSuccess { builder.setMediaSourceFactory(it) }
        builder.build().apply {
            repeatMode = if (autoScrollEnabled) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE
            volume = if (globalMuted) 0f else 1f
            setPlaybackSpeed(localSpeed)
        }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }

    LaunchedEffect(autoScrollEnabled) {
        player.repeatMode = if (autoScrollEnabled) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE
    }

    LaunchedEffect(player, globalMuted) {
        player.volume = if (globalMuted) 0f else 1f
    }

    LaunchedEffect(player, localSpeed) {
        player.setPlaybackSpeed(localSpeed.coerceIn(0.5f, 3f))
    }

    var playbackState by remember { mutableStateOf(Player.STATE_IDLE) }
    var playerFailed by remember { mutableStateOf(false) }
    var firstFrameRendered by remember { mutableStateOf(false) }
    var pausedItemId by remember { mutableStateOf<String?>(null) }
    var cleanMode by remember { mutableStateOf(false) }
    var showScreenOptions by remember { mutableStateOf(false) }
    var fitVideoInside by remember { mutableStateOf(false) }
    var showEndWatermark by remember { mutableStateOf(false) }

    val latestAutoScroll = rememberUpdatedState(autoScrollEnabled)
    val latestItemsSize = rememberUpdatedState(items.size)

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                playbackState = state
                if (state == Player.STATE_ENDED && latestAutoScroll.value && latestItemsSize.value > 1) {
                    val next = (pagerState.currentPage + 1) % latestItemsSize.value
                    scope.launch { pagerState.animateScrollToPage(next) }
                }
            }

            override fun onRenderedFirstFrame() {
                firstFrameRendered = true
            }

            override fun onPlayerError(error: PlaybackException) {
                playerFailed = true
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    LaunchedEffect(items.size) {
        if (items.isNotEmpty() && pagerState.currentPage > items.lastIndex) {
            pagerState.scrollToPage(items.lastIndex)
        }
    }

    // Recover automatically if a fling or programmatic transition ever pauses off-page
    LaunchedEffect(pagerState, items.size) {
        snapshotFlow { pagerState.isScrollInProgress }
            .collect { scrolling ->
                if (!scrolling && items.isNotEmpty()) {
                    val target = pagerState.currentPage.coerceIn(0, items.lastIndex)
                    if (abs(pagerState.currentPageOffsetFraction) > 0.01f) {
                        pagerState.animateScrollToPage(target)
                    }
                }
            }
    }

    val safePage = if (items.isEmpty()) 0 else pagerState.currentPage.coerceIn(0, items.lastIndex)
    val activeItem = items.getOrNull(safePage)

    LaunchedEffect(activeItem?.id, activeItem?.audioSource) {
        pausedItemId = null
        playerFailed = false
        firstFrameRendered = false
        if (activeItem == null) {
            player.stop()
            player.clearMediaItems()
            playbackState = Player.STATE_IDLE
        } else if (activeItem.isPhoto) {
            val audioMedia = activeItem.toAudioMediaItem()
            if (audioMedia != null) {
                playbackState = Player.STATE_BUFFERING
                player.setMediaItem(audioMedia)
                player.setPlaybackSpeed(1f)
                player.prepare()
                player.playWhenReady = true
            } else {
                player.stop()
                player.clearMediaItems()
                playbackState = Player.STATE_READY
            }
        } else {
            playbackState = Player.STATE_BUFFERING
            player.setMediaItem(activeItem.toMediaItem())
            player.setPlaybackSpeed(localSpeed.coerceIn(0.5f, 3f))
            player.prepare()
            player.playWhenReady = true
        }
        showEndWatermark = false
    }

    // Brief full-frame Nabd outro watermark during the last ~1.2s of video playback
    LaunchedEffect(activeItem?.id, playbackState, pausedItemId) {
        val cur = activeItem
        if (cur == null || cur.isPhoto || pausedItemId == cur.id) {
            showEndWatermark = false
            return@LaunchedEffect
        }
        while (true) {
            val dur = player.duration
            val pos = player.currentPosition
            showEndWatermark = playbackState == Player.STATE_ENDED ||
                (dur >= 4_000L && pos >= (dur - 1_200L).coerceAtLeast(0L))
            delay(200L)
        }
    }

    // Background prefetch next videos & thumbnails for faster swiping
    LaunchedEffect(safePage, items) {
        if (items.size <= 1) return@LaunchedEffect
        val upcoming = listOfNotNull(
            items.getOrNull(safePage + 1),
            items.getOrNull(safePage + 2),
        )
        withContext(Dispatchers.IO) {
            upcoming.forEach { nextItem ->
                if (!nextItem.isPhoto) {
                    VideoThumbs.load(context, nextItem)
                    NabdVideoCache.prefetchVideo(context, nextItem)
                }
            }
        }
    }

    // Auto-scroll timer for silent photo posts when autoScrollEnabled is ON
    LaunchedEffect(activeItem?.id, autoScrollEnabled, pausedItemId, items.size) {
        if (activeItem != null && activeItem.isPhoto && !activeItem.hasMusic &&
            autoScrollEnabled && pausedItemId != activeItem.id && items.size > 1
        ) {
            delay(8_000L)
            val next = (pagerState.currentPage + 1) % items.size
            pagerState.animateScrollToPage(next)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val pausedState = rememberUpdatedState(pausedItemId)
    val activeItemState = rememberUpdatedState(activeItem)
    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> player.pause()
                Lifecycle.Event.ON_START -> {
                    val cur = activeItemState.value
                    if (pausedState.value == null && cur != null && (!cur.isPhoto || cur.hasMusic)) {
                        player.play()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun handleTap() {
        if (cleanMode) {
            cleanMode = false
            return
        }
        val cur = activeItem ?: return
        if (playerFailed && !cur.isPhoto) return
        val shouldPause = pausedItemId != cur.id
        pausedItemId = if (shouldPause) cur.id else null
        if (!cur.isPhoto || cur.hasMusic) {
            if (shouldPause) player.pause() else player.play()
        }
    }

    val retryPlayback: () -> Unit = {
        playerFailed = false
        pausedItemId = null
        playbackState = Player.STATE_BUFFERING
        player.prepare()
        player.play()
    }

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        val emptyView: @Composable () -> Unit = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .let { if (onRefresh != null) it.verticalScroll(rememberScrollState()) else it }
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(top = 72.dp, bottom = 24.dp, start = 24.dp, end = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                emptyContent?.invoke()
            }
        }
        val pullRefreshState = rememberPullToRefreshState()
        if (items.isEmpty()) {
            if (onRefresh != null) {
                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = onRefresh,
                    state = pullRefreshState,
                    indicator = {
                        AnimatedVisibility(
                            visible = isRefreshing || pullRefreshState.distanceFraction > 0.12f,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .statusBarsPadding()
                                .padding(top = 68.dp),
                        ) {
                            PullToRefreshDefaults.Indicator(
                                state = pullRefreshState,
                                isRefreshing = isRefreshing,
                                containerColor = NabdSurfaceHigh,
                                color = NabdCoral,
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    emptyView()
                }
            } else {
                emptyView()
            }
        } else {
            // Stable nested scroll blocker prevents PullToRefreshBox from interfering on pages > 0
            // WITHOUT tearing down VerticalPager mid-swipe!
            val blockRefreshOnInnerPages = remember(pagerState) {
                object : NestedScrollConnection {
                    override fun onPostScroll(
                        consumed: Offset,
                        available: Offset,
                        source: NestedScrollSource,
                    ): Offset = if (pagerState.currentPage > 0 && available.y > 0f) {
                        Offset(0f, available.y)
                    } else {
                        Offset.Zero
                    }

                    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
                        if (pagerState.currentPage > 0 && available.y > 0f) {
                            Velocity(0f, available.y)
                        } else {
                            Velocity.Zero
                        }
                }
            }
            val pagerContent: @Composable () -> Unit = {
                VerticalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxSize()
                        .let { if (onRefresh != null) it.nestedScroll(blockRefreshOnInnerPages) else it },
                    beyondViewportPageCount = 2,
                    flingBehavior = PagerDefaults.flingBehavior(
                        state = pagerState,
                        snapPositionalThreshold = 0.14f,
                        snapAnimationSpec = spring(stiffness = Spring.StiffnessMedium),
                    ),
                    key = { index -> items[index].id },
                ) { page ->
                    val item = items[page]
                    val isActive = page == safePage
                    val showPaused = isActive && pausedItemId == item.id && !cleanMode
                    val showBuffering = isActive && !item.isPhoto && !playerFailed && !showPaused &&
                        (playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_IDLE)
                    MediaPage(
                        item = item,
                        isActive = isActive,
                        firstFrameRendered = isActive && firstFrameRendered,
                        player = player,
                        fitInside = fitVideoInside,
                        showEndWatermark = isActive && showEndWatermark && !item.isPhoto,
                        showPausedOverlay = showPaused,
                        showBuffering = showBuffering,
                        hasError = isActive && !item.isPhoto && playerFailed,
                        onTap = { if (isActive) handleTap() },
                        onLongPress = { if (isActive) showScreenOptions = true },
                        onRetry = retryPlayback,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            if (onRefresh != null) {
                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = onRefresh,
                    state = pullRefreshState,
                    indicator = {
                        AnimatedVisibility(
                            visible = isRefreshing || pullRefreshState.distanceFraction > 0.12f,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .statusBarsPadding()
                                .padding(top = 68.dp),
                        ) {
                            PullToRefreshDefaults.Indicator(
                                state = pullRefreshState,
                                isRefreshing = isRefreshing,
                                containerColor = NabdSurfaceHigh,
                                color = NabdCoral,
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    pagerContent()
                }
            } else {
                pagerContent()
            }
        }

        // Subtle gradients hidden in clean mode
        AnimatedVisibility(
            visible = !cleanMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.62f), Color.Transparent))),
            )
        }
        AnimatedVisibility(
            visible = !cleanMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)))),
            )
        }

        if (header != null) {
            AnimatedVisibility(
                visible = !cleanMode,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                header()
            }
        }

        // Subtle floating restore pill when clean mode is active
        AnimatedVisibility(
            visible = cleanMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(start = 16.dp, bottom = 20.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(20.dp))
                    .clickable { cleanMode = false }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("exit_clean_mode_button"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.FullscreenExit, contentDescription = s.restoreControls, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text(s.restoreControls, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        if (activeItem != null) {
            AnimatedVisibility(
                visible = !cleanMode,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 10.dp, bottom = 18.dp),
            ) {
                ActionRail(
                    showAdd = showAddButton,
                    globalMuted = globalMuted,
                    liked = activeItem.id in likedIds,
                    saved = activeItem.id in savedIds,
                    likeCount = likeCountFor(activeItem),
                    commentCount = commentCountFor(activeItem),
                    download = downloads[activeItem.id] ?: DownloadState.Idle,
                    onAdd = onAddClick,
                    onToggleMute = onToggleGlobalMute,
                    onLike = { onLikeClick(activeItem) },
                    onSave = { onSaveClick(activeItem) },
                    onShare = { onShareClick(activeItem) },
                    onComment = { onCommentClick(activeItem) },
                    onDownload = { onDownloadClick(activeItem) },
                )
            }

            AnimatedVisibility(
                visible = !cleanMode,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 84.dp, bottom = 18.dp),
            ) {
                CaptionBlock(
                    item = activeItem,
                    profile = profileFor(activeItem),
                    hasActiveStory = activeItem.authorId in activeStoryAuthorIds,
                    isCurrentUser = currentUserId != null && activeItem.authorId == currentUserId,
                    seriesPartCount = seriesCountFor(activeItem),
                    showFollowButton = onFollowClick != null &&
                        activeItem.authorId.isNotBlank() &&
                        activeItem.authorId != currentUserId &&
                        activeItem.authorId !in followingIds,
                    onFollowClick = onFollowClick?.let { cb -> { cb(activeItem) } },
                    onAuthorClick = { onAuthorClick(activeItem) },
                    onAvatarClick = {
                        when {
                            activeItem.authorId in activeStoryAuthorIds -> onAuthorStoryClick(activeItem)
                            currentUserId != null && activeItem.authorId == currentUserId -> onAddStoryClick()
                            else -> onAuthorClick(activeItem)
                        }
                    },
                    onHashtagClick = onHashtagClick,
                    onMentionClick = onMentionClick,
                    onSeriesNextClick = {
                        if (onSeriesNextClick != null) {
                            if (items.size > 1 && pagerState.settledPage < items.lastIndex &&
                                items[pagerState.settledPage + 1].seriesId == activeItem.seriesId &&
                                activeItem.seriesId.isNotBlank()
                            ) {
                                scope.launch { pagerState.animateScrollToPage(pagerState.settledPage + 1) }
                            } else {
                                onSeriesNextClick(activeItem)
                            }
                        }
                    },
                    onSeriesPlayAllClick = onSeriesPlayAllClick?.let { cb -> { cb(activeItem) } },
                    isMusicPlaying = activeItem.isPhoto && activeItem.hasMusic && pausedItemId != activeItem.id && !globalMuted,
                )
            }
        }
    }

    if (showScreenOptions && activeItem != null) {
        ScreenOptionsSheet(
            item = activeItem,
            cleanMode = cleanMode,
            fitInside = fitVideoInside,
            autoScrollEnabled = autoScrollEnabled,
            globalMuted = globalMuted,
            reposted = activeItem.id in repostIds,
            playbackSpeed = localSpeed,
            isOwner = canManageVideo(activeItem),
            onDismiss = { showScreenOptions = false },
            onToggleCleanMode = {
                cleanMode = !cleanMode
                showScreenOptions = false
            },
            onToggleFitInside = {
                fitVideoInside = !fitVideoInside
                showScreenOptions = false
            },
            onToggleAutoScroll = {
                onToggleAutoScroll()
            },
            onToggleGlobalMute = {
                onToggleGlobalMute()
            },
            onSelectSpeed = { speed ->
                localSpeed = speed
                onPlaybackSpeedChange(speed)
                player.setPlaybackSpeed(speed.coerceIn(0.5f, 3f))
            },
            onRepost = {
                showScreenOptions = false
                onRepostClick(activeItem)
            },
            onSaveSound = if (!activeItem.isPhoto || activeItem.hasMusic) {
                {
                    showScreenOptions = false
                    onSaveSoundClick(activeItem)
                }
            } else null,
            onDownload = {
                showScreenOptions = false
                onDownloadClick(activeItem)
            },
            onAppendPart = if (onAppendPartClick != null && !activeItem.isPhoto) {
                {
                    showScreenOptions = false
                    onAppendPartClick(activeItem)
                }
            } else null,
            onEdit = {
                showScreenOptions = false
                onEditVideoClick(activeItem)
            },
            onDelete = {
                showScreenOptions = false
                onDeleteVideoClick(activeItem)
            },
            onReport = {
                showScreenOptions = false
                onReportVideoClick(activeItem)
            },
            onBlock = {
                showScreenOptions = false
                onBlockAuthorClick(activeItem)
            },
        )
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaPage(
    item: VideoItem,
    isActive: Boolean,
    firstFrameRendered: Boolean,
    player: ExoPlayer,
    fitInside: Boolean = false,
    showEndWatermark: Boolean = false,
    showPausedOverlay: Boolean,
    showBuffering: Boolean,
    hasError: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.background(Color.Black)) {
        if (item.isPhoto) {
            val model = remember(item.sourceType, item.source) {
                if (item.sourceType == com.nabd.app.data.SourceType.FILE) File(item.source) else item.source
            }
            AsyncImage(
                model = model,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().alpha(0.32f),
            )
            AsyncImage(
                model = model,
                contentDescription = item.title,
                contentScale = if (fitInside) ContentScale.Fit else ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            if (!isActive || !firstFrameRendered) {
                VideoThumbnail(item = item, modifier = Modifier.fillMaxSize())
            }
            if (isActive) {
                val targetResize = if (fitInside) {
                    AspectRatioFrameLayout.RESIZE_MODE_FIT
                } else {
                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                }
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            resizeMode = targetResize
                            setShutterBackgroundColor(AndroidColor.TRANSPARENT)
                            setPlayer(player)
                        }
                    },
                    update = { view ->
                        if (view.player !== player) view.player = player
                        if (view.resizeMode != targetResize) view.resizeMode = targetResize
                    },
                    onRelease = { view -> view.player = null },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Full-frame Nabd watermark outro card at the end of a video
        AnimatedVisibility(
            visible = showEndWatermark,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0xD90A0A10),
                                Color(0xE6140E1A),
                                Color(0xD90A0A10),
                            ),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(
                        painter = painterResource(id = R.drawable.nabd_audio_logo),
                        contentDescription = LocalNabdStrings.current.appName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(92.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .border(2.dp, NabdCoral.copy(alpha = 0.7f), RoundedCornerShape(24.dp)),
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = LocalNabdStrings.current.appName,
                            color = Color.White,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(NabdCoral),
                        )
                    }
                    if (item.authorUsername.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = lri("@${item.authorUsername}"),
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        // Single tap play/pause (or exit clean mode); Long press opens screen options sheet
        Box(
            modifier = Modifier
                .fillMaxSize()
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = if (showPausedOverlay) "تشغيل" else "إيقاف مؤقت",
                    onLongClickLabel = "خيارات الشاشة",
                    onClick = onTap,
                    onLongClick = onLongPress,
                ),
        )

        if (showBuffering) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center).size(38.dp),
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.2f),
                strokeWidth = 2.5.dp,
            )
        }

        AnimatedVisibility(
            visible = showPausedOverlay,
            enter = fadeIn() + scaleIn(initialScale = 0.8f),
            exit = fadeOut() + scaleOut(targetScale = 0.85f),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Box(
                modifier = Modifier
                    .size(78.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = NabdIcons.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(46.dp).offset(x = 2.dp),
                )
            }
        }

        if (hasError) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 40.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.Black.copy(alpha = 0.8f))
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(NabdIcons.ErrorOutline, contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
                Spacer(Modifier.height(10.dp))
                Text(LocalNabdStrings.current.videoPlayError, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = onRetry, colors = ButtonDefaults.textButtonColors(contentColor = NabdCoral)) {
                    Text(LocalNabdStrings.current.retry, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScreenOptionsSheet(
    item: VideoItem,
    cleanMode: Boolean,
    fitInside: Boolean = false,
    autoScrollEnabled: Boolean,
    globalMuted: Boolean = false,
    reposted: Boolean = false,
    playbackSpeed: Float,
    isOwner: Boolean,
    onDismiss: () -> Unit,
    onToggleCleanMode: () -> Unit,
    onToggleFitInside: () -> Unit = {},
    onToggleAutoScroll: () -> Unit,
    onToggleGlobalMute: () -> Unit = {},
    onSelectSpeed: (Float) -> Unit,
    onRepost: () -> Unit = {},
    onSaveSound: (() -> Unit)? = null,
    onDownload: () -> Unit,
    onAppendPart: (() -> Unit)? = null,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onReport: () -> Unit,
    onBlock: () -> Unit,
) {
    val s = LocalNabdStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NabdSurface,
        contentColor = NabdText,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Text(
                text = s.viewOptions,
                color = NabdText,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
            )
            SheetOptionRow(
                icon = if (cleanMode) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                title = if (cleanMode) s.cleanModeShow else s.cleanModeHide,
                onClick = onToggleCleanMode,
                tag = "option_clean_mode",
            )
            SheetOptionRow(
                icon = Icons.Rounded.AspectRatio,
                title = if (fitInside) "ملء الشاشة" else "احتواء كامل",
                onClick = onToggleFitInside,
                tag = "option_fit_mode",
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(NabdSurfaceHigh)
                    .clickable(onClick = onToggleGlobalMute)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("option_global_mute"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (globalMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = null,
                    tint = if (globalMuted) NabdCoral else NabdText,
                    modifier = Modifier.size(21.dp),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = s.globalMuteOptionTitle,
                    color = NabdText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = globalMuted,
                    onCheckedChange = { onToggleGlobalMute() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = NabdCoral,
                    ),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(NabdSurfaceHigh)
                    .clickable(onClick = onToggleAutoScroll)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("option_auto_scroll"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.AutoMode, contentDescription = null, tint = NabdCoral, modifier = Modifier.size(21.dp))
                Spacer(Modifier.width(12.dp))
                Text(
                    text = s.autoScrollTitle,
                    color = NabdText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = autoScrollEnabled,
                    onCheckedChange = { onToggleAutoScroll() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = NabdCoral,
                    ),
                )
            }
            if (!item.isPhoto) {
                VideoSpeedOptionCard(
                    playbackSpeed = playbackSpeed,
                    onSelectSpeed = onSelectSpeed,
                )
            }
            SheetOptionRow(
                icon = NabdIcons.Repost,
                title = if (reposted) s.undoRepost else s.repost,
                tint = if (reposted) NabdSuccess else NabdText,
                onClick = onRepost,
                tag = "option_repost_post",
            )
            if (onSaveSound != null) {
                SheetOptionRow(
                    icon = Icons.Rounded.MusicNote,
                    title = "حفظ الصوت",
                    tint = NabdCoral,
                    onClick = onSaveSound,
                    tag = "option_save_sound",
                )
            }
            SheetOptionRow(
                icon = Icons.Rounded.Download,
                title = if (item.isPhoto) s.savePhotoGallery else s.saveVideoGallery,
                onClick = onDownload,
                tag = "option_download",
            )
            if (isOwner) {
                if (onAppendPart != null) {
                    SheetOptionRow(
                        icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        title = s.seriesAddPartTitle,
                        tint = NabdCoral,
                        onClick = onAppendPart,
                        tag = "option_append_part",
                    )
                }
                SheetOptionRow(
                    icon = Icons.Rounded.Edit,
                    title = s.editPostTitle,
                    onClick = onEdit,
                    tag = "option_edit_post",
                )
                SheetOptionRow(
                    icon = Icons.Rounded.DeleteOutline,
                    title = s.deletePostTitle,
                    tint = NabdCoral,
                    onClick = onDelete,
                    tag = "option_delete_post",
                )
            } else if (item.authorId.isNotBlank() && item.authorId != com.nabd.app.data.NabdRepository.OFFICIAL_ID) {
                SheetOptionRow(
                    icon = Icons.Rounded.Flag,
                    title = s.reportPostTitle,
                    tint = NabdCoral,
                    onClick = onReport,
                    tag = "option_report_post",
                )
                SheetOptionRow(
                    icon = Icons.Rounded.Block,
                    title = s.blockUserTitle(item.authorUsername),
                    tint = NabdCoral,
                    onClick = onBlock,
                    tag = "option_block_author",
                )
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun SheetOptionRow(
    icon: ImageVector,
    title: String,
    tint: Color = NabdText,
    tag: String = "",
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(NabdSurfaceHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp)
            .let { if (tag.isNotBlank()) it.testTag(tag) else it },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            color = tint,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

private val VIDEO_SPEED_OPTIONS = listOf(0.5f, 1f, 1.25f, 1.5f, 2f)

@Composable
private fun VideoSpeedOptionCard(
    playbackSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
) {
    val s = LocalNabdStrings.current
    val formatSpeed: (Float) -> String = { speed ->
        if (speed % 1f == 0f) "${speed.toInt()}x"
        else "${speed.toString().trimEnd('0').trimEnd('.')}x"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(NabdSurfaceHigh)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("option_video_speed"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Speed,
                contentDescription = null,
                tint = NabdCoral,
                modifier = Modifier.size(21.dp),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = s.videoSpeedTitle,
                color = NabdText,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(NabdCoral.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = lri(formatSpeed(playbackSpeed)),
                    color = NabdCoral,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            VIDEO_SPEED_OPTIONS.forEach { speed ->
                val selected = abs(playbackSpeed - speed) < 0.01f
                val label = formatSpeed(speed)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) NabdCoral else NabdSurface)
                        .border(
                            width = 1.dp,
                            color = if (selected) NabdCoral else NabdOutline,
                            shape = RoundedCornerShape(12.dp),
                        )
                        .clickable { onSelectSpeed(speed) }
                        .testTag("speed_chip_$label"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = lri(label),
                        color = if (selected) Color.White else NabdText,
                        fontSize = 12.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * Clean, distraction-free TopBar: Brand on one side, Search / Chats / Profile on the other.
 * Saved videos live inside ProfileScreen and the '+' button lives above Like in ActionRail.
 */
@Composable
internal fun TopBar(
    unreadChatsCount: Int,
    unreadNotificationsCount: Int = 0,
    onBrandClick: (() -> Unit)? = null,
    onSearchClick: () -> Unit,
    onChatsClick: () -> Unit,
    onNotificationsClick: () -> Unit = {},
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = LocalNabdStrings.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(14.dp))
                .then(
                    if (onBrandClick != null) {
                        Modifier.clickable(
                            onClickLabel = s.brandRefreshDesc,
                            onClick = onBrandClick,
                        )
                    } else Modifier,
                )
                .padding(horizontal = 4.dp, vertical = 4.dp)
                .testTag("top_brand_refresh_button"),
        ) {
            Image(
                painter = painterResource(id = R.drawable.nabd_audio_logo),
                contentDescription = s.brandRefreshDesc,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp)),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = s.appName,
                color = Color.White,
                fontSize = 21.sp,
                fontWeight = FontWeight.ExtraBold,
                style = TextStyle(shadow = softShadow),
            )
            Spacer(Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(NabdCoral),
            )
        }
        Spacer(Modifier.weight(1f))
        TopActionButton(
            icon = Icons.Rounded.Search,
            contentDescription = s.searchAccountsDesc,
            onClick = onSearchClick,
            tag = "top_search_button",
        )
        Spacer(Modifier.width(2.dp))
        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            TopActionButton(
                icon = Icons.Rounded.ChatBubbleOutline,
                contentDescription = s.privateMessagesDesc,
                onClick = onChatsClick,
                tag = "top_chats_button",
            )
            if (unreadChatsCount > 0) {
                TopBarCountBadge(
                    count = unreadChatsCount,
                    tag = "top_chats_badge",
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-1).dp, y = 2.dp),
                )
            }
        }
        Spacer(Modifier.width(2.dp))
        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            TopActionButton(
                icon = Icons.Rounded.Notifications,
                contentDescription = s.notificationsDesc,
                onClick = onNotificationsClick,
                tag = "top_notifications_button",
            )
            if (unreadNotificationsCount > 0) {
                TopBarCountBadge(
                    count = unreadNotificationsCount,
                    tag = "top_notifications_badge",
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-1).dp, y = 2.dp),
                )
            }
        }
        Spacer(Modifier.width(2.dp))
        TopActionButton(
            icon = Icons.Rounded.Person,
            contentDescription = s.myAccountDesc,
            onClick = onProfileClick,
            tag = "top_profile_button",
        )
    }
}

@Composable
private fun TopBarCountBadge(
    count: Int,
    tag: String,
    modifier: Modifier = Modifier,
) {
    val label = if (count > 99) "99+" else lri(count.toString())
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 21.dp, minHeight = 21.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(NabdAlertRed)
            .border(1.5.dp, Color.Black.copy(alpha = 0.85f), RoundedCornerShape(999.dp))
            .padding(horizontal = 5.dp, vertical = 1.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 10.5.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            softWrap = false,
            style = TextStyle(
                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
            ),
        )
    }
}

@Composable
private fun TopActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tag: String,
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(42.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.34f))
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(21.dp),
        )
    }
}

@Composable
private fun CaptionBlock(
    item: VideoItem,
    profile: AuthorProfile,
    hasActiveStory: Boolean = false,
    isCurrentUser: Boolean = false,
    seriesPartCount: Int,
    showFollowButton: Boolean,
    onFollowClick: (() -> Unit)?,
    onAuthorClick: () -> Unit,
    onAvatarClick: () -> Unit = onAuthorClick,
    onHashtagClick: (String) -> Unit,
    onMentionClick: (String) -> Unit,
    onSeriesNextClick: (() -> Unit)?,
    onSeriesPlayAllClick: (() -> Unit)?,
    isMusicPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = item.title,
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 24.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(shadow = softShadow),
        )

        if (item.description.isNotBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = item.description,
                color = Color.White.copy(alpha = 0.86f),
                fontSize = 13.sp,
                lineHeight = 18.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(shadow = softShadow),
            )
        }

        if (item.hashtags.isNotEmpty() || item.mentions.isNotEmpty()) {
            Spacer(Modifier.height(5.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item.mentions.forEach { handle ->
                    Text(
                        text = "@$handle",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.42f))
                            .clickable { onMentionClick(handle) }
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                }
                item.hashtags.forEach { tag ->
                    Text(
                        text = "#$tag",
                        color = NabdCoral,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.42f))
                            .clickable { onHashtagClick(tag) }
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                }
            }
        }

        val s = LocalNabdStrings.current
        val isOfficialAuthor = profile.isOfficial || profile.id == NabdRepository.OFFICIAL_ID
        if (!isOfficialAuthor) {
            // Clean author line with direct profile tap + Follow pill (hides once followed; unfollow from Profile)
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Tapping inside the avatar opens the active Story (or adds one for own identity)
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable(
                                onClickLabel = if (hasActiveStory) s.storyViewDesc else if (isCurrentUser) s.storyAddAction else s.openAuthorProfile,
                                onClick = onAvatarClick,
                            )
                            .padding(2.dp)
                            .testTag("caption_avatar_story_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        NabdAvatar(
                            displayName = profile.displayName,
                            photoUrl = profile.photoUrl,
                            size = if (hasActiveStory) 40.dp else 36.dp,
                            fontSize = 13.sp,
                            hasStoryRing = hasActiveStory,
                            isOfficial = false,
                        )
                        if (isCurrentUser && !hasActiveStory) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(NabdCoral)
                                    .border(1.5.dp, Color.Black, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = s.storyAddAction,
                                    tint = Color.White,
                                    modifier = Modifier.size(11.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    // Tapping the name or @username opens the creator's profile directly
                    Column(
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClickLabel = s.openAuthorProfile, onClick = onAuthorClick)
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                            .testTag("caption_author_button"),
                    ) {
                        Text(
                            text = lri("@${profile.username}"),
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            style = TextStyle(shadow = softShadow),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (profile.displayName.isNotBlank()) {
                            Text(
                                text = profile.displayName,
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                style = TextStyle(shadow = softShadow),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (showFollowButton && onFollowClick != null) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(14.dp))
                            .background(NabdCoral)
                            .clickable(onClickLabel = s.followAction, onClick = onFollowClick)
                            .padding(horizontal = 11.dp, vertical = 5.dp)
                            .testTag("caption_follow_button_${profile.id}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = s.followAction,
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        if (item.isPhoto && item.hasMusic) {
            Spacer(Modifier.height(6.dp))
            MusicDiscChip(title = item.audioTitle.ifBlank { s.attachedMusic }, playing = isMusicPlaying)
        }

        val totalParts = maxOf(item.totalParts, seriesPartCount)
        if (totalParts > 1 && (onSeriesPlayAllClick != null || onSeriesNextClick != null)) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onSeriesNextClick != null && item.partIndex < totalParts) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(NabdCoral)
                            .clickable(onClick = onSeriesNextClick)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("series_next_pill"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(s.seriesNext, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(3.dp))
                        Icon(Icons.Rounded.SkipNext, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
                if (onSeriesPlayAllClick != null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black.copy(alpha = 0.56f))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
                            .clickable(onClick = onSeriesPlayAllClick)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("series_play_all_pill"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, tint = NabdCoral, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "${s.seriesPlayAll} (${lri(s.seriesPartBadge(item.partIndex, totalParts))})",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicDiscChip(title: String, playing: Boolean) {
    val infinite = rememberInfiniteTransition(label = "musicDisc")
    val angle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(4500, easing = LinearEasing), RepeatMode.Restart),
        label = "discAngle",
    )
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black.copy(alpha = 0.45f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = NabdCoral,
            modifier = Modifier.size(14.dp).rotate(if (playing) angle else 0f),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = title,
            color = Color.White,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Right-side vertical ActionRail with the '+' (Add Post) button placed directly ABOVE the Like button.
 */
@Composable
internal fun ActionRail(
    showAdd: Boolean,
    globalMuted: Boolean = false,
    liked: Boolean,
    saved: Boolean,
    likeCount: Int,
    commentCount: Int,
    download: DownloadState,
    onAdd: () -> Unit,
    onToggleMute: () -> Unit = {},
    onLike: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit = {},
    onComment: () -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val likeScale by animateFloatAsState(
        targetValue = if (liked) 1.12f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "likeScale",
    )
    val s = LocalNabdStrings.current
    val likeLabel = if (likeCount == 0) s.like else formatCount(likeCount)
    val commentLabel = if (commentCount == 0) s.comment else formatCount(commentCount)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (showAdd) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .shadow(10.dp, CircleShape, ambientColor = NabdCoral, spotColor = NabdCoral)
                    .clip(CircleShape)
                    .background(NabdCoral)
                    .clickable(onClick = onAdd)
                    .testTag("rail_add_post_button"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = s.addPostDesc,
                    tint = Color.White,
                    modifier = Modifier.size(27.dp),
                )
            }
        }

        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(
                    if (globalMuted) NabdCoral.copy(alpha = 0.88f)
                    else Color.Black.copy(alpha = 0.36f),
                )
                .border(
                    width = 1.dp,
                    color = if (globalMuted) Color.White.copy(alpha = 0.45f)
                    else Color.White.copy(alpha = 0.14f),
                    shape = CircleShape,
                )
                .clickable(onClick = onToggleMute)
                .testTag("rail_mute_button"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (globalMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = if (globalMuted) s.globalMuteOffLabel else s.globalMuteOnLabel,
                tint = Color.White,
                modifier = Modifier.size(23.dp),
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .graphicsLayer {
                        scaleX = likeScale
                        scaleY = likeScale
                    }
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.36f))
                    .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                    .clickable(onClick = onLike),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (liked) NabdIcons.Favorite else NabdIcons.FavoriteBorder,
                    contentDescription = if (liked) s.unlike else s.like,
                    tint = if (liked) NabdCoral else Color.White,
                    modifier = Modifier.size(25.dp),
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = likeLabel,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(shadow = softShadow),
                maxLines = 1,
            )
        }

        ActionItem(
            label = commentLabel,
            icon = NabdIcons.Comment,
            tint = Color.White,
            contentDescription = s.comments,
            onClick = onComment,
        )

        val canShare = download is DownloadState.Done
        ActionItem(
            label = "مشاركة",
            icon = Icons.Rounded.Share,
            tint = if (canShare) Color.White else Color.White.copy(alpha = 0.42f),
            contentDescription = "مشاركة المنشور",
            enabled = canShare,
            tag = "rail_share_button",
            onClick = onShare,
        )

        ActionItem(
            label = if (saved) s.savedAction else s.saveAction,
            icon = if (saved) NabdIcons.Bookmark else NabdIcons.BookmarkBorder,
            tint = if (saved) NabdCoral else Color.White,
            contentDescription = if (saved) s.removeSaved else s.saveAction,
            onClick = onSave,
        )

        DownloadAction(download = download, onClick = onDownload)
    }
}

@Composable
private fun ActionItem(
    label: String,
    icon: ImageVector,
    tint: Color,
    contentDescription: String,
    enabled: Boolean = true,
    tag: String = "",
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = if (enabled) Modifier else Modifier.alpha(0.45f),
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = if (enabled) 0.36f else 0.22f))
                .border(1.dp, Color.White.copy(alpha = if (enabled) 0.12f else 0.06f), CircleShape)
                .clickable(enabled = enabled, onClick = onClick)
                .let { if (tag.isNotBlank()) it.testTag(tag) else it },
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            color = if (enabled) Color.White else Color.White.copy(alpha = 0.65f),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            style = TextStyle(shadow = softShadow),
            maxLines = 1,
        )
    }
}

@Composable
private fun DownloadAction(
    download: DownloadState,
    onClick: () -> Unit,
) {
    val s = LocalNabdStrings.current
    val label: String
    val tint: Color
    val icon: ImageVector
    when (download) {
        DownloadState.Idle -> { label = s.download; tint = Color.White; icon = NabdIcons.Download }
        is DownloadState.InProgress -> {
            label = if (download.progress >= 0f) "${(download.progress.coerceIn(0f, 1f) * 100f).roundToInt()}%" else s.downloading
            tint = Color.White; icon = NabdIcons.Download
        }
        is DownloadState.Done -> { label = s.downloaded; tint = NabdSuccess; icon = NabdIcons.CheckCircle }
        is DownloadState.Failed -> { label = s.retry; tint = NabdCoral; icon = NabdIcons.ErrorOutline }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.36f))
                .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            if (download is DownloadState.InProgress) {
                val progress = download.progress
                if (progress >= 0f) {
                    CircularProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.size(48.dp),
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.18f),
                        strokeWidth = 2.5.dp,
                    )
                } else {
                    CircularProgressIndicator(
                        modifier = Modifier.size(48.dp),
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.18f),
                        strokeWidth = 2.5.dp,
                    )
                }
            }
            Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(23.dp))
        }
        Spacer(Modifier.height(3.dp))
        Text(text = label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, style = TextStyle(shadow = softShadow), maxLines = 1)
    }
}

internal fun formatCount(value: Int): String = when {
    value >= 1_000_000 -> lri("${trimDecimal(value / 1_000_000f)}م")
    value >= 1_000 -> lri("${trimDecimal(value / 1_000f)}ك")
    else -> lri(value.toString())
}

internal fun timeAgo(timestamp: Long): String {
    if (timestamp <= 0L) return ""
    val diff = System.currentTimeMillis() - timestamp
    val minutes = diff / 60_000L
    val hours = diff / 3_600_000L
    val days = diff / 86_400_000L
    return when {
        minutes < 1L -> "الآن"
        minutes < 60L -> "قبل $minutes د"
        hours < 24L -> "قبل $hours س"
        days < 7L -> "قبل $days ي"
        else -> java.text.SimpleDateFormat("d MMM yyyy", Locale("ar")).format(java.util.Date(timestamp))
    }
}

private fun trimDecimal(value: Float): String {
    val rounded = (value * 10f).roundToInt() / 10f
    return if (rounded % 1f == 0f) rounded.toInt().toString()
    else String.format(Locale.US, "%.1f", rounded)
}

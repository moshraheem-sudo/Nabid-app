package com.nabd.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.nabd.app.data.AuthorProfile
import com.nabd.app.data.DownloadState
import com.nabd.app.data.SourceType
import com.nabd.app.data.VideoImporter
import com.nabd.app.data.VideoItem
import java.io.File
import kotlin.math.ceil

/**
 * Dialog shown when the user picks a video longer than 5 minutes.
 * Lets the user auto-split into sequential <=5 min parts (up to 50 parts).
 */
@Composable
fun SplitVideoDialog(
    durationMs: Long,
    onConfirmSplit: (partCount: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val s = LocalNabdStrings.current
    val minParts = ceil(durationMs.toDouble() / VideoImporter.MAX_VIDEO_DURATION_MS.toDouble())
        .toInt()
        .coerceIn(2, VideoImporter.MAX_SERIES_PARTS)
    val parts3Min = ceil(durationMs.toDouble() / (3.0 * 60.0 * 1000.0))
        .toInt()
        .coerceIn(minParts, VideoImporter.MAX_SERIES_PARTS)

    var selectedParts by remember(durationMs) { mutableIntStateOf(minParts) }
    var customText by remember(durationMs) { mutableStateOf(minParts.toString()) }

    val partDurationEach = VideoImporter.formatDuration(durationMs / selectedParts.coerceAtLeast(1))

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NabdSurface,
        titleContentColor = NabdText,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.ContentCut,
                    contentDescription = null,
                    tint = NabdCoral,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(s.splitVideoTitle, color = NabdText, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = s.splitVideoDesc(VideoImporter.formatDuration(durationMs)),
                    color = NabdMuted,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                )

                // Preset: every 5 minutes (minimum valid parts)
                SplitPresetRow(
                    title = s.splitOption5Min,
                    subtitle = s.splitOptionByParts(minParts, VideoImporter.formatDuration(durationMs / minParts)),
                    selected = selectedParts == minParts,
                    tag = "split_preset_5min",
                    onClick = {
                        selectedParts = minParts
                        customText = minParts.toString()
                    },
                )

                // Preset: every 3 minutes
                if (parts3Min != minParts) {
                    SplitPresetRow(
                        title = s.splitOption3Min,
                        subtitle = s.splitOptionByParts(parts3Min, VideoImporter.formatDuration(durationMs / parts3Min)),
                        selected = selectedParts == parts3Min,
                        tag = "split_preset_3min",
                        onClick = {
                            selectedParts = parts3Min
                            customText = parts3Min.toString()
                        },
                    )
                }

                // Custom part count (minParts..50)
                OutlinedTextField(
                    value = customText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(2)
                        customText = digits
                        val parsed = digits.toIntOrNull()
                        if (parsed != null && parsed in minParts..VideoImporter.MAX_SERIES_PARTS) {
                            selectedParts = parsed
                        }
                    },
                    label = { Text(s.splitPartsCustomLabel, color = NabdMuted, fontSize = 12.sp) },
                    supportingText = {
                        Text(
                            text = s.splitOptionByParts(selectedParts, partDurationEach),
                            color = NabdCoral,
                            fontSize = 11.sp,
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NabdCoral,
                        unfocusedBorderColor = NabdOutline,
                        focusedTextColor = NabdText,
                        unfocusedTextColor = NabdText,
                        cursorColor = NabdCoral,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("split_custom_parts_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmSplit(selectedParts.coerceIn(minParts, VideoImporter.MAX_SERIES_PARTS)) },
                colors = ButtonDefaults.buttonColors(containerColor = NabdCoral, contentColor = Color.White),
                modifier = Modifier.testTag("split_confirm_button"),
            ) {
                Text(s.splitConfirmButton(selectedParts), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(s.cancel, color = NabdText)
            }
        },
    )
}

@Composable
private fun SplitPresetRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) NabdCoral.copy(alpha = 0.18f) else NabdSurfaceHigh)
            .border(
                width = 1.dp,
                color = if (selected) NabdCoral.copy(alpha = 0.65f) else NabdOutline,
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(tag),
    ) {
        Text(text = title, color = NabdText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(2.dp))
        Text(text = subtitle, color = if (selected) NabdCoral else NabdMuted, fontSize = 11.sp)
    }
}

/**
 * Bottom sheet displaying all episodes/parts of a series (supports 50+ parts cleanly with LazyColumn).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeriesPlaylistSheet(
    seriesTitle: String,
    episodes: List<VideoItem>,
    currentEpisodeId: String?,
    canAddEpisode: Boolean,
    onSelectEpisode: (index: Int) -> Unit,
    onPlayAll: () -> Unit,
    onAddEpisode: () -> Unit,
    onDismiss: () -> Unit,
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
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.VideoLibrary,
                    contentDescription = null,
                    tint = NabdCoral,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = seriesTitle.ifBlank { s.seriesEpisodesTitle(episodes.size) },
                        color = NabdText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = s.seriesEpisodesTitle(episodes.size),
                        color = NabdMuted,
                        fontSize = 11.sp,
                    )
                }
                Button(
                    onClick = onPlayAll,
                    colors = ButtonDefaults.buttonColors(containerColor = NabdCoral, contentColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(40.dp).testTag("series_sheet_play_all"),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(s.seriesPlayAll, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (canAddEpisode) {
                OutlinedButton(
                    onClick = onAddEpisode,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .padding(bottom = 4.dp)
                        .testTag("series_sheet_add_episode"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = NabdCoral, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(s.seriesAddPartTitle, color = NabdText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(6.dp))
            }

            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 18.dp),
            ) {
                itemsIndexed(episodes, key = { _, ep -> ep.id }) { index, ep ->
                    val isCurrent = ep.id == currentEpisodeId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isCurrent) NabdCoral.copy(alpha = 0.16f) else NabdSurfaceHigh)
                            .border(
                                width = 1.dp,
                                color = if (isCurrent) NabdCoral.copy(alpha = 0.6f) else NabdOutline,
                                shape = RoundedCornerShape(14.dp),
                            )
                            .clickable { onSelectEpisode(index) }
                            .padding(10.dp)
                            .testTag("series_episode_row_${ep.partIndex}"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 62.dp, height = 46.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.Black),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (ep.isPhoto) {
                                val model = remember(ep.sourceType, ep.source) {
                                    if (ep.sourceType == SourceType.FILE) File(ep.source) else ep.source
                                }
                                AsyncImage(
                                    model = model,
                                    contentDescription = ep.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                VideoThumbnail(item = ep, modifier = Modifier.fillMaxSize())
                            }
                            Text(
                                text = "${ep.partIndex}",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(3.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.Black.copy(alpha = 0.72f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ep.title,
                                color = NabdText,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (ep.description.isNotBlank()) {
                                Text(
                                    text = ep.description,
                                    color = NabdMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (ep.durationMs > 0L) {
                                Text(
                                    text = lri(VideoImporter.formatDuration(ep.durationMs)),
                                    color = if (isCurrent) NabdCoral else NabdMuted,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        if (isCurrent) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = NabdCoral,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Full-screen sequential player for a series (always auto-advances between parts).
 */
@Composable
fun SeriesFeedScreen(
    seriesTitle: String,
    episodes: List<VideoItem>,
    initialIndex: Int,
    likedIds: Set<String>,
    savedIds: Set<String>,
    repostIds: Set<String>,
    downloads: Map<String, DownloadState>,
    likeCountFor: (VideoItem) -> Int,
    commentCountFor: (VideoItem) -> Int,
    profileFor: (VideoItem) -> AuthorProfile,
    canManageVideo: (VideoItem) -> Boolean,
    onBack: () -> Unit,
    onOpenPlaylist: (currentItem: VideoItem) -> Unit,
    onAppendPartClick: (VideoItem) -> Unit,
    onAddClick: () -> Unit,
    onLikeClick: (VideoItem) -> Unit,
    onSaveClick: (VideoItem) -> Unit,
    onRepostClick: (VideoItem) -> Unit,
    onShareClick: (VideoItem) -> Unit = {},
    onSaveSoundClick: (VideoItem) -> Unit = {},
    onDownloadClick: (VideoItem) -> Unit,
    onEditVideoClick: (VideoItem) -> Unit,
    onDeleteVideoClick: (VideoItem) -> Unit,
    onReportVideoClick: (VideoItem) -> Unit,
    onBlockAuthorClick: (VideoItem) -> Unit,
    onAuthorClick: (VideoItem) -> Unit,
    followingIds: Set<String> = emptySet(),
    currentUserId: String? = null,
    playbackSpeed: Float = 1f,
    onPlaybackSpeedChange: (Float) -> Unit = {},
    globalMuted: Boolean = false,
    onToggleGlobalMute: () -> Unit = {},
    activeStoryAuthorIds: Set<String> = emptySet(),
    onAuthorStoryClick: (VideoItem) -> Unit = {},
    onAddStoryClick: () -> Unit = {},
    onFollowClick: ((VideoItem) -> Unit)? = null,
    onHashtagClick: (String) -> Unit,
    onMentionClick: (String) -> Unit,
    onCommentClick: (VideoItem) -> Unit,
) {
    BackHandler(onBack = onBack)
    val s = LocalNabdStrings.current
    val safeInitial = if (episodes.isEmpty()) 0 else initialIndex.coerceIn(0, episodes.lastIndex)
    val pagerState = rememberPagerState(
        initialPage = safeInitial,
        pageCount = { episodes.size.coerceAtLeast(1) },
    )
    val currentEp = episodes.getOrNull(pagerState.settledPage.coerceIn(0, (episodes.size - 1).coerceAtLeast(0)))

    VideoFeedScreen(
        items = episodes,
        pagerState = pagerState,
        likedIds = likedIds,
        savedIds = savedIds,
        repostIds = repostIds,
        downloads = downloads,
        autoScrollEnabled = true, // Series mode auto-advances smoothly to next episode!
        globalMuted = globalMuted,
        onToggleGlobalMute = onToggleGlobalMute,
        playbackSpeed = playbackSpeed,
        onPlaybackSpeedChange = onPlaybackSpeedChange,
        likeCountFor = likeCountFor,
        commentCountFor = commentCountFor,
        profileFor = profileFor,
        activeStoryAuthorIds = activeStoryAuthorIds,
        onAuthorStoryClick = onAuthorStoryClick,
        onAddStoryClick = onAddStoryClick,
        canManageVideo = canManageVideo,
        seriesCountFor = { episodes.size },
        onSeriesNextClick = { /* VideoFeedScreen smoothly scrolls to the next matching episode */ },
        onSeriesPlayAllClick = onOpenPlaylist,
        onAppendPartClick = onAppendPartClick,
        onAddClick = onAddClick,
        onLikeClick = onLikeClick,
        onSaveClick = onSaveClick,
        onRepostClick = onRepostClick,
        onShareClick = onShareClick,
        onSaveSoundClick = onSaveSoundClick,
        onDownloadClick = onDownloadClick,
        onEditVideoClick = onEditVideoClick,
        onDeleteVideoClick = onDeleteVideoClick,
        onReportVideoClick = onReportVideoClick,
        onBlockAuthorClick = onBlockAuthorClick,
        onAuthorClick = onAuthorClick,
        followingIds = followingIds,
        currentUserId = currentUserId,
        onFollowClick = onFollowClick,
        onHashtagClick = onHashtagClick,
        onMentionClick = onMentionClick,
        onCommentClick = onCommentClick,
        header = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)),
                ) {
                    Icon(NabdIcons.ArrowBack, contentDescription = s.back, tint = Color.White, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(8.dp))
                Row(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .clickable { currentEp?.let(onOpenPlaylist) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                        contentDescription = null,
                        tint = NabdCoral,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = seriesTitle.ifBlank { currentEp?.seriesTitle.orEmpty() }.ifBlank { s.seriesPlayAll },
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (currentEp != null && episodes.size > 1) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = lri(s.seriesPartBadge(pagerState.settledPage + 1, episodes.size)),
                            color = NabdCoral,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    )
}

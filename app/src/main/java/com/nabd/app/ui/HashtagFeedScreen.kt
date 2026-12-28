package com.nabd.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nabd.app.data.AuthorProfile
import com.nabd.app.data.DownloadState
import com.nabd.app.data.VideoItem

@Composable
fun HashtagFeedScreen(
    hashtag: String,
    items: List<VideoItem>,
    likedIds: Set<String>,
    savedIds: Set<String>,
    repostIds: Set<String>,
    downloads: Map<String, DownloadState>,
    autoScrollEnabled: Boolean,
    likeCountFor: (VideoItem) -> Int,
    commentCountFor: (VideoItem) -> Int,
    profileFor: (VideoItem) -> AuthorProfile,
    canManageVideo: (VideoItem) -> Boolean,
    onBack: () -> Unit,
    onAddClick: () -> Unit,
    onLikeClick: (VideoItem) -> Unit,
    onSaveClick: (VideoItem) -> Unit,
    onRepostClick: (VideoItem) -> Unit,
    onShareClick: (VideoItem) -> Unit = {},
    onSaveSoundClick: (VideoItem) -> Unit = {},
    onDownloadClick: (VideoItem) -> Unit,
    onToggleAutoScroll: () -> Unit,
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
    onMentionClick: (String) -> Unit,
    onHashtagClick: (String) -> Unit,
    onCommentClick: (VideoItem) -> Unit,
) {
    BackHandler(onBack = onBack)

    val pagerState = rememberPagerState(pageCount = { items.size.coerceAtLeast(1) })
    VideoFeedScreen(
        items = items,
        pagerState = pagerState,
        likedIds = likedIds,
        savedIds = savedIds,
        repostIds = repostIds,
        downloads = downloads,
        autoScrollEnabled = autoScrollEnabled,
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
        onAddClick = onAddClick,
        onLikeClick = onLikeClick,
        onSaveClick = onSaveClick,
        onRepostClick = onRepostClick,
        onShareClick = onShareClick,
        onSaveSoundClick = onSaveSoundClick,
        onDownloadClick = onDownloadClick,
        onToggleAutoScroll = onToggleAutoScroll,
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
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f)),
                ) {
                    Icon(
                        imageVector = NabdIcons.ArrowBack,
                        contentDescription = "رجوع",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tag,
                        contentDescription = null,
                        tint = NabdCoral,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = hashtag,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = LocalNabdStrings.current.hashtagCount(items.size),
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 12.sp,
                    )
                }
            }
        },
        emptyContent = {
            Text(
                text = LocalNabdStrings.current.hashtagEmpty(hashtag),
                color = NabdMuted,
                fontSize = 14.sp,
            )
        },
        modifier = Modifier.fillMaxSize(),
    )
}

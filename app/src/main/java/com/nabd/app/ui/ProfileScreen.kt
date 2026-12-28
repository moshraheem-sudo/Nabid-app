package com.nabd.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.nabd.app.data.Account
import com.nabd.app.data.AuthorProfile
import com.nabd.app.data.DownloadState
import com.nabd.app.data.NabdRepository
import com.nabd.app.data.SourceType
import com.nabd.app.data.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ProfileTab(val description: String) {
    POSTS("منشوراتي"),
    LIKED("أعجبني"),
    REPOSTS("إعاداتي"),
    SAVED("المحفوظات"),
}

@Composable
fun ProfileScreen(
    profile: AuthorProfile,
    currentUser: Account?,
    allVideos: List<VideoItem>,
    likedIds: Set<String>,
    savedIds: Set<String>,
    repostIds: Set<String>,
    downloads: Map<String, DownloadState>,
    autoScrollEnabled: Boolean,
    isBlockedByMe: Boolean,
    isFollowing: Boolean = false,
    isFollowingOfficial: Boolean = false,
    followingIds: Set<String> = emptySet(),
    followersCount: Int = 0,
    followerProfiles: List<AuthorProfile> = emptyList(),
    profileFollowingProfiles: List<AuthorProfile> = emptyList(),
    myFollowerIds: Set<String> = emptySet(),
    commentCountFor: (VideoItem) -> Int,
    profileFor: (VideoItem) -> AuthorProfile,
    onBack: () -> Unit,
    onOpenEditProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onStartChat: (AuthorProfile) -> Unit,
    onToggleFollow: (AuthorProfile) -> Unit = {},
    onRemoveFollower: (AuthorProfile) -> Unit = {},
    onFollowFromVideo: (VideoItem) -> Unit = {},
    onToggleBlock: (AuthorProfile) -> Unit,
    onReportProfile: (AuthorProfile) -> Unit,
    onOpenProfile: (String) -> Unit,
    onAddClick: () -> Unit,
    onToggleLike: (VideoItem) -> Unit,
    onToggleSave: (VideoItem) -> Unit,
    onToggleRepost: (VideoItem) -> Unit,
    onShareVideo: (VideoItem) -> Unit = {},
    onSaveSound: (VideoItem) -> Unit = {},
    onToggleAutoScroll: () -> Unit,
    onDownload: (VideoItem) -> Unit,
    onEditVideo: (VideoItem) -> Unit,
    onDeleteVideo: (VideoItem) -> Unit,
    onReportVideo: (VideoItem) -> Unit,
    onHashtagClick: (String) -> Unit,
    onMentionClick: (String) -> Unit,
    onCommentClick: (VideoItem) -> Unit,
    playbackSpeed: Float = 1f,
    onPlaybackSpeedChange: (Float) -> Unit = {},
    globalMuted: Boolean = false,
    onToggleGlobalMute: () -> Unit = {},
    activeStoryAuthorIds: Set<String> = emptySet(),
    onOpenAuthorStory: (String) -> Unit = {},
    onAddStoryClick: () -> Unit = {},
) {
    val s = LocalNabdStrings.current
    val isOwn = currentUser != null && currentUser.id == profile.id
    val posts = remember(allVideos, profile.id) { allVideos.filter { it.authorId == profile.id } }
    val likedVideos = remember(allVideos, likedIds) { allVideos.filter { it.id in likedIds } }
    val repostedVideos = remember(allVideos, repostIds) { allVideos.filter { it.id in repostIds } }
    val savedVideos = remember(allVideos, savedIds) { allVideos.filter { it.id in savedIds } }

    var tabName by rememberSaveable(profile.id) { mutableStateOf(ProfileTab.POSTS.name) }
    val tab = remember(tabName) { ProfileTab.entries.firstOrNull { it.name == tabName } ?: ProfileTab.POSTS }
    val tabVideos = when (tab) {
        ProfileTab.POSTS -> posts
        ProfileTab.LIKED -> likedVideos
        ProfileTab.REPOSTS -> repostedVideos
        ProfileTab.SAVED -> savedVideos
    }

    var watchTabName by rememberSaveable(profile.id) { mutableStateOf<String?>(null) }
    var watchIndex by rememberSaveable(profile.id) { mutableStateOf(0) }
    var openFollowSheetTab by rememberSaveable(profile.id) { mutableStateOf<String?>(null) }

    val watchList = when (watchTabName) {
        ProfileTab.POSTS.name -> posts
        ProfileTab.LIKED.name -> likedVideos
        ProfileTab.REPOSTS.name -> repostedVideos
        ProfileTab.SAVED.name -> savedVideos
        else -> null
    }

    if (watchList != null && watchList.isNotEmpty()) {
        BackHandler { watchTabName = null }
        val pagerState = rememberPagerState(
            initialPage = watchIndex.coerceIn(0, watchList.lastIndex),
            pageCount = { watchList.size },
        )
        VideoFeedScreen(
            items = watchList,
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
            likeCountFor = { item -> item.baseLikes + if (item.id in likedIds) 1 else 0 },
            commentCountFor = commentCountFor,
            profileFor = profileFor,
            activeStoryAuthorIds = activeStoryAuthorIds,
            onAuthorStoryClick = { item -> onOpenAuthorStory(item.authorId) },
            onAddStoryClick = onAddStoryClick,
            canManageVideo = { item -> currentUser != null && item.authorId == currentUser.id },
            onAddClick = onAddClick,
            onLikeClick = onToggleLike,
            onSaveClick = onToggleSave,
            onRepostClick = onToggleRepost,
            onShareClick = onShareVideo,
            onSaveSoundClick = onSaveSound,
            onDownloadClick = onDownload,
            onToggleAutoScroll = onToggleAutoScroll,
            onEditVideoClick = onEditVideo,
            onDeleteVideoClick = onDeleteVideo,
            onReportVideoClick = onReportVideo,
            onBlockAuthorClick = { item -> onToggleBlock(profileFor(item)) },
            onAuthorClick = { item -> onOpenProfile(item.authorId) },
            followingIds = followingIds,
            currentUserId = currentUser?.id,
            onFollowClick = onFollowFromVideo,
            onHashtagClick = onHashtagClick,
            onMentionClick = onMentionClick,
            onCommentClick = onCommentClick,
            header = {
                WatchHeader(onBack = { watchTabName = null })
            },
            modifier = Modifier.fillMaxSize(),
        )
        return
    }

    BackHandler(onBack = onBack)

    val receivedLikes = posts.sumOf { it.baseLikes }

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize().background(NabdBackground),
        contentPadding = PaddingValues(bottom = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(modifier = Modifier.fillMaxWidth()) {
                ProfileTopBar(
                    isOwn = isOwn,
                    isOfficial = profile.isOfficial || profile.id == NabdRepository.OFFICIAL_ID,
                    isBlockedByMe = isBlockedByMe,
                    onBack = onBack,
                    onEdit = onOpenEditProfile,
                    onOpenSettings = onOpenSettings,
                    onToggleBlock = { onToggleBlock(profile) },
                    onReportProfile = { onReportProfile(profile) },
                )
                ProfileHeader(
                    profile = profile,
                    isOwn = isOwn,
                    hasActiveStory = profile.id in activeStoryAuthorIds,
                    isFollowing = isFollowing,
                    isFollowingOfficial = isFollowingOfficial,
                    isBlockedByMe = isBlockedByMe,
                    postsCount = posts.size,
                    followersCount = followersCount,
                    followingCount = profileFollowingProfiles.size,
                    receivedLikes = receivedLikes,
                    onFollowersClick = { openFollowSheetTab = FollowListTab.FOLLOWERS.name },
                    onFollowingClick = { openFollowSheetTab = FollowListTab.FOLLOWING.name },
                    onAvatarClick = {
                        when {
                            profile.id in activeStoryAuthorIds -> onOpenAuthorStory(profile.id)
                            isOwn -> onAddStoryClick()
                        }
                    },
                    onAddStoryClick = onAddStoryClick,
                    onToggleFollow = { onToggleFollow(profile) },
                    onToggleFollowOfficial = { onToggleFollow(NabdRepository.OFFICIAL_PROFILE) },
                    onOpenOfficialProfile = { onOpenProfile(NabdRepository.OFFICIAL_ID) },
                    onStartChat = { onStartChat(profile) },
                    onToggleBlock = { onToggleBlock(profile) },
                    onReportProfile = { onReportProfile(profile) },
                )
                if (isOwn) {
                    IconProfileTabs(
                        selected = tab,
                        counts = listOf(posts.size, likedVideos.size, repostedVideos.size, savedVideos.size),
                        onSelect = { tabName = it.name },
                    )
                } else {
                    Row(
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.GridOn, contentDescription = null, tint = NabdCoral, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(posts.size.toString(), color = NabdMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        if (tabVideos.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyProfileTab(tab = tab, isOwn = isOwn)
            }
        } else {
            itemsIndexed(tabVideos, key = { _, item -> item.id }) { index, item ->
                val canManage = isOwn && tab == ProfileTab.POSTS && item.authorId == currentUser?.id
                ProfileGridItem(
                    item = item,
                    likeLabel = formatCount(item.baseLikes),
                    canManage = canManage,
                    onEdit = { onEditVideo(item) },
                    onDelete = { onDeleteVideo(item) },
                    onClick = {
                        watchTabName = tab.name
                        watchIndex = index
                    },
                )
            }
        }
    }

    openFollowSheetTab?.let { tabKey ->
        val sheetInitial = FollowListTab.entries.firstOrNull { it.name == tabKey } ?: FollowListTab.FOLLOWERS
        FollowListSheet(
            profileDisplayName = profile.displayName,
            initialTab = sheetInitial,
            isOwnProfile = isOwn,
            currentUserId = currentUser?.id,
            followers = followerProfiles,
            following = profileFollowingProfiles,
            myFollowingIds = followingIds,
            myFollowerIds = myFollowerIds,
            onDismiss = { openFollowSheetTab = null },
            onOpenProfile = { id ->
                openFollowSheetTab = null
                onOpenProfile(id)
            },
            onToggleFollow = onToggleFollow,
            onRemoveFollower = onRemoveFollower,
        )
    }

}

@Composable
private fun ProfileTopBar(
    isOwn: Boolean,
    isOfficial: Boolean,
    isBlockedByMe: Boolean,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleBlock: () -> Unit,
    onReportProfile: () -> Unit,
) {
    val s = LocalNabdStrings.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.clip(CircleShape).background(NabdSurfaceHigh),
        ) {
            Icon(NabdIcons.ArrowBack, contentDescription = s.back, tint = NabdText, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.weight(1f))
        if (isOwn) {
            IconButton(
                onClick = onEdit,
                modifier = Modifier.clip(CircleShape).background(NabdSurfaceHigh).testTag("edit_profile_button"),
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = s.editProfileDesc, tint = NabdText, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.clip(CircleShape).background(NabdSurfaceHigh).testTag("profile_settings_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = s.settingsTitle,
                    tint = NabdText,
                    modifier = Modifier.size(21.dp),
                )
            }
        } else if (!isOfficial) {
            IconButton(
                onClick = onToggleBlock,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (isBlockedByMe) NabdCoral.copy(alpha = 0.2f) else NabdSurfaceHigh)
                    .testTag("profile_block_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Block,
                    contentDescription = if (isBlockedByMe) s.unblockAction else s.blockAction,
                    tint = if (isBlockedByMe) NabdCoral else NabdText,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = onReportProfile,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(NabdSurfaceHigh)
                    .testTag("profile_report_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Flag,
                    contentDescription = s.reportAction,
                    tint = NabdCoral,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun ProfileHeader(
    profile: AuthorProfile,
    isOwn: Boolean,
    hasActiveStory: Boolean = false,
    isFollowing: Boolean,
    isFollowingOfficial: Boolean,
    isBlockedByMe: Boolean,
    postsCount: Int,
    followersCount: Int,
    followingCount: Int,
    receivedLikes: Int,
    onFollowersClick: () -> Unit = {},
    onFollowingClick: () -> Unit = {},
    onAvatarClick: () -> Unit = {},
    onAddStoryClick: () -> Unit = {},
    onToggleFollow: () -> Unit,
    onToggleFollowOfficial: () -> Unit,
    onOpenOfficialProfile: () -> Unit,
    onStartChat: () -> Unit,
    onToggleBlock: () -> Unit,
    onReportProfile: () -> Unit,
) {
    val s = LocalNabdStrings.current
    val isOfficial = profile.isOfficial || profile.id == NabdRepository.OFFICIAL_ID
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(86.dp),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(CircleShape)
                        .then(
                            if (hasActiveStory || isOwn) {
                                Modifier.clickable(
                                    onClickLabel = if (hasActiveStory) s.storyViewDesc else s.storyAddAction,
                                    onClick = onAvatarClick,
                                )
                            } else Modifier,
                        )
                        .testTag("profile_avatar_story_button"),
                ) {
                    NabdAvatar(
                        displayName = profile.displayName,
                        photoUrl = profile.photoUrl,
                        size = 82.dp,
                        showRing = !hasActiveStory,
                        hasStoryRing = hasActiveStory,
                        isOfficial = isOfficial,
                    )
                }
                if (isOwn) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(NabdCoral)
                            .border(2.5.dp, NabdBackground, CircleShape)
                            .clickable(onClick = onAddStoryClick)
                            .testTag("profile_add_story_badge"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = s.storyAddAction,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = profile.displayName,
                        color = NabdText,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isOfficial) {
                        Spacer(Modifier.width(6.dp))
                        Icon(NabdIcons.CheckCircle, contentDescription = s.officialAccount, tint = NabdCoral, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(lri("@${profile.username}"), color = NabdMuted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }

        if (profile.bio.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(profile.bio, color = NabdText.copy(alpha = 0.88f), fontSize = 13.sp, lineHeight = 20.sp)
        }

        if (profile.createdAt > 0L) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${s.joinedPrefix} ${formatJoined(profile.createdAt)}",
                color = NabdMuted,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        if (!isOwn) {
            Spacer(Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isFollowing) {
                    OutlinedButton(
                        onClick = onToggleFollow,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, NabdOutline),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("profile_unfollow_button"),
                    ) {
                        Icon(Icons.Rounded.PersonRemove, contentDescription = null, tint = NabdText, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = s.unfollowAction,
                            color = NabdText,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    Button(
                        onClick = onToggleFollow,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = NabdCoral, contentColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("profile_follow_button"),
                    ) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = s.followAction,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (!isOfficial) {
                    OutlinedButton(
                        onClick = onStartChat,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, NabdCoral.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = NabdSurfaceHigh,
                            contentColor = NabdText,
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("profile_message_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChatBubbleOutline,
                            contentDescription = null,
                            tint = NabdCoral,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = s.messageAction,
                            color = NabdText,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(NabdSurface)
                .border(1.dp, NabdOutline, RoundedCornerShape(18.dp))
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatItem(value = postsCount.toString(), label = s.postsStatLabel, modifier = Modifier.weight(1f))
            Box(Modifier.width(1.dp).height(26.dp).background(NabdOutline))
            StatItem(
                value = formatCount(followersCount),
                label = s.followersStatLabel,
                onClick = onFollowersClick,
                tag = "profile_followers_stat_button",
                modifier = Modifier.weight(1f),
            )
            Box(Modifier.width(1.dp).height(26.dp).background(NabdOutline))
            StatItem(
                value = formatCount(followingCount),
                label = s.followingStatLabel,
                onClick = onFollowingClick,
                tag = "profile_following_stat_button",
                modifier = Modifier.weight(1f),
            )
            Box(Modifier.width(1.dp).height(26.dp).background(NabdOutline))
            StatItem(value = formatCount(receivedLikes), label = s.likesStatLabel, modifier = Modifier.weight(1f))
        }

        if (isOwn) {
            Spacer(Modifier.height(12.dp))
            // Related Accounts card featuring the official @nabd account
            val official = NabdRepository.OFFICIAL_PROFILE
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(NabdSurface)
                    .border(1.dp, NabdOutline, RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("related_accounts_card"),
            ) {
                Text(
                    text = s.relatedAccountsTitle,
                    color = NabdMuted,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(NabdSurfaceHigh)
                        .clickable(onClick = onOpenOfficialProfile)
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                        .testTag("related_official_nabd_row"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NabdAvatar(
                        displayName = official.displayName,
                        photoUrl = official.photoUrl,
                        size = 42.dp,
                        showRing = true,
                        isOfficial = true,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = official.displayName,
                                color = NabdText,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = s.officialAccount,
                                tint = NabdCoral,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                        Text(
                            text = lri("@${official.username}"),
                            color = NabdMuted,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    if (isFollowingOfficial) {
                        OutlinedButton(
                            onClick = onToggleFollowOfficial,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, NabdOutline),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(40.dp).testTag("related_official_unfollow_button"),
                        ) {
                            Text(s.unfollowAction, color = NabdText, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    } else {
                        Button(
                            onClick = onToggleFollowOfficial,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = NabdCoral, contentColor = Color.White),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier.height(40.dp).testTag("related_official_follow_button"),
                        ) {
                            Text(s.followAction, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

/**
 * Ultra-clean icon-only tabs inside ProfileScreen:
 * Posts (Grid), Liked (Heart), Reposts (Repeat), Saved (Bookmark).
 */
@Composable
private fun IconProfileTabs(
    selected: ProfileTab,
    counts: List<Int>,
    onSelect: (ProfileTab) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProfileTab.entries.forEachIndexed { idx, tab ->
            val isSelected = tab == selected
            val icon = when (tab) {
                ProfileTab.POSTS -> Icons.Rounded.GridOn
                ProfileTab.LIKED -> if (isSelected) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder
                ProfileTab.REPOSTS -> Icons.Rounded.Repeat
                ProfileTab.SAVED -> if (isSelected) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder
            }
            val count = counts.getOrElse(idx) { 0 }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClickLabel = tab.description) { onSelect(tab) }
                    .testTag("profile_tab_${tab.name.lowercase()}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = icon,
                        contentDescription = tab.description,
                        tint = if (isSelected) NabdText else NabdMuted,
                        modifier = Modifier.size(23.dp),
                    )
                    if (count > 0) {
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = formatCount(count),
                            color = if (isSelected) NabdCoral else NabdMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .width(26.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) NabdCoral else Color.Transparent),
                )
            }
        }
    }
}

@Composable
private fun StatItem(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    tag: String? = null,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
            )
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .padding(horizontal = 2.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = value,
            color = NabdText,
            fontSize = if (value.length >= 7) 11.5.sp else 15.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            color = if (onClick != null) NabdText.copy(alpha = 0.72f) else NabdMuted,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ProfileGridItem(
    item: VideoItem,
    likeLabel: String,
    canManage: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier.aspectRatio(0.75f).background(NabdSurfaceHigh).clickable(onClick = onClick),
    ) {
        if (item.isPhoto) {
            val model = remember(item.sourceType, item.source) {
                if (item.sourceType == SourceType.FILE) File(item.source) else item.source
            }
            AsyncImage(model = model, contentDescription = item.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            VideoThumbnail(item = item, modifier = Modifier.fillMaxSize())
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(54.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)))),
        )

        if (item.isPhoto) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (item.hasMusic) Icons.Rounded.MusicNote else Icons.Rounded.Image,
                    contentDescription = if (item.hasMusic) "صورة مع موسيقى" else "صورة",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
        } else if (item.isInSeries) {
            Text(
                text = LocalNabdStrings.current.seriesTotalPartsBadge(item.totalParts),
                color = Color.White,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(NabdCoral.copy(alpha = 0.88f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }

        if (canManage) {
            Row(modifier = Modifier.align(Alignment.TopEnd)) {
                IconButton(onClick = onEdit, modifier = Modifier.testTag("grid_edit_${item.id}")) {
                    Box(
                        modifier = Modifier.size(26.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = "تعديل", tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }
                IconButton(onClick = onDelete, modifier = Modifier.testTag("grid_delete_${item.id}")) {
                    Box(
                        modifier = Modifier.size(26.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف", tint = NabdCoral, modifier = Modifier.size(15.dp))
                    }
                }
            }
        }

        Row(
            modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 7.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (item.isPhoto) Icons.Rounded.Image else NabdIcons.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(3.dp))
            Text(text = likeLabel, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
private fun EmptyProfileTab(tab: ProfileTab, isOwn: Boolean) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val (icon, title, body) = when (tab) {
            ProfileTab.POSTS -> Triple(
                Icons.Rounded.GridOn,
                if (isOwn) "لا توجد منشورات بعد" else "لا توجد منشورات",
                if (isOwn) "اضغط زر + في الشاشة الرئيسية لنشر فيديو أو صورة مع موسيقى." else "ستظهر منشورات هذا الحساب هنا.",
            )
            ProfileTab.LIKED -> Triple(
                Icons.Rounded.FavoriteBorder,
                "لا توجد إعجابات",
                "المحتوى الذي تُعجب به سيظهر هنا.",
            )
            ProfileTab.REPOSTS -> Triple(
                Icons.Rounded.Repeat,
                "لا توجد إعادات نشر",
                "المحتوى الذي تعيد نشره سيظهر هنا.",
            )
            ProfileTab.SAVED -> Triple(
                Icons.Rounded.BookmarkBorder,
                "لا توجد محفوظات",
                "المحتوى الذي تحفظه سيظهر هنا لسهولة الوصول إليه.",
            )
        }
        Icon(icon, contentDescription = null, tint = NabdMuted.copy(alpha = 0.55f), modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(10.dp))
        Text(title, color = NabdText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(body, color = NabdMuted, fontSize = 13.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun WatchHeader(onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.42f))) {
            Icon(NabdIcons.ArrowBack, contentDescription = "رجوع", tint = Color.White, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
internal fun VideoThumbnail(item: VideoItem, modifier: Modifier = Modifier) {
    if (item.isPhoto) {
        val model = remember(item.sourceType, item.source) {
            if (item.sourceType == SourceType.FILE) java.io.File(item.source) else item.source
        }
        Box(
            modifier = modifier.background(Brush.linearGradient(listOf(Color(0xFF2A2A35), Color(0xFF17171E)))),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = model,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }
    val context = LocalContext.current
    var thumb by remember(item.id) { mutableStateOf(VideoThumbs.peek(item.id)) }
    LaunchedEffect(item.id) {
        if (thumb == null) thumb = withContext(Dispatchers.IO) { VideoThumbs.load(context, item) }
    }
    Box(
        modifier = modifier.background(Brush.linearGradient(listOf(Color(0xFF2A2A35), Color(0xFF17171E)))),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = thumb
        if (bitmap != null) {
            Image(bitmap = bitmap, contentDescription = item.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(NabdIcons.PlayArrow, contentDescription = null, tint = Color.White.copy(alpha = 0.35f), modifier = Modifier.size(28.dp))
        }
    }
}

private fun formatJoined(timestamp: Long): String {
    if (timestamp <= 0L) return "—"
    return runCatching {
        lri(SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(timestamp)))
    }.getOrDefault("—")
}

internal object VideoThumbs {
    private val cache = LruCache<String, ImageBitmap>(64)

    fun peek(id: String): ImageBitmap? = cache.get(id)

    fun load(context: Context, item: VideoItem): ImageBitmap? {
        peek(item.id)?.let { return it }
        val raw: Bitmap = runCatching {
            if (item.sourceType == SourceType.REMOTE || item.isPhoto) return null
            val retriever = MediaMetadataRetriever()
            try {
                if (item.sourceType == SourceType.ASSET) {
                    context.assets.openFd(item.source).use {
                        retriever.setDataSource(it.fileDescriptor, it.startOffset, it.length)
                        retriever.frameAtTime
                    }
                } else {
                    retriever.setDataSource(item.source)
                    retriever.frameAtTime
                }
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrNull() ?: return null

        val scaled = if (raw.width > 360) {
            val h = (raw.height * 360f / raw.width).toInt().coerceAtLeast(1)
            runCatching { Bitmap.createScaledBitmap(raw, 360, h, true) }.getOrDefault(raw)
        } else raw
        val image = scaled.asImageBitmap()
        cache.put(item.id, image)
        return image
    }
}

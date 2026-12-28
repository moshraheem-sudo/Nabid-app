package com.nabd.app.ui

import android.Manifest
import android.content.ClipData
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import com.nabd.app.NabdApp
import com.nabd.app.data.Account
import com.nabd.app.data.AccountDeletionResult
import com.nabd.app.data.ActiveCallState
import com.nabd.app.data.AudioExtractor
import com.nabd.app.data.AudioMixMode
import com.nabd.app.data.AuthorProfile
import com.nabd.app.data.BlockedAccount
import com.nabd.app.data.CallStatus
import com.nabd.app.data.CallType
import com.nabd.app.data.ChatSummary
import com.nabd.app.data.Comment
import com.nabd.app.data.DownloadState
import com.nabd.app.data.DraftsStorage
import com.nabd.app.data.ImportResult
import com.nabd.app.data.InteractionDoc
import com.nabd.app.data.MediaEditConfig
import com.nabd.app.data.NabdRepository
import com.nabd.app.data.NotificationItem
import com.nabd.app.data.PostDraftMeta
import com.nabd.app.data.SavedPostDraft
import com.nabd.app.data.SoundItem
import com.nabd.app.data.StoryImportResult
import com.nabd.app.data.StoryItem
import com.nabd.app.data.VideoImporter
import com.nabd.app.data.VideoItem
import java.io.File
import com.nabd.app.download.DownloadService
import com.nabd.app.download.NabdNotifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private enum class OverlayScreen { NONE, AUTH, SEARCH, CHATS, CHAT_DETAIL, NOTIFICATIONS, PROFILE, EDIT_PROFILE, SETTINGS, HASHTAG, SERIES }

private data class ReportTarget(
    val targetType: String, // "VIDEO" or "USER"
    val targetId: String,
    val targetUserId: String,
    val dialogTitle: String,
)

private fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? {
    val fsError = generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
    if (fsError == null && error is CancellationException) throw error
    return fsError
}

@Composable
fun NabdRoot(
    initialChatId: String? = null,
    onInitialChatConsumed: () -> Unit = {},
    initialProfileId: String? = null,
    onInitialProfileConsumed: () -> Unit = {},
    initialVideoId: String? = null,
    initialOpenVideoComments: Boolean = false,
    onInitialVideoConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val s = LocalNabdStrings.current
    val langPref = LocalLanguagePreference.current
    val themeMode = LocalThemeMode.current
    val app = context.applicationContext as NabdApp
    val repository = app.repository
    val firebaseRepo = app.firebaseRepository
    val auth = remember { Firebase.auth }
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val showMessage: (String) -> Unit = { message ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = message,
                withDismissAction = false,
                duration = SnackbarDuration.Short,
            )
        }
    }

    // Track Firebase Auth state via AuthStateListener
    var authUser by remember { mutableStateOf<FirebaseUser?>(auth.currentUser) }
    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            authUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    // Silent Google auto sign-in once on cold start
    var autoSignInAttempted by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!autoSignInAttempted && auth.currentUser == null) {
            autoSignInAttempted = true
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = { },
                onUnauthenticated = { },
            )
        }
    }

    // Local device caches
    val localVideos by repository.localVideos.collectAsState()
    val localStories by repository.localStories.collectAsState()
    val localAutoScroll by repository.localAutoScroll.collectAsState()
    val globalMuted by repository.globalMuted.collectAsState()
    val downloads by repository.downloads.collectAsState()

    LaunchedEffect(Unit) {
        repository.pruneExpiredLocalStories()
    }

    // Cloud state (cleared whenever authUser changes)
    var syncedAccount by remember(authUser?.uid) { mutableStateOf<Account?>(null) }
    var publicProfiles by remember(authUser?.uid) { mutableStateOf<Map<String, AuthorProfile>>(emptyMap()) }
    var interactions by remember(authUser?.uid) { mutableStateOf<Map<String, InteractionDoc>>(emptyMap()) }
    var blockedMap by remember(authUser?.uid) { mutableStateOf<Map<String, BlockedAccount>>(emptyMap()) }
    var blockedChatsMap by remember(authUser?.uid) { mutableStateOf<Map<String, BlockedAccount>>(emptyMap()) }
    var followingIds by remember(authUser?.uid) { mutableStateOf<Set<String>>(emptySet()) }
    var cloudVideos by remember(authUser?.uid) { mutableStateOf<List<VideoItem>>(emptyList()) }
    var cloudStories by remember(authUser?.uid) { mutableStateOf<List<StoryItem>>(emptyList()) }
    var cloudSounds by remember(authUser?.uid) { mutableStateOf<List<SoundItem>>(emptyList()) }
    var chats by remember(authUser?.uid) { mutableStateOf<List<ChatSummary>>(emptyList()) }
    var notificationsList by remember(authUser?.uid) { mutableStateOf<List<NotificationItem>>(emptyList()) }
    var pendingCreatedChat by remember(authUser?.uid) { mutableStateOf<ChatSummary?>(null) }
    var activeCall by remember(authUser?.uid) { mutableStateOf<ActiveCallState?>(null) }
    var dismissedCallIds by remember(authUser?.uid) { mutableStateOf<Set<String>>(emptySet()) }
    var commentsCache by remember(authUser?.uid) { mutableStateOf<Map<String, List<Comment>>>(emptyMap()) }

    val fallbackAccount: () -> Account? = {
        authUser?.let { user ->
            val name = user.displayName?.trim().takeIf { !it.isNullOrBlank() } ?: "عضو نبض"
            val emailPrefix = user.email?.substringBefore('@')?.lowercase()
                ?.replace(Regex("[^a-z0-9._]"), "")?.take(20)?.takeIf { it.length >= 3 }
            val uname = emailPrefix ?: "user_${user.uid.take(6).lowercase()}"
            Account(
                id = user.uid,
                username = uname,
                displayName = name,
                bio = "",
                email = user.email.orEmpty(),
                photoUrl = user.photoUrl?.toString().orEmpty(),
                createdAt = user.metadata?.creationTimestamp?.takeIf { it > 0L } ?: System.currentTimeMillis(),
            )
        }
    }

    // Navigation state
    var overlayName by rememberSaveable { mutableStateOf(OverlayScreen.NONE.name) }
    val overlay = remember(overlayName) {
        OverlayScreen.entries.firstOrNull { it.name == overlayName } ?: OverlayScreen.NONE
    }
    var authMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var profileAuthorId by rememberSaveable { mutableStateOf<String?>(null) }
    var activeHashtag by rememberSaveable { mutableStateOf<String?>(null) }
    var activeChatId by rememberSaveable { mutableStateOf<String?>(null) }
    var commentVideoId by rememberSaveable { mutableStateOf<String?>(null) }

    // Dialog & composer state
    var showCreateTypeDialog by remember { mutableStateOf(false) }
    var showDraftsDialog by remember { mutableStateOf(false) }
    var savedDrafts by remember { mutableStateOf(DraftsStorage.loadDrafts(context)) }
    var activeDraftId by remember { mutableStateOf<String?>(null) }
    var draftInitialDesc by remember { mutableStateOf("") }
    var draftInitialTags by remember { mutableStateOf<List<String>>(emptyList()) }
    var draftInitialMentions by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingMediaUri by remember { mutableStateOf<Uri?>(null) }
    var pendingMediaIsPhoto by remember { mutableStateOf(false) }
    var pendingStoryMode by remember { mutableStateOf(false) }
    var storyViewerAuthorId by rememberSaveable { mutableStateOf<String?>(null) }
    var createStep by remember { mutableStateOf("NONE") } // NONE, EDITOR, PREVIEW
    var pendingEditConfig by remember { mutableStateOf(MediaEditConfig()) }
    var selectedAudioUri by remember { mutableStateOf<Uri?>(null) }
    var selectedAudioName by remember { mutableStateOf("") }
    var isPublishing by remember { mutableStateOf(false) }
    var publishingStatus by remember { mutableStateOf("جارٍ تجهيز المنشور…") }
    var editingPost by remember { mutableStateOf<VideoItem?>(null) }
    var pendingDeleteVideo by remember { mutableStateOf<VideoItem?>(null) }
    var reportingTarget by remember { mutableStateOf<ReportTarget?>(null) }
    var showBlockedDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showSupportCenter by remember { mutableStateOf(false) }
    var isDeletingAccount by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var playbackSpeed by rememberSaveable { mutableFloatStateOf(1f) }

    // Optimistic interaction & follow overlays for 0 ms instant feedback
    var optimisticInteractions by remember(authUser?.uid) { mutableStateOf<Map<String, InteractionDoc>>(emptyMap()) }
    var optimisticFollowAdd by remember(authUser?.uid) { mutableStateOf<Set<String>>(emptySet()) }
    var optimisticFollowRemove by remember(authUser?.uid) { mutableStateOf<Set<String>>(emptySet()) }

    // Series / auto-split / append state
    var pendingSplitUri by remember { mutableStateOf<Uri?>(null) }
    var pendingSplitDurationMs by remember { mutableStateOf(0L) }
    var pendingSplitPartCount by remember { mutableStateOf<Int?>(null) }
    var appendTargetPost by remember { mutableStateOf<VideoItem?>(null) }
    var activeSeriesId by rememberSaveable { mutableStateOf<String?>(null) }
    var activeSeriesTitle by rememberSaveable { mutableStateOf("") }
    var activeSeriesStartIndex by rememberSaveable { mutableStateOf(0) }
    var sheetSeriesId by rememberSaveable { mutableStateOf<String?>(null) }
    var sheetCurrentEpId by rememberSaveable { mutableStateOf<String?>(null) }
    var singleExploreVideoId by rememberSaveable { mutableStateOf<String?>(null) }
    var customExploreFeedIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingSaveSoundItem by remember { mutableStateOf<VideoItem?>(null) }
    var isSavingSound by remember { mutableStateOf(false) }
    var isClearingData by remember { mutableStateOf(false) }
    var pendingSoundIdForPost by remember { mutableStateOf<String?>(null) }
    var preselectedCloudSound by remember { mutableStateOf<Triple<Uri, String, String>?>(null) }

    val openOverlay: (OverlayScreen) -> Unit = { target -> overlayName = target.name }
    val openAuth: (String?) -> Unit = { msg ->
        authMessage = msg
        openOverlay(OverlayScreen.AUTH)
    }
    val requireLogin: (String, () -> Unit) -> Unit = { msg, action ->
        if (authUser == null) openAuth(msg) else action()
    }

    // Authenticated Firestore listeners scoped cleanly by key(uid)
    val signedInUid = authUser?.uid
    if (signedInUid != null) {
        key(signedInUid) {
            LaunchedEffect(signedInUid) {
                val user = authUser ?: return@LaunchedEffect
                firebaseRepo.ensureUserProfile(user)
                    .onSuccess { syncedAccount = it }
                    .onFailure { showMessage("تعذر مزامنة ملفك الشخصي حالياً.") }
            }

            LaunchedEffect(signedInUid) {
                firebaseRepo.observePrivateAccount(signedInUid)
                    .catch { error -> unwrapFirestoreException(error) }
                    .collect { doc -> if (doc != null) syncedAccount = doc }
            }

            LaunchedEffect(signedInUid) {
                firebaseRepo.observePublicProfiles()
                    .catch { error -> unwrapFirestoreException(error) }
                    .collect { map -> publicProfiles = map }
            }

            LaunchedEffect(signedInUid) {
                firebaseRepo.observeInteractions(signedInUid)
                    .catch { error -> unwrapFirestoreException(error) }
                    .collect { map -> interactions = map }
            }

            LaunchedEffect(signedInUid) {
                firebaseRepo.observeBlockedUsers(signedInUid)
                    .catch { error -> unwrapFirestoreException(error) }
                    .collect { map -> blockedMap = map }
            }

            LaunchedEffect(signedInUid) {
                firebaseRepo.observeBlockedChats(signedInUid)
                    .catch { error -> unwrapFirestoreException(error) }
                    .collect { map -> blockedChatsMap = map }
            }

            LaunchedEffect(signedInUid) {
                firebaseRepo.observeFollowing(signedInUid)
                    .catch { error -> unwrapFirestoreException(error) }
                    .collect { ids -> followingIds = ids }
            }

            LaunchedEffect(signedInUid) {
                firebaseRepo.observeStories(repository.videosDir)
                    .catch { error -> unwrapFirestoreException(error) }
                    .collect { list -> cloudStories = list }
            }

            LaunchedEffect(signedInUid) {
                firebaseRepo.observeSounds()
                    .catch { error -> unwrapFirestoreException(error) }
                    .collect { list -> cloudSounds = list }
            }

            LaunchedEffect(signedInUid, followingIds) {
                if (followingIds.isNotEmpty()) {
                    firebaseRepo.syncFollowersMirror(followingIds)
                }
            }

            var initialNotificationsLoaded by remember { mutableStateOf(false) }
            var dispatchedNotifIds by remember { mutableStateOf<Set<String>>(emptySet()) }
            LaunchedEffect(signedInUid) {
                firebaseRepo.observeNotifications(signedInUid)
                    .catch { error -> unwrapFirestoreException(error) }
                    .collect { list ->
                        notificationsList = list
                        val notifEnabled = syncedAccount?.notificationsEnabled ?: true
                        val now = System.currentTimeMillis()
                        if (notifEnabled) {
                            list.forEach { n ->
                                val isFreshOnColdStart = !initialNotificationsLoaded &&
                                    !n.read &&
                                    (now - n.createdAt) in 0L..(3 * 60_000L)
                                val shouldNotify = !n.read &&
                                    n.id !in dispatchedNotifIds &&
                                    (initialNotificationsLoaded || isFreshOnColdStart)
                                if (shouldNotify) {
                                    when (n.type) {
                                        "LIKE" -> NabdNotifier.showLikeNotification(
                                            context = context,
                                            key = n.id,
                                            actorName = n.actorName,
                                            videoTitle = n.videoTitle,
                                            actorId = n.actorId,
                                            videoId = n.videoId,
                                        )
                                        "COMMENT" -> NabdNotifier.showCommentNotification(
                                            context = context,
                                            key = n.id,
                                            actorName = n.actorName,
                                            commentPreview = n.preview,
                                            actorId = n.actorId,
                                            videoId = n.videoId,
                                        )
                                        "FOLLOW" -> NabdNotifier.showFollowNotification(
                                            context = context,
                                            key = n.id,
                                            actorName = n.actorName,
                                            actorId = n.actorId,
                                        )
                                        "NEW_VIDEO" -> NabdNotifier.showNewVideoNotification(
                                            context = context,
                                            videoId = n.videoId.ifBlank { n.id },
                                            creatorName = n.actorName,
                                            videoTitle = n.videoTitle,
                                            authorId = n.actorId,
                                        )
                                    }
                                }
                            }
                        }
                        dispatchedNotifIds = dispatchedNotifIds + list.map { it.id }
                        initialNotificationsLoaded = true
                    }
            }

            var initialVideosLoaded by remember { mutableStateOf(false) }
            var seenVideoIds by remember { mutableStateOf<Set<String>>(emptySet()) }
            LaunchedEffect(signedInUid) {
                firebaseRepo.observeCloudVideos(repository.videosDir)
                    .catch { error -> unwrapFirestoreException(error) }
                    .collect { list ->
                        val notifEnabled = syncedAccount?.notificationsEnabled ?: true
                        if (initialVideosLoaded && notifEnabled) {
                            list.forEach { video ->
                                if (video.id !in seenVideoIds &&
                                    video.authorId != signedInUid &&
                                    video.authorId !in blockedMap.keys
                                ) {
                                    NabdNotifier.showNewVideoNotification(
                                        context = context,
                                        videoId = video.id,
                                        creatorName = video.author,
                                        videoTitle = video.title,
                                        authorId = video.authorId,
                                    )
                                }
                            }
                        }
                        seenVideoIds = seenVideoIds + list.map { it.id }
                        initialVideosLoaded = true
                        cloudVideos = list
                    }
            }

            var initialChatsLoaded by remember { mutableStateOf(false) }
            var prevUnreadTimestamps by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
            LaunchedEffect(signedInUid) {
                firebaseRepo.observeChats(signedInUid)
                    .catch { error -> unwrapFirestoreException(error) }
                    .collect { nextChats ->
                        val notifEnabled = syncedAccount?.notificationsEnabled ?: true
                        if (initialChatsLoaded && notifEnabled) {
                            nextChats.forEach { chat ->
                                val prevTs = prevUnreadTimestamps[chat.id] ?: 0L
                                val isCurrentlyOpen = overlay == OverlayScreen.CHAT_DETAIL && activeChatId == chat.id
                                if (chat.unread && chat.lastSenderId != signedInUid &&
                                    chat.updatedAt > prevTs && !isCurrentlyOpen
                                ) {
                                    NabdNotifier.showIncomingMessage(
                                        context = context,
                                        chatId = chat.id,
                                        senderName = chat.otherDisplayName,
                                        preview = chat.lastMessagePreview,
                                    )
                                }
                            }
                        }
                        // Incoming call signaling check
                        nextChats.firstOrNull {
                            it.activeCallId.isNotBlank() &&
                                it.activeCallStatus == CallStatus.RINGING &&
                                it.activeCallerId != signedInUid &&
                                it.activeCallId !in dismissedCallIds
                        }?.let { ringingChat ->
                            if (activeCall?.callId != ringingChat.activeCallId) {
                                activeCall = ActiveCallState(
                                    chatId = ringingChat.id,
                                    callId = ringingChat.activeCallId,
                                    participantIds = ringingChat.participantIds,
                                    callerId = ringingChat.activeCallerId,
                                    calleeId = signedInUid,
                                    peerName = ringingChat.activeCallerName.ifBlank { ringingChat.otherDisplayName },
                                    callType = ringingChat.activeCallType,
                                    status = CallStatus.RINGING,
                                    isIncoming = true,
                                )
                                if (notifEnabled) {
                                    NabdNotifier.showIncomingCall(
                                        context = context,
                                        chatId = ringingChat.id,
                                        callerName = ringingChat.activeCallerName.ifBlank { ringingChat.otherDisplayName },
                                        isVideo = ringingChat.activeCallType == CallType.VIDEO,
                                    )
                                }
                            }
                        }
                        prevUnreadTimestamps = nextChats.associate { it.id to it.updatedAt }
                        initialChatsLoaded = true
                        chats = nextChats
                    }
            }
        }
    }

    // Observe active call status updates & auto-dismiss on terminal status
    val currentCall = activeCall
    LaunchedEffect(currentCall?.chatId, currentCall?.callId, signedInUid) {
        if (currentCall == null || signedInUid == null) return@LaunchedEffect
        firebaseRepo.observeCall(currentCall.chatId, currentCall.callId)
            .catch { error -> unwrapFirestoreException(error) }
            .collect { status ->
                val latest = activeCall ?: return@collect
                if (latest.callId == currentCall.callId) {
                    activeCall = latest.copy(status = status)
                    if (status.isTerminal) {
                        dismissedCallIds = dismissedCallIds + latest.callId
                        delay(1200L)
                        if (activeCall?.callId == latest.callId) activeCall = null
                    }
                }
            }
    }

    // Observe comments for the open CommentsSheet
    LaunchedEffect(commentVideoId, signedInUid) {
        val vid = commentVideoId ?: return@LaunchedEffect
        if (signedInUid == null) return@LaunchedEffect
        firebaseRepo.observeComments(vid)
            .catch { error -> unwrapFirestoreException(error) }
            .collect { list -> commentsCache = commentsCache + (vid to list) }
    }

    // Handle deep links from notifications (chat / call / profile / video)
    LaunchedEffect(initialChatId, signedInUid, chats) {
        val target = initialChatId ?: return@LaunchedEffect
        if (signedInUid == null) {
            openAuth("سجّل الدخول لفتح المحادثة.")
            onInitialChatConsumed()
        } else if (chats.any { it.id == target }) {
            activeChatId = target
            openOverlay(OverlayScreen.CHAT_DETAIL)
            onInitialChatConsumed()
        }
    }
    LaunchedEffect(initialProfileId) {
        val target = initialProfileId ?: return@LaunchedEffect
        profileAuthorId = target
        openOverlay(OverlayScreen.PROFILE)
        onInitialProfileConsumed()
    }
    LaunchedEffect(initialVideoId, initialOpenVideoComments, cloudVideos, localVideos) {
        val target = initialVideoId ?: return@LaunchedEffect
        val exists = (cloudVideos + localVideos).firstOrNull {
            it.id == target && it.authorId != NabdRepository.OFFICIAL_ID && !it.id.startsWith("demo_")
        } ?: firebaseRepo.getVideoById(target, repository.videosDir)
        if (exists != null) {
            if (exists.seriesId.isNotBlank()) {
                val episodes = (cloudVideos + localVideos)
                    .filter { it.seriesId == exists.seriesId }
                    .sortedWith(compareBy<VideoItem> { it.partIndex }.thenBy { it.createdAt })
                val idx = episodes.indexOfFirst { it.id == exists.id }.coerceAtLeast(0)
                activeSeriesId = exists.seriesId
                activeSeriesTitle = exists.seriesTitle.ifBlank { exists.title }
                activeSeriesStartIndex = idx
                singleExploreVideoId = null
            } else {
                activeSeriesId = null
                singleExploreVideoId = exists.id
                activeSeriesTitle = exists.title
                activeSeriesStartIndex = 0
            }
            openOverlay(OverlayScreen.SERIES)
            commentVideoId = if (initialOpenVideoComments) exists.id else null
            onInitialVideoConsumed()
        }
    }

    // Derived UI state (merge optimistic interactions & follows for instant feedback)
    val effectiveInteractions = remember(interactions, optimisticInteractions) {
        if (optimisticInteractions.isEmpty()) interactions
        else interactions + optimisticInteractions
    }
    val effectiveFollowingIds = remember(followingIds, optimisticFollowAdd, optimisticFollowRemove) {
        (followingIds + optimisticFollowAdd) - optimisticFollowRemove
    }
    val likedIds = remember(effectiveInteractions) { effectiveInteractions.filterValues { it.liked }.keys }
    val savedIds = remember(effectiveInteractions) { effectiveInteractions.filterValues { it.saved }.keys }
    val repostIds = remember(effectiveInteractions) { effectiveInteractions.filterValues { it.reposted }.keys }
    val blockedIds = remember(blockedMap) { blockedMap.keys }
    val chatBlockedIds = remember(blockedChatsMap) { blockedChatsMap.keys }
    val unreadChatsList = remember(chats, blockedIds) {
        chats.filter { it.unread && it.otherUserId !in blockedIds }
    }
    val unreadChatsCount = unreadChatsList.size
    val unreadNotificationsCount = remember(notificationsList) {
        notificationsList.count { !it.read }
    }
    val autoScrollEnabled = syncedAccount?.autoScrollEnabled ?: localAutoScroll

    // Active 24h stories grouped by ownerId (deduped cloud + local)
    val activeStoriesByAuthor = remember(cloudStories, localStories, blockedIds) {
        val merged = LinkedHashMap<String, StoryItem>()
        cloudStories.forEach { merged[it.id] = it }
        localStories.forEach { merged.putIfAbsent(it.id, it) }
        val now = System.currentTimeMillis()
        merged.values
            .filter { !it.isExpired(now) && it.ownerId !in blockedIds }
            .groupBy { it.ownerId }
            .mapValues { (_, list) -> list.sortedBy { it.createdAt } }
    }
    val activeStoryAuthorIds = remember(activeStoriesByAuthor) { activeStoriesByAuthor.keys }

    // All visible posts including series episodes (real user posts only; demo/official posts excluded)
    val allPosts = remember(cloudVideos, localVideos, blockedIds) {
        val merged = LinkedHashMap<String, VideoItem>()
        cloudVideos.forEach { merged[it.id] = it }
        localVideos.forEach { merged.putIfAbsent(it.id, it) }
        merged.values
            .filterNot {
                it.authorId in blockedIds ||
                    it.authorId == NabdRepository.OFFICIAL_ID ||
                    it.id.startsWith("demo_")
            }
            .sortedByDescending { it.createdAt }
    }

    // Group episodes by seriesId sorted by partIndex
    val seriesEpisodesMap = remember(allPosts) {
        allPosts
            .filter { it.seriesId.isNotBlank() }
            .groupBy { it.seriesId }
            .mapValues { (_, list) -> list.sortedWith(compareBy<VideoItem> { it.partIndex }.thenBy { it.createdAt }) }
    }

    // Home feed shows ONLY standalone posts and Part 1 (isSeriesHead == true) of each series!
    val feed = remember(allPosts) {
        allPosts.filter { it.seriesId.isBlank() || it.isSeriesHead || it.partIndex <= 1 }
    }

    val availableMentionProfiles = remember(publicProfiles, blockedIds) {
        publicProfiles.values
            .filterNot { it.id in blockedIds }
            .sortedBy { it.username }
    }

    val hashtagFeed = remember(feed, activeHashtag) {
        val tag = activeHashtag?.trim()?.lowercase()?.removePrefix("#").orEmpty()
        if (tag.isBlank()) emptyList()
        else feed.filter { item -> item.hashtags.any { it.equals(tag, ignoreCase = true) } }
    }

    val feedPager = rememberPagerState(pageCount = { feed.size.coerceAtLeast(1) })
    var scrollFeedToTop by remember { mutableStateOf(false) }
    LaunchedEffect(scrollFeedToTop, feed.size) {
        if (!scrollFeedToTop || feed.isEmpty()) return@LaunchedEffect
        snapshotFlow { feedPager.pageCount }.first { it >= feed.size }
        feedPager.scrollToPage(0)
        scrollFeedToTop = false
    }

    // Media pickers (Video with >5 min auto-split prompt, Photo, Music)
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val durationMs = withContext(Dispatchers.IO) {
                    VideoImporter.readVideoDurationMs(app, uri)
                }
                if (durationMs > VideoImporter.MAX_VIDEO_DURATION_MS) {
                    if (appendTargetPost != null) {
                        showMessage(s.videoTooLongError(VideoImporter.formatDuration(durationMs)))
                        appendTargetPost = null
                    } else {
                        pendingSplitUri = uri
                        pendingSplitDurationMs = durationMs
                    }
                } else {
                    pendingSplitPartCount = null
                    activeDraftId = null
                    draftInitialDesc = ""
                    draftInitialTags = emptyList()
                    draftInitialMentions = emptyList()
                    pendingMediaUri = uri
                    pendingMediaIsPhoto = false
                    createStep = "EDITOR"
                    val preSound = preselectedCloudSound
                    if (preSound != null) {
                        selectedAudioUri = preSound.first
                        selectedAudioName = preSound.second
                        pendingSoundIdForPost = preSound.third
                        pendingEditConfig = MediaEditConfig(
                            musicUri = preSound.first,
                            musicTitle = preSound.second,
                            audioMixMode = AudioMixMode.MIX,
                        )
                        preselectedCloudSound = null
                    } else {
                        pendingEditConfig = MediaEditConfig()
                        selectedAudioUri = null
                        selectedAudioName = ""
                        pendingSoundIdForPost = null
                    }
                }
            }
        } else {
            appendTargetPost = null
        }
    }
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            activeDraftId = null
            draftInitialDesc = ""
            draftInitialTags = emptyList()
            draftInitialMentions = emptyList()
            pendingMediaUri = uri
            pendingMediaIsPhoto = true
            createStep = "EDITOR"
            val preSound = preselectedCloudSound
            if (preSound != null) {
                selectedAudioUri = preSound.first
                selectedAudioName = preSound.second
                pendingSoundIdForPost = preSound.third
                pendingEditConfig = MediaEditConfig(
                    musicUri = preSound.first,
                    musicTitle = preSound.second,
                    audioMixMode = AudioMixMode.MIX,
                )
                preselectedCloudSound = null
            } else {
                pendingEditConfig = MediaEditConfig()
                selectedAudioUri = null
                selectedAudioName = ""
                pendingSoundIdForPost = null
            }
        }
    }
    val musicPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            selectedAudioUri = uri
            val name = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && !c.isNull(idx)) c.getString(idx) else null
                    } else null
                }
            }.getOrNull()
            val resolvedName = name?.substringBeforeLast('.')?.take(60).orEmpty().ifBlank { s.attachedMusic }
            selectedAudioName = resolvedName
            pendingEditConfig = pendingEditConfig.copy(
                musicUri = uri,
                musicTitle = resolvedName,
                audioMixMode = if (pendingEditConfig.audioMixMode == com.nabd.app.data.AudioMixMode.ORIGINAL) {
                    com.nabd.app.data.AudioMixMode.MIX
                } else pendingEditConfig.audioMixMode,
            )
        }
    }

    val storyPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
            val lowerUri = uri.toString().lowercase()
            val isPhotoPick = mime.startsWith("image/") ||
                (!mime.startsWith("video/") && (
                    lowerUri.endsWith(".jpg") ||
                        lowerUri.endsWith(".jpeg") ||
                        lowerUri.endsWith(".png") ||
                        lowerUri.endsWith(".webp")
                    ))
            pendingSplitPartCount = null
            appendTargetPost = null
            pendingStoryMode = true
            pendingMediaUri = uri
            pendingMediaIsPhoto = isPhotoPick
            createStep = "EDITOR"
            pendingEditConfig = MediaEditConfig()
            selectedAudioUri = null
            selectedAudioName = ""
        }
    }

    val openCreateFlow: () -> Unit = {
        if (!isPublishing) {
            requireLogin(s.authLoginToPost) {
                showCreateTypeDialog = true
            }
        }
    }

    val openAddStoryFlow: () -> Unit = {
        if (!isPublishing) {
            requireLogin(s.authLoginToPost) {
                storyViewerAuthorId = null
                runCatching {
                    storyPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                    )
                }.onFailure {
                    showMessage("تعذر فتح المعرض على هذا الجهاز.")
                }
            }
        }
    }

    val onToggleGlobalMute: () -> Unit = {
        val next = !globalMuted
        repository.setGlobalMuted(next)
        showMessage(if (next) s.globalMuteOnLabel else s.globalMuteOffLabel)
    }

    val publishStory: (Uri, Boolean, MediaEditConfig) -> Unit = { uri, isPhoto, editCfg ->
        val account = syncedAccount ?: fallbackAccount()
        if (account != null && !isPublishing) {
            pendingMediaUri = null
            createStep = "NONE"
            pendingStoryMode = false
            pendingEditConfig = MediaEditConfig()
            selectedAudioUri = null
            selectedAudioName = ""
            pendingSplitPartCount = null
            appendTargetPost = null
            isPublishing = true
            publishingStatus = s.storyPublishingMsg
            scope.launch {
                val importer = VideoImporter(app, repository)
                val result = withContext(Dispatchers.IO) {
                    importer.importStory(
                        mediaUri = uri,
                        isPhoto = isPhoto,
                        account = account,
                        caption = editCfg.textOverlay?.text.orEmpty(),
                        editConfig = editCfg,
                        onStatus = { msg -> scope.launch { publishingStatus = msg } },
                    )
                }
                when (result) {
                    is StoryImportResult.Success -> {
                        publishingStatus = s.syncingGoogle
                        val synced = if (signedInUid != null) {
                            firebaseRepo.publishStoryMetadata(result.story, account).isSuccess
                        } else {
                            false
                        }
                        showMessage(if (synced || signedInUid == null) s.storyPublishedMsg else s.savedLocallySyncFailed)
                    }
                    is StoryImportResult.Failure -> showMessage(result.message)
                }
                isPublishing = false
            }
        }
    }

    val confirmPublish: (PostDraftMeta, MediaEditConfig) -> Unit = { meta, editCfg ->
        val uri = pendingMediaUri
        val isPhoto = pendingMediaIsPhoto
        val audioUri = editCfg.voiceoverUri ?: editCfg.musicUri ?: selectedAudioUri
        val audioTitle = if (editCfg.voiceoverUri != null) {
            s.editorVoiceover
        } else {
            editCfg.musicTitle.ifBlank { selectedAudioName }
        }
        val account = syncedAccount ?: fallbackAccount()
        val splitParts = pendingSplitPartCount
        val splitDur = pendingSplitDurationMs
        val parentForAppend = appendTargetPost
        val usedSoundId = pendingSoundIdForPost
        val publishedDraftId = activeDraftId
        if (uri != null && account != null && !isPublishing) {
            pendingMediaUri = null
            createStep = "NONE"
            pendingEditConfig = MediaEditConfig()
            selectedAudioUri = null
            selectedAudioName = ""
            pendingSoundIdForPost = null
            preselectedCloudSound = null
            pendingSplitPartCount = null
            pendingSplitDurationMs = 0L
            appendTargetPost = null
            activeDraftId = null
            draftInitialDesc = ""
            draftInitialTags = emptyList()
            draftInitialMentions = emptyList()
            isPublishing = true
            publishingStatus = when {
                isPhoto -> s.compressingPhoto
                splitParts != null -> s.preparingVideo
                else -> s.preparingVideo
            }
            scope.launch {
                val importer = VideoImporter(app, repository)
                val targetSeriesId = parentForAppend?.let {
                    it.seriesId.ifBlank { "series_${it.id}" }
                }.orEmpty()
                val existingEpisodes = if (targetSeriesId.isNotBlank()) {
                    seriesEpisodesMap[targetSeriesId].orEmpty().ifEmpty { listOfNotNull(parentForAppend) }
                } else emptyList()
                val nextPartIndex = existingEpisodes.size + 1
                val newTotalParts = existingEpisodes.size + 1
                val resolvedSeriesTitle = parentForAppend?.let {
                    it.seriesTitle.ifBlank { it.title }
                }.orEmpty()

                val result = withContext(Dispatchers.IO) {
                    when {
                        isPhoto -> importer.importPhotoWithMusic(
                            imageUri = uri,
                            audioUri = audioUri,
                            audioTitleInput = audioTitle,
                            meta = meta,
                            account = account,
                            editConfig = editCfg,
                            onStatus = { msg -> scope.launch { publishingStatus = msg } },
                        )
                        splitParts != null && splitParts >= 2 -> importer.importLongVideoSplit(
                            uri = uri,
                            meta = meta,
                            account = account,
                            totalDurationMs = splitDur,
                            partCount = splitParts,
                            onStatus = { msg -> scope.launch { publishingStatus = msg } },
                        )
                        parentForAppend != null -> importer.importVideo(
                            uri = uri,
                            meta = meta,
                            account = account,
                            seriesId = targetSeriesId,
                            seriesTitle = resolvedSeriesTitle,
                            partIndex = nextPartIndex,
                            totalParts = newTotalParts,
                            isSeriesHead = false,
                            editConfig = editCfg,
                            onStatus = { msg -> scope.launch { publishingStatus = msg } },
                        )
                        else -> importer.importVideo(
                            uri = uri,
                            meta = meta,
                            account = account,
                            editConfig = editCfg,
                            onStatus = { msg -> scope.launch { publishingStatus = msg } },
                        )
                    }
                }
                when (result) {
                    is ImportResult.MultiSuccess -> {
                        publishingStatus = s.syncingGoogle
                        var allSynced = true
                        result.items.forEach { part ->
                            firebaseRepo.publishVideoMetadata(part, account)
                                .onFailure { allSynced = false }
                        }
                        if (!usedSoundId.isNullOrBlank()) {
                            firebaseRepo.incrementSoundUseCount(usedSoundId)
                        }
                        if (!publishedDraftId.isNullOrBlank()) {
                            savedDrafts = DraftsStorage.deleteDraft(context, publishedDraftId)
                        }
                        overlayName = OverlayScreen.NONE.name
                        scrollFeedToTop = true
                        showMessage(
                            if (allSynced) s.splitSeriesPublished(result.items.size)
                            else s.savedLocallySyncFailed,
                        )
                    }
                    is ImportResult.Success -> {
                        if (!publishedDraftId.isNullOrBlank()) {
                            savedDrafts = DraftsStorage.deleteDraft(context, publishedDraftId)
                        }
                        publishingStatus = s.syncingGoogle
                        val compressionNote = result.compressionSummary
                        if (parentForAppend != null) {
                            existingEpisodes.forEach { ep ->
                                val isHead = ep.partIndex == 1 || ep.id == parentForAppend.id && ep.seriesId.isBlank()
                                repository.updateLocalSeriesMeta(
                                    videoId = ep.id,
                                    seriesId = targetSeriesId,
                                    seriesTitle = resolvedSeriesTitle,
                                    partIndex = if (ep.seriesId.isBlank()) 1 else ep.partIndex,
                                    totalParts = newTotalParts,
                                    isSeriesHead = isHead,
                                )
                                firebaseRepo.updateSeriesInfo(
                                    videoId = ep.id,
                                    seriesId = targetSeriesId,
                                    seriesTitle = resolvedSeriesTitle,
                                    partIndex = if (ep.seriesId.isBlank()) 1 else ep.partIndex,
                                    totalParts = newTotalParts,
                                    isSeriesHead = isHead,
                                )
                            }
                        }
                        firebaseRepo.publishVideoMetadata(result.item, account)
                            .onSuccess {
                                if (!usedSoundId.isNullOrBlank()) {
                                    firebaseRepo.incrementSoundUseCount(usedSoundId)
                                }
                                if (parentForAppend != null) {
                                    showMessage(s.seriesPartAdded(nextPartIndex, newTotalParts))
                                } else {
                                    overlayName = OverlayScreen.NONE.name
                                    scrollFeedToTop = true
                                    val baseMsg = if (isPhoto) s.photoPublished else s.videoPublished
                                    showMessage(baseMsg)
                                }
                            }
                            .onFailure {
                                showMessage(
                                    if (compressionNote != null) "${s.savedLocallySyncFailed} ($compressionNote)"
                                    else s.savedLocallySyncFailed,
                                )
                            }
                    }
                    is ImportResult.TooLong -> {
                        showMessage(s.videoTooLongError(VideoImporter.formatDuration(result.durationMs)))
                    }
                    is ImportResult.Failure -> showMessage(result.message)
                }
                isPublishing = false
            }
        }
    }

    // Notifications & downloads permission flow
    var askedNotificationOnce by rememberSaveable { mutableStateOf(false) }
    var pendingDownload by remember { mutableStateOf<VideoItem?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val item = pendingDownload
        pendingDownload = null
        if (item != null) {
            val storageDenied = Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
                result[Manifest.permission.WRITE_EXTERNAL_STORAGE] != true &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
                PackageManager.PERMISSION_GRANTED
            if (storageDenied) showMessage(s.storagePermissionNeeded)
            else {
                val p = repository.profileFor(item.authorId, item.author, item.authorUsername, publicProfiles)
                DownloadService.start(app, item, p.username, p.displayName)
            }
        }
    }

    // Proactively request POST_NOTIFICATIONS once after sign-in so Notification Center works for all alerts
    LaunchedEffect(signedInUid) {
        if (signedInUid != null &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !askedNotificationOnce &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            askedNotificationOnce = true
            permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        }
    }

    val handleDownload: (VideoItem) -> Unit = { item ->
        val label = if (item.isPhoto) s.photoLabel else s.videoLabel
        when (downloads[item.id] ?: DownloadState.Idle) {
            DownloadState.Idle, is DownloadState.Failed -> {
                val missing = buildList {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !askedNotificationOnce &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                        PackageManager.PERMISSION_GRANTED
                    ) add(Manifest.permission.POST_NOTIFICATIONS)
                    if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
                        PackageManager.PERMISSION_GRANTED
                    ) add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }
                if (missing.isEmpty()) {
                    val p = repository.profileFor(item.authorId, item.author, item.authorUsername, publicProfiles)
                    DownloadService.start(app, item, p.username, p.displayName)
                } else {
                    if (Manifest.permission.POST_NOTIFICATIONS in missing) askedNotificationOnce = true
                    pendingDownload = item
                    permissionLauncher.launch(missing.toTypedArray())
                }
            }
            is DownloadState.InProgress -> showMessage(s.savingInProgress(label))
            is DownloadState.Done -> {
                val folder = if (item.isPhoto) "Pictures/Nabd" else "Movies/Nabd"
                showMessage(s.alreadySavedInGallery(label, folder))
            }
        }
    }

    var previousDownloads by remember { mutableStateOf<Map<String, DownloadState>>(emptyMap()) }
    LaunchedEffect(downloads) {
        val prev = previousDownloads
        previousDownloads = downloads
        downloads.forEach { (id, state) ->
            if (prev[id] is DownloadState.InProgress) {
                when (state) {
                    is DownloadState.Done -> showMessage(s.savedInGallery)
                    is DownloadState.Failed -> showMessage(state.message)
                    else -> Unit
                }
            }
        }
    }

    // Core actions with 0 ms optimistic interaction updates
    val toggleInteraction: (String, (InteractionDoc) -> Triple<Boolean, Boolean, Boolean>) -> Unit = { vid, transform ->
        requireLogin(s.authLoginToInteract) {
            val cur = effectiveInteractions[vid] ?: InteractionDoc(id = vid)
            val (liked, saved, reposted) = transform(cur)
            optimisticInteractions = optimisticInteractions + (vid to InteractionDoc(id = vid, liked = liked, saved = saved, reposted = reposted))
            scope.launch {
                firebaseRepo.setInteraction(vid, liked, saved, reposted)
                    .onSuccess {
                        optimisticInteractions = optimisticInteractions - vid
                    }
                    .onFailure {
                        optimisticInteractions = optimisticInteractions - vid
                        showMessage(s.retry)
                    }
            }
        }
    }
    val onLikeClick: (VideoItem) -> Unit = { item ->
        val wasLiked = item.id in likedIds
        toggleInteraction(item.id) { Triple(!it.liked, it.saved, it.reposted) }
        val actor = syncedAccount ?: fallbackAccount()
        if (!wasLiked && actor != null && item.authorId != actor.id && item.authorId != NabdRepository.OFFICIAL_ID) {
            scope.launch {
                firebaseRepo.sendActivityNotification(
                    recipientId = item.authorId,
                    actor = actor,
                    type = "LIKE",
                    videoId = item.id,
                    videoTitle = item.title,
                )
            }
        }
    }
    val onSaveClick: (VideoItem) -> Unit = { item ->
        toggleInteraction(item.id) { Triple(it.liked, !it.saved, it.reposted) }
    }
    val onRepostClick: (VideoItem) -> Unit = { item ->
        toggleInteraction(item.id) { Triple(it.liked, it.saved, !it.reposted) }
    }
    val handleShareVideo: (VideoItem) -> Unit = { item ->
        val doneState = downloads[item.id] as? DownloadState.Done
        if (doneState == null) {
            showMessage("نزّل الملف أولاً لتتمكن من مشاركته.")
        } else {
            val mimeType = if (item.isPhoto) "image/*" else "video/*"
            val directUri = doneState.mediaUri.takeIf { it.isNotBlank() }?.let { raw ->
                runCatching {
                    val parsed = Uri.parse(raw)
                    if (parsed.scheme == "file" && !parsed.path.isNullOrBlank()) {
                        FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            File(parsed.path!!),
                        )
                    } else parsed
                }.getOrNull()
            }
            val resolvedUri = directUri ?: runCatching {
                val collection = if (item.isPhoto) {
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                } else {
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                }
                val colId = MediaStore.MediaColumns._ID
                val colName = MediaStore.MediaColumns.DISPLAY_NAME
                context.contentResolver.query(
                    collection,
                    arrayOf(colId),
                    "$colName = ?",
                    arrayOf(doneState.displayName),
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val id = cursor.getLong(cursor.getColumnIndexOrThrow(colId))
                        ContentUris.withAppendedId(collection, id)
                    } else null
                }
            }.getOrNull()

            if (resolvedUri == null) {
                showMessage("لم يتم العثور على الملف المنزل؛ أعد تنزيله للمشاركة.")
            } else {
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = mimeType
                    putExtra(Intent.EXTRA_STREAM, resolvedUri)
                    putExtra(Intent.EXTRA_SUBJECT, item.title)
                    clipData = ClipData.newUri(context.contentResolver, item.title, resolvedUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                runCatching {
                    context.startActivity(Intent.createChooser(sendIntent, "مشاركة الملف"))
                }.onFailure {
                    showMessage("تعذر فتح نافذة المشاركة.")
                }
            }
        }
    }
    val handleSaveSound: (VideoItem) -> Unit = { item ->
        requireLogin("سجّل الدخول لحفظ الأصوات واستخدامها.") {
            pendingSaveSoundItem = item
        }
    }
    val handleFollowProfile: (AuthorProfile) -> Unit = { target ->
        requireLogin(s.authLoginToFollow) {
            if (target.id.isNotBlank() && target.id != signedInUid && target.id !in effectiveFollowingIds) {
                optimisticFollowAdd = optimisticFollowAdd + target.id
                optimisticFollowRemove = optimisticFollowRemove - target.id
                scope.launch {
                    firebaseRepo.followUser(target, syncedAccount ?: fallbackAccount())
                        .onSuccess {
                            optimisticFollowAdd = optimisticFollowAdd - target.id
                            showMessage(s.followedMsg(target.username))
                        }
                        .onFailure {
                            optimisticFollowAdd = optimisticFollowAdd - target.id
                            showMessage(s.retry)
                        }
                }
            }
        }
    }
    val handleFollowFromVideo: (VideoItem) -> Unit = { item ->
        val profile = repository.profileFor(item.authorId, item.author, item.authorUsername, publicProfiles)
        handleFollowProfile(profile)
    }
    val handleToggleFollow: (AuthorProfile) -> Unit = { target ->
        requireLogin(s.authLoginToFollow) {
            val isCurrentlyFollowing = target.id in effectiveFollowingIds
            if (isCurrentlyFollowing) {
                optimisticFollowRemove = optimisticFollowRemove + target.id
                optimisticFollowAdd = optimisticFollowAdd - target.id
                scope.launch {
                    firebaseRepo.unfollowUser(target.id)
                        .onSuccess {
                            optimisticFollowRemove = optimisticFollowRemove - target.id
                            showMessage(s.unfollowedMsg(target.username))
                        }
                        .onFailure {
                            optimisticFollowRemove = optimisticFollowRemove - target.id
                            showMessage(s.retry)
                        }
                }
            } else {
                handleFollowProfile(target)
            }
        }
    }
    val handleToggleAutoScroll: () -> Unit = {
        val next = !autoScrollEnabled
        repository.setLocalAutoScroll(next)
        val account = syncedAccount
        if (account != null) {
            scope.launch {
                firebaseRepo.updatePreferences(next, account.notificationsEnabled)
            }
        }
        showMessage(if (next) s.autoScrollOnMsg else s.autoScrollOffMsg)
    }
    val handleHashtagClick: (String) -> Unit = { rawTag ->
        val clean = rawTag.trim().removePrefix("#")
        if (clean.isNotBlank()) {
            activeHashtag = clean
            openOverlay(OverlayScreen.HASHTAG)
        }
    }
    val handleMentionClick: (String) -> Unit = { rawHandle ->
        val clean = rawHandle.trim().removePrefix("@").lowercase()
        val matched = when {
            clean == NabdRepository.OFFICIAL_USERNAME -> NabdRepository.OFFICIAL_PROFILE
            else -> publicProfiles.values.firstOrNull { it.username.equals(clean, ignoreCase = true) }
        }
        if (matched != null) {
            profileAuthorId = matched.id
            openOverlay(OverlayScreen.PROFILE)
        } else {
            showMessage(s.userNotFoundMsg(clean))
        }
    }
    val handleToggleBlock: (AuthorProfile) -> Unit = { target ->
        requireLogin(s.authLoginToBlock) {
            val isBlocked = target.id in blockedIds
            scope.launch {
                if (isBlocked) {
                    firebaseRepo.unblockUser(target.id)
                        .onSuccess { showMessage(s.unblockedMsg(target.username)) }
                        .onFailure { err -> showMessage(err.message ?: s.retry) }
                } else {
                    firebaseRepo.blockUser(target)
                        .onSuccess {
                            showMessage(s.blockedMsg(target.username))
                            if (overlay == OverlayScreen.PROFILE && profileAuthorId == target.id) {
                                overlayName = OverlayScreen.NONE.name
                            }
                        }
                        .onFailure { err -> showMessage(err.message ?: s.retry) }
                }
            }
        }
    }
    val handleBlockAuthorFromVideo: (VideoItem) -> Unit = { item ->
        val profile = repository.profileFor(item.authorId, item.author, item.authorUsername, publicProfiles)
        handleToggleBlock(profile)
    }
    val handleReportVideo: (VideoItem) -> Unit = { item ->
        requireLogin(s.authLoginToReport) {
            reportingTarget = ReportTarget(
                targetType = "VIDEO",
                targetId = item.id,
                targetUserId = item.authorId,
                dialogTitle = s.reportDialogTitlePost,
            )
        }
    }
    val handleReportProfile: (AuthorProfile) -> Unit = { target ->
        requireLogin(s.authLoginToReport) {
            reportingTarget = ReportTarget(
                targetType = "USER",
                targetId = target.id,
                targetUserId = target.id,
                dialogTitle = s.reportDialogTitleUser(target.username),
            )
        }
    }
    val onStartChatWithProfile: (AuthorProfile) -> Unit = { target ->
        requireLogin(s.authLoginToChat) {
            if (target.id in blockedIds) {
                showMessage(s.unblockBeforeChatMsg)
            } else {
                val me = syncedAccount ?: fallbackAccount()
                if (me == null) {
                    showMessage(s.loading)
                } else {
                    scope.launch {
                        firebaseRepo.getOrCreateChat(me, target)
                            .onSuccess { chat ->
                                pendingCreatedChat = chat
                                activeChatId = chat.id
                                openOverlay(OverlayScreen.CHAT_DETAIL)
                            }
                            .onFailure { err ->
                                val msg = if (unwrapFirestoreException(err) != null) s.chatStartError
                                else err.message?.takeIf { it.isNotBlank() } ?: s.chatStartError
                                showMessage(msg)
                            }
                    }
                }
            }
        }
    }
    val handleLogout: () -> Unit = {
        performGoogleSignOut(
            credentialManager = credentialManager,
            scope = scope,
            onSignOutComplete = {
                overlayName = OverlayScreen.NONE.name
                profileAuthorId = null
                activeChatId = null
                activeCall = null
                showMessage(s.loggedOutMsg)
            },
        )
    }
    val handleDeleteAccount: () -> Unit = {
        if (!isDeletingAccount) {
            isDeletingAccount = true
            val uid = signedInUid.orEmpty()
            scope.launch {
                val res = firebaseRepo.deleteAccountCompletely(repository.videosDir) {
                    if (uid.isNotBlank()) repository.clearUserLocalData(uid)
                }
                isDeletingAccount = false
                when (res) {
                    AccountDeletionResult.Success -> {
                        performGoogleSignOut(
                            credentialManager = credentialManager,
                            scope = scope,
                            onSignOutComplete = {
                                overlayName = OverlayScreen.NONE.name
                                profileAuthorId = null
                                activeChatId = null
                                activeCall = null
                                showMessage(s.accountDeletedMsg)
                            },
                        )
                    }
                    AccountDeletionResult.RequiresReauth -> {
                        openAuth(s.reauthToDeleteMsg)
                    }
                    is AccountDeletionResult.Error -> showMessage(res.message)
                }
            }
        }
    }

    val triggerRefresh: () -> Unit = {
        if (!isRefreshing) {
            isRefreshing = true
            scope.launch {
                try {
                    if (signedInUid != null) {
                        withTimeoutOrNull(8_000L) {
                            firebaseRepo.refreshCloudVideos(repository.videosDir)
                                .onSuccess { cloudVideos = it }
                            firebaseRepo.refreshPublicProfiles()
                                .onSuccess { publicProfiles = it }
                        }
                    } else {
                        delay(350L)
                    }
                } finally {
                    isRefreshing = false
                }
                showMessage(s.refreshedMsg)
            }
        }
    }

    val seriesCountFor: (VideoItem) -> Int = { item ->
        if (item.seriesId.isNotBlank()) {
            maxOf(item.totalParts, seriesEpisodesMap[item.seriesId]?.size ?: 1)
        } else 1
    }

    val openSeriesAt: (VideoItem, Int) -> Unit = { item, index ->
        customExploreFeedIds = emptyList()
        if (item.seriesId.isNotBlank()) {
            singleExploreVideoId = null
            activeSeriesId = item.seriesId
            activeSeriesTitle = item.seriesTitle.ifBlank { item.title }
            activeSeriesStartIndex = index
            openOverlay(OverlayScreen.SERIES)
        } else {
            activeSeriesId = null
            singleExploreVideoId = item.id
            activeSeriesTitle = item.title
            activeSeriesStartIndex = 0
            openOverlay(OverlayScreen.SERIES)
        }
    }

    val startAppendPartFlow: (VideoItem) -> Unit = { parent ->
        requireLogin(s.authLoginToPost) {
            appendTargetPost = parent
            runCatching {
                videoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly),
                )
            }.onFailure {
                appendTargetPost = null
                showMessage("تعذر فتح معرض الفيديوهات على هذا الجهاز.")
            }
        }
    }

    val likeCountFor: (VideoItem) -> Int = { item -> item.baseLikes + if (item.id in likedIds) 1 else 0 }
    val commentCountFor: (VideoItem) -> Int = { item -> commentsCache[item.id]?.size ?: 0 }
    val canManageVideo: (VideoItem) -> Boolean = { item -> signedInUid != null && item.authorId == signedInUid }
    val profileFor: (VideoItem) -> AuthorProfile = { item ->
        repository.profileFor(item.authorId, item.author, item.authorUsername, publicProfiles)
    }
    val resolveProfile: (String) -> AuthorProfile = { id ->
        val fallback = allPosts.firstOrNull { it.authorId == id }
        val base = repository.profileFor(id, fallback?.author, fallback?.authorUsername, publicProfiles)
        if (syncedAccount?.id == id) {
            val acc = syncedAccount!!
            base.copy(
                displayName = acc.displayName,
                username = acc.username,
                bio = acc.bio,
                photoUrl = acc.photoUrl.ifBlank { base.photoUrl },
                createdAt = acc.createdAt.takeIf { it > 0L } ?: base.createdAt,
            )
        } else base
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        when (overlay) {
            OverlayScreen.AUTH -> AuthScreen(
                initialMessage = authMessage,
                canBrowseAsGuest = true,
                onOpenLanguagePicker = { showLanguageDialog = true },
                onBack = {
                    overlayName = OverlayScreen.NONE.name
                    authMessage = null
                },
                onSuccess = {
                    overlayName = OverlayScreen.NONE.name
                    authMessage = null
                    showMessage(s.authSuccessMsg)
                },
            )

            OverlayScreen.SEARCH -> {
                val uid = signedInUid
                if (uid == null) {
                    LaunchedEffect(Unit) { openAuth("سجّل الدخول للبحث عن الحسابات.") }
                } else {
                    SearchAccountsScreen(
                        firebaseRepository = firebaseRepo,
                        currentUserId = uid,
                        blockedIds = blockedIds,
                        exploreItems = allPosts,
                        cloudSounds = cloudSounds,
                        isRefreshing = isRefreshing,
                        onRefresh = triggerRefresh,
                        onBack = { overlayName = OverlayScreen.NONE.name },
                        onOpenProfile = { target ->
                            profileAuthorId = target.id
                            openOverlay(OverlayScreen.PROFILE)
                        },
                        onStartChat = onStartChatWithProfile,
                        onOpenHashtag = handleHashtagClick,
                        onOpenExploreFeed = { orderedList ->
                            if (orderedList.isNotEmpty()) {
                                customExploreFeedIds = orderedList.map { it.id }
                                activeSeriesId = null
                                singleExploreVideoId = null
                                activeSeriesTitle = "استكشاف نبض"
                                activeSeriesStartIndex = 0
                                openOverlay(OverlayScreen.SERIES)
                            }
                        },
                        onUseSound = { sound ->
                            scope.launch {
                                val file = withContext(Dispatchers.IO) {
                                    AudioExtractor.materializeSoundFile(context, sound)
                                }
                                if (file != null) {
                                    val soundUri = Uri.fromFile(file)
                                    preselectedCloudSound = Triple(soundUri, sound.title, sound.id)
                                    selectedAudioUri = soundUri
                                    selectedAudioName = sound.title
                                    pendingSoundIdForPost = sound.id
                                    showCreateTypeDialog = true
                                } else {
                                    showMessage("تعذر تحميل الصوت حالياً.")
                                }
                            }
                        },
                    )
                }
            }

            OverlayScreen.CHATS -> ChatsListScreen(
                chats = chats.filterNot { it.otherUserId in blockedIds },
                publicProfiles = publicProfiles,
                followingIds = effectiveFollowingIds,
                currentUserId = signedInUid.orEmpty(),
                blockedIds = blockedIds,
                chatBlockedIds = chatBlockedIds,
                firebaseRepository = firebaseRepo,
                onBack = { overlayName = OverlayScreen.NONE.name },
                onOpenSearch = { openOverlay(OverlayScreen.SEARCH) },
                onOpenChat = { chat ->
                    activeChatId = chat.id
                    openOverlay(OverlayScreen.CHAT_DETAIL)
                },
                onStartChatWithProfile = onStartChatWithProfile,
                onShowMessage = showMessage,
            )

            OverlayScreen.CHAT_DETAIL -> {
                val chat = chats.firstOrNull { it.id == activeChatId }
                    ?: pendingCreatedChat?.takeIf { it.id == activeChatId }
                val uid = signedInUid
                if (chat != null && uid != null) {
                    ChatDetailScreen(
                        chat = chat,
                        otherPhotoUrl = publicProfiles[chat.otherUserId]?.photoUrl.orEmpty(),
                        currentUserId = uid,
                        isChatBlocked = chat.otherUserId in chatBlockedIds,
                        firebaseRepository = firebaseRepo,
                        onBack = {
                            pendingCreatedChat = null
                            openOverlay(OverlayScreen.CHATS)
                        },
                        onStartCall = { callType ->
                            val caller = syncedAccount ?: fallbackAccount() ?: return@ChatDetailScreen
                            scope.launch {
                                firebaseRepo.startCall(chat, caller, callType)
                                    .onSuccess { activeCall = it }
                                    .onFailure { showMessage("تعذر بدء المكالمة.") }
                            }
                        },
                        onShowMessage = showMessage,
                    )
                } else {
                    LaunchedEffect(Unit) { openOverlay(OverlayScreen.CHATS) }
                }
            }

            OverlayScreen.NOTIFICATIONS -> {
                NotificationsScreen(
                    notifications = notificationsList,
                    unreadChats = unreadChatsList,
                    publicProfiles = publicProfiles,
                    onBack = { overlayName = OverlayScreen.NONE.name },
                    onMarkAllRead = {
                        val unreadIds = notificationsList.filter { !it.read }.map { it.id }
                        if (unreadIds.isNotEmpty()) {
                            scope.launch { firebaseRepo.markAllNotificationsRead(unreadIds) }
                        }
                    },
                    onOpenNotification = { item ->
                        if (!item.read) {
                            scope.launch { firebaseRepo.markNotificationRead(item.id) }
                        }
                        if (item.type == "FOLLOW" || item.videoId.isBlank()) {
                            commentVideoId = null
                            if (item.actorId.isNotBlank()) {
                                profileAuthorId = item.actorId
                                openOverlay(OverlayScreen.PROFILE)
                            }
                        } else {
                            scope.launch {
                                val matchedPost = allPosts.firstOrNull { it.id == item.videoId }
                                    ?: firebaseRepo.getVideoById(item.videoId, repository.videosDir)
                                if (matchedPost != null) {
                                    val epIndex = if (matchedPost.seriesId.isNotBlank()) {
                                        seriesEpisodesMap[matchedPost.seriesId]
                                            ?.indexOfFirst { it.id == matchedPost.id }
                                            ?.coerceAtLeast(0)
                                            ?: (matchedPost.partIndex - 1).coerceAtLeast(0)
                                    } else 0
                                    openSeriesAt(matchedPost, epIndex)
                                    commentVideoId = if (item.type == "COMMENT") matchedPost.id else null
                                } else {
                                    showMessage(s.postNotAvailable)
                                }
                            }
                        }
                    },
                    onDeleteNotification = { item ->
                        scope.launch { firebaseRepo.deleteNotification(item.id) }
                    },
                    onOpenChat = { chat ->
                        activeChatId = chat.id
                        openOverlay(OverlayScreen.CHAT_DETAIL)
                    },
                )
            }

            OverlayScreen.HASHTAG -> {
                val tag = activeHashtag.orEmpty()
                HashtagFeedScreen(
                    hashtag = tag,
                    items = hashtagFeed,
                    likedIds = likedIds,
                    savedIds = savedIds,
                    repostIds = repostIds,
                    downloads = downloads,
                    autoScrollEnabled = autoScrollEnabled,
                    likeCountFor = likeCountFor,
                    commentCountFor = commentCountFor,
                    profileFor = profileFor,
                    canManageVideo = canManageVideo,
                    onBack = { overlayName = OverlayScreen.NONE.name },
                    onAddClick = openCreateFlow,
                    onLikeClick = onLikeClick,
                    onSaveClick = onSaveClick,
                    onRepostClick = onRepostClick,
                    onDownloadClick = handleDownload,
                    onToggleAutoScroll = handleToggleAutoScroll,
                    onEditVideoClick = { item -> editingPost = item },
                    onDeleteVideoClick = { item -> pendingDeleteVideo = item },
                    onReportVideoClick = handleReportVideo,
                    onBlockAuthorClick = handleBlockAuthorFromVideo,
                    onAuthorClick = { item ->
                        profileAuthorId = item.authorId
                        openOverlay(OverlayScreen.PROFILE)
                    },
                    followingIds = effectiveFollowingIds,
                    currentUserId = signedInUid,
                    globalMuted = globalMuted,
                    onToggleGlobalMute = onToggleGlobalMute,
                    activeStoryAuthorIds = activeStoryAuthorIds,
                    onAuthorStoryClick = { item -> storyViewerAuthorId = item.authorId },
                    onAddStoryClick = openAddStoryFlow,
                    playbackSpeed = playbackSpeed,
                    onPlaybackSpeedChange = { playbackSpeed = it },
                    onFollowClick = handleFollowFromVideo,
                    onMentionClick = handleMentionClick,
                    onHashtagClick = handleHashtagClick,
                    onCommentClick = { item -> commentVideoId = item.id },
                    onShareClick = handleShareVideo,
                    onSaveSoundClick = handleSaveSound,
                )
            }

            OverlayScreen.PROFILE -> {
                val targetId = profileAuthorId ?: signedInUid
                if (targetId != null) {
                    val isOwnTarget = signedInUid != null && targetId == signedInUid
                    val followerIdsFlow = remember(targetId, signedInUid) {
                        firebaseRepo.observeFollowerIds(targetId)
                    }
                    val followingPublicFlow = remember(targetId, signedInUid) {
                        firebaseRepo.observeFollowingIdsPublic(targetId)
                    }
                    val myFollowersFlow = remember(signedInUid) {
                        val uid = signedInUid
                        if (uid.isNullOrBlank()) kotlinx.coroutines.flow.flowOf(emptyList())
                        else firebaseRepo.observeFollowerIds(uid)
                    }
                    val rawFollowerIds by followerIdsFlow.collectAsState(initial = emptyList())
                    val rawFollowingPublicIds by followingPublicFlow.collectAsState(initial = emptyList())
                    val rawMyFollowerIds by myFollowersFlow.collectAsState(initial = emptyList())

                    val effectiveProfileFollowerIds = remember(rawFollowerIds, signedInUid, targetId, optimisticFollowAdd, optimisticFollowRemove) {
                        val base = rawFollowerIds.toMutableList()
                        val uid = signedInUid
                        if (uid != null && !isOwnTarget) {
                            if (targetId in optimisticFollowAdd && uid !in base) base.add(0, uid)
                            if (targetId in optimisticFollowRemove) base.remove(uid)
                        }
                        base.distinct()
                    }
                    val effectiveProfileFollowingIds = remember(rawFollowingPublicIds, effectiveFollowingIds, isOwnTarget) {
                        if (isOwnTarget) {
                            (effectiveFollowingIds.toList() + rawFollowingPublicIds).distinct()
                        } else {
                            rawFollowingPublicIds.distinct()
                        }
                    }

                    val followerProfiles = remember(effectiveProfileFollowerIds, publicProfiles, syncedAccount, allPosts) {
                        effectiveProfileFollowerIds
                            .filter { it.isNotBlank() }
                            .map { resolveProfile(it) }
                    }
                    val profileFollowingProfiles = remember(effectiveProfileFollowingIds, publicProfiles, syncedAccount, allPosts) {
                        effectiveProfileFollowingIds
                            .filter { it.isNotBlank() }
                            .map { resolveProfile(it) }
                    }

                    val handleRemoveFollower: (AuthorProfile) -> Unit = { follower ->
                        scope.launch {
                            firebaseRepo.removeFollower(follower.id)
                                .onSuccess { showMessage(s.followerRemovedMsg(follower.username)) }
                                .onFailure { showMessage(s.retry) }
                        }
                    }

                    ProfileScreen(
                        profile = resolveProfile(targetId),
                        currentUser = syncedAccount,
                        allVideos = allPosts,
                        likedIds = likedIds,
                        savedIds = savedIds,
                        repostIds = repostIds,
                        downloads = downloads,
                        autoScrollEnabled = autoScrollEnabled,
                        isBlockedByMe = targetId in blockedIds,
                        isFollowing = targetId in effectiveFollowingIds,
                        isFollowingOfficial = NabdRepository.OFFICIAL_ID in effectiveFollowingIds,
                        followingIds = effectiveFollowingIds,
                        followersCount = followerProfiles.size,
                        followerProfiles = followerProfiles,
                        profileFollowingProfiles = profileFollowingProfiles,
                        myFollowerIds = rawMyFollowerIds.toSet(),
                        commentCountFor = commentCountFor,
                        profileFor = profileFor,
                        onBack = { overlayName = OverlayScreen.NONE.name },
                        onOpenEditProfile = { openOverlay(OverlayScreen.EDIT_PROFILE) },
                        onOpenSettings = { openOverlay(OverlayScreen.SETTINGS) },
                        onStartChat = onStartChatWithProfile,
                        onToggleFollow = handleToggleFollow,
                        onRemoveFollower = handleRemoveFollower,
                        onFollowFromVideo = handleFollowFromVideo,
                        onToggleBlock = handleToggleBlock,
                        onReportProfile = handleReportProfile,
                        onOpenProfile = { id -> profileAuthorId = id },
                        onAddClick = openCreateFlow,
                        onToggleLike = onLikeClick,
                        onToggleSave = onSaveClick,
                        onToggleRepost = onRepostClick,
                        onToggleAutoScroll = handleToggleAutoScroll,
                        onDownload = handleDownload,
                        onEditVideo = { item -> editingPost = item },
                        onDeleteVideo = { item -> pendingDeleteVideo = item },
                        onReportVideo = handleReportVideo,
                        onHashtagClick = handleHashtagClick,
                        onMentionClick = handleMentionClick,
                        onCommentClick = { item -> commentVideoId = item.id },
                        globalMuted = globalMuted,
                        onToggleGlobalMute = onToggleGlobalMute,
                        activeStoryAuthorIds = activeStoryAuthorIds,
                        onOpenAuthorStory = { id -> storyViewerAuthorId = id },
                        onAddStoryClick = openAddStoryFlow,
                        playbackSpeed = playbackSpeed,
                        onPlaybackSpeedChange = { playbackSpeed = it },
                        onShareVideo = handleShareVideo,
                        onSaveSound = handleSaveSound,
                    )
                }
            }

            OverlayScreen.EDIT_PROFILE -> {
                val acc = syncedAccount
                if (acc != null) {
                    EditProfileScreen(
                        account = acc,
                        onBack = { openOverlay(OverlayScreen.PROFILE) },
                        onSave = { name, username, bio, photoUrl, onDone ->
                            scope.launch {
                                firebaseRepo.updateProfile(name, username, bio, photoUrl)
                                    .onSuccess {
                                        syncedAccount = acc.copy(
                                            displayName = name.trim(),
                                            username = username.trim().lowercase(),
                                            bio = bio.trim(),
                                            photoUrl = photoUrl ?: acc.photoUrl,
                                        )
                                        showMessage(s.profileUpdatedMsg)
                                        onDone(null)
                                    }
                                    .onFailure { err -> onDone(err.message ?: s.retry) }
                            }
                        },
                    )
                } else {
                    LaunchedEffect(Unit) { openOverlay(OverlayScreen.PROFILE) }
                }
            }

            OverlayScreen.SETTINGS -> {
                val acc = syncedAccount
                val myFollowersFlow = remember(signedInUid) {
                    val uid = signedInUid
                    if (uid.isNullOrBlank()) kotlinx.coroutines.flow.flowOf(0)
                    else firebaseRepo.observeFollowerCount(uid)
                }
                val myFollowersCount by myFollowersFlow.collectAsState(initial = 0)
                val myPostsCount = remember(allPosts, signedInUid) {
                    if (signedInUid.isNullOrBlank()) 0 else allPosts.count { it.authorId == signedInUid }
                }
                SettingsScreen(
                    currentTheme = themeMode,
                    currentLanguage = langPref,
                    blockedCount = blockedMap.size + blockedChatsMap.size,
                    username = acc?.username.orEmpty(),
                    isDeletingAccount = isDeletingAccount,
                    likedCount = likedIds.size,
                    savedCount = savedIds.size,
                    repostCount = repostIds.size,
                    myPostsCount = myPostsCount,
                    followersCount = myFollowersCount,
                    followingCount = effectiveFollowingIds.size,
                    isClearingData = isClearingData,
                    onBack = { openOverlay(OverlayScreen.PROFILE) },
                    onSelectTheme = { mode ->
                        repository.setThemePref(mode.storageKey)
                        showMessage(s.themeUpdatedMsg)
                    },
                    onOpenLanguagePicker = { showLanguageDialog = true },
                    onOpenBlockedList = { showBlockedDialog = true },
                    onOpenSupportCenter = { showSupportCenter = true },
                    onLogout = handleLogout,
                    onDeleteAccountConfirmed = handleDeleteAccount,
                    onClearLikes = {
                        isClearingData = true
                        scope.launch {
                            firebaseRepo.clearAllMyInteractionsByType("LIKE")
                                .onSuccess { count -> showMessage("تم حذف $count إعجاب بنجاح.") }
                                .onFailure { showMessage("تعذر حذف الإعجابات حالياً.") }
                            isClearingData = false
                        }
                    },
                    onClearSaved = {
                        isClearingData = true
                        scope.launch {
                            firebaseRepo.clearAllMyInteractionsByType("SAVE")
                                .onSuccess { count -> showMessage("تم مسح $count محفوظ بنجاح.") }
                                .onFailure { showMessage("تعذر مسح المحفوظات حالياً.") }
                            isClearingData = false
                        }
                    },
                    onClearReposts = {
                        isClearingData = true
                        scope.launch {
                            firebaseRepo.clearAllMyInteractionsByType("REPOST")
                                .onSuccess { count -> showMessage("تم حذف $count إعادة نشر بنجاح.") }
                                .onFailure { showMessage("تعذر حذف إعادات النشر حالياً.") }
                            isClearingData = false
                        }
                    },
                    onClearComments = {
                        isClearingData = true
                        scope.launch {
                            firebaseRepo.deleteAllMyComments(allPosts.map { it.id })
                                .onSuccess { count -> showMessage("تم حذف $count تعليق ورد بنجاح.") }
                                .onFailure { showMessage("تعذر حذف التعليقات حالياً.") }
                            isClearingData = false
                        }
                    },
                    onClearFollowers = {
                        isClearingData = true
                        scope.launch {
                            firebaseRepo.clearAllMyFollowers()
                                .onSuccess { count -> showMessage("تمت إزالة $count متابع بنجاح.") }
                                .onFailure { showMessage("تعذر إزالة المتابعين حالياً.") }
                            isClearingData = false
                        }
                    },
                    onUnfollowAll = {
                        isClearingData = true
                        scope.launch {
                            firebaseRepo.unfollowAll()
                                .onSuccess { count -> showMessage("تم إلغاء متابعة $count حساب بنجاح.") }
                                .onFailure { showMessage("تعذر إلغاء المتابعات حالياً.") }
                            isClearingData = false
                        }
                    },
                    onDeleteAllMyPosts = {
                        isClearingData = true
                        val myLocalIds = allPosts.filter { it.authorId == signedInUid }.map { it.id }
                        scope.launch {
                            firebaseRepo.deleteAllMyPosts(repository.videosDir)
                                .onSuccess { count ->
                                    myLocalIds.forEach { id -> repository.removeLocalVideo(id) }
                                    showMessage("تم حذف $count منشور بنجاح.")
                                }
                                .onFailure { showMessage("تعذر حذف المنشورات حالياً.") }
                            isClearingData = false
                        }
                    },
                )
            }

            OverlayScreen.SERIES -> {
                val sid = activeSeriesId
                val singleId = singleExploreVideoId
                val exploreIds = customExploreFeedIds
                val episodes = when {
                    !sid.isNullOrBlank() -> seriesEpisodesMap[sid].orEmpty()
                    !singleId.isNullOrBlank() -> listOfNotNull(allPosts.firstOrNull { it.id == singleId })
                    exploreIds.isNotEmpty() -> {
                        val map = allPosts.associateBy { it.id }
                        exploreIds.mapNotNull { map[it] }
                    }
                    else -> emptyList()
                }
                if (episodes.isEmpty()) {
                    LaunchedEffect(Unit) { overlayName = OverlayScreen.NONE.name }
                } else {
                    SeriesFeedScreen(
                        seriesTitle = activeSeriesTitle,
                        episodes = episodes,
                        initialIndex = activeSeriesStartIndex,
                        likedIds = likedIds,
                        savedIds = savedIds,
                        repostIds = repostIds,
                        downloads = downloads,
                        likeCountFor = likeCountFor,
                        commentCountFor = commentCountFor,
                        profileFor = profileFor,
                        canManageVideo = canManageVideo,
                        onBack = {
                            customExploreFeedIds = emptyList()
                            overlayName = OverlayScreen.NONE.name
                        },
                        onOpenPlaylist = { current ->
                            if (current.seriesId.isNotBlank()) {
                                sheetSeriesId = current.seriesId
                                sheetCurrentEpId = current.id
                            }
                        },
                        onAppendPartClick = startAppendPartFlow,
                        onAddClick = openCreateFlow,
                        onLikeClick = onLikeClick,
                        onSaveClick = onSaveClick,
                        onRepostClick = onRepostClick,
                        onDownloadClick = handleDownload,
                        onEditVideoClick = { item -> editingPost = item },
                        onDeleteVideoClick = { item -> pendingDeleteVideo = item },
                        onReportVideoClick = handleReportVideo,
                        onBlockAuthorClick = handleBlockAuthorFromVideo,
                        onAuthorClick = { item ->
                            profileAuthorId = item.authorId
                            openOverlay(OverlayScreen.PROFILE)
                        },
                        followingIds = effectiveFollowingIds,
                        currentUserId = signedInUid,
                        globalMuted = globalMuted,
                        onToggleGlobalMute = onToggleGlobalMute,
                        activeStoryAuthorIds = activeStoryAuthorIds,
                        onAuthorStoryClick = { item -> storyViewerAuthorId = item.authorId },
                        onAddStoryClick = openAddStoryFlow,
                        playbackSpeed = playbackSpeed,
                        onPlaybackSpeedChange = { playbackSpeed = it },
                        onFollowClick = handleFollowFromVideo,
                        onHashtagClick = handleHashtagClick,
                        onMentionClick = handleMentionClick,
                        onCommentClick = { item -> commentVideoId = item.id },
                        onShareClick = handleShareVideo,
                        onSaveSoundClick = handleSaveSound,
                    )
                }
            }

            OverlayScreen.NONE -> {
                val headerBar: @Composable () -> Unit = {
                    TopBar(
                        unreadChatsCount = unreadChatsCount,
                        unreadNotificationsCount = unreadNotificationsCount,
                        onBrandClick = triggerRefresh,
                        onSearchClick = {
                            requireLogin(s.authLoginToSearch) { openOverlay(OverlayScreen.SEARCH) }
                        },
                        onChatsClick = {
                            requireLogin(s.authLoginToChat) { openOverlay(OverlayScreen.CHATS) }
                        },
                        onNotificationsClick = {
                            requireLogin(s.authLoginToInteract) { openOverlay(OverlayScreen.NOTIFICATIONS) }
                        },
                        onProfileClick = {
                            val uid = signedInUid
                            if (uid == null) openAuth(s.authLoginToViewProfile)
                            else {
                                profileAuthorId = uid
                                openOverlay(OverlayScreen.PROFILE)
                            }
                        },
                    )
                }

                VideoFeedScreen(
                    items = feed,
                    pagerState = feedPager,
                    likedIds = likedIds,
                    savedIds = savedIds,
                    repostIds = repostIds,
                    downloads = downloads,
                    autoScrollEnabled = autoScrollEnabled,
                    globalMuted = globalMuted,
                    onToggleGlobalMute = onToggleGlobalMute,
                    playbackSpeed = playbackSpeed,
                    onPlaybackSpeedChange = { playbackSpeed = it },
                    likeCountFor = likeCountFor,
                    commentCountFor = commentCountFor,
                    profileFor = profileFor,
                    activeStoryAuthorIds = activeStoryAuthorIds,
                    onAuthorStoryClick = { item -> storyViewerAuthorId = item.authorId },
                    onAddStoryClick = openAddStoryFlow,
                    canManageVideo = canManageVideo,
                    showAddButton = true,
                    isRefreshing = isRefreshing,
                    onRefresh = triggerRefresh,
                    seriesCountFor = seriesCountFor,
                    onSeriesNextClick = { item ->
                        if (item.seriesId.isNotBlank()) openSeriesAt(item, 1)
                    },
                    onSeriesPlayAllClick = { item ->
                        if (item.seriesId.isNotBlank()) {
                            sheetSeriesId = item.seriesId
                            sheetCurrentEpId = item.id
                        }
                    },
                    onAppendPartClick = startAppendPartFlow,
                    onAddClick = openCreateFlow,
                    onLikeClick = onLikeClick,
                    onSaveClick = onSaveClick,
                    onRepostClick = onRepostClick,
                    onDownloadClick = handleDownload,
                    onToggleAutoScroll = handleToggleAutoScroll,
                    onEditVideoClick = { item -> editingPost = item },
                    onDeleteVideoClick = { item -> pendingDeleteVideo = item },
                    onReportVideoClick = handleReportVideo,
                    onBlockAuthorClick = handleBlockAuthorFromVideo,
                    onAuthorClick = { item ->
                        profileAuthorId = item.authorId
                        openOverlay(OverlayScreen.PROFILE)
                    },
                    followingIds = effectiveFollowingIds,
                    currentUserId = signedInUid,
                    onFollowClick = handleFollowFromVideo,
                    onHashtagClick = handleHashtagClick,
                    onMentionClick = handleMentionClick,
                    onCommentClick = { item -> commentVideoId = item.id },
                    onShareClick = handleShareVideo,
                    onSaveSoundClick = handleSaveSound,
                    header = headerBar,
                    emptyContent = {
                        Column(
                            modifier = Modifier
                                .widthIn(max = 340.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(28.dp))
                                .background(Color.White.copy(alpha = 0.06f))
                                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(28.dp))
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(NabdCoral.copy(alpha = 0.16f))
                                    .border(1.dp, NabdCoral.copy(alpha = 0.35f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Videocam,
                                    contentDescription = null,
                                    tint = NabdCoral,
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                            Spacer(Modifier.height(16.dp))
                            Text(
                                text = s.feedEmptyTitle,
                                color = Color.White,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = s.feedEmptySub,
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 13.5.sp,
                                lineHeight = 20.sp,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(22.dp))
                            Button(
                                onClick = openCreateFlow,
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = NabdCoral,
                                    contentColor = Color.White,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("empty_feed_post_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = s.feedEmptyCta,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            TextButton(
                                onClick = triggerRefresh,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("empty_feed_refresh_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.8f),
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = s.retry,
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Live Voice/Video Call Overlay
        val callToRender = activeCall
        if (callToRender != null) {
            val peerId = if (callToRender.callerId == signedInUid) callToRender.calleeId else callToRender.callerId
            val currentCallUid = signedInUid.orEmpty()
            val callSignalsFlow = remember(callToRender.chatId, callToRender.callId, currentCallUid) {
                firebaseRepo.observeCallSignals(callToRender.chatId, callToRender.callId, currentCallUid)
            }
            CallOverlay(
                call = callToRender,
                peerPhotoUrl = publicProfiles[peerId]?.photoUrl.orEmpty(),
                currentUid = currentCallUid,
                signalsFlow = callSignalsFlow,
                onSendSignal = { signalType, payload, sdpMid, sdpMLineIndex ->
                    scope.launch {
                        firebaseRepo.sendCallSignal(callToRender, signalType, payload, sdpMid, sdpMLineIndex)
                    }
                },
                onAccept = {
                    scope.launch {
                        firebaseRepo.updateCallStatus(callToRender, CallStatus.ACCEPTED)
                            .onSuccess { activeCall = callToRender.copy(status = CallStatus.ACCEPTED) }
                            .onFailure { showMessage("تعذر قبول المكالمة.") }
                    }
                },
                onDeclineOrEnd = {
                    val nextStatus = if (callToRender.isIncoming && callToRender.status == CallStatus.RINGING) {
                        CallStatus.DECLINED
                    } else CallStatus.ENDED
                    dismissedCallIds = dismissedCallIds + callToRender.callId
                    scope.launch {
                        firebaseRepo.updateCallStatus(callToRender, nextStatus)
                        activeCall = null
                    }
                },
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 86.dp),
        ) { data ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xF21E1F28),
                contentColor = Color.White,
                shadowElevation = 10.dp,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
            ) {
                Box(
                    modifier = Modifier
                        .widthIn(min = 160.dp, max = 360.dp)
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = data.visuals.message,
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        if (isPublishing) PublishingOverlay(statusText = publishingStatus)

        if (showCreateTypeDialog) {
            CreatePostTypeDialog(
                onPickVideo = {
                    showCreateTypeDialog = false
                    pendingStoryMode = false
                    runCatching {
                        videoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly),
                        )
                    }.onFailure { showMessage("تعذر فتح معرض الفيديوهات على هذا الجهاز.") }
                },
                onPickPhoto = {
                    showCreateTypeDialog = false
                    pendingStoryMode = false
                    runCatching {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    }.onFailure { showMessage("تعذر فتح معرض الصور على هذا الجهاز.") }
                },
                onPickStory = {
                    showCreateTypeDialog = false
                    openAddStoryFlow()
                },
                draftsCount = savedDrafts.size,
                onOpenDrafts = {
                    showCreateTypeDialog = false
                    savedDrafts = DraftsStorage.loadDrafts(context)
                    showDraftsDialog = true
                },
                onDismiss = { showCreateTypeDialog = false },
            )
        }

        if (showDraftsDialog) {
            DraftsListDialog(
                drafts = savedDrafts,
                onResumeDraft = { draft ->
                    val cfg = draft.toMediaEditConfig()
                    pendingMediaUri = Uri.fromFile(File(draft.mediaPath))
                    pendingMediaIsPhoto = draft.isPhoto
                    pendingEditConfig = cfg
                    selectedAudioUri = cfg.musicUri
                    selectedAudioName = draft.musicTitle
                    activeDraftId = draft.id
                    draftInitialDesc = draft.description
                    draftInitialTags = draft.hashtags
                    draftInitialMentions = draft.mentions
                    pendingStoryMode = false
                    pendingSplitPartCount = null
                    appendTargetPost = null
                    createStep = "PREVIEW"
                    showDraftsDialog = false
                },
                onDeleteDraft = { draft ->
                    savedDrafts = DraftsStorage.deleteDraft(context, draft.id)
                    showMessage("تم حذف المسودة.")
                },
                onDismiss = { showDraftsDialog = false },
            )
        }

        val splitUri = pendingSplitUri
        if (splitUri != null) {
            SplitVideoDialog(
                durationMs = pendingSplitDurationMs,
                onConfirmSplit = { partCount ->
                    pendingSplitUri = null
                    pendingSplitPartCount = partCount
                    activeDraftId = null
                    draftInitialDesc = ""
                    draftInitialTags = emptyList()
                    draftInitialMentions = emptyList()
                    pendingMediaUri = splitUri
                    pendingMediaIsPhoto = false
                    createStep = "EDITOR"
                    pendingEditConfig = MediaEditConfig()
                    selectedAudioUri = null
                    selectedAudioName = ""
                },
                onDismiss = {
                    pendingSplitUri = null
                    pendingSplitDurationMs = 0L
                },
            )
        }

        val openSheetSeriesId = sheetSeriesId
        if (openSheetSeriesId != null) {
            val eps = seriesEpisodesMap[openSheetSeriesId].orEmpty()
            if (eps.isNotEmpty()) {
                val head = eps.first()
                SeriesPlaylistSheet(
                    seriesTitle = head.seriesTitle.ifBlank { head.title },
                    episodes = eps,
                    currentEpisodeId = sheetCurrentEpId,
                    canAddEpisode = signedInUid != null && head.authorId == signedInUid,
                    onSelectEpisode = { index ->
                        sheetSeriesId = null
                        openSeriesAt(head, index)
                    },
                    onPlayAll = {
                        sheetSeriesId = null
                        openSeriesAt(head, 0)
                    },
                    onAddEpisode = {
                        sheetSeriesId = null
                        startAppendPartFlow(head)
                    },
                    onDismiss = { sheetSeriesId = null },
                )
            } else {
                sheetSeriesId = null
            }
        }

        val activePendingUri = pendingMediaUri
        if (activePendingUri != null) {
            val clearDraft: () -> Unit = {
                pendingMediaUri = null
                createStep = "NONE"
                pendingStoryMode = false
                pendingEditConfig = MediaEditConfig()
                selectedAudioUri = null
                selectedAudioName = ""
                pendingSoundIdForPost = null
                preselectedCloudSound = null
                pendingSplitPartCount = null
                appendTargetPost = null
                activeDraftId = null
                draftInitialDesc = ""
                draftInitialTags = emptyList()
                draftInitialMentions = emptyList()
            }
            if (createStep == "PREVIEW") {
                PublishPreviewScreen(
                    mediaUri = activePendingUri,
                    isPhoto = pendingMediaIsPhoto,
                    editConfig = pendingEditConfig,
                    isSubmitting = isPublishing,
                    statusMessage = publishingStatus,
                    initialDescription = draftInitialDesc,
                    initialHashtags = draftInitialTags,
                    initialMentions = draftInitialMentions,
                    onBackToEditor = { cfg ->
                        pendingEditConfig = cfg
                        if (pendingSplitPartCount != null) {
                            clearDraft()
                        } else {
                            createStep = "EDITOR"
                        }
                    },
                    onSaveDraftAndExit = { cfg ->
                        pendingEditConfig = cfg
                        showMessage(s.previewDraftSavedMsg)
                        if (pendingSplitPartCount != null) {
                            clearDraft()
                        } else {
                            createStep = "EDITOR"
                        }
                    },
                    onSaveDraftFull = { meta, cfg ->
                        val targetDraftId = activeDraftId
                        val targetPhoto = pendingMediaIsPhoto
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                DraftsStorage.saveDraft(
                                    context = context,
                                    mediaUri = activePendingUri,
                                    isPhoto = targetPhoto,
                                    meta = meta,
                                    editConfig = cfg,
                                    existingDraftId = targetDraftId,
                                )
                            }
                            res.onSuccess {
                                savedDrafts = DraftsStorage.loadDrafts(context)
                                clearDraft()
                                showMessage(s.previewDraftSavedMsg)
                            }.onFailure { err ->
                                showMessage(err.message ?: "تعذر حفظ المسودة.")
                            }
                        }
                    },
                    onPublish = { meta, cfg ->
                        pendingEditConfig = cfg
                        confirmPublish(meta, cfg)
                    },
                )
            } else {
                MediaEditorScreen(
                    mediaUri = activePendingUri,
                    isPhoto = pendingMediaIsPhoto,
                    initialConfig = pendingEditConfig,
                    cloudSounds = cloudSounds,
                    onPickMusic = {
                        runCatching { musicPicker.launch("audio/*") }
                            .onFailure { showMessage("تعذر فتح ملفات الصوت على هذا الجهاز.") }
                    },
                    onSelectCloudSound = { uri, title, soundId ->
                        selectedAudioUri = uri
                        selectedAudioName = title
                        pendingSoundIdForPost = soundId
                        pendingEditConfig = pendingEditConfig.copy(
                            musicUri = uri,
                            musicTitle = title,
                            audioMixMode = if (pendingEditConfig.audioMixMode == AudioMixMode.ORIGINAL) {
                                AudioMixMode.MIX
                            } else pendingEditConfig.audioMixMode,
                        )
                    },
                    onClearMusic = {
                        selectedAudioUri = null
                        selectedAudioName = ""
                        pendingSoundIdForPost = null
                        pendingEditConfig = pendingEditConfig.copy(
                            musicUri = null,
                            musicTitle = "",
                        )
                    },
                    onCancel = clearDraft,
                    onNext = { cfg ->
                        pendingEditConfig = cfg
                        if (pendingStoryMode) {
                            publishStory(activePendingUri, pendingMediaIsPhoto, cfg)
                        } else {
                            createStep = "PREVIEW"
                        }
                    },
                    onQuickStory = { cfg ->
                        pendingEditConfig = cfg
                        publishStory(activePendingUri, pendingMediaIsPhoto, cfg)
                    },
                )
            }
        }

        val viewerAuthorId = storyViewerAuthorId
        if (viewerAuthorId != null) {
            val viewerStories = activeStoriesByAuthor[viewerAuthorId].orEmpty()
            if (viewerStories.isEmpty()) {
                LaunchedEffect(viewerAuthorId) { storyViewerAuthorId = null }
            } else {
                StoryViewerDialog(
                    stories = viewerStories,
                    currentUserId = signedInUid.orEmpty(),
                    authorPhotoFallback = resolveProfile(viewerAuthorId).photoUrl,
                    globalMuted = globalMuted,
                    onToggleGlobalMute = onToggleGlobalMute,
                    onOpenProfile = { uid ->
                        storyViewerAuthorId = null
                        profileAuthorId = uid
                        openOverlay(OverlayScreen.PROFILE)
                    },
                    onAddStoryClick = openAddStoryFlow,
                    onDeleteStory = { story ->
                        repository.removeLocalStory(story.id)
                        scope.launch {
                            if (signedInUid != null) {
                                firebaseRepo.deleteStory(story, repository.videosDir)
                            }
                            showMessage(s.storyDeletedMsg)
                        }
                    },
                    onDismiss = { storyViewerAuthorId = null },
                )
            }
        }

        val postToEdit = editingPost
        if (postToEdit != null) {
            PostComposerDialog(
                isEdit = true,
                isPhoto = postToEdit.isPhoto,
                initialTitle = postToEdit.title,
                initialDescription = postToEdit.description,
                initialHashtags = postToEdit.hashtags,
                initialMentions = postToEdit.mentions,
                availableProfiles = availableMentionProfiles,
                currentUserId = signedInUid.orEmpty(),
                onDismiss = { editingPost = null },
                onConfirm = { meta ->
                    editingPost = null
                    scope.launch {
                        firebaseRepo.updatePostMetadata(
                            videoId = postToEdit.id,
                            titleInput = meta.title,
                            descriptionInput = meta.description,
                            hashtags = meta.hashtags,
                            mentions = meta.mentions,
                            requireDescription = !postToEdit.isPhoto,
                        ).onSuccess {
                            repository.updateLocalVideo(
                                videoId = postToEdit.id,
                                title = meta.title,
                                description = meta.description,
                                hashtags = meta.hashtags,
                                mentions = meta.mentions,
                            )
                            showMessage(s.postUpdatedMsg)
                        }.onFailure { err ->
                            showMessage(err.message ?: s.retry)
                        }
                    }
                },
            )
        }

        val toDelete = pendingDeleteVideo
        if (toDelete != null) {
            Dialog(onDismissRequest = { pendingDeleteVideo = null }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(26.dp))
                        .background(NabdSurface)
                        .border(1.dp, NabdOutline, RoundedCornerShape(26.dp))
                        .padding(horizontal = 22.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(NabdCoral.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = NabdIcons.Delete,
                            contentDescription = null,
                            tint = NabdCoral,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = if (toDelete.isPhoto) s.deletePhotoTitle else s.deleteVideoTitle,
                        color = NabdText,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = s.deleteMediaConfirm(toDelete.title),
                        color = NabdMuted,
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { pendingDeleteVideo = null },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, NabdOutline),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("cancel_delete_video_button"),
                        ) {
                            Text(s.cancel, color = NabdText, fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = {
                                pendingDeleteVideo = null
                                scope.launch {
                                    firebaseRepo.deleteVideoFromServer(toDelete, repository.videosDir)
                                        .onSuccess {
                                            repository.removeLocalVideo(toDelete.id)
                                            showMessage(s.postDeletedMsg)
                                        }
                                        .onFailure { err ->
                                            showMessage(err.message ?: s.retry)
                                        }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NabdCoral,
                                contentColor = Color.White,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("confirm_delete_video_button"),
                        ) {
                            Text(s.delete, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        val report = reportingTarget
        if (report != null) {
            ReportDialog(
                title = report.dialogTitle,
                onDismiss = { reportingTarget = null },
                onSubmit = { reason, note ->
                    reportingTarget = null
                    scope.launch {
                        firebaseRepo.submitReport(
                            targetType = report.targetType,
                            targetId = report.targetId,
                            targetUserId = report.targetUserId,
                            reason = reason,
                            note = note,
                        ).onSuccess {
                            showMessage(s.reportSentMsg)
                        }.onFailure { err ->
                            showMessage(err.message ?: s.retry)
                        }
                    }
                },
            )
        }

        if (showBlockedDialog) {
            BlockedAccountsDialog(
                blocked = blockedMap.values.sortedByDescending { it.createdAt },
                chatBlocked = blockedChatsMap.values.sortedByDescending { it.createdAt },
                onUnblock = { targetUid ->
                    scope.launch {
                        firebaseRepo.unblockUser(targetUid)
                            .onSuccess { showMessage(s.unblockedMsg("")) }
                            .onFailure { err -> showMessage(err.message ?: s.retry) }
                    }
                },
                onUnblockChat = { targetUid ->
                    val name = blockedChatsMap[targetUid]?.username.orEmpty()
                    scope.launch {
                        firebaseRepo.unblockChatOnly(targetUid)
                            .onSuccess { showMessage(s.chatUnblockedOnlyMsg(name)) }
                            .onFailure { err -> showMessage(err.message ?: s.retry) }
                    }
                },
                onDismiss = { showBlockedDialog = false },
            )
        }

        if (showLanguageDialog) {
            LanguagePickerDialog(
                current = langPref,
                onSelect = { selected ->
                    repository.setLanguagePref(selected.storageKey)
                    showLanguageDialog = false
                    showMessage(stringsFor(resolveAppLanguage(selected, context)).languageUpdatedMsg)
                },
                onDismiss = { showLanguageDialog = false },
            )
        }

        if (showSupportCenter) {
            SupportCenterSheet(
                onSubmitTicket = { category, message, onDone ->
                    val acc = syncedAccount
                    if (acc == null) {
                        onDone(null)
                        showSupportCenter = false
                        openAuth(s.authLoginToSupport)
                    } else {
                        scope.launch {
                            firebaseRepo.submitSupportTicket(acc, category, message)
                                .onSuccess {
                                    onDone(null)
                                    showMessage(s.supportSentMsg)
                                }
                                .onFailure { err ->
                                    onDone(err.message ?: s.retry)
                                }
                        }
                    }
                },
                onDismiss = { showSupportCenter = false },
            )
        }

        val soundTarget = pendingSaveSoundItem
        if (soundTarget != null) {
            var soundTitle by remember(soundTarget.id) {
                mutableStateOf("الصوت الأصلي - ${soundTarget.author}".take(80))
            }
            AlertDialog(
                onDismissRequest = { if (!isSavingSound) pendingSaveSoundItem = null },
                containerColor = NabdSurface,
                titleContentColor = NabdText,
                textContentColor = NabdMuted,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = NabdCoral,
                    )
                },
                title = { Text("حفظ الصوت في مكتبة نبض", fontWeight = FontWeight.ExtraBold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "سيتم استخراج الصوت من منشور \"${soundTarget.title}\" وحفظه سحابياً باسم المصدر ليتمكن الجميع من استخدامه.",
                            fontSize = 13.sp,
                            color = NabdMuted,
                        )
                        OutlinedTextField(
                            value = soundTitle,
                            onValueChange = { if (it.length <= 80) soundTitle = it },
                            label = { Text("اسم الصوت") },
                            singleLine = true,
                            enabled = !isSavingSound,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = NabdCoral,
                                unfocusedBorderColor = NabdOutline,
                                focusedTextColor = NabdText,
                                unfocusedTextColor = NabdText,
                                focusedLabelColor = NabdCoral,
                                unfocusedLabelColor = NabdMuted,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("save_sound_title_input"),
                        )
                        if (isSavingSound) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CircularProgressIndicator(
                                    color = NabdCoral,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "جارٍ استخراج الصوت وحفظه…",
                                    color = NabdCoral,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !isSavingSound && soundTitle.trim().isNotBlank(),
                        onClick = {
                            val titleToSave = soundTitle.trim().take(80)
                            isSavingSound = true
                            scope.launch {
                                val extracted = withContext(Dispatchers.IO) {
                                    AudioExtractor.extractAudioFromVideo(context, soundTarget)
                                }
                                extracted.onSuccess { audio ->
                                    val creatorProfile = resolveProfile(soundTarget.authorId)
                                    val saved = firebaseRepo.saveSoundToCloud(
                                        title = titleToSave,
                                        sourceVideoId = soundTarget.id,
                                        sourceVideoTitle = soundTarget.title,
                                        creatorName = creatorProfile.displayName.ifBlank { soundTarget.author },
                                        creatorUsername = creatorProfile.username.ifBlank { soundTarget.authorUsername },
                                        audioDataUri = audio.dataUri,
                                        mimeType = audio.mimeType,
                                        durationMs = audio.durationMs,
                                    )
                                    saved.onSuccess {
                                        pendingSaveSoundItem = null
                                        showMessage("تم حفظ الصوت في مكتبة نبض بنجاح.")
                                    }.onFailure { err ->
                                        showMessage(err.message ?: "تعذر رفع الصوت إلى الخادم.")
                                    }
                                }.onFailure { err ->
                                    showMessage(err.message ?: "تعذر استخراج الصوت من هذا المنشور.")
                                }
                                isSavingSound = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NabdCoral, contentColor = Color.White),
                        modifier = Modifier.testTag("confirm_save_sound_button"),
                    ) {
                        Text("حفظ الصوت", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !isSavingSound,
                        onClick = { pendingSaveSoundItem = null },
                    ) {
                        Text(s.cancel, color = NabdText)
                    }
                },
            )
        }

        val commentId = commentVideoId
        if (commentId != null) {
            val commentItem = allPosts.firstOrNull { it.id == commentId }
            if (commentItem != null) {
                val activeActor = syncedAccount ?: fallbackAccount()
                CommentsSheet(
                    item = commentItem,
                    comments = commentsCache[commentId].orEmpty(),
                    currentUser = activeActor,
                    publicProfiles = publicProfiles,
                    onAddComment = { text, replyTo, onDone ->
                        val acc = activeActor
                        if (acc == null) {
                            onDone(s.authLoginToComment)
                        } else {
                            scope.launch {
                                firebaseRepo.addComment(
                                    videoId = commentId,
                                    account = acc,
                                    textInput = text,
                                    parentCommentId = replyTo?.id.orEmpty(),
                                    replyToName = replyTo?.authorName.orEmpty(),
                                    replyToUsername = replyTo?.authorUsername.orEmpty(),
                                )
                                    .onSuccess {
                                        onDone(null)
                                        val notifRecipient = if (replyTo != null && replyTo.userId.isNotBlank()) {
                                            replyTo.userId
                                        } else {
                                            commentItem.authorId
                                        }
                                        if (notifRecipient != acc.id &&
                                            notifRecipient != NabdRepository.OFFICIAL_ID
                                        ) {
                                            firebaseRepo.sendActivityNotification(
                                                recipientId = notifRecipient,
                                                actor = acc,
                                                type = "COMMENT",
                                                videoId = commentItem.id,
                                                videoTitle = commentItem.title,
                                                preview = text.take(160),
                                            )
                                        }
                                    }
                                    .onFailure { err ->
                                        val msg = if (unwrapFirestoreException(err) != null) s.commentSendError
                                        else err.message?.takeIf { it.isNotBlank() } ?: s.commentSendError
                                        onDone(msg)
                                    }
                            }
                        }
                    },
                    onDeleteComment = { comment ->
                        scope.launch {
                            firebaseRepo.deleteComment(comment.videoId, comment.id)
                                .onFailure { showMessage(s.commentSendError) }
                        }
                    },
                    onLoginClick = {
                        commentVideoId = null
                        openAuth(s.authLoginToComment)
                    },
                    onDismiss = { commentVideoId = null },
                )
            }
        }
    }
}

@Composable
private fun PublishingOverlay(statusText: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.68f))
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = {}),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 32.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(NabdSurface)
                .padding(horizontal = 28.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CircularProgressIndicator(color = NabdCoral, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
            Spacer(Modifier.height(14.dp))
            Text(
                text = statusText,
                color = NabdText,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
        }
    }
}

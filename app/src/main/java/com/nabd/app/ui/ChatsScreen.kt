package com.nabd.app.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Base64
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.ContextCompat
import com.google.firebase.firestore.FirebaseFirestoreException
import com.nabd.app.data.AuthorProfile
import com.nabd.app.data.CallType
import com.nabd.app.data.ChatMessageItem
import com.nabd.app.data.ChatSummary
import com.nabd.app.data.ContentSafetyFilter
import com.nabd.app.data.MediaCompressor
import com.nabd.app.data.NabdFirebaseRepository
import com.nabd.app.data.NabdRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun ChatsListScreen(
    chats: List<ChatSummary>,
    publicProfiles: Map<String, AuthorProfile>,
    followingIds: Set<String> = emptySet(),
    currentUserId: String = "",
    blockedIds: Set<String> = emptySet(),
    chatBlockedIds: Set<String> = emptySet(),
    firebaseRepository: NabdFirebaseRepository,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenChat: (ChatSummary) -> Unit,
    onStartChatWithProfile: (AuthorProfile) -> Unit,
    onShowMessage: (String) -> Unit = {},
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val s = LocalNabdStrings.current
    val scope = rememberCoroutineScope()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Primary, 1 = Requests
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchedAccounts by remember { mutableStateOf<List<AuthorProfile>>(emptyList()) }
    var isSearchingAccounts by remember { mutableStateOf(false) }
    var pendingDeleteChat by remember { mutableStateOf<ChatSummary?>(null) }
    var showGlobalWallpaperSheet by rememberSaveable { mutableStateOf(false) }
    var globalWallpaper by remember { mutableStateOf(ChatWallpaperStorage.loadGlobal(context)) }

    val cleanQuery = if (searchExpanded) searchQuery.trim().removePrefix("@").lowercase() else ""

    val visibleChats = remember(chats, blockedIds, chatBlockedIds) {
        chats.filter { it.otherUserId !in blockedIds }
    }
    val requestChats = remember(visibleChats, currentUserId, followingIds, chatBlockedIds) {
        visibleChats.filter {
            it.otherUserId !in chatBlockedIds && it.isRequestFor(currentUserId, followingIds)
        }
    }
    val primaryChats = remember(visibleChats, requestChats) {
        val reqIds = requestChats.mapTo(HashSet()) { it.id }
        visibleChats.filter { it.id !in reqIds }
    }
    val primaryUnreadCount = remember(primaryChats) { primaryChats.count { it.unread } }
    val requestUnreadCount = remember(requestChats) { requestChats.count { it.unread } }

    val activeSource = if (selectedTab == 1) requestChats else primaryChats
    val filteredChats = remember(activeSource, cleanQuery, publicProfiles) {
        if (cleanQuery.isBlank()) activeSource
        else activeSource.filter { chat ->
            val p = publicProfiles[chat.otherUserId]
            val name = p?.displayName?.takeIf { it.isNotBlank() } ?: chat.otherDisplayName
            val user = p?.username?.takeIf { it.isNotBlank() } ?: chat.otherUsername
            name.contains(cleanQuery, ignoreCase = true) ||
                user.contains(cleanQuery, ignoreCase = true) ||
                chat.lastMessagePreview.contains(cleanQuery, ignoreCase = true)
        }
    }

    LaunchedEffect(cleanQuery, blockedIds, currentUserId) {
        if (cleanQuery.isBlank()) {
            searchedAccounts = emptyList()
            isSearchingAccounts = false
            return@LaunchedEffect
        }
        isSearchingAccounts = true
        delay(220L)
        val localMatches = publicProfiles.values
            .filter { p ->
                p.id != currentUserId &&
                    p.id !in blockedIds &&
                    p.id != NabdRepository.OFFICIAL_ID &&
                    (p.username.contains(cleanQuery, ignoreCase = true) ||
                        p.displayName.contains(cleanQuery, ignoreCase = true))
            }
        firebaseRepository.searchAccounts(cleanQuery)
            .onSuccess { remote ->
                val combined = LinkedHashMap<String, AuthorProfile>()
                remote.forEach { p ->
                    if (p.id != currentUserId && p.id !in blockedIds && p.id != NabdRepository.OFFICIAL_ID) {
                        combined[p.id] = p
                    }
                }
                localMatches.forEach { combined.putIfAbsent(it.id, it) }
                searchedAccounts = combined.values.toList()
                isSearchingAccounts = false
            }
            .onFailure {
                searchedAccounts = localMatches
                isSearchingAccounts = false
            }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NabdBackground)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Polished DM Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(NabdSurface)
                    .border(1.dp, NabdOutline, CircleShape)
                    .testTag("chats_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = s.back,
                    tint = NabdText,
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = s.chatsTitle,
                color = NabdText,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = {
                    if (searchExpanded) {
                        searchExpanded = false
                        searchQuery = ""
                    } else {
                        searchExpanded = true
                    }
                },
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (searchExpanded) NabdCoral.copy(alpha = 0.16f) else NabdSurface)
                    .border(
                        1.dp,
                        if (searchExpanded) NabdCoral.copy(alpha = 0.5f) else NabdOutline,
                        CircleShape,
                    )
                    .testTag("chats_toggle_search_button"),
            ) {
                Icon(
                    imageVector = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                    contentDescription = if (searchExpanded) s.close else s.chatsSearchHint,
                    tint = if (searchExpanded) NabdCoral else NabdText,
                )
            }
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = onOpenSearch,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(NabdSurface)
                    .border(1.dp, NabdOutline, CircleShape)
                    .testTag("chats_new_search_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PersonSearch,
                    contentDescription = s.searchAccountsDesc,
                    tint = NabdText,
                )
            }
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = { showGlobalWallpaperSheet = true },
                modifier = Modifier
                    .clip(CircleShape)
                    .background(NabdSurface)
                    .border(1.dp, NabdOutline, CircleShape)
                    .testTag("chats_wallpaper_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Palette,
                    contentDescription = "تغيير خلفية المحادثة",
                    tint = NabdText,
                )
            }
        }

        // Expandable compact search field
        AnimatedVisibility(
            visible = searchExpanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it.take(40) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 10.dp)
                    .testTag("chats_search_input"),
                placeholder = {
                    Text(
                        text = s.chatsSearchHint,
                        color = NabdMuted,
                        fontSize = 13.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = NabdCoral,
                        modifier = Modifier.size(20.dp),
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = s.close,
                                tint = NabdMuted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {}),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NabdCoral,
                    unfocusedBorderColor = NabdOutline,
                    focusedTextColor = NabdText,
                    unfocusedTextColor = NabdText,
                    cursorColor = NabdCoral,
                    focusedContainerColor = NabdSurface,
                    unfocusedContainerColor = NabdSurface,
                ),
            )
        }

        // Primary / Requests segmented tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .padding(bottom = 10.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(NabdSurface)
                .border(1.dp, NabdOutline, RoundedCornerShape(16.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ChatSegmentTab(
                label = s.chatsTabPrimary,
                count = if (primaryUnreadCount > 0) primaryUnreadCount else primaryChats.size,
                highlightBadge = primaryUnreadCount > 0,
                selected = selectedTab == 0,
                tag = "chats_tab_primary",
                modifier = Modifier.weight(1f),
                onClick = { selectedTab = 0 },
            )
            ChatSegmentTab(
                label = s.chatsTabRequests,
                count = if (requestUnreadCount > 0) requestUnreadCount else requestChats.size,
                highlightBadge = requestUnreadCount > 0 || requestChats.isNotEmpty(),
                selected = selectedTab == 1,
                tag = "chats_tab_requests",
                modifier = Modifier.weight(1f),
                onClick = { selectedTab = 1 },
            )
        }

        val showEmptyRequests = selectedTab == 1 && cleanQuery.isBlank() && requestChats.isEmpty()
        val showEmptyPrimary = selectedTab == 0 && cleanQuery.isBlank() && primaryChats.isEmpty()
        if (showEmptyRequests) {
            EmptyChatPlaceholder(
                title = s.requestsEmptyTitle,
                subtitle = s.requestsEmptySub,
                actionLabel = null,
                onAction = {},
            )
        } else if (showEmptyPrimary) {
            EmptyChatPlaceholder(
                title = s.chatsEmptyPrimaryTitle,
                subtitle = s.chatsEmptyPrimarySub,
                actionLabel = s.searchAccountsDesc,
                onAction = onOpenSearch,
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (cleanQuery.isNotBlank()) {
                    if (isSearchingAccounts) {
                        item(key = "chats_searching_spinner") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    color = NabdCoral,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    } else if (searchedAccounts.isNotEmpty()) {
                        item(key = "chats_accounts_heading") {
                            Text(
                                text = s.searchTabAccounts,
                                color = NabdMuted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                        }
                        items(searchedAccounts, key = { "search_acc_${it.id}" }) { person ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(NabdSurface)
                                    .border(1.dp, NabdOutline, RoundedCornerShape(16.dp))
                                    .clickable { onStartChatWithProfile(person) }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                                    .testTag("chat_search_account_${person.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                NabdAvatar(
                                    displayName = person.displayName,
                                    photoUrl = person.photoUrl,
                                    size = 44.dp,
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = person.displayName,
                                        color = NabdText,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = lri("@${person.username}"),
                                        color = NabdMuted,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ChatBubbleOutline,
                                    contentDescription = s.messageAction,
                                    tint = NabdCoral,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }

                if (cleanQuery.isNotBlank() && filteredChats.isEmpty() && !isSearchingAccounts && searchedAccounts.isEmpty()) {
                    item(key = "chats_search_empty") {
                        Text(
                            text = s.chatsDirectEmptySearch,
                            color = NabdMuted,
                            fontSize = 13.5.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                        )
                    }
                }

                items(filteredChats, key = { it.id }) { chat ->
                    val peer = publicProfiles[chat.otherUserId]
                    val otherPhoto = peer?.photoUrl.orEmpty()
                    val displayName = peer?.displayName?.takeIf { it.isNotBlank() } ?: chat.otherDisplayName
                    val isRequest = selectedTab == 1
                    val isChatBlocked = chat.otherUserId in chatBlockedIds

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (chat.unread) NabdSurfaceHigh else NabdSurface)
                            .border(
                                1.dp,
                                if (chat.unread) NabdAlertRed.copy(alpha = 0.6f) else NabdOutline,
                                RoundedCornerShape(18.dp),
                            )
                            .clickable { onOpenChat(chat) }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("chat_item_${chat.id}"),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            NabdAvatar(
                                displayName = displayName,
                                photoUrl = otherPhoto,
                                size = 52.dp,
                                showRing = chat.unread,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = displayName,
                                        color = NabdText,
                                        fontSize = 15.sp,
                                        fontWeight = if (chat.unread) FontWeight.ExtraBold else FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = timeAgo(chat.updatedAt),
                                        color = if (chat.unread) NabdAlertRed else NabdMuted,
                                        fontSize = 11.sp,
                                        fontWeight = if (chat.unread) FontWeight.Bold else FontWeight.Normal,
                                    )
                                    if (chat.unread) {
                                        Spacer(Modifier.width(6.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(NabdAlertRed),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (isChatBlocked) Icons.Rounded.Block else Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = if (isChatBlocked) NabdCoral else NabdSuccess.copy(alpha = 0.85f),
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = if (isChatBlocked) {
                                            s.chatBlockedBanner
                                        } else {
                                            chat.lastMessagePreview.ifBlank { s.chatEncryptionBanner }
                                        },
                                        color = if (chat.unread) NabdText else NabdMuted,
                                        fontSize = 13.sp,
                                        fontWeight = if (chat.unread) FontWeight.Medium else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (!isRequest) {
                                IconButton(
                                    onClick = { pendingDeleteChat = chat },
                                    modifier = Modifier.testTag("delete_chat_${chat.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = s.chatDeleteTitle,
                                        tint = NabdMuted.copy(alpha = 0.8f),
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }
                        }

                        if (isRequest) {
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            firebaseRepository.acceptChatRequest(chat)
                                                .onSuccess {
                                                    selectedTab = 0
                                                    onShowMessage(s.requestAcceptedMsg)
                                                }
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = NabdCoral, contentColor = Color.White),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("req_accept_${chat.id}"),
                                ) {
                                    Text(s.requestAccept, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { pendingDeleteChat = chat },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("req_delete_${chat.id}"),
                                ) {
                                    Text(s.requestDelete, color = NabdText, fontSize = 12.sp, maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val target = peer ?: AuthorProfile(
                                            id = chat.otherUserId,
                                            displayName = chat.otherDisplayName,
                                            username = chat.otherUsername,
                                            bio = "",
                                            createdAt = 0L,
                                        )
                                        scope.launch {
                                            firebaseRepository.blockChatOnly(target)
                                                .onSuccess {
                                                    onShowMessage(s.chatBlockedOnlyMsg(target.username))
                                                }
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.height(48.dp).testTag("req_block_${chat.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Block,
                                        contentDescription = s.requestBlockChat,
                                        tint = NabdCoral,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDeleteChat?.let { targetChat ->
        AlertDialog(
            onDismissRequest = { pendingDeleteChat = null },
            containerColor = NabdSurface,
            titleContentColor = NabdText,
            title = { Text(s.chatDeleteTitle, fontWeight = FontWeight.Bold) },
            text = { Text(s.chatDeleteConfirmMsg, color = NabdMuted, fontSize = 13.5.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteChat = null
                        scope.launch {
                            firebaseRepository.deleteChatCompletely(targetChat)
                                .onSuccess { onShowMessage(s.chatDeletedMsg) }
                                .onFailure { onShowMessage(s.chatSendError) }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NabdCoral, contentColor = Color.White),
                ) { Text(s.delete, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteChat = null }) { Text(s.cancel, color = NabdText) }
            },
        )
    }

    if (showGlobalWallpaperSheet) {
        ChatWallpaperSheet(
            chatId = null,
            currentConfig = globalWallpaper,
            onConfigUpdated = { globalWallpaper = it },
            onShowMessage = onShowMessage,
            onDismiss = { showGlobalWallpaperSheet = false },
        )
    }
}

@Composable
private fun ChatSegmentTab(
    label: String,
    count: Int,
    selected: Boolean,
    tag: String,
    modifier: Modifier = Modifier,
    highlightBadge: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(if (selected) NabdSurfaceHigh else Color.Transparent)
            .clickable(onClick = onClick)
            .testTag(tag),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = if (selected) NabdText else NabdMuted,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
        if (count > 0) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = count.toString(),
                color = if (highlightBadge) Color.White else NabdMuted,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (highlightBadge) NabdAlertRed else NabdOutline)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun EmptyChatPlaceholder(
    title: String,
    subtitle: String,
    actionLabel: String?,
    onAction: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(NabdSurfaceHigh)
                .border(1.dp, NabdOutline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.ChatBubbleOutline,
                contentDescription = null,
                tint = NabdCoral,
                modifier = Modifier.size(38.dp),
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(text = title, color = NabdText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            color = NabdMuted,
            fontSize = 13.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
        )
        if (!actionLabel.isNullOrBlank()) {
            Spacer(Modifier.height(22.dp))
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NabdCoral, contentColor = Color.White),
                modifier = Modifier.height(48.dp).testTag("chats_empty_search_button"),
            ) {
                Text(text = actionLabel, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun ChatDetailScreen(
    chat: ChatSummary,
    otherPhotoUrl: String,
    currentUserId: String,
    isChatBlocked: Boolean = false,
    firebaseRepository: NabdFirebaseRepository,
    onBack: () -> Unit,
    onStartCall: (CallType) -> Unit,
    onShowMessage: (String) -> Unit,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val s = LocalNabdStrings.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var draft by rememberSaveable(chat.id) { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }
    var isSendingMedia by remember { mutableStateOf(false) }
    var sendingLabel by remember { mutableStateOf("") }
    var previewBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var openTimedMessage by remember { mutableStateOf<ChatMessageItem?>(null) }
    var loadError by remember(chat.id) { mutableStateOf<String?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }
    var confirmDeleteChat by remember { mutableStateOf(false) }
    var showWallpaperSheet by rememberSaveable(chat.id) { mutableStateOf(false) }
    var wallpaperConfig by remember(chat.id) {
        mutableStateOf(ChatWallpaperStorage.loadForChat(context, chat.id))
    }

    // Pending compressed photo waiting for Normal vs Timed selection
    var pendingCompressedPhoto by remember { mutableStateOf<Pair<ByteArray, Long>?>(null) }

    // Voice note recorder state
    var isRecording by remember { mutableStateOf(false) }
    var recordingSeconds by remember { mutableIntStateOf(0) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordingFile by remember { mutableStateOf<File?>(null) }
    var recordingStartMs by remember { mutableLongStateOf(0L) }

    fun cleanupRecorder(deleteFile: Boolean) {
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        isRecording = false
        recordingSeconds = 0
        if (deleteFile) {
            runCatching { recordingFile?.delete() }
            recordingFile = null
        }
    }

    fun startVoiceRecording() {
        runCatching {
            val outFile = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioEncodingBitRate(32_000)
            mr.setAudioSamplingRate(16_000)
            mr.setOutputFile(outFile.absolutePath)
            mr.prepare()
            mr.start()
            recordingFile = outFile
            recordingStartMs = System.currentTimeMillis()
            recordingSeconds = 0
            recorder = mr
            isRecording = true
        }.onFailure {
            cleanupRecorder(deleteFile = true)
            onShowMessage(s.voiceNoteSendError)
        }
    }

    fun finishAndSendVoiceRecording() {
        val file = recordingFile
        val durationMs = (System.currentTimeMillis() - recordingStartMs).coerceAtLeast(0L)
        cleanupRecorder(deleteFile = false)
        if (file == null || !file.isFile || durationMs < 600L) {
            runCatching { file?.delete() }
            onShowMessage(s.voiceNoteTooShort)
            return
        }
        isSendingMedia = true
        sendingLabel = s.voiceNoteSending
        scope.launch {
            val bytes = withContext(Dispatchers.IO) { runCatching { file.readBytes() }.getOrNull() }
            runCatching { file.delete() }
            if (bytes == null || bytes.isEmpty()) {
                onShowMessage(s.voiceNoteSendError)
            } else {
                firebaseRepository.sendEncryptedVoiceMessage(
                    chat = chat,
                    audioBytes = bytes,
                    durationMs = durationMs,
                    previewLabel = s.voiceNotePreviewLabel,
                ).onFailure { err ->
                    onShowMessage(err.message ?: s.voiceNoteSendError)
                }
            }
            isSendingMedia = false
            sendingLabel = ""
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) startVoiceRecording() else onShowMessage(s.voiceNotePermissionNeeded)
    }

    LaunchedEffect(isRecording) {
        while (isRecording) {
            delay(1000L)
            recordingSeconds++
            if (recordingSeconds >= 60) {
                finishAndSendVoiceRecording()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { cleanupRecorder(deleteFile = true) }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null && !isSendingMedia) {
            isSendingMedia = true
            sendingLabel = s.chatSendingPhoto
            scope.launch {
                val safety = withContext(Dispatchers.IO) {
                    ContentSafetyFilter.checkImageUri(context, uri)
                }
                if (!safety.allowed) {
                    onShowMessage(safety.reason.ifBlank { s.safetyBlockedGeneric })
                    isSendingMedia = false
                    sendingLabel = ""
                    return@launch
                }
                val compressed = withContext(Dispatchers.IO) {
                    runCatching { MediaCompressor.compressImageForChat(context, uri) }.getOrNull()
                }
                isSendingMedia = false
                sendingLabel = ""
                if (compressed == null || compressed.bytes.isEmpty()) {
                    onShowMessage(s.chatPhotoSendError)
                } else {
                    pendingCompressedPhoto = compressed.bytes to compressed.originalBytes
                }
            }
        }
    }

    val messagesFlow = remember(chat.id, currentUserId) {
        firebaseRepository.observeMessages(chat, currentUserId)
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                loadError = "تعذر تحديث الرسائل."
                emit(emptyList())
            }
    }
    val messages by messagesFlow.collectAsState(initial = null)

    LaunchedEffect(chat.id, chat.unread) {
        if (chat.unread) firebaseRepository.markChatRead(chat)
    }

    LaunchedEffect(messages?.size) {
        val count = messages?.size ?: 0
        if (count > 0) listState.animateScrollToItem(count - 1)
    }

    // Automatically purge any timed image whose countdown elapsed on either side
    LaunchedEffect(messages) {
        val now = System.currentTimeMillis()
        messages.orEmpty().forEach { msg ->
            if (msg.isTimedImage && !msg.expired && msg.openedAtMs > 0L) {
                val elapsedSec = (now - msg.openedAtMs) / 1000L
                if (elapsedSec >= msg.expiresAfterSec.coerceAtLeast(1)) {
                    firebaseRepository.expireAndDeleteTimedPhoto(chat, msg.id)
                }
            }
        }
    }

    val send: () -> Unit = {
        val text = draft.trim()
        if (text.isNotEmpty() && !isSending && !isChatBlocked) {
            val safety = ContentSafetyFilter.checkText(text)
            if (!safety.allowed) {
                onShowMessage(safety.reason)
            } else {
                isSending = true
                draft = ""
                scope.launch {
                    firebaseRepository.sendEncryptedMessage(chat, text)
                        .onFailure {
                            draft = text
                            onShowMessage(s.chatSendError)
                        }
                    isSending = false
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NabdBackground)
            .statusBarsPadding()
            .imePadding()
            .navigationBarsPadding(),
    ) {
        // Header with Audio, Video Call & Options Menu
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(NabdSurface)
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("chat_detail_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = s.back,
                    tint = NabdText,
                )
            }
            NabdAvatar(
                displayName = chat.otherDisplayName,
                photoUrl = otherPhotoUrl,
                size = 36.dp,
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f).padding(end = 4.dp)) {
                Text(
                    text = chat.otherDisplayName,
                    color = NabdText,
                    fontSize = 13.5.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = NabdSuccess,
                        modifier = Modifier.size(10.dp),
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = "@${chat.otherUsername}",
                        color = NabdSuccess,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(
                onClick = { if (!isChatBlocked) onStartCall(CallType.AUDIO) },
                enabled = !isChatBlocked,
                modifier = Modifier.testTag("chat_audio_call_button"),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(NabdSurfaceHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = s.callBadgeAudio,
                        tint = if (isChatBlocked) NabdMuted else NabdSuccess,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
            IconButton(
                onClick = { if (!isChatBlocked) onStartCall(CallType.VIDEO) },
                enabled = !isChatBlocked,
                modifier = Modifier.testTag("chat_video_call_button"),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(NabdSurfaceHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Videocam,
                        contentDescription = s.callBadgeVideo,
                        tint = if (isChatBlocked) NabdMuted else NabdCoral,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("chat_options_menu_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = s.chatMenuDesc,
                        tint = NabdText,
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = NabdSurfaceHigh,
                ) {
                    DropdownMenuItem(
                        text = { Text("تغيير خلفية المحادثة", color = NabdText) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Palette, contentDescription = null, tint = NabdCoral)
                        },
                        modifier = Modifier.testTag("chat_menu_wallpaper"),
                        onClick = {
                            menuExpanded = false
                            showWallpaperSheet = true
                        },
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = if (isChatBlocked) s.chatUnblockOnlyAction else s.chatBlockOnlyAction,
                                color = NabdText,
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Rounded.Block, contentDescription = null, tint = NabdCoral)
                        },
                        onClick = {
                            menuExpanded = false
                            val peerProfile = AuthorProfile(
                                id = chat.otherUserId,
                                displayName = chat.otherDisplayName,
                                username = chat.otherUsername,
                                bio = "",
                                createdAt = 0L,
                            )
                            scope.launch {
                                if (isChatBlocked) {
                                    firebaseRepository.unblockChatOnly(chat.otherUserId)
                                        .onSuccess { onShowMessage(s.chatUnblockedOnlyMsg(chat.otherUsername)) }
                                } else {
                                    firebaseRepository.blockChatOnly(peerProfile)
                                        .onSuccess { onShowMessage(s.chatBlockedOnlyMsg(chat.otherUsername)) }
                                }
                            }
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(s.chatDeleteTitle, color = NabdCoral) },
                        leadingIcon = {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = NabdCoral)
                        },
                        onClick = {
                            menuExpanded = false
                            confirmDeleteChat = true
                        },
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            ChatWallpaperBackdrop(
                config = wallpaperConfig,
                modifier = Modifier.matchParentSize(),
            )
            Column(modifier = Modifier.fillMaxSize()) {
                // Clean encryption notice (no Google servers wording)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (wallpaperConfig.isCustomized) Color.Black.copy(alpha = 0.52f)
                            else NabdSurface,
                        )
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = NabdSuccess,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = s.chatEncryptionBanner,
                        color = if (wallpaperConfig.isCustomized) Color.White.copy(alpha = 0.85f) else NabdMuted,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                    )
                }

                // Messages list
                val currentMessages = messages
                when {
                    loadError != null -> {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(text = loadError.orEmpty(), color = NabdCoral, fontSize = 14.sp)
                        }
                    }
                    currentMessages == null -> {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = NabdCoral, strokeWidth = 2.5.dp)
                        }
                    }
                    currentMessages.isEmpty() -> {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "أرسل أول رسالة مشفّرة إلى ${chat.otherDisplayName}",
                                color = if (wallpaperConfig.isCustomized) Color.White.copy(alpha = 0.85f) else NabdMuted,
                                fontSize = 13.sp,
                            )
                        }
                    }
                    else -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(currentMessages, key = { it.id }) { msg ->
                                ChatBubble(
                                    message = msg,
                                    isMine = msg.senderId == currentUserId,
                                    onImageClick = { bmp -> previewBitmap = bmp },
                                    onTimedImageClick = {
                                        if (!msg.expired) openTimedMessage = msg
                                    },
                                    onDelete = {
                                        scope.launch {
                                            firebaseRepository.deleteMessage(chat.id, msg.id)
                                                .onFailure { onShowMessage("تعذر حذف الرسالة.") }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isSendingMedia) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NabdSurfaceHigh)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator(color = NabdCoral, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = sendingLabel.ifBlank { s.chatSendingPhoto },
                    color = NabdText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        // Composer or chat-blocked notice
        if (isChatBlocked) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NabdSurface)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.Block, contentDescription = null, tint = NabdCoral, modifier = Modifier.size(18.dp))
                Text(
                    text = s.chatBlockedBanner,
                    color = NabdMuted,
                    fontSize = 12.5.sp,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = {
                        scope.launch {
                            firebaseRepository.unblockChatOnly(chat.otherUserId)
                                .onSuccess { onShowMessage(s.chatUnblockedOnlyMsg(chat.otherUsername)) }
                        }
                    },
                ) {
                    Text(s.chatUnblockOnlyAction, color = NabdCoral, fontWeight = FontWeight.Bold)
                }
            }
        } else if (isRecording) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NabdSurface)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { cleanupRecorder(deleteFile = true) },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(NabdSurfaceHigh),
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = s.voiceNoteCancelDesc, tint = NabdCoral)
                }
                Spacer(Modifier.width(10.dp))
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(NabdCoral.copy(alpha = 0.14f))
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(NabdCoral))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = s.voiceNoteRecording(String.format(java.util.Locale.US, "%02d:%02d", recordingSeconds / 60, recordingSeconds % 60)),
                        color = NabdText,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.width(10.dp))
                IconButton(
                    onClick = { finishAndSendVoiceRecording() },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(NabdCoral)
                        .testTag("chat_voice_send_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = s.voiceNoteSendDesc, tint = Color.White)
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NabdSurface)
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        if (!isSendingMedia) {
                            runCatching {
                                imagePicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            }.onFailure { onShowMessage(s.chatPhotoSendError) }
                        }
                    },
                    enabled = !isSendingMedia,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(NabdSurfaceHigh)
                        .testTag("chat_attach_photo_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Image,
                        contentDescription = s.chatPickPhotoDesc,
                        tint = NabdCoral,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(1000) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_message_input"),
                    placeholder = {
                        Text(text = "اكتب رسالة مشفّرة…", color = NabdMuted, fontSize = 14.sp)
                    },
                    maxLines = 4,
                    shape = RoundedCornerShape(22.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { send() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NabdCoral,
                        unfocusedBorderColor = NabdOutline,
                        focusedTextColor = NabdText,
                        unfocusedTextColor = NabdText,
                        cursorColor = NabdCoral,
                        focusedContainerColor = NabdSurfaceHigh,
                        unfocusedContainerColor = NabdSurfaceHigh,
                    ),
                )
                Spacer(Modifier.width(6.dp))
                if (draft.isBlank()) {
                    IconButton(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO,
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) startVoiceRecording()
                            else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        enabled = !isSendingMedia,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(NabdSurfaceHigh)
                            .testTag("chat_record_voice_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = s.voiceNoteRecordDesc,
                            tint = NabdCoral,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                } else {
                    IconButton(
                        onClick = send,
                        enabled = !isSending,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(NabdCoral)
                            .testTag("chat_send_button"),
                    ) {
                        if (isSending) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "إرسال",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    // Normal vs Timed photo mode sheet
    pendingCompressedPhoto?.let { (bytes, originalBytes) ->
        AlertDialog(
            onDismissRequest = { pendingCompressedPhoto = null },
            containerColor = NabdSurface,
            titleContentColor = NabdText,
            title = { Text(s.photoSendModeTitle, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(NabdSurfaceHigh)
                            .clickable {
                                pendingCompressedPhoto = null
                                isSendingMedia = true
                                sendingLabel = s.chatSendingPhoto
                                scope.launch {
                                    firebaseRepository.sendEncryptedImageMessage(
                                        chat = chat,
                                        jpegBytes = bytes,
                                        previewLabel = s.chatPhotoPreviewLabel,
                                    ).onSuccess {
                                        if (originalBytes > 5L * 1024 * 1024) {
                                            onShowMessage(
                                                s.chatPhotoCompressedMsg(
                                                    MediaCompressor.formatMb(originalBytes),
                                                    "${(bytes.size / 1024).coerceAtLeast(1)} KB",
                                                ),
                                            )
                                        }
                                    }.onFailure { onShowMessage(s.chatPhotoSendError) }
                                    isSendingMedia = false
                                    sendingLabel = ""
                                }
                            }
                            .padding(14.dp)
                            .testTag("send_photo_normal_option"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, tint = NabdSuccess)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(s.photoSendNormal, color = NabdText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(s.photoSendNormalSub, color = NabdMuted, fontSize = 11.5.sp)
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(NabdCoral.copy(alpha = 0.12f))
                            .border(1.dp, NabdCoral.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .padding(14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Timer, contentDescription = null, tint = NabdCoral)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(s.photoSendTimed, color = NabdText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(s.photoSendTimedSub, color = NabdMuted, fontSize = 11.sp)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(5, 10, 30).forEach { seconds ->
                                Button(
                                    onClick = {
                                        pendingCompressedPhoto = null
                                        isSendingMedia = true
                                        sendingLabel = s.chatSendingPhoto
                                        scope.launch {
                                            firebaseRepository.sendTimedPhotoMessage(
                                                chat = chat,
                                                jpegBytes = bytes,
                                                expiresAfterSec = seconds,
                                                previewLabel = s.timedPhotoPreviewLabel,
                                            ).onFailure { onShowMessage(s.chatPhotoSendError) }
                                            isSendingMedia = false
                                            sendingLabel = ""
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = NabdCoral, contentColor = Color.White),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("send_photo_timed_${seconds}s"),
                                ) {
                                    Text(s.timedPhotoSeconds(seconds), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCompressedPhoto = null }) { Text(s.cancel, color = NabdText) }
            },
            confirmButton = {},
        )
    }

    if (showWallpaperSheet) {
        ChatWallpaperSheet(
            chatId = chat.id,
            currentConfig = wallpaperConfig,
            onConfigUpdated = { wallpaperConfig = it },
            onShowMessage = onShowMessage,
            onDismiss = { showWallpaperSheet = false },
        )
    }

    if (confirmDeleteChat) {
        AlertDialog(
            onDismissRequest = { confirmDeleteChat = false },
            containerColor = NabdSurface,
            titleContentColor = NabdText,
            title = { Text(s.chatDeleteTitle, fontWeight = FontWeight.Bold) },
            text = { Text(s.chatDeleteConfirmMsg, color = NabdMuted, fontSize = 13.5.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDeleteChat = false
                        scope.launch {
                            firebaseRepository.deleteChatCompletely(chat)
                                .onSuccess {
                                    onShowMessage(s.chatDeletedMsg)
                                    onBack()
                                }
                                .onFailure { onShowMessage(s.chatSendError) }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NabdCoral, contentColor = Color.White),
                ) { Text(s.delete, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteChat = false }) { Text(s.cancel, color = NabdText) }
            },
        )
    }

    // Normal full-screen photo preview
    val openBitmap = previewBitmap
    if (openBitmap != null) {
        Dialog(
            onDismissRequest = { previewBitmap = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f))
                    .clickable { previewBitmap = null }
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                Image(
                    bitmap = openBitmap,
                    contentDescription = s.chatPhotoPreviewLabel,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                )
                IconButton(
                    onClick = { previewBitmap = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(14.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f)),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = s.close, tint = Color.White)
                }
            }
        }
    }

    // Timed self-destructing photo viewer with FLAG_SECURE screenshot blocking
    openTimedMessage?.let { timedMsg ->
        TimedPhotoViewerDialog(
            message = timedMsg,
            isRecipient = timedMsg.senderId != currentUserId,
            onMarkOpened = {
                firebaseRepository.markTimedPhotoOpened(chat, timedMsg.id)
            },
            onExpireAndDelete = {
                openTimedMessage = null
                scope.launch {
                    firebaseRepository.expireAndDeleteTimedPhoto(chat, timedMsg.id)
                }
            },
            onDismiss = {
                val shouldWipeOnClose = timedMsg.senderId != currentUserId && timedMsg.openedAtMs > 0L
                openTimedMessage = null
                if (shouldWipeOnClose) {
                    scope.launch {
                        firebaseRepository.expireAndDeleteTimedPhoto(chat, timedMsg.id)
                    }
                }
            },
        )
    }
}

@Composable
private fun TimedPhotoViewerDialog(
    message: ChatMessageItem,
    isRecipient: Boolean,
    onMarkOpened: suspend () -> Result<Long>,
    onExpireAndDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val s = LocalNabdStrings.current
    val context = LocalContext.current
    val view = LocalView.current

    val bitmap = remember(message.id, message.text) {
        runCatching {
            val bytes = Base64.decode(message.text, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }

    var localOpenedAt by remember(message.id) { mutableLongStateOf(message.openedAtMs) }
    var remainingSec by remember(message.id, message.expiresAfterSec) {
        mutableIntStateOf(message.expiresAfterSec.coerceAtLeast(5))
    }

    // Start countdown strictly when the recipient opens the photo
    LaunchedEffect(message.id, isRecipient) {
        if (isRecipient && localOpenedAt == 0L) {
            onMarkOpened().onSuccess { ts -> localOpenedAt = ts }
                .onFailure { localOpenedAt = System.currentTimeMillis() }
        }
        val activeStart = if (isRecipient && localOpenedAt == 0L) System.currentTimeMillis() else localOpenedAt
        if (activeStart > 0L) {
            while (true) {
                val elapsed = ((System.currentTimeMillis() - activeStart) / 1000L).toInt()
                val left = message.expiresAfterSec.coerceAtLeast(5) - elapsed
                if (left <= 0) {
                    onExpireAndDelete()
                    break
                }
                remainingSec = left
                delay(250L)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        val activityWindow = remember(context) { context.findActivity()?.window }

        DisposableEffect(dialogWindow, activityWindow) {
            val hadActivityFlag = ((activityWindow?.attributes?.flags ?: 0) and WindowManager.LayoutParams.FLAG_SECURE) != 0
            val hadDialogFlag = ((dialogWindow?.attributes?.flags ?: 0) and WindowManager.LayoutParams.FLAG_SECURE) != 0
            activityWindow?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            dialogWindow?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            onDispose {
                if (!hadActivityFlag) activityWindow?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                if (!hadDialogFlag) dialogWindow?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = s.timedPhotoPreviewLabel,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(12.dp),
                )
            } else {
                Text(
                    text = s.timedPhotoExpiredLabel,
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(NabdCoral.copy(alpha = 0.88f))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Timer, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = s.timedPhotoRemainingSec(remainingSec),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.65f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = NabdSuccess, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(text = s.timedPhotoSecureBadge, color = Color.White, fontSize = 10.5.sp)
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f)),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = s.close, tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessageItem,
    isMine: Boolean,
    onImageClick: (ImageBitmap) -> Unit,
    onTimedImageClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val s = LocalNabdStrings.current
    val decodedBitmap = remember(message.id, message.messageType, message.text) {
        if (message.isImage && !message.expired) {
            runCatching {
                val bytes = Base64.decode(message.text, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        } else null
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (isMine) {
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_msg_${message.id}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "حذف الرسالة",
                    tint = NabdMuted.copy(alpha = 0.65f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Column(
            modifier = Modifier
                .widthIn(max = 280.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = if (isMine) 18.dp else 4.dp,
                        bottomEnd = if (isMine) 4.dp else 18.dp,
                    ),
                )
                .background(if (isMine) NabdCoral else NabdSurfaceHigh)
                .padding(
                    horizontal = if (decodedBitmap != null) 6.dp else 14.dp,
                    vertical = if (decodedBitmap != null) 6.dp else 10.dp,
                ),
        ) {
            val bubbleFg = if (isMine) Color.White else NabdText
            when {
                message.isTimedImage -> {
                    Row(
                        modifier = Modifier
                            .clickable(enabled = !message.expired, onClick = onTimedImageClick)
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = null,
                            tint = bubbleFg,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when {
                                message.expired -> s.timedPhotoExpiredLabel
                                isMine -> "${s.timedPhotoSentWaiting} (${s.timedPhotoSeconds(message.expiresAfterSec.coerceAtLeast(5))})"
                                else -> s.timedPhotoTapToView
                            },
                            color = bubbleFg,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                message.isVoice -> {
                    VoiceNoteBubbleContent(
                        message = message,
                        foreground = bubbleFg,
                    )
                }
                decodedBitmap != null -> {
                    Image(
                        bitmap = decodedBitmap,
                        contentDescription = s.chatPhotoPreviewLabel,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 260.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onImageClick(decodedBitmap) },
                    )
                }
                else -> {
                    Text(
                        text = if (message.isImage) s.chatPhotoPreviewLabel else message.text,
                        color = bubbleFg,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = if (decodedBitmap != null) Modifier.padding(horizontal = 6.dp, vertical = 2.dp) else Modifier,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = bubbleFg.copy(alpha = 0.65f),
                    modifier = Modifier.size(10.dp),
                )
                Text(
                    text = timeAgo(message.createdAt),
                    color = bubbleFg.copy(alpha = 0.7f),
                    fontSize = 10.sp,
                )
            }
        }
    }
}

@Composable
private fun VoiceNoteBubbleContent(
    message: ChatMessageItem,
    foreground: Color,
) {
    val context = LocalContext.current
    val s = LocalNabdStrings.current
    var isPlaying by remember(message.id) { mutableStateOf(false) }
    var mediaPlayer by remember(message.id) { mutableStateOf<MediaPlayer?>(null) }

    fun stopPlayer() {
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        isPlaying = false
    }

    DisposableEffect(message.id) {
        onDispose { stopPlayer() }
    }

    val secs = ((message.durationMs / 1000L).toInt()).coerceAtLeast(1)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 2.dp),
    ) {
        IconButton(
            onClick = {
                if (isPlaying) {
                    stopPlayer()
                } else {
                    runCatching {
                        val bytes = Base64.decode(message.text, Base64.DEFAULT)
                        val tmp = File(context.cacheDir, "play_${message.id}.m4a")
                        tmp.writeBytes(bytes)
                        val mp = MediaPlayer().apply {
                            setDataSource(tmp.absolutePath)
                            setOnCompletionListener {
                                stopPlayer()
                                runCatching { tmp.delete() }
                            }
                            prepare()
                            start()
                        }
                        mediaPlayer = mp
                        isPlaying = true
                    }.onFailure { stopPlayer() }
                }
            },
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(foreground.copy(alpha = 0.18f)),
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) s.voiceNotePauseDesc else s.voiceNotePlayDesc,
                tint = foreground,
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = Icons.Rounded.GraphicEq,
            contentDescription = null,
            tint = foreground.copy(alpha = 0.85f),
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = String.format(java.util.Locale.US, "%02d:%02d", secs / 60, secs % 60),
            color = foreground,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

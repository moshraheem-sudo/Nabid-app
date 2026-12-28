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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nabd.app.data.AuthorProfile
import com.nabd.app.data.ChatSummary
import com.nabd.app.data.NotificationItem

@Composable
fun NotificationsScreen(
    notifications: List<NotificationItem>,
    unreadChats: List<ChatSummary>,
    publicProfiles: Map<String, AuthorProfile>,
    onBack: () -> Unit,
    onMarkAllRead: () -> Unit,
    onOpenNotification: (NotificationItem) -> Unit,
    onDeleteNotification: (NotificationItem) -> Unit,
    onOpenChat: (ChatSummary) -> Unit,
) {
    BackHandler(onBack = onBack)
    val s = LocalNabdStrings.current
    val unreadNotifCount = notifications.count { !it.read }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NabdBackground)
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(NabdSurfaceHigh)
                    .testTag("notifications_back_button"),
            ) {
                Icon(NabdIcons.ArrowBack, contentDescription = s.back, tint = NabdText, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = s.notificationsTitle,
                color = NabdText,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (unreadNotifCount > 0) {
                TextButton(
                    onClick = onMarkAllRead,
                    modifier = Modifier.testTag("notifications_mark_all_read"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DoneAll,
                        contentDescription = null,
                        tint = NabdCoral,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = s.notificationsMarkAllRead,
                        color = NabdCoral,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }

        if (notifications.isEmpty() && unreadChats.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 36.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(NabdSurfaceHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsNone,
                            contentDescription = null,
                            tint = NabdMuted,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = s.notificationsEmpty,
                        color = NabdText,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = s.notificationsEmptySub,
                        color = NabdMuted,
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (unreadChats.isNotEmpty()) {
                    item(key = "unread_messages_banner") {
                        UnreadMessagesBanner(
                            unreadChats = unreadChats,
                            publicProfiles = publicProfiles,
                            onOpenChat = onOpenChat,
                        )
                    }
                }
                items(notifications, key = { it.id }) { item ->
                    val profile = publicProfiles[item.actorId]
                    val actorPhoto = profile?.photoUrl.orEmpty()
                    val actorDisplayName = profile?.displayName?.takeIf { it.isNotBlank() } ?: item.actorName
                    NotificationRow(
                        item = item,
                        actorDisplayName = actorDisplayName,
                        actorPhotoUrl = actorPhoto,
                        onClick = { onOpenNotification(item) },
                        onDelete = { onDeleteNotification(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun UnreadMessagesBanner(
    unreadChats: List<ChatSummary>,
    publicProfiles: Map<String, AuthorProfile>,
    onOpenChat: (ChatSummary) -> Unit,
) {
    val s = LocalNabdStrings.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(NabdAlertRed.copy(alpha = 0.12f))
            .border(1.dp, NabdAlertRed.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.ChatBubbleOutline,
                contentDescription = null,
                tint = NabdAlertRed,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = s.notificationsUnreadMessages(unreadChats.size),
                color = NabdText,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        unreadChats.take(4).forEach { chat ->
            val photoUrl = publicProfiles[chat.otherUserId]?.photoUrl.orEmpty()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(NabdSurface)
                    .clickable { onOpenChat(chat) }
                    .padding(horizontal = 10.dp, vertical = 9.dp)
                    .testTag("notif_unread_chat_${chat.id}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NabdAvatar(
                    displayName = chat.otherDisplayName,
                    photoUrl = photoUrl,
                    size = 36.dp,
                    fontSize = 14.sp,
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = chat.otherDisplayName,
                        color = NabdText,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (chat.lastMessagePreview.isNotBlank()) {
                        Text(
                            text = chat.lastMessagePreview,
                            color = NabdMuted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(NabdAlertRed),
                )
            }
        }
    }
}

@Composable
private fun NotificationRow(
    item: NotificationItem,
    actorDisplayName: String,
    actorPhotoUrl: String,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val s = LocalNabdStrings.current
    val (badgeIcon, badgeColor, actionLabel) = when (item.type) {
        "LIKE" -> Triple(Icons.Rounded.Favorite, NabdCoral, s.notifLikedPost)
        "COMMENT" -> Triple(Icons.Rounded.ChatBubble, Color(0xFFF59E0B), s.notifCommentedPost)
        "FOLLOW" -> Triple(Icons.Rounded.PersonAdd, NabdSuccess, s.notifFollowedYou)
        else -> Triple(Icons.Rounded.PlayArrow, NabdCoral, s.notifNewVideo)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (!item.read) NabdSurfaceHigh else NabdSurface)
            .border(
                width = 1.dp,
                color = if (!item.read) NabdAlertRed.copy(alpha = 0.55f) else NabdOutline,
                shape = RoundedCornerShape(18.dp),
            )
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 4.dp, top = 11.dp, bottom = 11.dp)
            .testTag("notification_row_${item.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(46.dp)) {
            NabdAvatar(
                displayName = actorDisplayName,
                photoUrl = actorPhotoUrl,
                size = 44.dp,
                fontSize = 16.sp,
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(badgeColor)
                    .border(1.5.dp, NabdSurface, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = badgeIcon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(11.dp),
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            val headline = androidx.compose.ui.text.buildAnnotatedString {
                pushStyle(androidx.compose.ui.text.SpanStyle(color = NabdText, fontWeight = FontWeight.Bold))
                append(actorDisplayName)
                pop()
                append(" ")
                pushStyle(
                    androidx.compose.ui.text.SpanStyle(
                        color = NabdText.copy(alpha = 0.85f),
                        fontWeight = FontWeight.Normal,
                    ),
                )
                append(actionLabel)
                pop()
            }
            Text(
                text = headline,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            val detail = item.preview.ifBlank { item.videoTitle }
            if (detail.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = detail,
                    color = NabdMuted,
                    fontSize = 12.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 17.sp,
                )
            }

            Spacer(Modifier.height(3.dp))
            Text(
                text = timeAgo(item.createdAt),
                color = NabdMuted,
                fontSize = 11.sp,
                maxLines = 1,
            )
        }

        if (!item.read) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(NabdAlertRed),
            )
        }

        IconButton(
            onClick = onDelete,
            modifier = Modifier.testTag("delete_notification_${item.id}"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = s.delete,
                tint = NabdMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

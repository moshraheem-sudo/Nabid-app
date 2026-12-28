package com.nabd.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nabd.app.data.Account
import com.nabd.app.data.AuthorProfile
import com.nabd.app.data.Comment
import com.nabd.app.data.MAX_REPLY_WORDS
import com.nabd.app.data.NabdRepository
import com.nabd.app.data.VideoItem
import com.nabd.app.data.countWords

private data class CommentThread(
    val parent: Comment,
    val replies: List<Comment>,
)

@Composable
fun CommentsSheet(
    item: VideoItem,
    comments: List<Comment>,
    currentUser: Account?,
    publicProfiles: Map<String, AuthorProfile> = emptyMap(),
    onAddComment: (text: String, replyTo: Comment?, onDone: (String?) -> Unit) -> Unit,
    onDeleteComment: (Comment) -> Unit,
    onLoginClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(onBack = onDismiss)
    val s = LocalNabdStrings.current
    var draft by rememberSaveable(item.id) { mutableStateOf("") }
    var error by rememberSaveable(item.id) { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    var replyingTo by remember(item.id) { mutableStateOf<Comment?>(null) }
    var expandedThreadIds by remember(item.id) { mutableStateOf<Set<String>>(emptySet()) }

    val threads = remember(comments) {
        val byId = comments.associateBy { it.id }
        val topLevel = mutableListOf<Comment>()
        val repliesMap = linkedMapOf<String, MutableList<Comment>>()
        comments.forEach { c ->
            val parentId = c.parentCommentId
            if (parentId.isBlank() || parentId !in byId) {
                topLevel.add(c)
            } else {
                // Flatten nested replies under the root thread parent for clean TikTok/IG style
                var rootId = parentId
                var guard = 0
                while (guard < 5) {
                    val p = byId[rootId] ?: break
                    if (p.parentCommentId.isNotBlank() && p.parentCommentId in byId) {
                        rootId = p.parentCommentId
                        guard++
                    } else break
                }
                repliesMap.getOrPut(rootId) { mutableListOf() }.add(c)
            }
        }
        topLevel.map { parent ->
            CommentThread(
                parent = parent,
                replies = repliesMap[parent.id].orEmpty().sortedBy { it.createdAt },
            )
        }
    }

    val wordCount = remember(draft) { countWords(draft) }
    val isReplyMode = replyingTo != null
    val isOverWordLimit = isReplyMode && wordCount > MAX_REPLY_WORDS
    val canSend = draft.isNotBlank() && !sending && !isOverWordLimit

    val send: () -> Unit = {
        val text = draft.trim()
        if (isReplyMode && countWords(text) > MAX_REPLY_WORDS) {
            error = "الرد يجب ألا يتجاوز $MAX_REPLY_WORDS كلمة."
        } else if (text.isNotEmpty() && !sending) {
            val target = replyingTo
            sending = true
            onAddComment(text, target) { result ->
                sending = false
                if (result == null) {
                    if (target != null) {
                        val rootId = target.parentCommentId.ifBlank { target.id }
                        expandedThreadIds = expandedThreadIds + rootId
                    }
                    draft = ""
                    error = null
                    replyingTo = null
                } else {
                    error = result
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.58f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 10.dp)
            .padding(top = 24.dp, bottom = 14.dp),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = 580.dp)
                .shadow(24.dp, RoundedCornerShape(28.dp))
                .clip(RoundedCornerShape(28.dp))
                .background(NabdSurface)
                .border(1.dp, NabdOutline, RoundedCornerShape(28.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .testTag("comments_card"),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 40.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(NabdText.copy(alpha = 0.22f)),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = s.comments,
                    color = NabdText,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
                if (comments.isNotEmpty()) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = formatCount(comments.size),
                        color = NabdMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("comments_close_button"),
                ) {
                    Icon(
                        imageVector = NabdIcons.Close,
                        contentDescription = s.close,
                        tint = NabdText.copy(alpha = 0.8f),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Text(
                text = item.title,
                color = NabdMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 20.dp),
            )

            if (threads.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .padding(horizontal = 28.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = NabdIcons.Comment,
                        contentDescription = null,
                        tint = NabdMuted.copy(alpha = 0.6f),
                        modifier = Modifier.size(34.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "لا توجد تعليقات بعد",
                        color = NabdText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "كن أول من يعلّق على هذا الفيديو.",
                        color = NabdMuted,
                        fontSize = 12.5.sp,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .padding(top = 8.dp),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        bottom = 10.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(threads, key = { it.parent.id }) { thread ->
                        val parent = thread.parent
                        val resolvedProfile = publicProfiles[parent.userId]
                        val resolvedPhotoUrl = resolvedProfile?.photoUrl?.takeIf { it.isNotBlank() }
                            ?: if (currentUser?.id == parent.userId) currentUser.photoUrl else ""
                        val resolvedDisplayName = resolvedProfile?.displayName?.takeIf { it.isNotBlank() }
                            ?: parent.authorName
                        val isOfficial = parent.userId == NabdRepository.OFFICIAL_ID ||
                            resolvedProfile?.isOfficial == true

                        Column(modifier = Modifier.fillMaxWidth()) {
                            CommentRow(
                                comment = parent,
                                displayName = resolvedDisplayName,
                                photoUrl = resolvedPhotoUrl,
                                isOfficial = isOfficial,
                                isReply = false,
                                canDelete = currentUser?.id == parent.userId,
                                canReply = currentUser != null,
                                onReply = {
                                    replyingTo = parent
                                    error = null
                                },
                                onDelete = { onDeleteComment(parent) },
                            )

                            if (thread.replies.isNotEmpty()) {
                                val expanded = parent.id in expandedThreadIds
                                val visibleReplies = if (thread.replies.size <= 2 || expanded) {
                                    thread.replies
                                } else {
                                    thread.replies.take(2)
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 24.dp, top = 6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(2.dp)
                                            .height(14.dp)
                                            .background(NabdOutline),
                                    )
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 30.dp)
                                        .border(
                                            width = 0.dp,
                                            color = Color.Transparent,
                                        ),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    visibleReplies.forEach { reply ->
                                        val rProf = publicProfiles[reply.userId]
                                        val rPhoto = rProf?.photoUrl?.takeIf { it.isNotBlank() }
                                            ?: if (currentUser?.id == reply.userId) currentUser.photoUrl else ""
                                        val rName = rProf?.displayName?.takeIf { it.isNotBlank() }
                                            ?: reply.authorName
                                        val rOfficial = reply.userId == NabdRepository.OFFICIAL_ID ||
                                            rProf?.isOfficial == true
                                        Row(modifier = Modifier.fillMaxWidth()) {
                                            Box(
                                                modifier = Modifier
                                                    .padding(top = 8.dp, end = 8.dp)
                                                    .width(2.dp)
                                                    .height(28.dp)
                                                    .clip(CircleShape)
                                                    .background(NabdCoral.copy(alpha = 0.35f)),
                                            )
                                            CommentRow(
                                                comment = reply,
                                                displayName = rName,
                                                photoUrl = rPhoto,
                                                isOfficial = rOfficial,
                                                isReply = true,
                                                canDelete = currentUser?.id == reply.userId,
                                                canReply = currentUser != null,
                                                onReply = {
                                                    replyingTo = reply
                                                    error = null
                                                },
                                                onDelete = { onDeleteComment(reply) },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }

                                    if (thread.replies.size > 2) {
                                        Row(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable {
                                                    expandedThreadIds = if (expanded) {
                                                        expandedThreadIds - parent.id
                                                    } else {
                                                        expandedThreadIds + parent.id
                                                    }
                                                }
                                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                                .testTag("toggle_replies_${parent.id}"),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                                contentDescription = null,
                                                tint = NabdCoral,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = if (expanded) "إخفاء الردود" else "عرض كل الردود (${thread.replies.size})",
                                                color = NabdCoral,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(NabdOutline),
            )

            if (currentUser == null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "سجّل الدخول لتتمكن من التعليق.",
                        color = NabdMuted,
                        fontSize = 13.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onLoginClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("comments_login_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NabdCoral,
                            contentColor = Color.White,
                        ),
                    ) {
                        Text(text = "تسجيل الدخول", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 12.dp, top = 8.dp, bottom = 12.dp),
                ) {
                    val activeReplyTarget = replyingTo
                    if (activeReplyTarget != null) {
                        val targetLabel = activeReplyTarget.authorUsername.takeIf { it.isNotBlank() }
                            ?.let { lri("@$it") }
                            ?: activeReplyTarget.authorName
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(NabdSurfaceHigh)
                                .border(1.dp, NabdCoral.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("replying_to_banner"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Reply,
                                contentDescription = null,
                                tint = NabdCoral,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "الرد على $targetLabel",
                                color = NabdText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = lri("$wordCount/$MAX_REPLY_WORDS"),
                                color = if (isOverWordLimit) NabdCoral else NabdMuted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.testTag("reply_word_counter"),
                            )
                            Spacer(Modifier.width(4.dp))
                            IconButton(
                                onClick = {
                                    replyingTo = null
                                    error = null
                                },
                                modifier = Modifier.testTag("cancel_reply_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "إلغاء الرد",
                                    tint = NabdMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }

                    if (isOverWordLimit) {
                        Text(
                            text = "الحد الأقصى للرد هو $MAX_REPLY_WORDS كلمة.",
                            color = NabdCoral,
                            fontSize = 11.5.sp,
                            modifier = Modifier.padding(start = 6.dp, bottom = 5.dp),
                        )
                    } else error?.let { message ->
                        Text(
                            text = message,
                            color = NabdCoral,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(start = 6.dp, bottom = 6.dp),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val myPhotoUrl = currentUser.photoUrl.ifBlank {
                            publicProfiles[currentUser.id]?.photoUrl.orEmpty()
                        }
                        NabdAvatar(
                            displayName = currentUser.displayName,
                            photoUrl = myPhotoUrl,
                            size = 36.dp,
                            fontSize = 14.sp,
                            isOfficial = currentUser.id == NabdRepository.OFFICIAL_ID,
                            modifier = Modifier.testTag("comment_composer_avatar"),
                        )
                        Spacer(Modifier.width(8.dp))
                        OutlinedTextField(
                            value = draft,
                            onValueChange = {
                                draft = it.take(300)
                                if (error != null) error = null
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("comment_input_field"),
                            placeholder = {
                                Text(
                                    text = if (isReplyMode) "اكتب ردك (حتى $MAX_REPLY_WORDS كلمة)…" else "أضف تعليقاً…",
                                    color = NabdMuted,
                                    fontSize = 13.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            isError = isOverWordLimit,
                            singleLine = true,
                            shape = RoundedCornerShape(20.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { send() }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = NabdCoral,
                                unfocusedBorderColor = NabdOutline,
                                errorBorderColor = NabdCoral,
                                focusedTextColor = NabdText,
                                unfocusedTextColor = NabdText,
                                cursorColor = NabdCoral,
                                focusedContainerColor = NabdSurfaceHigh,
                                unfocusedContainerColor = NabdSurfaceHigh,
                            ),
                        )
                        Spacer(Modifier.width(8.dp))
                        IconButton(
                            onClick = send,
                            enabled = canSend,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(if (canSend) NabdCoral else NabdSurfaceHigh)
                                .testTag("comment_send_button"),
                        ) {
                            if (sending) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = NabdIcons.Send,
                                    contentDescription = if (isReplyMode) "إرسال الرد" else "إرسال التعليق",
                                    tint = if (canSend) Color.White else NabdMuted,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentRow(
    comment: Comment,
    displayName: String,
    photoUrl: String,
    isOfficial: Boolean,
    isReply: Boolean,
    canDelete: Boolean,
    canReply: Boolean,
    onReply: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(verticalAlignment = Alignment.Top, modifier = modifier.fillMaxWidth()) {
        NabdAvatar(
            displayName = displayName,
            photoUrl = photoUrl,
            size = if (isReply) 30.dp else 36.dp,
            fontSize = if (isReply) 11.sp else 13.5.sp,
            isOfficial = isOfficial,
            modifier = Modifier.testTag("comment_avatar_${comment.id}"),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = displayName,
                    color = NabdText.copy(alpha = 0.9f),
                    fontSize = if (isReply) 12.sp else 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = timeAgo(comment.createdAt),
                    color = NabdMuted,
                    fontSize = 11.sp,
                )
            }
            Spacer(Modifier.height(2.dp))
            if (isReply && (comment.replyToUsername.isNotBlank() || comment.replyToName.isNotBlank())) {
                val target = comment.replyToUsername.takeIf { it.isNotBlank() }
                    ?.let { lri("@$it") }
                    ?: comment.replyToName
                Text(
                    text = "رد على $target",
                    color = NabdCoral.copy(alpha = 0.9f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(1.dp))
            }
            Text(
                text = comment.text,
                color = NabdText,
                fontSize = if (isReply) 13.sp else 14.sp,
                lineHeight = 20.sp,
            )
            if (canReply) {
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onReply)
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .testTag("reply_comment_${comment.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Reply,
                        contentDescription = null,
                        tint = NabdMuted,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "رد",
                        color = NabdMuted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        if (canDelete) {
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_comment_${comment.id}"),
            ) {
                Icon(
                    imageVector = NabdIcons.Delete,
                    contentDescription = "حذف التعليق",
                    tint = NabdMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

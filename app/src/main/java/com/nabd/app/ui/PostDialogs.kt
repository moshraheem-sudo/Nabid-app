package com.nabd.app.ui

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Drafts
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.nabd.app.R
import com.nabd.app.data.AuthorProfile
import com.nabd.app.data.BlockedAccount
import com.nabd.app.data.PostDraftMeta
import com.nabd.app.data.PostTextParser
import com.nabd.app.data.SavedPostDraft
import java.io.File

@Composable
fun CreatePostTypeDialog(
    onPickVideo: () -> Unit,
    onPickPhoto: () -> Unit,
    onPickStory: (() -> Unit)? = null,
    draftsCount: Int = 0,
    onOpenDrafts: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val s = LocalNabdStrings.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f))
                .clickable(onClick = onDismiss)
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(NabdSurface)
                    .clickable(enabled = false, onClick = {})
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = s.createPostTitle,
                    color = NabdText,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                )
                CreateOptionCard(
                    icon = Icons.Rounded.Videocam,
                    title = s.createVideoTitle,
                    subtitle = s.createVideoSub,
                    accent = NabdCoral,
                    tag = "create_video_option",
                    onClick = onPickVideo,
                )
                CreateOptionCard(
                    icon = Icons.Rounded.Image,
                    title = s.createPhotoTitle,
                    subtitle = s.createPhotoSub,
                    accent = NabdSuccess,
                    tag = "create_photo_option",
                    onClick = onPickPhoto,
                )
                if (onPickStory != null) {
                    CreateOptionCard(
                        icon = Icons.Rounded.AutoAwesome,
                        drawableRes = R.drawable.nabd_audio_logo,
                        title = s.createStoryTitle,
                        subtitle = s.createStorySub,
                        accent = NabdCoral,
                        tag = "create_story_option",
                        onClick = onPickStory,
                    )
                }
                if (draftsCount > 0 && onOpenDrafts != null) {
                    CreateOptionCard(
                        icon = Icons.Rounded.Drafts,
                        title = "${s.previewDraftsButton} ($draftsCount)",
                        subtitle = "تابع تعديل أو نشر منشوراتك المحفوظة",
                        accent = Color(0xFF4CC9F0),
                        tag = "create_drafts_option",
                        onClick = onOpenDrafts,
                    )
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Text(s.cancel, color = NabdMuted, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun DraftsListDialog(
    drafts: List<SavedPostDraft>,
    onResumeDraft: (SavedPostDraft) -> Unit,
    onDeleteDraft: (SavedPostDraft) -> Unit,
    onDismiss: () -> Unit,
) {
    val s = LocalNabdStrings.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.65f))
                .clickable(onClick = onDismiss)
                .padding(horizontal = 20.dp, vertical = 32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(NabdSurface)
                    .clickable(enabled = false, onClick = {})
                    .padding(18.dp)
                    .testTag("drafts_list_dialog"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Drafts,
                        contentDescription = null,
                        tint = Color(0xFF4CC9F0),
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${s.previewDraftsButton} (${drafts.size})",
                        color = NabdText,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("drafts_close_button"),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = s.cancel, tint = NabdMuted)
                    }
                }

                if (drafts.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "لا توجد مسودات محفوظة حالياً.",
                            color = NabdMuted,
                            fontSize = 14.sp,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(drafts, key = { it.id }) { draft ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(NabdSurfaceHigh)
                                    .border(1.dp, NabdOutline, RoundedCornerShape(16.dp))
                                    .clickable { onResumeDraft(draft) }
                                    .padding(10.dp)
                                    .testTag("draft_item_${draft.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(NabdBackground),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (draft.isPhoto && File(draft.mediaPath).isFile) {
                                        AsyncImage(
                                            model = File(draft.mediaPath),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (draft.isPhoto) Icons.Rounded.Image else Icons.Rounded.Videocam,
                                            contentDescription = null,
                                            tint = if (draft.isPhoto) NabdSuccess else NabdCoral,
                                            modifier = Modifier.size(26.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(
                                        text = draft.description.ifBlank { "بدون وصف" },
                                        color = NabdText,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val metaParts = buildList {
                                        add(if (draft.isPhoto) "صورة" else "فيديو")
                                        if (draft.hashtags.isNotEmpty()) add("${draft.hashtags.size} هاشتاك")
                                        if (draft.musicTitle.isNotBlank()) add(draft.musicTitle)
                                    }
                                    Text(
                                        text = metaParts.joinToString(" • "),
                                        color = NabdMuted,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteDraft(draft) },
                                    modifier = Modifier.testTag("draft_delete_${draft.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "حذف المسودة",
                                        tint = NabdCoral,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateOptionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    tag: String,
    drawableRes: Int? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(NabdSurfaceHigh)
            .border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            if (drawableRes != null) {
                Image(
                    painter = painterResource(id = drawableRes),
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)),
                )
            } else {
                Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(25.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = NabdText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(text = subtitle, color = NabdMuted, fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
}

@Composable
fun PostComposerDialog(
    isEdit: Boolean,
    isPhoto: Boolean,
    initialTitle: String = "",
    initialDescription: String = "",
    initialHashtags: List<String> = emptyList(),
    initialMentions: List<String> = emptyList(),
    selectedAudioUri: Uri? = null,
    selectedAudioName: String = "",
    availableProfiles: List<AuthorProfile>,
    currentUserId: String,
    onPickMusic: (() -> Unit)? = null,
    onClearMusic: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onConfirm: (PostDraftMeta) -> Unit,
) {
    val s = LocalNabdStrings.current
    var title by rememberSaveable { mutableStateOf(initialTitle) }
    var description by rememberSaveable { mutableStateOf(initialDescription) }
    var descriptionError by rememberSaveable { mutableStateOf(false) }
    var hashtagsInput by rememberSaveable {
        mutableStateOf(initialHashtags.joinToString(" ") { "#$it" })
    }
    var selectedMentions by remember { mutableStateOf(initialMentions) }
    var mentionFilter by remember { mutableStateOf("") }

    val parsedTags = remember(title, description, hashtagsInput) {
        (PostTextParser.normalizeHashtagInput(hashtagsInput) +
            PostTextParser.extractHashtags(title, description))
            .distinct()
            .take(15)
    }
    val mentionCandidates = remember(availableProfiles, mentionFilter, currentUserId, selectedMentions) {
        availableProfiles
            .filter { it.id != currentUserId && it.username.isNotBlank() }
            .filter {
                val q = mentionFilter.trim().removePrefix("@").lowercase()
                q.isBlank() || it.username.contains(q, true) || it.displayName.contains(q, true)
            }
            .take(8)
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = NabdCoral,
        unfocusedBorderColor = NabdOutline,
        errorBorderColor = NabdCoral,
        focusedTextColor = NabdText,
        unfocusedTextColor = NabdText,
        errorTextColor = NabdText,
        cursorColor = NabdCoral,
        errorCursorColor = NabdCoral,
        focusedContainerColor = NabdSurfaceHigh,
        unfocusedContainerColor = NabdSurfaceHigh,
        errorContainerColor = NabdSurfaceHigh,
        errorLabelColor = NabdCoral,
        errorSupportingTextColor = NabdCoral,
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.65f))
                .imePadding()
                .padding(horizontal = 18.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 640.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(NabdSurface)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = when {
                            isEdit -> s.editComposerTitle
                            isPhoto -> s.photoComposerTitle
                            else -> s.videoComposerTitle
                        },
                        color = NabdText,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = s.close, tint = NabdMuted)
                    }
                }

                if (!isEdit) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(NabdSuccess.copy(alpha = 0.12f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Compress,
                            contentDescription = null,
                            tint = NabdSuccess,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isPhoto) s.photoCompressTip else s.videoCompressTip,
                            color = NabdSuccess,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                if (isPhoto && !isEdit && onPickMusic != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(NabdSurfaceHigh)
                            .border(
                                1.dp,
                                if (selectedAudioUri != null) NabdCoral.copy(alpha = 0.5f) else NabdOutline,
                                RoundedCornerShape(14.dp),
                            )
                            .clickable(onClick = onPickMusic)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("pick_music_button"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = if (selectedAudioUri != null) NabdCoral else NabdText,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (selectedAudioUri != null) {
                                selectedAudioName.ifBlank { s.attachedMusic }
                            } else {
                                s.pickMusicOptional
                            },
                            color = NabdText,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (selectedAudioUri != null && onClearMusic != null) {
                            IconButton(
                                onClick = onClearMusic,
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = s.removeMusicDesc, tint = NabdMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(80) },
                    modifier = Modifier.fillMaxWidth().testTag("post_title_input"),
                    label = { Text(s.fieldTitle, color = NabdMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = {
                        description = it.take(400)
                        if (it.trim().isNotEmpty()) descriptionError = false
                    },
                    modifier = Modifier.fillMaxWidth().testTag("post_description_input"),
                    label = {
                        Text(
                            text = if (isPhoto) s.fieldDescription else s.fieldVideoDescriptionRequired,
                            color = if (!isPhoto && descriptionError) NabdCoral else NabdMuted,
                        )
                    },
                    isError = !isPhoto && descriptionError,
                    supportingText = if (!isPhoto) {
                        {
                            Text(
                                text = if (descriptionError) s.videoDescriptionError else s.videoDescriptionHelper,
                                color = if (descriptionError) NabdCoral else NabdMuted,
                                fontSize = 11.sp,
                            )
                        }
                    } else null,
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = hashtagsInput,
                    onValueChange = { hashtagsInput = it.take(180) },
                    modifier = Modifier.fillMaxWidth().testTag("post_hashtags_input"),
                    label = { Text(s.fieldHashtags, color = NabdMuted) },
                    leadingIcon = { Icon(Icons.Rounded.Tag, contentDescription = null, tint = NabdCoral, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                )

                if (parsedTags.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        parsedTags.forEach { tag ->
                            Text(
                                text = "#$tag",
                                color = NabdCoral,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(NabdCoral.copy(alpha = 0.14f))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                // Mention picker
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = mentionFilter,
                    onValueChange = { mentionFilter = it.take(25) },
                    modifier = Modifier.fillMaxWidth().testTag("post_mention_search"),
                    label = { Text(s.fieldMentions, color = NabdMuted) },
                    leadingIcon = { Icon(Icons.Rounded.AlternateEmail, contentDescription = null, tint = NabdMuted, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                )
                if (selectedMentions.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        selectedMentions.forEach { handle ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(NabdSurfaceHigh)
                                    .clickable { selectedMentions = selectedMentions - handle }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("@$handle", color = NabdText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.Rounded.Close, contentDescription = "إزالة", tint = NabdMuted, modifier = Modifier.size(12.dp))
                            }
                        }
                    }
                }
                if (mentionCandidates.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        mentionCandidates.forEach { p ->
                            val active = p.username in selectedMentions
                            Text(
                                text = "@${p.username}",
                                color = if (active) Color.Black else NabdText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) NabdSuccess else NabdSurfaceHigh)
                                    .clickable {
                                        selectedMentions = if (active) {
                                            selectedMentions - p.username
                                        } else {
                                            (selectedMentions + p.username).take(10)
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(s.cancel, color = NabdMuted, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {
                            val cleanDesc = description.trim()
                            if (!isPhoto && cleanDesc.isEmpty()) {
                                descriptionError = true
                                return@Button
                            }
                            val allMentions = (selectedMentions + PostTextParser.extractMentions(title, description))
                                .distinct().take(10)
                            onConfirm(
                                PostDraftMeta(
                                    title = title.trim().ifBlank { if (isPhoto) s.defaultPhotoTitle else s.defaultVideoTitle },
                                    description = cleanDesc,
                                    hashtags = parsedTags,
                                    mentions = allMentions,
                                ),
                            )
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("publish_confirm_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = NabdCoral, contentColor = Color.White),
                    ) {
                        Text(if (isEdit) s.saveChanges else s.publish, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun ReportDialog(
    title: String,
    onDismiss: () -> Unit,
    onSubmit: (reason: String, note: String) -> Unit,
) {
    val s = LocalNabdStrings.current
    val reasons = s.reportReasons
    var selected by remember(reasons) { mutableStateOf(reasons.first()) }
    var note by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NabdSurface,
        titleContentColor = NabdText,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Flag, contentDescription = null, tint = NabdCoral, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(title, color = NabdText, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                reasons.forEach { r ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selected = r }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selected == r,
                            onClick = { selected = r },
                            colors = RadioButtonDefaults.colors(selectedColor = NabdCoral, unselectedColor = NabdMuted),
                        )
                        Text(r, color = NabdText, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(300) },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(s.reportNoteHint, color = NabdMuted, fontSize = 12.sp) },
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NabdCoral,
                        unfocusedBorderColor = NabdOutline,
                        focusedTextColor = NabdText,
                        unfocusedTextColor = NabdText,
                    ),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(selected, note) },
                colors = ButtonDefaults.buttonColors(containerColor = NabdCoral, contentColor = Color.White),
                modifier = Modifier.testTag("submit_report_button"),
            ) { Text(s.submitReport, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.cancel, color = NabdText) }
        },
    )
}

@Composable
fun BlockedAccountsDialog(
    blocked: List<BlockedAccount>,
    onUnblock: (String) -> Unit,
    onDismiss: () -> Unit,
    chatBlocked: List<BlockedAccount> = emptyList(),
    onUnblockChat: (String) -> Unit = {},
) {
    val s = LocalNabdStrings.current
    val totalCount = blocked.size + chatBlocked.size
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NabdSurface,
        titleContentColor = NabdText,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Block, contentDescription = null, tint = NabdCoral, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(s.blockedListTitle(totalCount), color = NabdText, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
        },
        text = {
            if (blocked.isEmpty() && chatBlocked.isEmpty()) {
                Text(s.blockedListEmpty, color = NabdMuted, fontSize = 13.sp)
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (blocked.isNotEmpty()) {
                        item(key = "hdr_full") {
                            Text(
                                text = s.blockedFullSectionTitle(blocked.size),
                                color = NabdMuted,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 2.dp, bottom = 2.dp),
                            )
                        }
                        items(blocked, key = { "full_${it.id}" }) { item ->
                            BlockedAccountRow(
                                item = item,
                                buttonLabel = s.unblockAction,
                                onClick = { onUnblock(item.id) },
                            )
                        }
                    }
                    if (chatBlocked.isNotEmpty()) {
                        item(key = "hdr_chat") {
                            Text(
                                text = s.blockedChatsSectionTitle(chatBlocked.size),
                                color = NabdMuted,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                            )
                        }
                        items(chatBlocked, key = { "chat_${it.id}" }) { item ->
                            BlockedAccountRow(
                                item = item,
                                buttonLabel = s.chatUnblockOnlyAction,
                                onClick = { onUnblockChat(item.id) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(s.close, color = NabdText) }
        },
    )
}

@Composable
private fun BlockedAccountRow(
    item: BlockedAccount,
    buttonLabel: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(NabdSurfaceHigh)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(item.displayName, color = NabdText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(lri("@${item.username}"), color = NabdMuted, fontSize = 12.sp)
        }
        OutlinedButton(
            onClick = onClick,
            shape = RoundedCornerShape(10.dp),
        ) {
            Text(buttonLabel, color = NabdCoral, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

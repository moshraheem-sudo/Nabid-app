package com.nabd.app.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Drafts
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.nabd.app.data.EditorFilter
import com.nabd.app.data.MediaCompressor
import com.nabd.app.data.MediaEditConfig
import com.nabd.app.data.PostDraftMeta
import com.nabd.app.data.PostTextParser
import com.nabd.app.data.VideoImporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PublishPreviewScreen(
    mediaUri: Uri,
    isPhoto: Boolean,
    editConfig: MediaEditConfig,
    isSubmitting: Boolean = false,
    statusMessage: String? = null,
    initialDescription: String = "",
    initialHashtags: List<String> = emptyList(),
    initialMentions: List<String> = emptyList(),
    onBackToEditor: (MediaEditConfig) -> Unit,
    onSaveDraftAndExit: (MediaEditConfig) -> Unit,
    onSaveDraftFull: ((PostDraftMeta, MediaEditConfig) -> Unit)? = null,
    onPublish: (PostDraftMeta, MediaEditConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = LocalNabdStrings.current
    val context = LocalContext.current
    BackHandler(enabled = !isSubmitting) {
        onBackToEditor(editConfig)
    }

    var description by remember(mediaUri, initialDescription) { mutableStateOf(initialDescription) }
    var descriptionError by remember { mutableStateOf<String?>(null) }
    val hashtags = remember(mediaUri, initialHashtags) {
        mutableStateListOf<String>().apply { addAll(initialHashtags) }
    }
    val mentions = remember(mediaUri, initialMentions) {
        mutableStateListOf<String>().apply { addAll(initialMentions) }
    }
    var followersOnly by remember { mutableStateOf(false) }

    var coverTimeMs by remember(mediaUri) { mutableLongStateOf(editConfig.coverTimeMs) }
    var coverBitmap by remember(mediaUri, isPhoto) { mutableStateOf<Bitmap?>(null) }
    var coverCandidates by remember(mediaUri, isPhoto) { mutableStateOf<List<Pair<Long, Bitmap>>>(emptyList()) }

    var showCoverDialog by remember { mutableStateOf(false) }
    var showHashtagDialog by remember { mutableStateOf(false) }
    var showMentionDialog by remember { mutableStateOf(false) }

    // Extract video cover frame preview
    LaunchedEffect(mediaUri, isPhoto, coverTimeMs) {
        if (!isPhoto) {
            val bmp = withContext(Dispatchers.IO) {
                MediaCompressor.extractVideoFrame(context, mediaUri, coverTimeMs, maxDim = 480)
            }
            if (bmp != null) coverBitmap = bmp
        }
    }

    // Load multiple frame candidates when user taps "تعديل الغلاف"
    LaunchedEffect(showCoverDialog, mediaUri, isPhoto) {
        if (showCoverDialog && !isPhoto && coverCandidates.isEmpty()) {
            coverCandidates = withContext(Dispatchers.IO) {
                val totalMs = VideoImporter.readVideoDurationMs(context, mediaUri).coerceAtLeast(1_500L)
                listOf(0.05f, 0.25f, 0.50f, 0.72f, 0.90f).mapNotNull { pct ->
                    val ts = (totalMs * pct).toLong()
                    MediaCompressor.extractVideoFrame(context, mediaUri, ts, maxDim = 240)?.let { ts to it }
                }
            }
        }
    }

    val previewColorFilter = remember(editConfig.filter) {
        if (editConfig.filter == EditorFilter.NONE) null
        else ColorFilter.colorMatrix(ComposeColorMatrix(editConfig.filter.toColorMatrixValues()))
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(NabdBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("publish_preview_screen"),
    ) {
        // Top Header: Back chevron + "معاينة"
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = { if (!isSubmitting) onBackToEditor(editConfig.copy(coverTimeMs = coverTimeMs)) },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("preview_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = s.back,
                    tint = NabdText,
                )
            }
            Text(
                text = s.previewTitle,
                color = NabdText,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.size(48.dp))
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(8.dp))

            // Top Description + Clickable Cover Thumbnail Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                // Multi-line Description Input
                Column(modifier = Modifier.weight(1f)) {
                    BasicTextField(
                        value = description,
                        onValueChange = {
                            if (it.length <= 400) {
                                description = it
                                if (it.isNotBlank()) descriptionError = null
                            }
                        },
                        enabled = !isSubmitting,
                        textStyle = TextStyle(
                            color = NabdText,
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                        ),
                        cursorBrush = SolidColor(NabdCoral),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(148.dp)
                            .testTag("preview_description_input"),
                        decorationBox = { inner ->
                            Box(modifier = Modifier.fillMaxSize()) {
                                if (description.isEmpty()) {
                                    Text(
                                        text = s.previewDescriptionHint,
                                        color = NabdMuted,
                                        fontSize = 15.sp,
                                    )
                                }
                                inner()
                            }
                        },
                    )
                    descriptionError?.let { err ->
                        Text(
                            text = err,
                            color = NabdCoral,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }

                // Cover Thumbnail Card with "تعديل الغلاف" badge
                Box(
                    modifier = Modifier
                        .width(116.dp)
                        .aspectRatio(0.75f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(NabdSurfaceHigh)
                        .border(1.dp, NabdOutline.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .clickable(enabled = !isPhoto && !isSubmitting) { showCoverDialog = true }
                        .testTag("preview_cover_card"),
                ) {
                    if (isPhoto) {
                        AsyncImage(
                            model = mediaUri,
                            contentDescription = s.previewEditCover,
                            contentScale = ContentScale.Crop,
                            colorFilter = previewColorFilter,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else if (coverBitmap != null) {
                        Image(
                            bitmap = coverBitmap!!.asImageBitmap(),
                            contentDescription = s.previewEditCover,
                            contentScale = ContentScale.Crop,
                            colorFilter = previewColorFilter,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    if (!isPhoto) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(Color(0xA6000000))
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = s.previewEditCover,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Quick Action Pills: # هاشتاك & @ ذكر (never squeeze or wrap vertically)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = NabdSurfaceHigh,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(enabled = !isSubmitting) { showHashtagDialog = true }
                        .testTag("preview_hashtag_pill"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tag,
                            contentDescription = null,
                            tint = NabdText,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = s.previewHashtagsPill.removePrefix("#").trim(),
                            color = NabdText,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Visible,
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = NabdSurfaceHigh,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(enabled = !isSubmitting) { showMentionDialog = true }
                        .testTag("preview_mention_pill"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AlternateEmail,
                            contentDescription = null,
                            tint = NabdText,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = s.previewMentionPill.removePrefix("@").trim(),
                            color = NabdText,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Visible,
                        )
                    }
                }
            }

            // Added Hashtag & Mention Removable Chips
            if (hashtags.isNotEmpty() || mentions.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    hashtags.forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = NabdCoral.copy(alpha = 0.14f),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { hashtags.remove(tag) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("#$tag", color = NabdCoral, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.Rounded.Close, contentDescription = s.delete, tint = NabdCoral, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                    mentions.forEach { handle ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = NabdSurfaceHigh,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { mentions.remove(handle) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("@$handle", color = NabdText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.Rounded.Close, contentDescription = s.delete, tint = NabdMuted, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            HorizontalDivider(color = NabdOutline.copy(alpha = 0.35f))

            // Audience Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable(enabled = !isSubmitting) { followersOnly = !followersOnly }
                    .padding(vertical = 14.dp)
                    .testTag("preview_audience_row"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (followersOnly) Icons.Rounded.LockOpen else Icons.Rounded.Public,
                    contentDescription = null,
                    tint = NabdText,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = if (followersOnly) s.previewAudienceFollowers else s.previewAudienceEveryone,
                    color = NabdText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = NabdMuted,
                )
            }

            if (isSubmitting) {
                Spacer(Modifier.height(16.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = NabdSurface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            color = NabdCoral,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = statusMessage ?: s.previewExporting,
                            color = NabdText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }

        // Bottom Sticky Bar: "مسودة" + coral "نشر"
        HorizontalDivider(color = NabdOutline.copy(alpha = 0.25f))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(NabdBackground)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = NabdSurfaceHigh,
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .clickable(enabled = !isSubmitting) {
                        val trimmedDesc = description.trim()
                        val mergedTags = (hashtags + PostTextParser.extractHashtags(trimmedDesc)).distinct().take(15)
                        val mergedMentions = (mentions + PostTextParser.extractMentions(trimmedDesc)).distinct().take(10)
                        val cfg = editConfig.copy(coverTimeMs = coverTimeMs)
                        val meta = PostDraftMeta(
                            title = trimmedDesc.lineSequence().firstOrNull()?.trim()?.take(60).orEmpty(),
                            description = trimmedDesc,
                            hashtags = mergedTags,
                            mentions = mergedMentions,
                        )
                        if (onSaveDraftFull != null) onSaveDraftFull(meta, cfg)
                        else onSaveDraftAndExit(cfg)
                    }
                    .testTag("preview_drafts_button"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Drafts,
                        contentDescription = null,
                        tint = NabdText,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = s.previewDraftsButton,
                        color = NabdText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Visible,
                    )
                }
            }

            Button(
                onClick = {
                    val trimmedDesc = description.trim()
                    if (!isPhoto && trimmedDesc.isEmpty()) {
                        descriptionError = s.videoDescriptionError
                        return@Button
                    }
                    val mergedTags = (hashtags + PostTextParser.extractHashtags(trimmedDesc)).distinct().take(15)
                    val mergedMentions = (mentions + PostTextParser.extractMentions(trimmedDesc)).distinct().take(10)
                    val derivedTitle = trimmedDesc
                        .lineSequence()
                        .firstOrNull()
                        ?.trim()
                        ?.take(60)
                        ?.ifBlank { null }
                        ?: if (isPhoto) s.defaultPhotoTitle else s.defaultVideoTitle
                    onPublish(
                        PostDraftMeta(
                            title = derivedTitle,
                            description = trimmedDesc,
                            hashtags = mergedTags,
                            mentions = mergedMentions,
                        ),
                        editConfig.copy(coverTimeMs = coverTimeMs),
                    )
                },
                enabled = !isSubmitting,
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = NabdCoral,
                    contentColor = Color.White,
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("preview_publish_button"),
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowUpward,
                        contentDescription = null,
                        tint = NabdCoral,
                        modifier = Modifier.size(15.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = s.publish,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Visible,
                )
            }
        }
    }

    // Cover Frame Picker Dialog
    if (showCoverDialog) {
        AlertDialog(
            onDismissRequest = { showCoverDialog = false },
            containerColor = NabdSurface,
            title = { Text(s.previewCoverDialogTitle, color = NabdText, fontWeight = FontWeight.Bold) },
            text = {
                if (coverCandidates.isEmpty()) {
                    Box(Modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = NabdCoral)
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        coverCandidates.forEach { (ts, bmp) ->
                            val selected = ts == coverTimeMs
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 76.dp, height = 104.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) NabdCoral else NabdOutline,
                                        shape = RoundedCornerShape(10.dp),
                                    )
                                    .clickable {
                                        coverTimeMs = ts
                                        coverBitmap = bmp
                                        showCoverDialog = false
                                    },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCoverDialog = false }) {
                    Text(s.close, color = NabdCoral)
                }
            },
        )
    }

    // Hashtags Picker Dialog
    if (showHashtagDialog) {
        var input by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showHashtagDialog = false },
            containerColor = NabdSurface,
            title = { Text(s.previewHashtagDialogTitle, color = NabdText, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text(s.fieldHashtags, color = NabdMuted) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            dismissButton = {
                TextButton(onClick = { showHashtagDialog = false }) {
                    Text(s.cancel, color = NabdMuted)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        PostTextParser.normalizeHashtagInput(input).forEach { tag ->
                            if (!hashtags.contains(tag)) hashtags.add(tag)
                        }
                        showHashtagDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NabdCoral, contentColor = Color.White),
                ) {
                    Text(s.done)
                }
            },
        )
    }

    // Mentions Picker Dialog
    if (showMentionDialog) {
        var input by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showMentionDialog = false },
            containerColor = NabdSurface,
            title = { Text(s.previewMentionDialogTitle, color = NabdText, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("@username", color = NabdMuted) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            dismissButton = {
                TextButton(onClick = { showMentionDialog = false }) {
                    Text(s.cancel, color = NabdMuted)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleaned = input.trim().removePrefix("@").lowercase()
                            .filter { it.isLetterOrDigit() || it == '.' || it == '_' }
                        if (cleaned.length in 2..20 && !mentions.contains(cleaned)) {
                            mentions.add(cleaned)
                        }
                        showMentionDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NabdCoral, contentColor = Color.White),
                ) {
                    Text(s.done)
                }
            },
        )
    }
}

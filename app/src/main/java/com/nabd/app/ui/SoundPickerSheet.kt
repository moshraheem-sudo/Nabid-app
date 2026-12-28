package com.nabd.app.ui

import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nabd.app.data.AudioExtractor
import com.nabd.app.data.SoundItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

internal fun formatSoundDuration(durationMs: Long): String {
    if (durationMs <= 0L) return "0:00"
    val totalSec = (durationMs / 1000L).coerceAtLeast(1L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", min, sec)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudSoundsPickerSheet(
    sounds: List<SoundItem>,
    onPickDeviceAudio: () -> Unit,
    onSelectCloudSound: (uri: Uri, title: String, soundId: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var query by remember { mutableStateOf("") }
    var playingId by remember { mutableStateOf<String?>(null) }
    var loadingId by remember { mutableStateOf<String?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }

    fun stopPreview() {
        loadingId = null
        val existing = player
        player = null
        playingId = null
        if (existing != null) {
            runCatching {
                existing.setOnPreparedListener(null)
                existing.setOnCompletionListener(null)
                existing.setOnErrorListener(null)
                if (existing.isPlaying) existing.stop()
                existing.release()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { stopPreview() }
    }

    val filtered = remember(sounds, query) {
        val q = query.trim().lowercase().removePrefix("@")
        if (q.isBlank()) sounds
        else sounds.filter { s ->
            s.title.contains(q, ignoreCase = true) ||
                s.creatorName.contains(q, ignoreCase = true) ||
                s.creatorUsername.contains(q, ignoreCase = true) ||
                s.sourceVideoTitle.contains(q, ignoreCase = true)
        }
    }

    fun togglePreview(sound: SoundItem) {
        if (playingId == sound.id || loadingId == sound.id) {
            stopPreview()
            return
        }
        stopPreview()
        loadingId = sound.id
        scope.launch {
            val file = withContext(Dispatchers.IO) { AudioExtractor.materializeSoundFile(context, sound) }
            if (loadingId != sound.id) return@launch
            if (file == null) {
                loadingId = null
                return@launch
            }
            var mp: MediaPlayer? = null
            try {
                mp = MediaPlayer()
                val instance = mp
                instance.setDataSource(file.absolutePath)
                instance.setOnPreparedListener { ready ->
                    if (player === ready) {
                        loadingId = null
                        playingId = sound.id
                        runCatching { ready.start() }.onFailure { stopPreview() }
                    } else {
                        runCatching { ready.release() }
                    }
                }
                instance.setOnCompletionListener { finished ->
                    if (player === finished) {
                        player = null
                        playingId = null
                        loadingId = null
                    }
                    runCatching { finished.release() }
                }
                instance.setOnErrorListener { failed, _, _ ->
                    if (player === failed) {
                        player = null
                        playingId = null
                        loadingId = null
                    }
                    runCatching { failed.release() }
                    true
                }
                player = instance
                instance.prepareAsync()
            } catch (_: Exception) {
                if (player === mp) player = null
                loadingId = null
                playingId = null
                runCatching { mp?.release() }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            stopPreview()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = NabdSurface,
        contentColor = NabdText,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 320.dp, max = 560.dp)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("cloud_sounds_picker_sheet"),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = NabdCoral,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "الموسيقى",
                    color = NabdText,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = {
                        stopPreview()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("sounds_picker_close_button"),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "إغلاق", tint = NabdMuted)
                }
            }

            Spacer(Modifier.height(6.dp))

            OutlinedButton(
                onClick = {
                    stopPreview()
                    onDismiss()
                    onPickDeviceAudio()
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("sounds_pick_device_button"),
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = NabdCoral, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(8.dp))
                Text("اختيار ملف صوتي من الجهاز", color = NabdText, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
            }

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(40) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sounds_picker_search_input"),
                placeholder = {
                    Text("ابحث باسم الصوت أو صاحبه…", color = NabdMuted, fontSize = 13.5.sp, maxLines = 1)
                },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = NabdMuted) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "مسح", tint = NabdMuted, modifier = Modifier.size(18.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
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

            Spacer(Modifier.height(10.dp))

            if (filtered.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp, horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = NabdMuted.copy(alpha = 0.55f),
                        modifier = Modifier.size(44.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = if (query.isBlank()) "لا توجد موسيقى محفوظة بعد" else "لم يتم العثور على موسيقى مطابقة",
                        color = NabdText,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "يمكنك حفظ صوت أي فيديو من \"خيارات العرض\" ليظهر هنا لجميع المستخدمين.",
                        color = NabdMuted,
                        fontSize = 12.5.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                    contentPadding = PaddingValues(bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(filtered, key = { it.id }) { sound ->
                        SoundTrackRow(
                            sound = sound,
                            isPlaying = playingId == sound.id,
                            isLoading = loadingId == sound.id,
                            onTogglePlay = { togglePreview(sound) },
                            onUseSound = {
                                stopPreview()
                                loadingId = sound.id
                                scope.launch {
                                    val file = withContext(Dispatchers.IO) {
                                        AudioExtractor.materializeSoundFile(context, sound)
                                    }
                                    loadingId = null
                                    if (file != null) {
                                        onSelectCloudSound(Uri.fromFile(file), sound.title, sound.id)
                                        onDismiss()
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SoundTrackRow(
    sound: SoundItem,
    isPlaying: Boolean,
    isLoading: Boolean,
    onTogglePlay: () -> Unit,
    onUseSound: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (isPlaying) NabdSurfaceHigh else NabdBackground)
            .border(
                width = 1.dp,
                color = if (isPlaying) NabdCoral.copy(alpha = 0.55f) else NabdOutline,
                shape = RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onTogglePlay)
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag("sound_row_${sound.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(if (isPlaying) NabdCoral else NabdCoral.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    color = if (isPlaying) Color.White else NabdCoral,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp),
                )
            } else {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "إيقاف" else "تشغيل",
                    tint = if (isPlaying) Color.White else NabdCoral,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = sound.title,
                color = NabdText,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = lri("@${sound.creatorUsername.ifBlank { "nabd" }}"),
                color = NabdText.copy(alpha = 0.78f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            val metaParts = buildList {
                if (sound.durationMs > 0L) add(lri(formatSoundDuration(sound.durationMs)))
                if (sound.useCount > 0) add("${formatCount(sound.useCount)} استخدام")
            }
            if (metaParts.isNotEmpty()) {
                Text(
                    text = metaParts.joinToString(" • "),
                    color = if (sound.useCount > 0) NabdCoral.copy(alpha = 0.9f) else NabdMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Button(
            onClick = onUseSound,
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            colors = ButtonDefaults.buttonColors(containerColor = NabdCoral, contentColor = Color.White),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("use_sound_${sound.id}"),
        ) {
            Text(
                text = "استخدام",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

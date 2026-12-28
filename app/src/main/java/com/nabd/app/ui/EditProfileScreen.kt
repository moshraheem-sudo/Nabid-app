package com.nabd.app.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.nabd.app.data.Account
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun EditProfileScreen(
    account: Account,
    onBack: () -> Unit,
    onSave: (
        displayName: String,
        username: String,
        bio: String,
        photoUrl: String?,
        onDone: (String?) -> Unit,
    ) -> Unit,
) {
    val s = LocalNabdStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var displayName by rememberSaveable(account.id) { mutableStateOf(account.displayName) }
    var username by rememberSaveable(account.id) { mutableStateOf(account.username) }
    var bio by rememberSaveable(account.id) { mutableStateOf(account.bio) }
    var currentPhotoUrl by rememberSaveable(account.id) { mutableStateOf(account.photoUrl) }
    var photoModified by rememberSaveable(account.id) { mutableStateOf(false) }

    var processingPhoto by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val busy = saving || processingPhoto
    BackHandler { if (!busy) onBack() }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            processingPhoto = true
            errorMessage = null
            scope.launch {
                val encoded = withContext(Dispatchers.IO) {
                    AvatarDataUri.encodeFromUri(context, uri)
                }
                processingPhoto = false
                if (encoded != null) {
                    currentPhotoUrl = encoded
                    photoModified = true
                } else {
                    errorMessage = s.photoProcessError
                }
            }
        }
    }

    val openPicker: () -> Unit = {
        if (!busy) {
            runCatching {
                photoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            }.onFailure {
                errorMessage = s.photoProcessError
            }
        }
    }

    val triggerSave: () -> Unit = {
        if (!busy) {
            saving = true
            errorMessage = null
            onSave(
                displayName,
                username,
                bio,
                if (photoModified) currentPhotoUrl else null,
            ) { err ->
                saving = false
                if (err != null) errorMessage = err
                else onBack()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NabdBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // Full-screen top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = { if (!busy) onBack() },
                enabled = !busy,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(NabdSurfaceHigh)
                    .testTag("edit_profile_close_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = s.close,
                    tint = NabdText,
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = s.editProfileTitle,
                color = NabdText,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = triggerSave,
                enabled = !busy,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NabdCoral, contentColor = Color.White),
                modifier = Modifier
                    .height(44.dp)
                    .testTag("edit_profile_save_button"),
            ) {
                if (saving) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = if (saving) s.savingText else s.save,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(10.dp))

            // Editable hero avatar
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(124.dp)
                    .clickable(enabled = !busy, onClick = openPicker)
                    .testTag("edit_profile_avatar_picker"),
            ) {
                NabdAvatar(
                    displayName = displayName.ifBlank { account.displayName },
                    photoUrl = currentPhotoUrl,
                    size = 120.dp,
                    showRing = true,
                )
                if (processingPhoto) {
                    Box(
                        modifier = Modifier
                            .size(114.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(NabdCoral)
                        .border(3.dp, NabdBackground, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoCamera,
                        contentDescription = s.changePhoto,
                        tint = Color.White,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = openPicker,
                    enabled = !busy,
                    modifier = Modifier.testTag("edit_profile_change_photo_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoCamera,
                        contentDescription = null,
                        tint = NabdCoral,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = s.changePhoto,
                        color = NabdCoral,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (currentPhotoUrl.isNotBlank()) {
                    TextButton(
                        onClick = {
                            currentPhotoUrl = ""
                            photoModified = true
                        },
                        enabled = !busy,
                        modifier = Modifier.testTag("edit_profile_remove_photo_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = NabdMuted,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = s.removePhoto,
                            color = NabdMuted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            Spacer(Modifier.height(22.dp))

            // Form card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(NabdSurface)
                    .border(1.dp, NabdOutline, RoundedCornerShape(22.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NabdCoral,
                    unfocusedBorderColor = NabdOutline,
                    focusedTextColor = NabdText,
                    unfocusedTextColor = NabdText,
                    cursorColor = NabdCoral,
                    focusedContainerColor = NabdSurfaceHigh,
                    unfocusedContainerColor = NabdSurfaceHigh,
                    focusedLabelColor = NabdCoral,
                    unfocusedLabelColor = NabdMuted,
                )

                OutlinedTextField(
                    value = displayName,
                    onValueChange = {
                        displayName = it.take(30)
                        errorMessage = null
                    },
                    label = { Text(s.displayNameLabel) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Badge, contentDescription = null, tint = NabdMuted)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_profile_name_input"),
                )

                Column(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = {
                            username = it.take(20).filter { ch -> !ch.isWhitespace() }.lowercase()
                            errorMessage = null
                        },
                        label = { Text(s.usernameLabel) },
                        leadingIcon = {
                            Icon(Icons.Rounded.AlternateEmail, contentDescription = null, tint = NabdMuted)
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_profile_username_input"),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = s.usernameHelper,
                        color = NabdMuted,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 6.dp),
                    )
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = bio,
                        onValueChange = {
                            bio = it.take(120)
                            errorMessage = null
                        },
                        label = { Text(s.bioLabel) },
                        minLines = 3,
                        maxLines = 5,
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_profile_bio_input"),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = lri("${bio.length}/120"),
                        color = NabdMuted,
                        fontSize = 11.sp,
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                    )
                }
            }

            errorMessage?.let { msg ->
                Spacer(Modifier.height(14.dp))
                Text(
                    text = msg,
                    color = NabdCoral,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(24.dp))

            Button(
                onClick = triggerSave,
                enabled = !busy,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NabdCoral, contentColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("edit_profile_save_bottom_button"),
            ) {
                if (saving) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(s.savingText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                } else {
                    Text(s.save, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }

            Spacer(Modifier.height(28.dp))
        }
    }
}

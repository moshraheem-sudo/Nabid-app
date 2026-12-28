package com.nabd.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nabd.app.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupportCenterSheet(
    onSubmitTicket: (category: String, message: String, onDone: (error: String?) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    val s = LocalNabdStrings.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var expandedIndex by remember { mutableIntStateOf(-1) }
    var selectedCategory by remember(s.language) { mutableStateOf(s.supportCategories.firstOrNull().orEmpty()) }
    var message by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = { if (!submitting) onDismiss() },
        sheetState = sheetState,
        containerColor = NabdSurface,
        contentColor = NabdText,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Hero header with new Nabd logo
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(NabdSurfaceHigh)
                    .border(1.dp, NabdOutline, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(id = R.drawable.nabd_audio_logo),
                    contentDescription = s.appName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.SupportAgent,
                            contentDescription = null,
                            tint = NabdCoral,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = s.supportCenterTitle,
                            color = NabdText,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = s.supportCenterSub,
                        color = NabdMuted,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                    )
                }
            }

            // FAQ Section
            Text(
                text = s.supportFaqHeading,
                color = NabdText,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                s.supportFaqs.forEachIndexed { index, (question, answer) ->
                    val expanded = expandedIndex == index
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(NabdSurfaceHigh)
                            .border(
                                width = 1.dp,
                                color = if (expanded) NabdCoral.copy(alpha = 0.45f) else NabdOutline,
                                shape = RoundedCornerShape(14.dp),
                            )
                            .clickable { expandedIndex = if (expanded) -1 else index }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("support_faq_$index"),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = question,
                                color = NabdText,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = if (expanded) NabdCoral else NabdMuted,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        AnimatedVisibility(visible = expanded) {
                            Text(
                                text = answer,
                                color = NabdMuted,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }
                }
            }

            // Direct support ticket form
            Text(
                text = s.supportFormHeading,
                color = NabdText,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp),
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                s.supportCategories.forEach { cat ->
                    val selected = cat == selectedCategory
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) NabdCoral else NabdSurfaceHigh)
                            .border(
                                width = 1.dp,
                                color = if (selected) NabdCoral else NabdOutline,
                                shape = RoundedCornerShape(14.dp),
                            )
                            .clickable { selectedCategory = cat }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("support_category_chip"),
                    ) {
                        Text(
                            text = cat,
                            color = if (selected) Color.White else NabdText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            OutlinedTextField(
                value = message,
                onValueChange = {
                    message = it.take(500)
                    errorText = null
                },
                placeholder = { Text(s.supportMessageHint, color = NabdMuted, fontSize = 13.sp) },
                minLines = 3,
                maxLines = 5,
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
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("support_message_input"),
            )

            errorText?.let {
                Text(text = it, color = NabdCoral, fontSize = 12.sp)
            }

            Button(
                onClick = {
                    val trimmed = message.trim()
                    if (trimmed.length < 5) {
                        errorText = s.supportMinCharsError
                        return@Button
                    }
                    submitting = true
                    errorText = null
                    onSubmitTicket(selectedCategory, trimmed) { err ->
                        submitting = false
                        if (err != null) errorText = err
                        else {
                            message = ""
                            onDismiss()
                        }
                    }
                },
                enabled = !submitting,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NabdCoral),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("support_submit_button"),
            ) {
                if (submitting) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(s.supportSending, fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(s.supportSendButton, fontWeight = FontWeight.Bold)
                }
            }

            OutlinedButton(
                onClick = {
                    runCatching {
                        val intent = Intent(Intent.ACTION_SENDTO).apply {
                            data = Uri.parse("mailto:support@nabd.app")
                            putExtra(Intent.EXTRA_SUBJECT, "Nabd Support - $selectedCategory")
                        }
                        context.startActivity(intent)
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("support_email_button"),
            ) {
                Icon(Icons.Rounded.Email, contentDescription = null, tint = NabdText, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(s.supportEmailAction, color = NabdText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }

            Spacer(Modifier.height(10.dp))
        }
    }
}

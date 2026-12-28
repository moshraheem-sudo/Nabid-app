package com.nabd.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nabd.app.data.ActiveCallState
import com.nabd.app.data.CallSignalDoc
import com.nabd.app.data.CallStatus
import com.nabd.app.data.CallType
import com.nabd.app.data.NabdCallEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import org.webrtc.SurfaceViewRenderer

@Composable
fun CallOverlay(
    call: ActiveCallState,
    currentUid: String = "",
    peerPhotoUrl: String,
    signalsFlow: Flow<List<CallSignalDoc>> = emptyFlow(),
    onSendSignal: (signalType: String, payload: String, sdpMid: String, sdpMLineIndex: Int) -> Unit = { _, _, _, _ -> },
    onAccept: () -> Unit,
    onDeclineOrEnd: () -> Unit,
) {
    val s = LocalNabdStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isVideo = call.callType == CallType.VIDEO

    var muted by remember(call.callId) { mutableStateOf(false) }
    var speakerOn by remember(call.callId) { mutableStateOf(isVideo) }
    var cameraOn by remember(call.callId) { mutableStateOf(isVideo) }
    var elapsedSeconds by remember(call.callId, call.status) { mutableIntStateOf(0) }
    var permissionHint by remember(call.callId) { mutableStateOf<String?>(null) }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        hasAudioPermission = results[Manifest.permission.RECORD_AUDIO] == true || hasAudioPermission
        hasCameraPermission = results[Manifest.permission.CAMERA] == true || hasCameraPermission
        permissionHint = when {
            !hasAudioPermission -> if (isVideo) s.callPermissionsNeeded else s.callMicPermissionNeeded
            isVideo && !hasCameraPermission -> s.callPermissionsNeeded
            else -> null
        }
    }

    val callEngine = remember(call.callId, isVideo) {
        NabdCallEngine(
            context = context,
            isVideoCall = isVideo,
            isCaller = !call.isIncoming,
            onSendSignal = { type, payload, sdpMid, sdpMLineIndex ->
                scope.launch { onSendSignal(type, payload, sdpMid, sdpMLineIndex) }
            },
        )
    }

    val hasRemoteVideo by callEngine.hasRemoteVideo.collectAsStateWithLifecycle()

    LaunchedEffect(call.callId, call.status, isVideo) {
        val needed = buildList {
            if (!hasAudioPermission) add(Manifest.permission.RECORD_AUDIO)
            if (isVideo && !hasCameraPermission) add(Manifest.permission.CAMERA)
        }
        if (needed.isNotEmpty() && (!call.isIncoming || call.status == CallStatus.ACCEPTED)) {
            permissionsLauncher.launch(needed.toTypedArray())
        }
    }

    LaunchedEffect(call.status, hasAudioPermission, hasCameraPermission) {
        if (call.status == CallStatus.ACCEPTED && hasAudioPermission) {
            callEngine.start(
                hasAudioPermission = hasAudioPermission,
                hasCameraPermission = hasCameraPermission,
            )
            callEngine.setMuted(muted)
            callEngine.setSpeakerOn(speakerOn)
            callEngine.setCameraEnabled(cameraOn)
        }
    }

    LaunchedEffect(call.callId, call.status, currentUid) {
        if (call.status == CallStatus.ACCEPTED && currentUid.isNotBlank()) {
            signalsFlow.collect { signals ->
                callEngine.handleIncomingSignals(signals, currentUid)
            }
        }
    }

    DisposableEffect(callEngine) {
        onDispose { callEngine.release() }
    }

    LaunchedEffect(call.status) {
        if (call.status == CallStatus.ACCEPTED) {
            while (true) {
                delay(1000L)
                elapsedSeconds++
            }
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "callPulse")
    val ringScale by pulseTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "ringScale",
    )

    val statusText = when (call.status) {
        CallStatus.RINGING -> if (call.isIncoming) {
            if (isVideo) s.callIncomingVideo else s.callIncomingAudio
        } else {
            s.callConnecting
        }
        CallStatus.ACCEPTED -> formatCallDuration(elapsedSeconds)
        CallStatus.DECLINED -> s.callDeclined
        CallStatus.ENDED -> s.callEnded
        CallStatus.MISSED -> s.callMissed
    }

    val showCallControls = call.status == CallStatus.ACCEPTED ||
        (call.status == CallStatus.RINGING && !call.isIncoming)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF1F0D16), Color(0xFF0B0B10), Color(0xFF000000)),
                ),
            ),
    ) {
        // Full-screen remote video surface when active on video calls
        if (isVideo && call.status == CallStatus.ACCEPTED && callEngine.eglBase != null) {
            AndroidView(
                factory = { ctx ->
                    SurfaceViewRenderer(ctx).also { renderer ->
                        callEngine.attachRemoteRenderer(renderer)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            // Dark gradient scrims for crisp readability over video
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .background(
                        Brush.verticalGradient(listOf(Color(0xB3000000), Color.Transparent)),
                    ),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))),
                    ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.White.copy(alpha = 0.12f))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (isVideo) Icons.Rounded.Videocam else Icons.Rounded.Call,
                    contentDescription = null,
                    tint = if (isVideo) NabdCoral else NabdSuccess,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isVideo) s.callBadgeVideo else s.callBadgeAudio,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            if (isVideo && call.status == CallStatus.ACCEPTED && hasRemoteVideo) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = call.peerName,
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = statusText,
                    color = NabdSuccess,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.weight(1f))
            } else {
                Spacer(Modifier.weight(1f))

                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(180.dp)) {
                    if (call.status == CallStatus.RINGING || call.status == CallStatus.ACCEPTED) {
                        Box(
                            modifier = Modifier
                                .size((134 * ringScale).dp)
                                .clip(CircleShape)
                                .border(
                                    2.dp,
                                    (if (call.status == CallStatus.ACCEPTED) NabdSuccess else NabdCoral)
                                        .copy(alpha = 0.45f),
                                    CircleShape,
                                ),
                        )
                    }
                    NabdAvatar(
                        displayName = call.peerName,
                        photoUrl = peerPhotoUrl,
                        size = 124.dp,
                        showRing = true,
                    )
                }

                Spacer(Modifier.height(22.dp))
                Text(
                    text = call.peerName,
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = statusText,
                    color = if (call.status == CallStatus.ACCEPTED) NabdSuccess else NabdMuted,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                )

                permissionHint?.let { hint ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = hint,
                        color = NabdCoral,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }

                Spacer(Modifier.weight(1f))
            }

            // Mute, Speaker, Camera, and Flip-Camera controls
            if (showCallControls) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    CallToggleButton(
                        icon = if (muted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        label = if (muted) s.callMutedLabel else s.callMuteLabel,
                        active = muted,
                        testTag = "call_mute_button",
                        onClick = {
                            muted = !muted
                            callEngine.setMuted(muted)
                        },
                    )
                    CallToggleButton(
                        icon = Icons.AutoMirrored.Rounded.VolumeUp,
                        label = s.callSpeakerLabel,
                        active = speakerOn,
                        testTag = "call_speaker_button",
                        onClick = {
                            speakerOn = !speakerOn
                            callEngine.setSpeakerOn(speakerOn)
                        },
                    )
                    if (isVideo) {
                        CallToggleButton(
                            icon = if (cameraOn) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                            label = if (cameraOn) s.callCameraLabel else s.callCameraOffLabel,
                            active = !cameraOn,
                            testTag = "call_camera_toggle_button",
                            onClick = {
                                cameraOn = !cameraOn
                                callEngine.setCameraEnabled(cameraOn)
                            },
                        )
                        CallToggleButton(
                            icon = Icons.Rounded.Cameraswitch,
                            label = s.callSwitchCameraLabel,
                            active = false,
                            testTag = "call_switch_camera_button",
                            onClick = { callEngine.switchCamera() },
                        )
                    }
                }
                Spacer(Modifier.height(28.dp))
            }

            // Primary action buttons (Accept / Decline / End / Cancel)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (call.isIncoming && call.status == CallStatus.RINGING) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = onDeclineOrEnd,
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(NabdCoral)
                                .testTag("call_decline_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CallEnd,
                                contentDescription = s.callDeclineLabel,
                                tint = Color.White,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(s.callDeclineLabel, color = Color.White, fontSize = 13.sp)
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = onAccept,
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(NabdSuccess)
                                .testTag("call_accept_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = s.callAcceptLabel,
                                tint = Color.Black,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(s.callAcceptLabel, color = Color.White, fontSize = 13.sp)
                    }
                } else {
                    val endLabel = if (call.status == CallStatus.RINGING) s.callCancelLabel else s.callEndLabel
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = onDeclineOrEnd,
                            modifier = Modifier
                                .size(70.dp)
                                .clip(CircleShape)
                                .background(NabdCoral)
                                .testTag("call_end_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CallEnd,
                                contentDescription = endLabel,
                                tint = Color.White,
                                modifier = Modifier.size(32.dp),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(endLabel, color = Color.White, fontSize = 13.sp)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        // Corner PiP local camera preview for video calls
        if (isVideo && call.status == CallStatus.ACCEPTED && cameraOn && callEngine.eglBase != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 64.dp, end = 16.dp)
                    .size(width = 104.dp, height = 148.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.5.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .background(Color.Black),
            ) {
                AndroidView(
                    factory = { ctx ->
                        SurfaceViewRenderer(ctx).also { renderer ->
                            callEngine.attachLocalRenderer(renderer)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun CallToggleButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(if (active) Color.White else Color.White.copy(alpha = 0.16f))
                .testTag(testTag),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) Color.Black else Color.White,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(text = label, color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp)
    }
}

private fun formatCallDuration(totalSeconds: Int): String {
    val mins = totalSeconds / 60
    val secs = totalSeconds % 60
    return String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
}

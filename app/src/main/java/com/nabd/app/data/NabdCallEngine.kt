package com.nabd.app.data

import android.content.Context
import android.media.AudioManager
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Manages live two-way WebRTC audio/video sessions for Nabd calls, exchanging SDP offers/answers
 * and trickle ICE candidates through Firestore call signals.
 * Fails gracefully inside headless JVM/Robolectric unit tests where native WebRTC .so libraries
 * are not loaded.
 */
class NabdCallEngine(
    private val context: Context,
    private val isVideoCall: Boolean,
    private val isCaller: Boolean,
    private val onSendSignal: (signalType: String, payload: String, sdpMid: String, sdpMLineIndex: Int) -> Unit,
) {
    private val tag = "NabdCallEngine"
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val released = AtomicBoolean(false)
    private val processedSignalIds = ConcurrentHashMap.newKeySet<String>()
    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
    private var offerSent = false
    private var answerSent = false
    private var remoteDescriptionSet = false
    private var prevAudioMode: Int = AudioManager.MODE_NORMAL
    private var prevSpeakerOn: Boolean = false
    private var isFrontCamera = true

    private val _hasRemoteVideo = MutableStateFlow(false)
    val hasRemoteVideo: StateFlow<Boolean> = _hasRemoteVideo.asStateFlow()

    private val _connectionReady = MutableStateFlow(false)
    val connectionReady: StateFlow<Boolean> = _connectionReady.asStateFlow()

    var eglBase: EglBase? = null
        private set

    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var remoteVideoTrack: VideoTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var localRenderer: SurfaceViewRenderer? = null
    private var remoteRenderer: SurfaceViewRenderer? = null

    private var micMuted = false
    private var cameraEnabled = isVideoCall
    private var speakerOn = isVideoCall

    fun start(
        hasAudioPermission: Boolean,
        hasCameraPermission: Boolean,
    ) {
        if (released.get() || peerConnection != null) return
        if (!hasAudioPermission) return

        runCatching {
            configureAudioMode()
            ensureFactoryInitialized(context.applicationContext)
            val egl = EglBase.create()
            eglBase = egl

            val encoderFactory = DefaultVideoEncoderFactory(egl.eglBaseContext, true, true)
            val decoderFactory = DefaultVideoDecoderFactory(egl.eglBaseContext)
            val pcFactory = PeerConnectionFactory.builder()
                .setVideoEncoderFactory(encoderFactory)
                .setVideoDecoderFactory(decoderFactory)
                .createPeerConnectionFactory()
            factory = pcFactory

            val iceServers = listOf(
                PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
                PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
                PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer(),
            )
            val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
                iceCandidatePoolSize = 4
            }

            val pc = pcFactory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
                override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit
                override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                    when (state) {
                        PeerConnection.IceConnectionState.CONNECTED,
                        PeerConnection.IceConnectionState.COMPLETED -> _connectionReady.value = true
                        PeerConnection.IceConnectionState.FAILED -> {
                            runCatching { peerConnection?.restartIce() }
                        }
                        else -> Unit
                    }
                }
                override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
                override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit
                override fun onIceCandidate(candidate: IceCandidate?) {
                    if (candidate == null || released.get()) return
                    onSendSignal(
                        "ICE",
                        candidate.sdp,
                        candidate.sdpMid ?: "",
                        candidate.sdpMLineIndex,
                    )
                }
                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
                override fun onAddStream(stream: MediaStream?) {
                    val track = stream?.videoTracks?.firstOrNull() ?: return
                    attachRemoteVideoTrack(track)
                }
                override fun onRemoveStream(stream: MediaStream?) = Unit
                override fun onDataChannel(dc: DataChannel?) = Unit
                override fun onRenegotiationNeeded() = Unit
                override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                    val track = receiver?.track()
                    if (track is VideoTrack) {
                        attachRemoteVideoTrack(track)
                    }
                }
                override fun onTrack(transceiver: org.webrtc.RtpTransceiver?) {
                    val track = transceiver?.receiver?.track()
                    if (track is VideoTrack) {
                        attachRemoteVideoTrack(track)
                    }
                }
            }) ?: return
            peerConnection = pc

            // Audio track with echo cancellation, noise suppression, and auto gain
            val audioConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
            }
            val aSource = pcFactory.createAudioSource(audioConstraints)
            audioSource = aSource
            val aTrack = pcFactory.createAudioTrack("nabd_audio_0", aSource).apply {
                setEnabled(!micMuted)
            }
            localAudioTrack = aTrack
            pc.addTrack(aTrack, listOf("nabd_stream"))

            // Optional video track
            if (isVideoCall && hasCameraPermission) {
                startLocalVideo(pcFactory, pc, egl)
            }

            if (isCaller && !offerSent) {
                offerSent = true
                createAndSendOffer(pc)
            }
        }.onFailure { err ->
            Log.w(tag, "WebRTC start skipped/failed: ${err.message}")
        }
    }

    private fun startLocalVideo(
        pcFactory: PeerConnectionFactory,
        pc: PeerConnection,
        egl: EglBase,
    ) {
        val capturer = createCameraCapturer(context, front = isFrontCamera) ?: return
        videoCapturer = capturer
        val helper = SurfaceTextureHelper.create("NabdCamThread", egl.eglBaseContext)
        surfaceTextureHelper = helper
        val vSource = pcFactory.createVideoSource(capturer.isScreencast)
        videoSource = vSource
        capturer.initialize(helper, context, vSource.capturerObserver)
        capturer.startCapture(640, 480, 24)
        val vTrack = pcFactory.createVideoTrack("nabd_video_0", vSource).apply {
            setEnabled(cameraEnabled)
        }
        localVideoTrack = vTrack
        pc.addTrack(vTrack, listOf("nabd_stream"))
        localRenderer?.let { renderer ->
            runCatching { vTrack.addSink(renderer) }
        }
    }

    fun attachLocalRenderer(renderer: SurfaceViewRenderer) {
        if (localRenderer === renderer) return
        localRenderer = renderer
        eglBase?.let { egl ->
            runCatching {
                renderer.init(egl.eglBaseContext, null)
                renderer.setMirror(isFrontCamera)
                renderer.setEnableHardwareScaler(true)
                renderer.setZOrderMediaOverlay(true)
                localVideoTrack?.addSink(renderer)
            }
        }
    }

    fun attachRemoteRenderer(renderer: SurfaceViewRenderer) {
        if (remoteRenderer === renderer) return
        remoteRenderer = renderer
        eglBase?.let { egl ->
            runCatching {
                renderer.init(egl.eglBaseContext, null)
                renderer.setMirror(false)
                renderer.setEnableHardwareScaler(true)
                remoteVideoTrack?.addSink(renderer)
            }
        }
    }

    private fun attachRemoteVideoTrack(track: VideoTrack) {
        remoteVideoTrack = track
        _hasRemoteVideo.value = true
        remoteRenderer?.let { renderer ->
            runCatching { track.addSink(renderer) }
        }
    }

    fun setMuted(muted: Boolean) {
        micMuted = muted
        runCatching { localAudioTrack?.setEnabled(!muted) }
    }

    fun setSpeakerOn(enabled: Boolean) {
        speakerOn = enabled
        runCatching {
            @Suppress("DEPRECATION")
            audioManager?.isSpeakerphoneOn = enabled
        }
    }

    fun setCameraEnabled(enabled: Boolean) {
        cameraEnabled = enabled
        runCatching { localVideoTrack?.setEnabled(enabled) }
    }

    fun switchCamera() {
        val capturer = videoCapturer ?: return
        runCatching {
            capturer.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
                override fun onCameraSwitchDone(isFront: Boolean) {
                    isFrontCamera = isFront
                    runCatching { localRenderer?.setMirror(isFront) }
                }
                override fun onCameraSwitchError(error: String?) {
                    Log.w(tag, "switchCamera error: $error")
                }
            })
        }
    }

    fun handleIncomingSignals(signals: List<CallSignalDoc>, currentUid: String) {
        val pc = peerConnection ?: return
        for (signal in signals) {
            if (signal.senderId == currentUid) continue
            if (!processedSignalIds.add(signal.id)) continue
            when (signal.signalType) {
                "OFFER" -> {
                    if (isCaller) continue
                    val desc = SessionDescription(SessionDescription.Type.OFFER, signal.payload)
                    pc.setRemoteDescription(SimpleSdpObserver(
                        onSetSuccess = {
                            remoteDescriptionSet = true
                            flushPendingCandidates(pc)
                            if (!answerSent) {
                                answerSent = true
                                createAndSendAnswer(pc)
                            }
                        },
                    ), desc)
                }
                "ANSWER" -> {
                    if (!isCaller) continue
                    val desc = SessionDescription(SessionDescription.Type.ANSWER, signal.payload)
                    pc.setRemoteDescription(SimpleSdpObserver(
                        onSetSuccess = {
                            remoteDescriptionSet = true
                            flushPendingCandidates(pc)
                        },
                    ), desc)
                }
                "ICE" -> {
                    val candidate = IceCandidate(
                        signal.sdpMid,
                        signal.sdpMLineIndex.toInt(),
                        signal.payload,
                    )
                    if (remoteDescriptionSet) {
                        runCatching { pc.addIceCandidate(candidate) }
                    } else {
                        synchronized(pendingRemoteCandidates) {
                            pendingRemoteCandidates.add(candidate)
                        }
                    }
                }
            }
        }
    }

    private fun createAndSendOffer(pc: PeerConnection) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideoCall) "true" else "false"))
        }
        pc.createOffer(SimpleSdpObserver(
            onCreateSuccess = { sdp ->
                if (sdp == null || released.get()) return@SimpleSdpObserver
                pc.setLocalDescription(SimpleSdpObserver(
                    onSetSuccess = {
                        onSendSignal("OFFER", sdp.description, "", 0)
                    },
                ), sdp)
            },
        ), constraints)
    }

    private fun createAndSendAnswer(pc: PeerConnection) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideoCall) "true" else "false"))
        }
        pc.createAnswer(SimpleSdpObserver(
            onCreateSuccess = { sdp ->
                if (sdp == null || released.get()) return@SimpleSdpObserver
                pc.setLocalDescription(SimpleSdpObserver(
                    onSetSuccess = {
                        onSendSignal("ANSWER", sdp.description, "", 0)
                    },
                ), sdp)
            },
        ), constraints)
    }

    private fun flushPendingCandidates(pc: PeerConnection) {
        val copy = synchronized(pendingRemoteCandidates) {
            val out = pendingRemoteCandidates.toList()
            pendingRemoteCandidates.clear()
            out
        }
        copy.forEach { candidate ->
            runCatching { pc.addIceCandidate(candidate) }
        }
    }

    private fun configureAudioMode() {
        val am = audioManager ?: return
        runCatching {
            prevAudioMode = am.mode
            @Suppress("DEPRECATION")
            prevSpeakerOn = am.isSpeakerphoneOn
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = speakerOn
        }
    }

    fun release() {
        if (!released.compareAndSet(false, true)) return
        runCatching {
            localRenderer?.let { r ->
                localVideoTrack?.removeSink(r)
                r.release()
            }
            localRenderer = null
            remoteRenderer?.let { r ->
                remoteVideoTrack?.removeSink(r)
                r.release()
            }
            remoteRenderer = null
            videoCapturer?.let { cap ->
                runCatching { cap.stopCapture() }
                cap.dispose()
            }
            videoCapturer = null
            surfaceTextureHelper?.dispose()
            surfaceTextureHelper = null
            localVideoTrack?.dispose()
            localVideoTrack = null
            videoSource?.dispose()
            videoSource = null
            localAudioTrack?.dispose()
            localAudioTrack = null
            audioSource?.dispose()
            audioSource = null
            peerConnection?.close()
            peerConnection?.dispose()
            peerConnection = null
            factory?.dispose()
            factory = null
            eglBase?.release()
            eglBase = null
        }
        runCatching {
            audioManager?.let { am ->
                am.mode = prevAudioMode
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = prevSpeakerOn
            }
        }
    }

    private class SimpleSdpObserver(
        private val onCreateSuccess: ((SessionDescription?) -> Unit)? = null,
        private val onSetSuccess: (() -> Unit)? = null,
    ) : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) {
            onCreateSuccess?.invoke(sdp)
        }
        override fun onSetSuccess() {
            onSetSuccess?.invoke()
        }
        override fun onCreateFailure(error: String?) = Unit
        override fun onSetFailure(error: String?) = Unit
    }

    companion object {
        @Volatile
        private var factoryInitialized = false

        private fun ensureFactoryInitialized(appContext: Context) {
            if (factoryInitialized) return
            synchronized(this) {
                if (factoryInitialized) return
                val options = PeerConnectionFactory.InitializationOptions.builder(appContext)
                    .setEnableInternalTracer(false)
                    .createInitializationOptions()
                PeerConnectionFactory.initialize(options)
                factoryInitialized = true
            }
        }

        private fun createCameraCapturer(context: Context, front: Boolean): CameraVideoCapturer? {
            val enumerator = Camera2Enumerator(context)
            val deviceNames = enumerator.deviceNames
            val preferred = deviceNames.firstOrNull {
                if (front) enumerator.isFrontFacing(it) else enumerator.isBackFacing(it)
            } ?: deviceNames.firstOrNull() ?: return null
            return enumerator.createCapturer(preferred, null)
        }
    }
}

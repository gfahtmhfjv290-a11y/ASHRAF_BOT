package com.example.webrtc

import android.content.Context
import android.media.AudioManager
import android.util.Log
import com.example.model.WebRtcSignal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule

class WebRtcVoiceManager(
    context: Context,
    private val scope: CoroutineScope,
    private val onSendSignal: suspend (toUid: String, type: String, payload: String, sdpMid: String, sdpMLineIndex: Int) -> Unit,
    private val onConsumeSignal: suspend (signalId: String) -> Unit
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var factory: PeerConnectionFactory? = null
    private var audioDeviceModule: JavaAudioDeviceModule? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private val peers = mutableMapOf<String, PeerConnection>()
    private val processedSignalIds = mutableSetOf<String>()

    private val _connectedPeersCount = MutableStateFlow(0)
    val connectedPeersCount: StateFlow<Int> = _connectedPeersCount.asStateFlow()

    private val _voiceActive = MutableStateFlow(false)
    val voiceActive: StateFlow<Boolean> = _voiceActive.asStateFlow()

    private var myUid: String = ""

    private val iceServers = listOf(
        PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer()
    )

    fun startAudioEngine(currentUserId: String, hasRecordPermission: Boolean) {
        myUid = currentUserId
        if (factory != null) {
            localAudioTrack?.setEnabled(hasRecordPermission)
            return
        }
        try {
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(appContext)
                    .setEnableInternalTracer(false)
                    .createInitializationOptions()
            )
            val adm = JavaAudioDeviceModule.builder(appContext)
                .setUseHardwareAcousticEchoCanceler(true)
                .setUseHardwareNoiseSuppressor(true)
                .createAudioDeviceModule()
            audioDeviceModule = adm

            val pcf = PeerConnectionFactory.builder()
                .setAudioDeviceModule(adm)
                .createPeerConnectionFactory()
            factory = pcf

            if (hasRecordPermission) {
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
                }
                val src = pcf.createAudioSource(constraints)
                audioSource = src
                localAudioTrack = pcf.createAudioTrack("ashraf_audio_0", src).apply {
                    setEnabled(false) // muted until user sits on a mic and unmutes
                }
            }

            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = true
            _voiceActive.value = true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize WebRTC engine", e)
        }
    }

    fun setMicTransmitting(enabled: Boolean) {
        localAudioTrack?.setEnabled(enabled)
    }

    fun syncSpeakers(speakerUids: Set<String>) {
        val currentFactory = factory ?: return
        val targets = speakerUids.filter { it.isNotBlank() && it != myUid }.toSet()

        // Disconnect peers no longer speaking
        val toRemove = peers.keys.filter { it !in targets }
        toRemove.forEach { peerId ->
            peers.remove(peerId)?.dispose()
        }

        // Deterministic initiator: lexicographically smaller UID sends OFFER
        targets.forEach { remoteUid ->
            if (!peers.containsKey(remoteUid)) {
                val pc = createPeerConnection(currentFactory, remoteUid) ?: return@forEach
                peers[remoteUid] = pc
                if (myUid < remoteUid) {
                    createAndSendOffer(pc, remoteUid)
                }
            }
        }
        _connectedPeersCount.value = peers.size
    }

    fun handleIncomingSignals(signals: List<WebRtcSignal>) {
        val currentFactory = factory ?: return
        signals.forEach { signal ->
            if (!processedSignalIds.add(signal.id)) return@forEach
            val remoteUid = signal.fromUid
            if (remoteUid.isBlank() || remoteUid == myUid) return@forEach

            val pc = peers[remoteUid] ?: createPeerConnection(currentFactory, remoteUid)?.also {
                peers[remoteUid] = it
                _connectedPeersCount.value = peers.size
            } ?: return@forEach

            when (signal.signalType) {
                "OFFER" -> {
                    val offer = SessionDescription(SessionDescription.Type.OFFER, signal.sdpOrCandidate)
                    pc.setRemoteDescription(SimpleSdpObserver("setRemoteOffer"), offer)
                    createAndSendAnswer(pc, remoteUid)
                }
                "ANSWER" -> {
                    val answer = SessionDescription(SessionDescription.Type.ANSWER, signal.sdpOrCandidate)
                    pc.setRemoteDescription(SimpleSdpObserver("setRemoteAnswer"), answer)
                }
                "ICE" -> {
                    val candidate = IceCandidate(
                        signal.sdpMid,
                        signal.sdpMLineIndex,
                        signal.sdpOrCandidate
                    )
                    pc.addIceCandidate(candidate)
                }
            }
            scope.launch { onConsumeSignal(signal.id) }
        }
    }

    private fun createPeerConnection(pcf: PeerConnectionFactory, remoteUid: String): PeerConnection? {
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        val pc = pcf.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate == null) return
                scope.launch {
                    onSendSignal(
                        remoteUid,
                        "ICE",
                        candidate.sdp,
                        candidate.sdpMid ?: "0",
                        candidate.sdpMLineIndex
                    )
                }
            }

            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                Log.d(TAG, "ICE state with $remoteUid: $state")
            }

            override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
            override fun onAddStream(stream: MediaStream?) {}
            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(channel: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                Log.d(TAG, "Remote audio track received from $remoteUid")
            }
        })
        if (pc != null && localAudioTrack != null) {
            pc.addTrack(localAudioTrack, listOf("ashraf_audio_stream"))
        }
        return pc
    }

    private fun createAndSendOffer(pc: PeerConnection, remoteUid: String) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
        }
        pc.createOffer(object : SimpleSdpObserver("createOffer") {
            override fun onCreateSuccess(sdp: SessionDescription?) {
                if (sdp == null) return
                pc.setLocalDescription(SimpleSdpObserver("setLocalOffer"), sdp)
                scope.launch {
                    onSendSignal(remoteUid, "OFFER", sdp.description, "", 0)
                }
            }
        }, constraints)
    }

    private fun createAndSendAnswer(pc: PeerConnection, remoteUid: String) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
        }
        pc.createAnswer(object : SimpleSdpObserver("createAnswer") {
            override fun onCreateSuccess(sdp: SessionDescription?) {
                if (sdp == null) return
                pc.setLocalDescription(SimpleSdpObserver("setLocalAnswer"), sdp)
                scope.launch {
                    onSendSignal(remoteUid, "ANSWER", sdp.description, "", 0)
                }
            }
        }, constraints)
    }

    fun release() {
        try {
            peers.values.forEach { it.dispose() }
            peers.clear()
            processedSignalIds.clear()
            _connectedPeersCount.value = 0
            _voiceActive.value = false
            localAudioTrack?.dispose()
            localAudioTrack = null
            audioSource?.dispose()
            audioSource = null
            audioDeviceModule?.release()
            audioDeviceModule = null
            factory?.dispose()
            factory = null
            audioManager.mode = AudioManager.MODE_NORMAL
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing WebRTC engine", e)
        }
    }

    private open class SimpleSdpObserver(private val tag: String) : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {
            Log.w(TAG, "$tag create failure: $error")
        }
        override fun onSetFailure(error: String?) {
            Log.w(TAG, "$tag set failure: $error")
        }
    }

    private companion object {
        const val TAG = "WebRtcVoiceManager"
    }
}

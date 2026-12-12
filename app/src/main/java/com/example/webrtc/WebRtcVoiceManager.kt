package com.example.webrtc

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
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

    private data class PeerEntry(
        val pc: PeerConnection,
        var remoteDescriptionSet: Boolean = false,
        var hasLocalTrackAttached: Boolean = false,
        val pendingIceCandidates: MutableList<IceCandidate> = mutableListOf()
    )

    private var factory: PeerConnectionFactory? = null
    private var audioDeviceModule: JavaAudioDeviceModule? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private val peers = mutableMapOf<String, PeerEntry>()
    private val processedSignalIds = mutableSetOf<String>()
    private var lastSpeakers: Set<String> = emptySet()
    private var lastMembers: Set<String> = emptySet()
    private var lastAmISpeaker: Boolean = false

    private val _connectedPeersCount = MutableStateFlow(0)
    val connectedPeersCount: StateFlow<Int> = _connectedPeersCount.asStateFlow()

    private val _voiceActive = MutableStateFlow(false)
    val voiceActive: StateFlow<Boolean> = _voiceActive.asStateFlow()

    private val _incomingMuted = MutableStateFlow(false)
    val incomingMuted: StateFlow<Boolean> = _incomingMuted.asStateFlow()

    private var myUid: String = ""

    private val iceServers = listOf(
        PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer()
    )

    @Synchronized
    fun startAudioEngine(currentUserId: String, hasRecordPermission: Boolean) {
        myUid = currentUserId
        if (factory == null) {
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

                factory = PeerConnectionFactory.builder()
                    .setAudioDeviceModule(adm)
                    .createPeerConnectionFactory()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize WebRTC engine", e)
                return
            }
        }

        val currentFactory = factory ?: return
        var newlyCreatedTrack = false
        if (hasRecordPermission && localAudioTrack == null) {
            try {
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
                }
                val src = currentFactory.createAudioSource(constraints)
                audioSource = src
                localAudioTrack = currentFactory.createAudioTrack("ashraf_audio_0", src).apply {
                    setEnabled(false)
                }
                newlyCreatedTrack = true
            } catch (e: Exception) {
                Log.e(TAG, "Failed to create local audio track", e)
            }
        }

        if (newlyCreatedTrack) {
            val track = localAudioTrack
            if (track != null) {
                peers.forEach { (remoteUid, entry) ->
                    if (!entry.hasLocalTrackAttached) {
                        runCatching {
                            entry.pc.addTrack(track, listOf("ashraf_audio_stream"))
                            entry.hasLocalTrackAttached = true
                        }
                        if (myUid < remoteUid) {
                            createAndSendOffer(entry.pc, remoteUid)
                        }
                    }
                }
            }
        }

        configureVoiceSpeakerRouting()
        _voiceActive.value = true
    }

    private fun configureVoiceSpeakerRouting() {
        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val speaker = audioManager.availableCommunicationDevices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                }
                if (speaker != null) {
                    audioManager.setCommunicationDevice(speaker)
                }
            } else {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = true
            }
        }
    }

    @Synchronized
    fun setMicTransmitting(enabled: Boolean) {
        if (enabled && localAudioTrack == null && myUid.isNotBlank()) {
            startAudioEngine(myUid, hasRecordPermission = true)
        }
        localAudioTrack?.setEnabled(enabled)
        if (enabled) {
            configureVoiceSpeakerRouting()
        }
    }

    @Synchronized
    fun setIncomingAudioMuted(muted: Boolean) {
        _incomingMuted.value = muted
        peers.values.forEach { entry ->
            runCatching {
                entry.pc.receivers.forEach { receiver ->
                    val track = receiver.track()
                    if (track is AudioTrack) {
                        track.setEnabled(!muted)
                    }
                }
            }
        }
    }

    @Synchronized
    fun syncRoomPeers(
        speakerUids: Set<String>,
        memberUids: Set<String>,
        amISpeaker: Boolean
    ) {
        lastSpeakers = speakerUids
        lastMembers = memberUids
        lastAmISpeaker = amISpeaker

        val currentFactory = factory ?: return
        if (myUid.isBlank()) return

        // A WebRTC peer connection is needed between any two members if AT LEAST ONE is on a mic seat:
        // - If I am on a mic seat: connect to all other room members + speakers so everyone hears me.
        // - If I am listening: connect to all active mic speakers so I hear everyone speaking.
        val targets = if (amISpeaker) {
            (memberUids + speakerUids).filter { it.isNotBlank() && it != myUid }.toSet()
        } else {
            speakerUids.filter { it.isNotBlank() && it != myUid }.toSet()
        }

        val toRemove = peers.keys.filter { it !in targets }
        toRemove.forEach { peerId ->
            runCatching { peers.remove(peerId)?.pc?.dispose() }
        }

        targets.forEach { remoteUid ->
            val existing = peers[remoteUid]
            if (existing == null) {
                val entry = createPeerConnection(currentFactory, remoteUid) ?: return@forEach
                peers[remoteUid] = entry
                if (myUid < remoteUid) {
                    createAndSendOffer(entry.pc, remoteUid)
                }
            } else if (!existing.hasLocalTrackAttached && localAudioTrack != null) {
                runCatching {
                    existing.pc.addTrack(localAudioTrack, listOf("ashraf_audio_stream"))
                    existing.hasLocalTrackAttached = true
                    if (myUid < remoteUid) {
                        createAndSendOffer(existing.pc, remoteUid)
                    }
                }
            }
        }
        _connectedPeersCount.value = peers.size
    }

    @Synchronized
    fun handleIncomingSignals(signals: List<WebRtcSignal>) {
        val currentFactory = factory ?: return
        if (myUid.isBlank()) return

        signals.forEach { signal ->
            if (!processedSignalIds.add(signal.id)) return@forEach
            val remoteUid = signal.fromUid
            if (remoteUid.isBlank() || remoteUid == myUid) return@forEach

            val entry = peers[remoteUid] ?: createPeerConnection(currentFactory, remoteUid)?.also {
                peers[remoteUid] = it
                _connectedPeersCount.value = peers.size
            } ?: return@forEach

            when (signal.signalType) {
                "OFFER" -> {
                    val offer = SessionDescription(SessionDescription.Type.OFFER, signal.sdpOrCandidate)
                    entry.remoteDescriptionSet = false
                    entry.pc.setRemoteDescription(object : SimpleSdpObserver("setRemoteOffer") {
                        override fun onSetSuccess() {
                            onRemoteDescriptionApplied(remoteUid, entry)
                            createAndSendAnswer(entry.pc, remoteUid)
                        }
                    }, offer)
                }
                "ANSWER" -> {
                    val answer = SessionDescription(SessionDescription.Type.ANSWER, signal.sdpOrCandidate)
                    entry.pc.setRemoteDescription(object : SimpleSdpObserver("setRemoteAnswer") {
                        override fun onSetSuccess() {
                            onRemoteDescriptionApplied(remoteUid, entry)
                        }
                    }, answer)
                }
                "ICE" -> {
                    val candidate = IceCandidate(
                        signal.sdpMid,
                        signal.sdpMLineIndex,
                        signal.sdpOrCandidate
                    )
                    if (entry.remoteDescriptionSet) {
                        runCatching { entry.pc.addIceCandidate(candidate) }
                    } else {
                        entry.pendingIceCandidates.add(candidate)
                    }
                }
            }
            scope.launch { onConsumeSignal(signal.id) }
        }
    }

    @Synchronized
    private fun onRemoteDescriptionApplied(remoteUid: String, entry: PeerEntry) {
        if (peers[remoteUid] !== entry) return
        entry.remoteDescriptionSet = true
        if (entry.pendingIceCandidates.isNotEmpty()) {
            entry.pendingIceCandidates.forEach { candidate ->
                runCatching { entry.pc.addIceCandidate(candidate) }
            }
            entry.pendingIceCandidates.clear()
        }
    }

    private fun createPeerConnection(pcf: PeerConnectionFactory, remoteUid: String): PeerEntry? {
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
                val track = receiver?.track()
                if (track is AudioTrack) {
                    runCatching { track.setEnabled(!_incomingMuted.value) }
                }
                Log.d(TAG, "Remote audio track received from $remoteUid")
            }
        }) ?: return null

        var attached = false
        localAudioTrack?.let { track ->
            runCatching {
                pc.addTrack(track, listOf("ashraf_audio_stream"))
                attached = true
            }
        }
        return PeerEntry(pc = pc, hasLocalTrackAttached = attached)
    }

    private fun createAndSendOffer(pc: PeerConnection, remoteUid: String) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
        }
        pc.createOffer(object : SimpleSdpObserver("createOffer") {
            override fun onCreateSuccess(sdp: SessionDescription?) {
                if (sdp == null) return
                pc.setLocalDescription(object : SimpleSdpObserver("setLocalOffer") {
                    override fun onSetSuccess() {
                        scope.launch {
                            onSendSignal(remoteUid, "OFFER", sdp.description, "", 0)
                        }
                    }
                }, sdp)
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
                pc.setLocalDescription(object : SimpleSdpObserver("setLocalAnswer") {
                    override fun onSetSuccess() {
                        scope.launch {
                            onSendSignal(remoteUid, "ANSWER", sdp.description, "", 0)
                        }
                    }
                }, sdp)
            }
        }, constraints)
    }

    @Synchronized
    fun release() {
        try {
            peers.values.forEach { entry ->
                entry.pendingIceCandidates.clear()
                runCatching { entry.pc.dispose() }
            }
            peers.clear()
            processedSignalIds.clear()
            lastSpeakers = emptySet()
            lastMembers = emptySet()
            lastAmISpeaker = false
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching { audioManager.clearCommunicationDevice() }
            }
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

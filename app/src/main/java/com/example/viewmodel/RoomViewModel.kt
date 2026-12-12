package com.example.viewmodel

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.RoomMusicManager
import com.example.audio.RoomMusicState
import com.example.data.RoomRepository
import com.example.data.friendlyArabicError
import com.example.model.*
import com.example.notifications.FcmTopicManager
import com.example.notifications.NotificationHelper
import com.example.webrtc.WebRtcVoiceManager
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class RoomViewModel(
    private val roomRepository: RoomRepository,
    private val currentUserId: String,
    private val appContext: Context
) : ViewModel() {

    private val _activeRoomId = MutableStateFlow<String?>(null)
    val activeRoomId: StateFlow<String?> = _activeRoomId.asStateFlow()

    private val _roomEventMessage = MutableStateFlow<String?>(null)
    val roomEventMessage: StateFlow<String?> = _roomEventMessage.asStateFlow()

    private val _recentGiftBanner = MutableStateFlow<RoomMessage?>(null)
    val recentGiftBanner: StateFlow<RoomMessage?> = _recentGiftBanner.asStateFlow()

    private val _joinToastName = MutableStateFlow<String?>(null)
    val joinToastName: StateFlow<String?> = _joinToastName.asStateFlow()

    private val _musicMutedLocally = MutableStateFlow(false)
    val musicMutedLocally: StateFlow<Boolean> = _musicMutedLocally.asStateFlow()

    private val _isRoomBusy = MutableStateFlow(false)
    val isRoomBusy: StateFlow<Boolean> = _isRoomBusy.asStateFlow()

    // Track per-visit entry time so when you leave a room, old messages disappear from your view
    private val _sessionJoinTimeMs = MutableStateFlow(0L)

    private var lastShownGiftMsgId: String? = null
    private var initialMessagesLoadedForRoom: String? = null
    private val seenMessageIds = mutableSetOf<String>()
    private var initialMembersLoadedForRoom: String? = null
    private val knownMemberIds = mutableSetOf<String>()

    val musicManager = RoomMusicManager(appContext)
    val musicState: StateFlow<RoomMusicState> = musicManager.state

    val voiceManager = WebRtcVoiceManager(
        context = appContext,
        scope = viewModelScope,
        onSendSignal = { toUid, type, payload, mid, idx ->
            val roomId = _activeRoomId.value ?: return@WebRtcVoiceManager
            roomRepository.sendSignal(roomId, toUid, type, payload, mid, idx)
        },
        onConsumeSignal = { signalId ->
            val roomId = _activeRoomId.value ?: return@WebRtcVoiceManager
            roomRepository.consumeSignal(roomId, signalId)
        }
    )

    val micsMutedLocally: StateFlow<Boolean> = voiceManager.incomingMuted

    val roomsState: StateFlow<UiState<List<ChatRoom>>> = roomRepository.observeActiveRooms()
        .map<List<ChatRoom>, UiState<List<ChatRoom>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing rooms", fsError ?: error)
            emit(UiState.Error(friendlyArabicError(fsError ?: error)))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val globalGiftEvents: StateFlow<List<GlobalGiftEvent>> = roomRepository.observeGlobalGiftEvents()
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val activeRoom: StateFlow<ChatRoom?> = _activeRoomId
        .flatMapLatest { id ->
            if (id.isNullOrBlank()) flowOf(null)
            else roomRepository.observeRoom(id)
                .onEach { room ->
                    if (room != null && !_musicMutedLocally.value && !musicManager.state.value.isCustomFile) {
                        val matchingPreset = RoomMusicPreset.entries.firstOrNull { it.titleAr == room.musicTitle }
                        if (room.musicPlaying && matchingPreset != null) {
                            if (musicManager.state.value.activePresetKey != matchingPreset.key || !musicManager.state.value.isPlaying) {
                                musicManager.playPreset(matchingPreset)
                            }
                        } else if (!room.musicPlaying && musicManager.state.value.isPlaying && musicManager.state.value.activePresetKey != null) {
                            musicManager.stop()
                        }
                    }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    emit(null)
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val roomMessages: StateFlow<List<RoomMessage>> = combine(_activeRoomId, _sessionJoinTimeMs) { id, cutoff ->
        id to cutoff
    }.flatMapLatest { (id, cutoff) ->
        if (id.isNullOrBlank()) flowOf(emptyList())
        else roomRepository.observeRoomMessages(id)
            .onEach { list ->
                if (initialMessagesLoadedForRoom != id) {
                    seenMessageIds.clear()
                    seenMessageIds.addAll(list.map { it.id })
                    initialMessagesLoadedForRoom = id
                } else {
                    list.filter { seenMessageIds.add(it.id) }.forEach { msg ->
                        if (msg.senderId != currentUserId && msg.msgType == "TEXT") {
                            NotificationHelper.showNotification(
                                context = appContext,
                                notifType = "MESSAGE",
                                title = "رسالة جديدة من ${msg.senderName}",
                                body = msg.text,
                                notificationId = msg.id.hashCode(),
                                vibrate = false
                            )
                        }
                    }
                }
                val newestGift = list.lastOrNull { it.msgType == "GIFT" && ((it.createdAt?.toDate()?.time ?: Long.MAX_VALUE) >= cutoff) }
                if (newestGift != null && newestGift.id != lastShownGiftMsgId) {
                    lastShownGiftMsgId = newestGift.id
                    _recentGiftBanner.value = newestGift
                }
            }
            .map { list ->
                list.filter { (it.createdAt?.toDate()?.time ?: System.currentTimeMillis()) >= cutoff }
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                emit(emptyList())
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val roomMembers: StateFlow<List<RoomMember>> = _activeRoomId
        .flatMapLatest { id ->
            if (id.isNullOrBlank()) flowOf(emptyList())
            else roomRepository.observeRoomMembers(id)
                .onEach { list ->
                    if (initialMembersLoadedForRoom != id) {
                        knownMemberIds.clear()
                        knownMemberIds.addAll(list.map { it.userId })
                        initialMembersLoadedForRoom = id
                    } else {
                        list.filter { knownMemberIds.add(it.userId) }.forEach { joined ->
                            _joinToastName.value = joined.displayName
                        }
                    }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val micSeats: StateFlow<List<MicSeat>> = _activeRoomId
        .flatMapLatest { id ->
            if (id.isNullOrBlank()) flowOf(emptyList())
            else roomRepository.observeMicSeats(id)
                .onEach { seats ->
                    val mySeat = seats.firstOrNull { it.occupantUid == currentUserId }
                    val canTransmit = mySeat != null && !mySeat.micMuted && !mySeat.adminMuted
                    if (canTransmit && hasMicPermission()) {
                        voiceManager.startAudioEngine(currentUserId, hasRecordPermission = true)
                    }
                    voiceManager.setMicTransmitting(canTransmit)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val roomRoulette: StateFlow<RoomRouletteState> = _activeRoomId
        .flatMapLatest { id ->
            if (id.isNullOrBlank()) flowOf(RoomRouletteState())
            else roomRepository.observeRoomRoulette(id)
                .onEach { state ->
                    if (state.status == "FINISHED" && state.winnerUid == currentUserId && !state.winnerPrizeClaimed) {
                        roomRepository.claimRouletteWin(id)
                    }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    emit(RoomRouletteState())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), RoomRouletteState())

    init {
        viewModelScope.launch {
            combine(micSeats, roomMembers) { seats, members ->
                val activeSpeakers = seats.filter { it.occupantUid.isNotBlank() }.map { it.occupantUid }.toSet()
                val memberIds = members.map { it.userId }.toSet()
                Triple(activeSpeakers, memberIds, currentUserId in activeSpeakers)
            }.collect { (speakers, members, amISpeaker) ->
                if (_activeRoomId.value != null) {
                    voiceManager.syncRoomPeers(speakers, members, amISpeaker)
                }
            }
        }
        viewModelScope.launch {
            _activeRoomId.flatMapLatest { id ->
                if (id.isNullOrBlank()) flowOf(emptyList())
                else roomRepository.observeIncomingSignals(id, currentUserId).catch { emit(emptyList()) }
            }.collect { signals ->
                if (signals.isNotEmpty()) voiceManager.handleIncomingSignals(signals)
            }
        }
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun clearEventMessage() { _roomEventMessage.value = null }
    fun dismissGiftBanner() { _recentGiftBanner.value = null }
    fun dismissJoinToast() { _joinToastName.value = null }

    fun enterRoom(roomId: String, account: UserAccount, hasMicPermission: Boolean, onEntered: () -> Unit) {
        viewModelScope.launch {
            _isRoomBusy.value = true
            roomRepository.joinRoom(roomId, account)
                .onSuccess {
                    lastShownGiftMsgId = null
                    initialMessagesLoadedForRoom = null
                    seenMessageIds.clear()
                    initialMembersLoadedForRoom = null
                    knownMemberIds.clear()
                    _musicMutedLocally.value = false
                    _recentGiftBanner.value = null
                    _sessionJoinTimeMs.value = System.currentTimeMillis() - 10_000L
                    _joinToastName.value = account.displayName.ifBlank { "عضو" }
                    _activeRoomId.value = roomId
                    FcmTopicManager.syncRoomTopic(roomId, account.notifyMessages)
                    voiceManager.startAudioEngine(currentUserId, hasMicPermission || hasMicPermission())
                    onEntered()
                }
                .onFailure { err ->
                    _roomEventMessage.value = err.message ?: friendlyArabicError(err)
                }
            _isRoomBusy.value = false
        }
    }

    fun exitActiveRoom() {
        val id = _activeRoomId.value ?: return
        viewModelScope.launch {
            FcmTopicManager.syncRoomTopic(id, false)
            voiceManager.release()
            musicManager.release()
            _musicMutedLocally.value = false
            roomRepository.leaveRoom(id)
            _activeRoomId.value = null
            initialMessagesLoadedForRoom = null
            seenMessageIds.clear()
            initialMembersLoadedForRoom = null
            knownMemberIds.clear()
            _recentGiftBanner.value = null
            _joinToastName.value = null
        }
    }

    fun createRoom(
        name: String,
        description: String,
        coverKey: String,
        coverUrl: String,
        creator: UserAccount,
        hasMicPermission: Boolean,
        onRoomCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isRoomBusy.value = true
            roomRepository.createRoom(name, description, coverKey, coverUrl, creator)
                .onSuccess { roomId ->
                    _roomEventMessage.value = "تم إنشاء الغرفة بنجاح"
                    enterRoom(roomId, creator, hasMicPermission) { onRoomCreated(roomId) }
                }
                .onFailure { err -> _roomEventMessage.value = err.message ?: friendlyArabicError(err) }
            _isRoomBusy.value = false
        }
    }

    fun sendMessage(account: UserAccount, text: String) {
        val roomId = _activeRoomId.value ?: return
        viewModelScope.launch {
            roomRepository.sendMessage(roomId, account, text)
                .onFailure { err -> _roomEventMessage.value = err.message ?: friendlyArabicError(err) }
        }
    }

    fun deleteMessage(messageId: String) {
        val roomId = _activeRoomId.value ?: return
        viewModelScope.launch {
            roomRepository.deleteMessage(roomId, messageId)
                .onFailure { err -> _roomEventMessage.value = friendlyArabicError(err) }
        }
    }

    fun clearChatForMe() {
        _sessionJoinTimeMs.value = System.currentTimeMillis()
        _roomEventMessage.value = "تم مسح رسائل الغرفة من شاشتك"
    }

    fun clearAllRoomMessages() {
        val roomId = _activeRoomId.value ?: return
        viewModelScope.launch {
            roomRepository.clearAllRoomMessages(roomId)
                .onSuccess { _roomEventMessage.value = "تم مسح جميع رسائل الغرفة" }
                .onFailure { err -> _roomEventMessage.value = friendlyArabicError(err) }
        }
    }

    fun pinMessage(senderName: String, text: String) {
        val roomId = _activeRoomId.value ?: return
        viewModelScope.launch {
            roomRepository.pinMessage(roomId, senderName, text)
                .onSuccess { _roomEventMessage.value = "تم تثبيت الرسالة في أعلى الغرفة" }
                .onFailure { err -> _roomEventMessage.value = friendlyArabicError(err) }
        }
    }

    fun sendGift(sender: UserAccount, recipientUid: String, recipientName: String, gift: GiftCatalogItem) {
        val room = activeRoom.value ?: return
        viewModelScope.launch {
            _isRoomBusy.value = true
            roomRepository.sendGiftInRoom(room, sender, recipientUid, recipientName, gift)
                .onSuccess { _roomEventMessage.value = "تم إرسال ${gift.emoji} ${gift.arabicName} إلى $recipientName" }
                .onFailure { err -> _roomEventMessage.value = err.message ?: friendlyArabicError(err) }
            _isRoomBusy.value = false
        }
    }

    // ---- Roulette & Earnings ----

    fun configureRoulette(entryPoints: Long, winnerPrizePoints: Long) {
        val roomId = _activeRoomId.value ?: return
        viewModelScope.launch {
            roomRepository.configureRoomRoulette(roomId, entryPoints, winnerPrizePoints)
                .onSuccess { _roomEventMessage.value = "تم تحديث جولة الروليت (${entryPoints} ← ${winnerPrizePoints} نقطة)" }
                .onFailure { err -> _roomEventMessage.value = friendlyArabicError(err) }
        }
    }

    fun joinRoulette(account: UserAccount) {
        val roomId = _activeRoomId.value ?: return
        viewModelScope.launch {
            _isRoomBusy.value = true
            roomRepository.joinRoomRoulette(roomId, account)
                .onSuccess { state ->
                    if (state.status == "FINISHED") {
                        _roomEventMessage.value = if (state.winnerUid == currentUserId) {
                            "🎉 لقد فزت بالجولة (+${state.winnerPrizePoints} نقطة)!"
                        } else {
                            "😔 لم يحالفك الحظ! الفائز: ${state.winnerName}"
                        }
                    } else {
                        _roomEventMessage.value = "تم انضمامك لجولة الروليت (${state.parsedParticipants().size}/4)"
                    }
                }
                .onFailure { err -> _roomEventMessage.value = err.message ?: friendlyArabicError(err) }
            _isRoomBusy.value = false
        }
    }

    fun claimRoomOwnerEarnings(roomId: String) {
        viewModelScope.launch {
            roomRepository.claimRoomOwnerEarnings(roomId)
                .onSuccess { amount -> _roomEventMessage.value = "تم سحب $amount نقطة (حصة 10% لصاحب الغرفة)" }
                .onFailure { err -> _roomEventMessage.value = err.message ?: friendlyArabicError(err) }
        }
    }

    fun claimAppOwnerProfit(roomId: String) {
        viewModelScope.launch {
            roomRepository.claimAppOwnerProfit(roomId)
                .onSuccess { amount -> _roomEventMessage.value = "تم استلام $amount نقطة (حصة المالك 40%)" }
                .onFailure { err -> _roomEventMessage.value = err.message ?: friendlyArabicError(err) }
        }
    }

    // ---- Mics & Audio ----

    fun toggleIncomingMicsMute() {
        val next = !voiceManager.incomingMuted.value
        voiceManager.setIncomingAudioMuted(next)
        _roomEventMessage.value = if (next) "تم كتم صوت المايكات مؤقتاً" else "تم تفعيل سماع المايكات (ارفع صوت الهاتف)"
    }

    fun toggleMusicMuteLocally() {
        val next = !_musicMutedLocally.value
        _musicMutedLocally.value = next
        if (next) {
            musicManager.setVolume(0f)
            _roomEventMessage.value = "تم كتم صوت الموسيقى لديك"
        } else {
            musicManager.setVolume(0.75f)
            _roomEventMessage.value = "تم إلغاء كتم الموسيقى"
        }
    }

    fun takeMicSeat(seatIndex: Int, account: UserAccount, hasMicPermission: Boolean) {
        val roomId = _activeRoomId.value ?: return
        val effectivePermission = hasMicPermission || hasMicPermission()
        voiceManager.startAudioEngine(currentUserId, effectivePermission)
        viewModelScope.launch {
            roomRepository.takeMicSeat(roomId, seatIndex, account)
                .onSuccess {
                    if (effectivePermission) {
                        voiceManager.setMicTransmitting(true)
                        val speakers = (micSeats.value.filter { it.occupantUid.isNotBlank() }.map { it.occupantUid } + currentUserId).toSet()
                        val members = roomMembers.value.map { it.userId }.toSet()
                        voiceManager.syncRoomPeers(speakers, members, amISpeaker = true)
                    }
                    _roomEventMessage.value = "تم الصعود على المايك #${seatIndex + 1} 🎙️"
                }
                .onFailure { err -> _roomEventMessage.value = err.message ?: friendlyArabicError(err) }
        }
    }

    fun leaveMicSeat(seatIndex: Int) {
        val roomId = _activeRoomId.value ?: return
        voiceManager.setMicTransmitting(false)
        viewModelScope.launch {
            roomRepository.leaveMicSeat(roomId, seatIndex)
                .onFailure { err -> _roomEventMessage.value = friendlyArabicError(err) }
        }
    }

    fun toggleSelfMicMute(seat: MicSeat) {
        val roomId = _activeRoomId.value ?: return
        viewModelScope.launch {
            roomRepository.toggleSelfMicMute(roomId, seat)
                .onSuccess { voiceManager.setMicTransmitting(!(!seat.micMuted)) }
                .onFailure { err -> _roomEventMessage.value = err.message ?: friendlyArabicError(err) }
        }
    }

    fun modAdminMuteSeat(seat: MicSeat, mute: Boolean) {
        val roomId = _activeRoomId.value ?: return
        viewModelScope.launch {
            roomRepository.modAdminMuteSeat(roomId, seat, mute)
                .onFailure { err -> _roomEventMessage.value = err.message ?: friendlyArabicError(err) }
        }
    }

    fun modToggleSeatLock(seat: MicSeat) {
        val roomId = _activeRoomId.value ?: return
        viewModelScope.launch {
            roomRepository.modToggleSeatLock(roomId, seat)
                .onFailure { err -> _roomEventMessage.value = err.message ?: friendlyArabicError(err) }
        }
    }

    fun toggleMicsLocked(room: ChatRoom) {
        viewModelScope.launch {
            roomRepository.toggleMicsLocked(room)
                .onSuccess {
                    _roomEventMessage.value = if (!room.micsLocked) "تم قفل المايكات أمام الأعضاء" else "تم فتح المايكات للجميع"
                }
                .onFailure { err -> _roomEventMessage.value = friendlyArabicError(err) }
        }
    }

    fun updateRoomDetails(
        roomId: String,
        name: String,
        desc: String,
        coverKey: String,
        coverUrl: String,
        micsLocked: Boolean,
        locked: Boolean
    ) {
        viewModelScope.launch {
            roomRepository.updateRoomDetails(roomId, name, desc, coverKey, coverUrl, micsLocked, locked)
                .onSuccess { _roomEventMessage.value = "تم تحديث بيانات وخلفية الغرفة" }
                .onFailure { err -> _roomEventMessage.value = friendlyArabicError(err) }
        }
    }

    fun updateRoomAnnouncement(roomId: String, announcement: String, authorName: String) {
        viewModelScope.launch {
            roomRepository.updateRoomAnnouncement(roomId, announcement, authorName)
                .onSuccess {
                    _roomEventMessage.value = if (announcement.isBlank()) "تم حذف إعلان الغرفة" else "تم حفظ إعلان الغرفة للجميع"
                }
                .onFailure { err -> _roomEventMessage.value = friendlyArabicError(err) }
        }
    }

    fun playPresetMusic(preset: RoomMusicPreset, account: UserAccount, canBroadcastToRoom: Boolean) {
        _musicMutedLocally.value = false
        musicManager.setVolume(0.75f)
        musicManager.playPreset(preset)
        val roomId = _activeRoomId.value
        if (roomId != null && canBroadcastToRoom) {
            viewModelScope.launch {
                roomRepository.updateRoomMusicState(roomId, preset.titleAr, true, account.displayName)
            }
        }
        _roomEventMessage.value = "تم تشغيل: ${preset.titleAr}"
    }

    fun playLocalMusicFile(uri: Uri, account: UserAccount, canBroadcastToRoom: Boolean) {
        _musicMutedLocally.value = false
        musicManager.setVolume(0.75f)
        val trackTitle = musicManager.resolveAudioDisplayName(uri)
        musicManager.playLocalUri(uri, trackTitle)
        val roomId = _activeRoomId.value
        if (roomId != null && canBroadcastToRoom) {
            viewModelScope.launch {
                roomRepository.updateRoomMusicState(roomId, trackTitle, true, account.displayName)
            }
        }
        _roomEventMessage.value = "تم اختيار وتشغيل: $trackTitle"
    }

    fun toggleMusicPlayback(account: UserAccount, canBroadcastToRoom: Boolean) {
        val currentState = musicManager.state.value
        if (currentState.title.isBlank()) {
            val remoteTitle = activeRoom.value?.musicTitle.orEmpty()
            val preset = RoomMusicPreset.entries.firstOrNull { it.titleAr == remoteTitle } ?: RoomMusicPreset.VIOLET_CHILL
            playPresetMusic(preset, account, canBroadcastToRoom)
            return
        }
        val nowPlaying = musicManager.togglePlayPause()
        _musicMutedLocally.value = !nowPlaying
        val roomId = _activeRoomId.value
        if (roomId != null && canBroadcastToRoom) {
            viewModelScope.launch {
                roomRepository.updateRoomMusicState(roomId, currentState.title, nowPlaying, account.displayName)
            }
        }
    }

    fun stopMusic(account: UserAccount, canBroadcastToRoom: Boolean) {
        _musicMutedLocally.value = true
        musicManager.stop()
        val roomId = _activeRoomId.value
        if (roomId != null && canBroadcastToRoom) {
            viewModelScope.launch {
                roomRepository.updateRoomMusicState(roomId, "", false, account.displayName)
            }
        }
        _roomEventMessage.value = "تم إيقاف الموسيقى"
    }

    fun setMusicVolume(volume: Float) {
        _musicMutedLocally.value = volume <= 0.01f
        musicManager.setVolume(volume)
    }

    fun kickMember(room: ChatRoom, member: RoomMember) {
        viewModelScope.launch {
            roomRepository.kickMemberFromRoom(room, member)
                .onSuccess { _roomEventMessage.value = "تم طرد ${member.displayName} من الغرفة" }
                .onFailure { err -> _roomEventMessage.value = err.message ?: friendlyArabicError(err) }
        }
    }

    fun banMember(room: ChatRoom, member: RoomMember) {
        viewModelScope.launch {
            roomRepository.banMemberInRoom(room, member)
                .onSuccess { _roomEventMessage.value = "تم حظر ${member.displayName} من هذه الغرفة فقط" }
                .onFailure { err -> _roomEventMessage.value = err.message ?: friendlyArabicError(err) }
        }
    }

    fun toggleMuteMember(room: ChatRoom, member: RoomMember) {
        viewModelScope.launch {
            roomRepository.toggleMuteMemberInRoom(room, member)
                .onFailure { err -> _roomEventMessage.value = err.message ?: friendlyArabicError(err) }
        }
    }

    fun toggleRoomModerator(room: ChatRoom, member: RoomMember) {
        viewModelScope.launch {
            roomRepository.toggleRoomModerator(room, member)
                .onFailure { err -> _roomEventMessage.value = err.message ?: friendlyArabicError(err) }
        }
    }

    fun deleteOrCloseRoom(roomId: String, deletePermanently: Boolean, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            roomRepository.deleteOrCloseRoom(roomId, deletePermanently)
                .onSuccess {
                    if (_activeRoomId.value == roomId) {
                        voiceManager.release()
                        musicManager.release()
                        _activeRoomId.value = null
                    }
                    _roomEventMessage.value = if (deletePermanently) "تم حذف الغرفة" else "تم إغلاق الغرفة"
                    onDone()
                }
                .onFailure { err -> _roomEventMessage.value = friendlyArabicError(err) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceManager.release()
        musicManager.release()
    }

    private companion object {
        const val TAG = "RoomViewModel"
        const val STOP_TIMEOUT_MS = 5000L
    }
}

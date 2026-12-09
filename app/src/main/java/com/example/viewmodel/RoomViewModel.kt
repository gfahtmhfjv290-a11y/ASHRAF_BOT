package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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

    private val _isRoomBusy = MutableStateFlow(false)
    val isRoomBusy: StateFlow<Boolean> = _isRoomBusy.asStateFlow()

    private var lastShownGiftMsgId: String? = null
    private var initialMessagesLoadedForRoom: String? = null
    private val seenMessageIds = mutableSetOf<String>()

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

    val roomsState: StateFlow<UiState<List<ChatRoom>>> = roomRepository.observeActiveRooms()
        .map<List<ChatRoom>, UiState<List<ChatRoom>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing rooms", fsError ?: error)
            emit(UiState.Error(friendlyArabicError(fsError ?: error)))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val activeRoom: StateFlow<ChatRoom?> = _activeRoomId
        .flatMapLatest { id ->
            if (id.isNullOrBlank()) flowOf(null)
            else roomRepository.observeRoom(id)
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    emit(null)
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val roomMessages: StateFlow<List<RoomMessage>> = _activeRoomId
        .flatMapLatest { id ->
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
                                    notificationId = msg.id.hashCode()
                                )
                            }
                        }
                    }
                    val newestGift = list.lastOrNull { it.msgType == "GIFT" }
                    if (newestGift != null && newestGift.id != lastShownGiftMsgId) {
                        lastShownGiftMsgId = newestGift.id
                        _recentGiftBanner.value = newestGift
                    }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val roomMembers: StateFlow<List<RoomMember>> = _activeRoomId
        .flatMapLatest { id ->
            if (id.isNullOrBlank()) flowOf(emptyList())
            else roomRepository.observeRoomMembers(id)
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
                    val activeSpeakers = seats.filter { it.occupantUid.isNotBlank() }.map { it.occupantUid }.toSet()
                    voiceManager.syncSpeakers(activeSpeakers)
                    val mySeat = seats.firstOrNull { it.occupantUid == currentUserId }
                    val canTransmit = mySeat != null && !mySeat.micMuted && !mySeat.adminMuted
                    voiceManager.setMicTransmitting(canTransmit)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    init {
        viewModelScope.launch {
            _activeRoomId.flatMapLatest { id ->
                if (id.isNullOrBlank()) flowOf(emptyList())
                else roomRepository.observeIncomingSignals(id, currentUserId)
                    .catch { emit(emptyList()) }
            }.collect { signals ->
                if (signals.isNotEmpty()) {
                    voiceManager.handleIncomingSignals(signals)
                }
            }
        }
    }

    fun clearEventMessage() {
        _roomEventMessage.value = null
    }

    fun dismissGiftBanner() {
        _recentGiftBanner.value = null
    }

    fun enterRoom(roomId: String, account: UserAccount, hasMicPermission: Boolean, onEntered: () -> Unit) {
        viewModelScope.launch {
            _isRoomBusy.value = true
            roomRepository.joinRoom(roomId, account)
                .onSuccess {
                    lastShownGiftMsgId = null
                    initialMessagesLoadedForRoom = null
                    seenMessageIds.clear()
                    _recentGiftBanner.value = null
                    _activeRoomId.value = roomId
                    FcmTopicManager.syncRoomTopic(roomId, account.notifyMessages)
                    voiceManager.startAudioEngine(currentUserId, hasMicPermission)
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
            roomRepository.leaveRoom(id)
            _activeRoomId.value = null
            initialMessagesLoadedForRoom = null
            seenMessageIds.clear()
            _recentGiftBanner.value = null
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
                    enterRoom(roomId, creator, hasMicPermission) {
                        onRoomCreated(roomId)
                    }
                }
                .onFailure { err ->
                    _roomEventMessage.value = err.message ?: friendlyArabicError(err)
                }
            _isRoomBusy.value = false
        }
    }

    fun sendMessage(account: UserAccount, text: String) {
        val roomId = _activeRoomId.value ?: return
        viewModelScope.launch {
            roomRepository.sendMessage(roomId, account, text)
                .onFailure { err ->
                    _roomEventMessage.value = err.message ?: friendlyArabicError(err)
                }
        }
    }

    fun deleteMessage(messageId: String) {
        val roomId = _activeRoomId.value ?: return
        viewModelScope.launch {
            roomRepository.deleteMessage(roomId, messageId)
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

    fun takeMicSeat(seatIndex: Int, account: UserAccount, hasMicPermission: Boolean) {
        val roomId = _activeRoomId.value ?: return
        voiceManager.startAudioEngine(currentUserId, hasMicPermission)
        viewModelScope.launch {
            roomRepository.takeMicSeat(roomId, seatIndex, account)
                .onSuccess {
                    if (hasMicPermission) voiceManager.setMicTransmitting(true)
                }
                .onFailure { err ->
                    _roomEventMessage.value = err.message ?: friendlyArabicError(err)
                }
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
                .onSuccess {
                    val willBeMuted = !seat.micMuted
                    voiceManager.setMicTransmitting(!willBeMuted)
                }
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

    fun updateRoomDetails(roomId: String, name: String, desc: String, coverKey: String, micsLocked: Boolean, locked: Boolean) {
        viewModelScope.launch {
            roomRepository.updateRoomDetails(roomId, name, desc, coverKey, micsLocked, locked)
                .onSuccess { _roomEventMessage.value = "تم تحديث بيانات الغرفة" }
                .onFailure { err -> _roomEventMessage.value = friendlyArabicError(err) }
        }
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
                .onSuccess { _roomEventMessage.value = "تم حظر ${member.displayName} من الغرفة" }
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
    }

    private companion object {
        const val TAG = "RoomViewModel"
        const val STOP_TIMEOUT_MS = 5000L
    }
}

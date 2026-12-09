package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AshrafRepository
import com.example.data.friendlyArabicError
import com.example.model.*
import com.example.notifications.FcmTopicManager
import com.example.notifications.NotificationHelper
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val repository: AshrafRepository,
    val currentUserId: String,
    private val appContext: Context
) : ViewModel() {

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _darkTheme = MutableStateFlow(true)
    val darkTheme: StateFlow<Boolean> = _darkTheme.asStateFlow()

    private var initialNotificationsLoaded = false
    private val seenNotificationIds = mutableSetOf<String>()

    init {
        NotificationHelper.ensureChannels(appContext)
        viewModelScope.launch {
            repository.ensureUserInitialized().onFailure { err ->
                _actionMessage.value = friendlyArabicError(err)
            }
        }
    }

    val accountState: StateFlow<UiState<UserAccount?>> = repository.observeUserAccount(currentUserId)
        .onEach { account ->
            if (account != null && !account.banned) {
                FcmTopicManager.syncPreferencesAndToken(appContext, account) { token ->
                    if (token != account.fcmToken) {
                        viewModelScope.launch {
                            repository.updateFcmToken(token)
                        }
                    }
                }
            }
        }
        .map<UserAccount?, UiState<UserAccount?>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing account", fsError ?: error)
            emit(UiState.Error(friendlyArabicError(fsError ?: error)))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val publicProfiles: StateFlow<List<PublicProfile>> = repository.observePublicProfiles()
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val transactions: StateFlow<List<GemTransaction>> = repository.observeTransactions(currentUserId)
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val receivedGifts: StateFlow<List<ReceivedGift>> = repository.observeReceivedGifts(currentUserId)
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val friends: StateFlow<List<FriendLink>> = repository.observeFriends(currentUserId)
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val notifications: StateFlow<List<AppNotification>> = repository.observeNotifications(currentUserId)
        .onEach { list ->
            if (!initialNotificationsLoaded) {
                seenNotificationIds.addAll(list.map { it.id })
                initialNotificationsLoaded = true
            } else {
                list.filter { !it.read && seenNotificationIds.add(it.id) }.forEach { notif ->
                    NotificationHelper.showNotification(
                        context = appContext,
                        notifType = notif.notifType,
                        title = notif.title,
                        body = notif.body,
                        notificationId = notif.id.hashCode()
                    )
                }
            }
        }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val announcements: StateFlow<List<Announcement>> = repository.observeAnnouncements()
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val appConfig: StateFlow<AppConfig> = repository.observeAppConfig()
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(AppConfig())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AppConfig())

    val supportTickets: StateFlow<List<SupportTicket>> = accountState
        .flatMapLatest { state ->
            val account = (state as? UiState.Success)?.data
            val isPrivileged = account?.parsedRole == UserRole.OWNER || account?.parsedRole == UserRole.MODERATOR
            if (account == null) flowOf(emptyList())
            else repository.observeSupportTickets(currentUserId, isPrivileged)
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val allUsersForOwner: StateFlow<List<UserAccount>> = accountState
        .flatMapLatest { state ->
            val account = (state as? UiState.Success)?.data
            if (account?.parsedRole == UserRole.OWNER) {
                repository.observeAllUsersForOwner()
                    .catch { error ->
                        val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                        if (fsError == null && error is CancellationException) throw error
                        emit(emptyList())
                    }
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val _selectedTicketId = MutableStateFlow<String?>(null)
    val selectedTicketReplies: StateFlow<List<SupportReply>> = _selectedTicketId
        .flatMapLatest { id ->
            if (id.isNullOrBlank()) flowOf(emptyList())
            else repository.observeSupportReplies(id)
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    fun selectTicket(ticketId: String?) {
        _selectedTicketId.value = ticketId
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun toggleDarkTheme(enabled: Boolean) {
        _darkTheme.value = enabled
    }

    fun currentBaghdadDayIndex(): Long = repository.currentBaghdadDayIndex()

    fun claimDailyReward() {
        viewModelScope.launch {
            _isBusy.value = true
            repository.claimDailyReward()
                .onSuccess { amount ->
                    _actionMessage.value = "تم استلام $amount جوهرة بنجاح (مكافأة اليوم بتوقيت بغداد)"
                }
                .onFailure { err ->
                    _actionMessage.value = err.message ?: friendlyArabicError(err)
                }
            _isBusy.value = false
        }
    }

    fun updateProfile(
        displayName: String,
        username: String,
        bio: String,
        avatarKey: String,
        avatarUrl: String,
        profileBgKey: String,
        profileBgUrl: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateProfile(displayName, username, bio, avatarKey, avatarUrl, profileBgKey, profileBgUrl)
                .onSuccess { _actionMessage.value = "تم حفظ الملف الشخصي والخلفية بنجاح" }
                .onFailure { err -> _actionMessage.value = err.message ?: friendlyArabicError(err) }
            _isBusy.value = false
        }
    }

    fun updateNotificationSettings(
        notifyMessages: Boolean,
        notifyGifts: Boolean,
        notifyRewards: Boolean,
        notifySupport: Boolean,
        notifyAnnouncements: Boolean
    ) {
        viewModelScope.launch {
            repository.updateNotificationSettings(
                notifyMessages, notifyGifts, notifyRewards, notifySupport, notifyAnnouncements
            ).onSuccess {
                _actionMessage.value = "تم تحديث إعدادات الإشعارات الفورية"
            }.onFailure { err ->
                _actionMessage.value = friendlyArabicError(err)
            }
        }
    }

    fun sendTestPushNotification(account: UserAccount) {
        NotificationHelper.savePreferences(appContext, account)
        NotificationHelper.showNotification(
            context = appContext,
            notifType = "ANNOUNCEMENT",
            title = "اختبار إشعارات ASHRAF CHAT 💎",
            body = "نظام الإشعارات الفورية (FCM) يعمل بنجاح على جهازك يا ${account.displayName}!"
        )
        _actionMessage.value = "تم إرسال إشعار تجريبي إلى جهازك"
    }

    fun addFriend(profile: PublicProfile) {
        viewModelScope.launch {
            repository.addFriend(profile)
                .onSuccess { _actionMessage.value = "تمت إضافة ${profile.displayName} إلى الأصدقاء" }
                .onFailure { err -> _actionMessage.value = err.message ?: friendlyArabicError(err) }
        }
    }

    fun removeFriend(friendUid: String) {
        viewModelScope.launch {
            repository.removeFriend(friendUid)
                .onSuccess { _actionMessage.value = "تمت إزالة الصديق" }
                .onFailure { err -> _actionMessage.value = friendlyArabicError(err) }
        }
    }

    fun markNotificationRead(notifId: String) {
        viewModelScope.launch {
            repository.markNotificationRead(notifId)
        }
    }

    fun createSupportTicket(userName: String, subject: String, description: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.createSupportTicket(userName, subject, description)
                .onSuccess { _actionMessage.value = "تم إرسال تذكرة الدعم الفني بنجاح" }
                .onFailure { err -> _actionMessage.value = err.message ?: friendlyArabicError(err) }
            _isBusy.value = false
        }
    }

    fun sendSupportReply(ticket: SupportTicket, senderName: String, message: String, fromAdmin: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.sendSupportReply(ticket, senderName, message, fromAdmin)
                .onSuccess { _actionMessage.value = "تم إرسال الرد" }
                .onFailure { err -> _actionMessage.value = err.message ?: friendlyArabicError(err) }
            _isBusy.value = false
        }
    }

    // ---- Owner Controls ----

    fun ownerGrantGems(target: UserAccount, amount: Long) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.ownerGrantGems(target, amount)
                .onSuccess { _actionMessage.value = "تم تحديث رصيد ${target.displayName} بنجاح" }
                .onFailure { err -> _actionMessage.value = err.message ?: friendlyArabicError(err) }
            _isBusy.value = false
        }
    }

    fun ownerSetBanned(target: UserAccount, banned: Boolean) {
        viewModelScope.launch {
            repository.ownerSetUserBanned(target, banned)
                .onSuccess {
                    _actionMessage.value = if (banned) "تم حظر ${target.displayName} دائماً" else "تم فك الحظر عن ${target.displayName}"
                }
                .onFailure { err -> _actionMessage.value = err.message ?: friendlyArabicError(err) }
        }
    }

    fun ownerSetModerator(target: UserAccount, makeModerator: Boolean) {
        viewModelScope.launch {
            repository.ownerSetModeratorRole(target, makeModerator)
                .onSuccess {
                    _actionMessage.value = if (makeModerator) "تم تعيين ${target.displayName} مشرفاً عاماً" else "تم عزل ${target.displayName} من الإشراف"
                }
                .onFailure { err -> _actionMessage.value = err.message ?: friendlyArabicError(err) }
        }
    }

    fun ownerPublishAnnouncement(title: String, body: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.ownerPublishAnnouncement(title, body)
                .onSuccess { _actionMessage.value = "تم نشر الإعلان الرسمي لجميع المستخدمين" }
                .onFailure { err -> _actionMessage.value = err.message ?: friendlyArabicError(err) }
            _isBusy.value = false
        }
    }

    fun ownerUpdateConfig(roomCost: Long, ownerReward: Long, userReward: Long, maintenance: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.ownerUpdateAppConfig(roomCost, ownerReward, userReward, maintenance)
                .onSuccess { _actionMessage.value = "تم حفظ إعدادات التطبيق" }
                .onFailure { err -> _actionMessage.value = err.message ?: friendlyArabicError(err) }
            _isBusy.value = false
        }
    }

    suspend fun prepareSignOut() {
        repository.setOnlineStatus(false)
    }

    private companion object {
        const val TAG = "MainViewModel"
        const val STOP_TIMEOUT_MS = 5000L
    }
}

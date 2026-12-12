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

    private val langPrefsStorage = appContext.getSharedPreferences("viola_language_prefs", Context.MODE_PRIVATE)

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _darkTheme = MutableStateFlow(true)
    val darkTheme: StateFlow<Boolean> = _darkTheme.asStateFlow()

    private val _languagePrefs = MutableStateFlow(loadLanguagePrefs())
    val languagePrefs: StateFlow<LanguagePrefs> = _languagePrefs.asStateFlow()

    private val _referralSearchResult = MutableStateFlow<PublicProfile?>(null)
    val referralSearchResult: StateFlow<PublicProfile?> = _referralSearchResult.asStateFlow()

    private val _activeDmFriendUid = MutableStateFlow<String?>(null)
    val activeDmFriendUid: StateFlow<String?> = _activeDmFriendUid.asStateFlow()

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

    private fun loadLanguagePrefs(): LanguagePrefs {
        val code = langPrefsStorage.getString("selected_lang", AppLanguage.AR.code)
        val allowAr = langPrefsStorage.getBoolean("include_arabic", true)
        val allowEn = langPrefsStorage.getBoolean("include_english", true)
        return LanguagePrefs(
            selected = AppLanguage.fromCode(code),
            includeArabic = allowAr,
            includeEnglish = allowEn
        )
    }

    fun selectLanguage(lang: AppLanguage) {
        langPrefsStorage.edit().putString("selected_lang", lang.code).apply()
        _languagePrefs.value = _languagePrefs.value.copy(selected = lang)
    }

    fun setIncludeArabic(include: Boolean) {
        val current = _languagePrefs.value
        val nextSelected = if (!include && current.selected == AppLanguage.AR) {
            if (current.includeEnglish) AppLanguage.EN else AppLanguage.KU
        } else current.selected
        langPrefsStorage.edit()
            .putBoolean("include_arabic", include)
            .putString("selected_lang", nextSelected.code)
            .apply()
        _languagePrefs.value = current.copy(includeArabic = include, selected = nextSelected)
    }

    fun setIncludeEnglish(include: Boolean) {
        val current = _languagePrefs.value
        val nextSelected = if (!include && current.selected == AppLanguage.EN) {
            if (current.includeArabic) AppLanguage.AR else AppLanguage.KU
        } else current.selected
        langPrefsStorage.edit()
            .putBoolean("include_english", include)
            .putString("selected_lang", nextSelected.code)
            .apply()
        _languagePrefs.value = current.copy(includeEnglish = include, selected = nextSelected)
    }

    val accountState: StateFlow<UiState<UserAccount?>> = repository.observeUserAccount(currentUserId)
        .onEach { account ->
            if (account != null && !account.banned) {
                FcmTopicManager.syncPreferencesAndToken(appContext, account) { token ->
                    if (token != account.fcmToken) {
                        viewModelScope.launch { repository.updateFcmToken(token) }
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

    val incomingFriendRequests: StateFlow<List<FriendRequest>> = repository.observeIncomingFriendRequests(currentUserId)
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val outgoingFriendRequests: StateFlow<List<FriendRequest>> = repository.observeOutgoingFriendRequests(currentUserId)
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val activeDmMessages: StateFlow<List<DirectMessage>> = _activeDmFriendUid
        .flatMapLatest { friendUid ->
            if (friendUid.isNullOrBlank()) flowOf(emptyList())
            else repository.observeDirectMessages(currentUserId, friendUid)
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val notifications: StateFlow<List<AppNotification>> = repository.observeNotifications(currentUserId)
        .onEach { list ->
            val vibEnabled = (accountState.value as? UiState.Success)?.data?.vibrationEnabled ?: false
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
                        notificationId = notif.id.hashCode(),
                        vibrate = vibEnabled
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

    fun selectTicket(ticketId: String?) { _selectedTicketId.value = ticketId }
    fun clearMessage() { _actionMessage.value = null }
    fun toggleDarkTheme(enabled: Boolean) { _darkTheme.value = enabled }
    fun openDmWith(friendUid: String?) { _activeDmFriendUid.value = friendUid }
    fun clearReferralSearch() { _referralSearchResult.value = null }
    fun currentBaghdadDayIndex(): Long = repository.currentBaghdadDayIndex()

    fun completeRegistration(
        displayName: String,
        emailOrPhone: String,
        countryCode: String,
        referredByCode: String,
        newAccountCode: String,
        password: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val hash = com.example.data.AccountPasswordHelper.hashPassword(password)
            repository.completeRegistration(
                displayName = displayName,
                emailOrPhone = emailOrPhone,
                countryCode = countryCode,
                referredByCode = referredByCode,
                newAccountCode = newAccountCode,
                passwordHash = hash
            )
                .onSuccess {
                    com.example.data.AccountPasswordHelper.saveAccountCredentials(
                        context = appContext,
                        userId = currentUserId,
                        displayName = displayName.trim(),
                        contact = emailOrPhone.trim(),
                        countryCode = countryCode,
                        referralCode = newAccountCode.trim(),
                        passwordHash = hash
                    )
                    _actionMessage.value = "مرحباً بك في ديوان الأصدقاء! تم تفعيل الحساب وحفظ كلمة المرور"
                }
                .onFailure { err -> _actionMessage.value = err.message ?: friendlyArabicError(err) }
            _isBusy.value = false
        }
    }

    fun updateAccountPassword(account: UserAccount, newPassword: String) {
        if (newPassword.length < 6) {
            _actionMessage.value = "كلمة المرور يجب أن تكون 6 أحرف أو أرقام على الأقل"
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val hash = com.example.data.AccountPasswordHelper.hashPassword(newPassword)
            repository.updatePasswordHash(hash)
                .onSuccess {
                    val contact = account.phoneNumber.ifBlank { account.email }
                    com.example.data.AccountPasswordHelper.saveAccountCredentials(
                        context = appContext,
                        userId = account.userId,
                        displayName = account.displayName,
                        contact = contact,
                        countryCode = account.countryCode,
                        referralCode = account.referralCode,
                        passwordHash = hash
                    )
                    _actionMessage.value = "تم حفظ وتحديث كلمة مرور الحساب بنجاح"
                }
                .onFailure { err -> _actionMessage.value = err.message ?: friendlyArabicError(err) }
            _isBusy.value = false
        }
    }

    fun claimDailyReward() {
        viewModelScope.launch {
            _isBusy.value = true
            repository.claimDailyReward()
                .onSuccess { (gems, points) ->
                    _actionMessage.value = "تم استلام $gems جوهرة و $points نقطة بنجاح!"
                }
                .onFailure { err ->
                    _actionMessage.value = err.message ?: friendlyArabicError(err)
                }
            _isBusy.value = false
        }
    }

    fun claimWheelOfFortunePrize(prizePoints: Long) {
        viewModelScope.launch {
            repository.claimWheelOfFortunePrize(prizePoints)
                .onSuccess { won ->
                    _actionMessage.value = "🎡 مبروك! ربحت $won نقطة من عجلة الحظ!"
                }
                .onFailure { err ->
                    _actionMessage.value = err.message ?: friendlyArabicError(err)
                }
        }
    }

    fun updateProfile(
        displayName: String,
        username: String,
        bio: String,
        avatarKey: String,
        avatarUrl: String,
        avatarFrameKey: String,
        nameColorKey: String,
        profileBgKey: String,
        profileBgUrl: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateProfile(
                displayName, username, bio, avatarKey, avatarUrl,
                avatarFrameKey, nameColorKey, profileBgKey, profileBgUrl
            )
                .onSuccess { _actionMessage.value = "تم حفظ الملف الشخصي والإطارات بنجاح" }
                .onFailure { err -> _actionMessage.value = err.message ?: friendlyArabicError(err) }
            _isBusy.value = false
        }
    }

    fun updatePrivacyAndDeviceSettings(
        disableFriendRequests: Boolean,
        hideProfileInfo: Boolean,
        vibrationEnabled: Boolean
    ) {
        viewModelScope.launch {
            repository.updatePrivacyAndDeviceSettings(disableFriendRequests, hideProfileInfo, vibrationEnabled)
                .onSuccess { _actionMessage.value = "تم تحديث إعدادات الخصوصية والاهتزاز" }
                .onFailure { err -> _actionMessage.value = err.message ?: friendlyArabicError(err) }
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
            repository.updateNotificationSettings(notifyMessages, notifyGifts, notifyRewards, notifySupport, notifyAnnouncements)
                .onSuccess { _actionMessage.value = "تم تحديث إعدادات الإشعارات الفورية" }
                .onFailure { err -> _actionMessage.value = friendlyArabicError(err) }
        }
    }

    fun sendTestPushNotification(account: UserAccount) {
        NotificationHelper.savePreferences(appContext, account)
        NotificationHelper.showNotification(
            context = appContext,
            notifType = "ANNOUNCEMENT",
            title = "إشعار ديوان الأصدقاء 💙",
            body = "الإشعارات تعمل بنجاح يا ${account.displayName}!",
            vibrate = account.vibrationEnabled
        )
        _actionMessage.value = "تم إرسال إشعار تجريبي"
    }

    fun searchByReferralCode(code: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.findUserByReferralCode(code)
                .onSuccess { found ->
                    _referralSearchResult.value = found
                    if (found == null) _actionMessage.value = "لم يتم العثور على مستخدم بهذا الكود"
                }
                .onFailure { err -> _actionMessage.value = friendlyArabicError(err) }
            _isBusy.value = false
        }
    }

    fun sendFriendRequest(sender: UserAccount, target: PublicProfile) {
        viewModelScope.launch {
            repository.sendFriendRequest(sender, target)
                .onSuccess { delivered ->
                    // When target enabled "Disable Friendship", sender receives NOTHING
                    if (delivered) {
                        _actionMessage.value = "تم إرسال طلب الصداقة إلى ${target.displayName}"
                    }
                }
                .onFailure { err ->
                    _actionMessage.value = err.message ?: friendlyArabicError(err)
                }
        }
    }

    fun acceptFriendRequest(request: FriendRequest, myAccount: UserAccount) {
        viewModelScope.launch {
            repository.acceptFriendRequest(request, myAccount)
                .onSuccess { _actionMessage.value = "أصبحتما أصدقاء الآن! يمكنك الدردشة وحذف الطلب متى شئت" }
                .onFailure { err -> _actionMessage.value = err.message ?: friendlyArabicError(err) }
        }
    }

    fun deleteFriendRequest(requestId: String) {
        viewModelScope.launch {
            repository.deleteFriendRequest(requestId)
                .onSuccess { _actionMessage.value = "تم حذف طلب الصداقة" }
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

    fun sendDirectMessage(sender: UserAccount, recipientUid: String, text: String, imageUrl: String = "") {
        viewModelScope.launch {
            repository.sendDirectMessage(sender, recipientUid, text, imageUrl)
                .onFailure { err -> _actionMessage.value = err.message ?: friendlyArabicError(err) }
        }
    }

    fun markNotificationRead(notifId: String) {
        viewModelScope.launch { repository.markNotificationRead(notifId) }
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

    fun ownerGrantBalance(target: UserAccount, gemsDelta: Long, pointsDelta: Long) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.ownerGrantBalance(target, gemsDelta, pointsDelta)
                .onSuccess { _actionMessage.value = "تم تحديث رصيد ${target.displayName} بنجاح" }
                .onFailure { err -> _actionMessage.value = err.message ?: friendlyArabicError(err) }
            _isBusy.value = false
        }
    }

    fun ownerSetBanned(target: UserAccount, banned: Boolean) {
        viewModelScope.launch {
            repository.ownerSetUserBanned(target, banned)
                .onSuccess {
                    _actionMessage.value = if (banned) "تم حظر ${target.displayName} من التطبيق نهائياً" else "تم فك الحظر عن ${target.displayName}"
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

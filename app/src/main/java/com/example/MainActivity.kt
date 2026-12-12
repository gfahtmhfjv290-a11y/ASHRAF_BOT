package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.audio.AlarmManagerHelper
import com.example.audio.AlarmPlaybackController
import com.example.data.AshrafRepository
import com.example.data.RoomRepository
import com.example.data.authStateFlow
import com.example.data.signOutSession
import com.example.model.*
import com.example.ui.components.GlobalGiftBroadcastBanner
import com.example.ui.screens.*
import com.example.ui.theme.AshrafChatTheme
import com.example.ui.theme.GoldRoyal
import com.example.ui.theme.RubyAlert
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.RoomViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleAlarmStopIntent(intent)
        setContent {
            AshrafChatApp()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAlarmStopIntent(intent)
    }

    private fun handleAlarmStopIntent(intent: Intent?) {
        if (intent?.action == AlarmManagerHelper.ACTION_STOP_ALARM) {
            AlarmPlaybackController.stopAlarmRing(this)
        }
    }
}

private enum class MainTab(val route: String, val icon: ImageVector) {
    HOME("home", Icons.Filled.Home),
    ROOMS("rooms", Icons.Filled.Forum),
    FRIENDS("friends", Icons.Filled.People),
    WALLET("wallet", Icons.Filled.AccountBalanceWallet),
    PROFILE("profile", Icons.Filled.Person);

    fun label(labels: LocalizedLabels): String = when (this) {
        HOME -> labels.navHome
        ROOMS -> labels.navRooms
        FRIENDS -> labels.navFriends
        WALLET -> labels.navWallet
        PROFILE -> labels.navProfile
    }
}

private enum class SubPage {
    NONE, SUPPORT, NOTIFICATIONS, OWNER_PANEL
}

@Composable
fun AshrafChatApp() {
    val context = LocalContext.current
    var showSplash by remember { mutableStateOf(true) }
    var darkThemeState by remember { mutableStateOf(true) }
    var showPasswordRecoveryDialog by remember { mutableStateOf(false) }

    var languagePrefs by remember {
        val prefs = context.applicationContext.getSharedPreferences("viola_language_prefs", Context.MODE_PRIVATE)
        mutableStateOf(
            LanguagePrefs(
                selected = AppLanguage.fromCode(prefs.getString("selected_lang", AppLanguage.AR.code)),
                includeArabic = prefs.getBoolean("include_arabic", true),
                includeEnglish = prefs.getBoolean("include_english", true)
            )
        )
    }

    val labels = remember(languagePrefs.selected) { localizedLabelsFor(languagePrefs.selected) }

    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    CompositionLocalProvider(LocalAppLabels provides labels) {
        AshrafChatTheme(
            darkTheme = darkThemeState,
            layoutDirection = languagePrefs.selected.layoutDirection
        ) {
            if (showSplash) {
                SplashScreen(onFinished = { showSplash = false })
            } else {
                val user = currentUser
                if (user == null) {
                    AuthScreen(
                        onAuthSuccess = {},
                        onOpenForgotPassword = { showPasswordRecoveryDialog = true }
                    )
                } else {
                    val uid = user.uid
                    key(uid) {
                        AuthenticatedShell(
                            currentUserId = uid,
                            darkThemeEnabled = darkThemeState,
                            onDarkThemeChanged = { darkThemeState = it },
                            onLanguageSynced = { languagePrefs = it }
                        )
                    }
                }
            }

            if (showPasswordRecoveryDialog) {
                ForgotPasswordRecoveryDialog(
                    startedSignedOut = true,
                    onDismiss = { showPasswordRecoveryDialog = false },
                    onRecoveryComplete = { message ->
                        showPasswordRecoveryDialog = false
                        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                    }
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedShell(
    currentUserId: String,
    darkThemeEnabled: Boolean,
    onDarkThemeChanged: (Boolean) -> Unit,
    onLanguageSynced: (LanguagePrefs) -> Unit
) {
    val context = LocalContext.current
    val labels = LocalAppLabels.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val mainViewModel: MainViewModel = viewModel(
        key = "main_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                MainViewModel(AshrafRepository(db), currentUserId, app.applicationContext)
            }
        }
    )

    val roomViewModel: RoomViewModel = viewModel(
        key = "room_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                RoomViewModel(RoomRepository(db), currentUserId, app.applicationContext)
            }
        }
    )

    val accountState by mainViewModel.accountState.collectAsStateWithLifecycle()
    val publicProfiles by mainViewModel.publicProfiles.collectAsStateWithLifecycle()
    val transactions by mainViewModel.transactions.collectAsStateWithLifecycle()
    val receivedGifts by mainViewModel.receivedGifts.collectAsStateWithLifecycle()
    val friends by mainViewModel.friends.collectAsStateWithLifecycle()
    val incomingFriendRequests by mainViewModel.incomingFriendRequests.collectAsStateWithLifecycle()
    val outgoingFriendRequests by mainViewModel.outgoingFriendRequests.collectAsStateWithLifecycle()
    val referralSearchResult by mainViewModel.referralSearchResult.collectAsStateWithLifecycle()
    val activeDmMessages by mainViewModel.activeDmMessages.collectAsStateWithLifecycle()
    val notifications by mainViewModel.notifications.collectAsStateWithLifecycle()
    val announcements by mainViewModel.announcements.collectAsStateWithLifecycle()
    val appConfig by mainViewModel.appConfig.collectAsStateWithLifecycle()
    val supportTickets by mainViewModel.supportTickets.collectAsStateWithLifecycle()
    val selectedTicketReplies by mainViewModel.selectedTicketReplies.collectAsStateWithLifecycle()
    val allUsersForOwner by mainViewModel.allUsersForOwner.collectAsStateWithLifecycle()
    val languagePrefs by mainViewModel.languagePrefs.collectAsStateWithLifecycle()
    val mainMessage by mainViewModel.actionMessage.collectAsStateWithLifecycle()
    val isMainBusy by mainViewModel.isBusy.collectAsStateWithLifecycle()

    LaunchedEffect(languagePrefs) {
        onLanguageSynced(languagePrefs)
    }

    val roomsState by roomViewModel.roomsState.collectAsStateWithLifecycle()
    val activeRoom by roomViewModel.activeRoom.collectAsStateWithLifecycle()
    val roomMessages by roomViewModel.roomMessages.collectAsStateWithLifecycle()
    val roomMembers by roomViewModel.roomMembers.collectAsStateWithLifecycle()
    val micSeats by roomViewModel.micSeats.collectAsStateWithLifecycle()
    val roomRoulette by roomViewModel.roomRoulette.collectAsStateWithLifecycle()
    val globalGiftEvents by roomViewModel.globalGiftEvents.collectAsStateWithLifecycle()
    val recentGiftBanner by roomViewModel.recentGiftBanner.collectAsStateWithLifecycle()
    val joinToastName by roomViewModel.joinToastName.collectAsStateWithLifecycle()
    val connectedVoicePeers by roomViewModel.voiceManager.connectedPeersCount.collectAsStateWithLifecycle()
    val musicState by roomViewModel.musicState.collectAsStateWithLifecycle()
    val musicMutedLocally by roomViewModel.musicMutedLocally.collectAsStateWithLifecycle()
    val micsMutedLocally by roomViewModel.micsMutedLocally.collectAsStateWithLifecycle()
    val roomMessage by roomViewModel.roomEventMessage.collectAsStateWithLifecycle()
    val isRoomBusy by roomViewModel.isRoomBusy.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(MainTab.HOME) }
    var walletInitialTab by remember { mutableIntStateOf(0) }
    var subPage by remember { mutableStateOf(SubPage.NONE) }
    var dismissedGlobalGiftId by remember { mutableStateOf<String?>(null) }

    val latestGlobalGift = remember(globalGiftEvents, dismissedGlobalGiftId) {
        globalGiftEvents.lastOrNull()?.takeIf { it.id != dismissedGlobalGiftId }
    }

    LaunchedEffect(latestGlobalGift?.id) {
        val currentGiftId = latestGlobalGift?.id ?: return@LaunchedEffect
        delay(8000L)
        if (dismissedGlobalGiftId != currentGiftId) {
            dismissedGlobalGiftId = currentGiftId
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = {}
    )

    LaunchedEffect(currentUserId) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(mainMessage, accountState) {
        val account = (accountState as? UiState.Success)?.data
        if (account != null && mainMessage != null) {
            snackbarHostState.showSnackbar(mainMessage!!)
            mainViewModel.clearMessage()
        }
    }

    LaunchedEffect(roomMessage) {
        roomMessage?.let {
            snackbarHostState.showSnackbar(it)
            roomViewModel.clearEventMessage()
        }
    }

    val performSignOut: () -> Unit = {
        signOutSession(
            credentialManager = credentialManager,
            scope = scope,
            onPreSignOut = {
                roomViewModel.exitActiveRoom()
                mainViewModel.prepareSignOut()
            }
        )
    }

    when (val state = accountState) {
        is UiState.Loading -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = GoldRoyal)
            }
        }

        is UiState.Error -> {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        state.message,
                        color = MaterialTheme.colorScheme.error
                    )
                    OutlinedButton(onClick = performSignOut) {
                        Text(labels.signOut)
                    }
                }
            }
        }

        is UiState.Success -> {
            val account = state.data

            if (account == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (mainMessage != null) {
                            Text(
                                text = mainMessage!!,
                                color = MaterialTheme.colorScheme.error
                            )
                            OutlinedButton(onClick = performSignOut) {
                                Text(labels.signOut)
                            }
                        } else {
                            CircularProgressIndicator(color = GoldRoyal)
                            Text("جاري تجهيز حسابك...")
                        }
                    }
                }
            } else if (account.banned) {
                BannedAccountScreen(onSignOut = performSignOut)
            } else if (!account.registrationCompleted) {
                RegistrationCompletionScreen(
                    account = account,
                    isSubmitting = isMainBusy,
                    errorText = mainMessage,
                    onCompleteRegistration = { name, contact, countryCode, referredBy, newCode, password ->
                        mainViewModel.completeRegistration(
                            displayName = name,
                            emailOrPhone = contact,
                            countryCode = countryCode,
                            referredByCode = referredBy,
                            newAccountCode = newCode,
                            password = password
                        )
                    },
                    onSignOut = performSignOut
                )
            } else {
                val roomsList = (roomsState as? UiState.Success)?.data ?: emptyList()
                val unreadCount = notifications.count { !it.read }
                val pendingFriendsCount = incomingFriendRequests.count { it.status == "PENDING" }

                // Priority 1: Active Chat Room full screen
                val joinedRoom = activeRoom
                if (joinedRoom != null) {
                    val canBroadcastMusic =
                        account.parsedRole == UserRole.OWNER ||
                            joinedRoom.creatorId == account.userId ||
                            account.userId in joinedRoom.moderatorIds

                    Box(modifier = Modifier.fillMaxSize()) {
                        ChatRoomScreen(
                            room = joinedRoom,
                            account = account,
                            members = roomMembers,
                            messages = roomMessages,
                            micSeats = micSeats,
                            rouletteState = roomRoulette,
                            recentGiftBanner = recentGiftBanner,
                            globalGiftEvent = latestGlobalGift,
                            joinToastName = joinToastName,
                            connectedVoicePeers = connectedVoicePeers,
                            musicState = musicState,
                            musicMutedLocally = musicMutedLocally,
                            micsMutedLocally = micsMutedLocally,
                            isRoomBusy = isRoomBusy,
                            onDismissGiftBanner = { roomViewModel.dismissGiftBanner() },
                            onDismissGlobalGift = { dismissedGlobalGiftId = latestGlobalGift?.id },
                            onDismissJoinToast = { roomViewModel.dismissJoinToast() },
                            onLeaveRoom = { roomViewModel.exitActiveRoom() },
                            onSendMessage = { text -> roomViewModel.sendMessage(account, text) },
                            onDeleteMessage = { msgId -> roomViewModel.deleteMessage(msgId) },
                            onClearChatForMe = { roomViewModel.clearChatForMe() },
                            onClearAllRoomMessages = { roomViewModel.clearAllRoomMessages() },
                            onPinMessage = { sender, text -> roomViewModel.pinMessage(sender, text) },
                            onTakeMicSeat = { idx, perm -> roomViewModel.takeMicSeat(idx, account, perm) },
                            onLeaveMicSeat = { idx -> roomViewModel.leaveMicSeat(idx) },
                            onToggleSelfMicMute = { seat -> roomViewModel.toggleSelfMicMute(seat) },
                            onModAdminMuteSeat = { seat, mute -> roomViewModel.modAdminMuteSeat(seat, mute) },
                            onModToggleSeatLock = { seat -> roomViewModel.modToggleSeatLock(seat) },
                            onToggleMicsLocked = { roomViewModel.toggleMicsLocked(joinedRoom) },
                            onToggleMicsMutedLocally = { roomViewModel.toggleIncomingMicsMute() },
                            onToggleMusicMuteLocally = { roomViewModel.toggleMusicMuteLocally() },
                            onSendGift = { rUid, rName, gift -> roomViewModel.sendGift(account, rUid, rName, gift) },
                            onAddFriendFromMember = { member ->
                                val profile = publicProfiles.firstOrNull { it.userId == member.userId }
                                    ?: PublicProfile(
                                        userId = member.userId,
                                        referralCode = member.referralCode,
                                        displayName = member.displayName,
                                        avatarKey = member.avatarKey,
                                        avatarUrl = member.avatarUrl,
                                        avatarFrameKey = member.avatarFrameKey,
                                        nameColorKey = member.nameColorKey,
                                        disableFriendRequests = member.disableFriendRequests,
                                        hideProfileInfo = member.hideProfileInfo
                                    )
                                mainViewModel.sendFriendRequest(account, profile)
                            },
                            onJoinRoulette = { roomViewModel.joinRoulette(account) },
                            onConfigureRoulette = { entryPts, prizePts ->
                                roomViewModel.configureRoulette(entryPts, prizePts)
                            },
                            onClaimRoomEarnings = { roomViewModel.claimRoomOwnerEarnings(joinedRoom.id) },
                            onClaimAppOwnerProfit = { roomViewModel.claimAppOwnerProfit(joinedRoom.id) },
                            onKickMember = { member -> roomViewModel.kickMember(joinedRoom, member) },
                            onBanMember = { member -> roomViewModel.banMember(joinedRoom, member) },
                            onToggleMuteMember = { member -> roomViewModel.toggleMuteMember(joinedRoom, member) },
                            onToggleRoomModerator = { member -> roomViewModel.toggleRoomModerator(joinedRoom, member) },
                            onUpdateRoomDetails = { name, desc, cover, coverUrl, micsLocked, locked ->
                                roomViewModel.updateRoomDetails(joinedRoom.id, name, desc, cover, coverUrl, micsLocked, locked)
                            },
                            onUpdateRoomAnnouncement = { announcement ->
                                roomViewModel.updateRoomAnnouncement(joinedRoom.id, announcement, account.displayName)
                            },
                            onPlayPresetMusic = { preset ->
                                roomViewModel.playPresetMusic(preset, account, canBroadcastMusic)
                            },
                            onPlayLocalMusicFile = { uri ->
                                roomViewModel.playLocalMusicFile(uri, account, canBroadcastMusic)
                            },
                            onToggleMusicPlayback = {
                                roomViewModel.toggleMusicPlayback(account, canBroadcastMusic)
                            },
                            onStopMusic = {
                                roomViewModel.stopMusic(account, canBroadcastMusic)
                            },
                            onSetMusicVolume = { volume ->
                                roomViewModel.setMusicVolume(volume)
                            },
                            onDeleteOrCloseRoom = { deletePerm ->
                                roomViewModel.deleteOrCloseRoom(joinedRoom.id, deletePerm)
                            }
                        )

                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .safeDrawingPadding()
                                .padding(top = 60.dp)
                        )
                    }
                    return
                }

                // Priority 2: Sub-Pages
                when (subPage) {
                    SubPage.SUPPORT -> {
                        Box(modifier = Modifier.fillMaxSize()) {
                            SupportScreen(
                                account = account,
                                tickets = supportTickets,
                                selectedReplies = selectedTicketReplies,
                                isBusy = isMainBusy,
                                onSelectTicket = { mainViewModel.selectTicket(it) },
                                onCreateTicket = { subj, desc ->
                                    mainViewModel.createSupportTicket(account.displayName, subj, desc)
                                },
                                onSendReply = { ticket, msg, fromAdmin ->
                                    mainViewModel.sendSupportReply(ticket, account.displayName, msg, fromAdmin)
                                },
                                onBack = { subPage = SubPage.NONE }
                            )

                            SnackbarHost(
                                hostState = snackbarHostState,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .navigationBarsPadding()
                            )
                        }
                        return
                    }

                    SubPage.NOTIFICATIONS -> {
                        NotificationsScreen(
                            notifications = notifications,
                            onMarkRead = { mainViewModel.markNotificationRead(it) },
                            onBack = { subPage = SubPage.NONE }
                        )
                        return
                    }

                    SubPage.OWNER_PANEL -> {
                        Box(modifier = Modifier.fillMaxSize()) {
                            OwnerDashboardScreen(
                                ownerAccount = account,
                                allUsers = allUsersForOwner,
                                allRooms = roomsList,
                                supportTickets = supportTickets,
                                appConfig = appConfig,
                                isBusy = isMainBusy,
                                onGrantBalance = { target, gemsDelta, pointsDelta ->
                                    mainViewModel.ownerGrantBalance(target, gemsDelta, pointsDelta)
                                },
                                onSetBanned = { target, banned ->
                                    mainViewModel.ownerSetBanned(target, banned)
                                },
                                onSetModerator = { target, mod ->
                                    mainViewModel.ownerSetModerator(target, mod)
                                },
                                onCloseOrDeleteRoom = { roomId, perm ->
                                    roomViewModel.deleteOrCloseRoom(roomId, perm)
                                },
                                onPublishAnnouncement = { t, b ->
                                    mainViewModel.ownerPublishAnnouncement(t, b)
                                },
                                onUpdateAppConfig = { fee, oRew, uRew, maint ->
                                    mainViewModel.ownerUpdateConfig(fee, oRew, uRew, maint)
                                },
                                onOpenSupport = { subPage = SubPage.SUPPORT },
                                onBack = { subPage = SubPage.NONE }
                            )

                            SnackbarHost(
                                hostState = snackbarHostState,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .navigationBarsPadding()
                            )
                        }
                        return
                    }

                    SubPage.NONE -> Unit
                }

                // Priority 3: Main Adaptive Navigation Shell
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useRail = maxWidth >= 600.dp

                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            if (!useRail) {
                                NavigationBar {
                                    MainTab.entries.forEach { tab ->
                                        val tabLabel = tab.label(labels)
                                        NavigationBarItem(
                                            selected = currentTab == tab,
                                            onClick = { currentTab = tab },
                                            icon = {
                                                if (tab == MainTab.FRIENDS && pendingFriendsCount > 0) {
                                                    BadgedBox(
                                                        badge = {
                                                            Badge(containerColor = RubyAlert) {
                                                                Text(pendingFriendsCount.toString())
                                                            }
                                                        }
                                                    ) {
                                                        Icon(tab.icon, contentDescription = tabLabel)
                                                    }
                                                } else {
                                                    Icon(tab.icon, contentDescription = tabLabel)
                                                }
                                            },
                                            label = { Text(tabLabel) },
                                            modifier = Modifier.testTag("nav_tab_${tab.route}")
                                        )
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            if (useRail) {
                                NavigationRail {
                                    Spacer(Modifier.height(12.dp))
                                    MainTab.entries.forEach { tab ->
                                        val tabLabel = tab.label(labels)
                                        NavigationRailItem(
                                            selected = currentTab == tab,
                                            onClick = { currentTab = tab },
                                            icon = {
                                                if (tab == MainTab.FRIENDS && pendingFriendsCount > 0) {
                                                    BadgedBox(
                                                        badge = {
                                                            Badge(containerColor = RubyAlert) {
                                                                Text(pendingFriendsCount.toString())
                                                            }
                                                        }
                                                    ) {
                                                        Icon(tab.icon, contentDescription = tabLabel)
                                                    }
                                                } else {
                                                    Icon(tab.icon, contentDescription = tabLabel)
                                                }
                                            },
                                            label = { Text(tabLabel) },
                                            modifier = Modifier.testTag("rail_tab_${tab.route}")
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                Column(
                                    modifier = Modifier
                                        .widthIn(max = 760.dp)
                                        .fillMaxSize()
                                ) {
                                    GlobalGiftBroadcastBanner(
                                        event = latestGlobalGift,
                                        onDismiss = { dismissedGlobalGiftId = latestGlobalGift?.id }
                                    )
                                    Crossfade(
                                        targetState = currentTab,
                                        animationSpec = tween(220),
                                        label = "main_tab_crossfade",
                                        modifier = Modifier.weight(1f).fillMaxWidth()
                                    ) { tab ->
                                        when (tab) {
                                            MainTab.HOME -> HomeScreen(
                                                account = account,
                                                rooms = roomsList,
                                                announcements = announcements,
                                                unreadNotificationsCount = unreadCount,
                                                baghdadDayIndex = mainViewModel.currentBaghdadDayIndex(),
                                                isBusy = isMainBusy,
                                                onClaimDailyReward = { mainViewModel.claimDailyReward() },
                                                onClaimWheelPrize = { prize -> mainViewModel.claimWheelOfFortunePrize(prize) },
                                                onOpenRoom = { room ->
                                                    roomViewModel.enterRoom(room.id, account, false) {}
                                                },
                                                onNavigateToRooms = { currentTab = MainTab.ROOMS },
                                                onNavigateToStore = {
                                                    walletInitialTab = 2
                                                    currentTab = MainTab.WALLET
                                                },
                                                onNavigateToSupport = { subPage = SubPage.SUPPORT },
                                                onNavigateToNotifications = { subPage = SubPage.NOTIFICATIONS },
                                                onNavigateToOwnerPanel = { subPage = SubPage.OWNER_PANEL }
                                            )

                                            MainTab.ROOMS -> RoomsListScreen(
                                                account = account,
                                                roomsState = roomsState,
                                                roomCreationCost = appConfig.roomCreationCost,
                                                isBusy = isRoomBusy,
                                                onEnterRoom = { room ->
                                                    roomViewModel.enterRoom(room.id, account, false) {}
                                                },
                                                onCreateRoom = { name, desc, coverKey, coverUrl ->
                                                    roomViewModel.createRoom(
                                                        name, desc, coverKey, coverUrl, account, false
                                                    ) {}
                                                }
                                            )

                                            MainTab.FRIENDS -> FriendsScreen(
                                                currentAccount = account,
                                                friends = friends,
                                                incomingRequests = incomingFriendRequests,
                                                outgoingRequests = outgoingFriendRequests,
                                                publicProfiles = publicProfiles,
                                                referralSearchResult = referralSearchResult,
                                                activeDmMessages = activeDmMessages,
                                                isBusy = isMainBusy,
                                                onSearchByReferralCode = { mainViewModel.searchByReferralCode(it) },
                                                onClearReferralSearch = { mainViewModel.clearReferralSearch() },
                                                onSendFriendRequest = { target -> mainViewModel.sendFriendRequest(account, target) },
                                                onAcceptFriendRequest = { req -> mainViewModel.acceptFriendRequest(req, account) },
                                                onDeleteFriendRequest = { reqId -> mainViewModel.deleteFriendRequest(reqId) },
                                                onRemoveFriend = { uid -> mainViewModel.removeFriend(uid) },
                                                onOpenDmChat = { friendUid -> mainViewModel.openDmWith(friendUid) },
                                                onSendDirectMessage = { toUid, text, imgUrl ->
                                                    mainViewModel.sendDirectMessage(account, toUid, text, imgUrl)
                                                }
                                            )

                                            MainTab.WALLET -> WalletRewardsStoreScreen(
                                                account = account,
                                                transactions = transactions,
                                                receivedGifts = receivedGifts,
                                                baghdadDayIndex = mainViewModel.currentBaghdadDayIndex(),
                                                isBusy = isMainBusy,
                                                initialTab = walletInitialTab,
                                                onClaimDailyReward = { mainViewModel.claimDailyReward() },
                                                onClaimWheelPrize = { prize -> mainViewModel.claimWheelOfFortunePrize(prize) },
                                                onNavigateToRooms = { currentTab = MainTab.ROOMS }
                                            )

                                            MainTab.PROFILE -> ProfileAndSettingsScreen(
                                                account = account,
                                                receivedGifts = receivedGifts,
                                                friendsCount = friends.size,
                                                unreadNotificationsCount = unreadCount,
                                                fcmConnected = account.fcmToken.isNotBlank(),
                                                darkThemeEnabled = darkThemeEnabled,
                                                languagePrefs = languagePrefs,
                                                isBusy = isMainBusy,
                                                onUpdateProfile = { name, uname, bio, aKey, aUrl, frameKey, nameColorKey, bgKey, bgUrl ->
                                                    mainViewModel.updateProfile(
                                                        name, uname, bio, aKey, aUrl,
                                                        frameKey, nameColorKey, bgKey, bgUrl
                                                    )
                                                },
                                                onUpdatePrivacyAndDeviceSettings = { disableFriends, hideInfo, vib ->
                                                    mainViewModel.updatePrivacyAndDeviceSettings(disableFriends, hideInfo, vib)
                                                },
                                                onSelectLanguage = { mainViewModel.selectLanguage(it) },
                                                onSetIncludeArabic = { mainViewModel.setIncludeArabic(it) },
                                                onSetIncludeEnglish = { mainViewModel.setIncludeEnglish(it) },
                                                onUpdateNotificationSettings = { m, g, r, s, a ->
                                                    mainViewModel.updateNotificationSettings(m, g, r, s, a)
                                                },
                                                onSendTestPushNotification = {
                                                    mainViewModel.sendTestPushNotification(account)
                                                },
                                                onToggleDarkTheme = onDarkThemeChanged,
                                                onOpenNotifications = { subPage = SubPage.NOTIFICATIONS },
                                                onOpenSupport = { subPage = SubPage.SUPPORT },
                                                onOpenOwnerPanel = { subPage = SubPage.OWNER_PANEL },
                                                onUpdatePassword = { newPass ->
                                                    mainViewModel.updateAccountPassword(account, newPass)
                                                },
                                                onSignOut = performSignOut
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

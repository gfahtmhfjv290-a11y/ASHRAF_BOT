
package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.audio.RoomMusicState
import com.example.data.AshrafRepository
import com.example.data.RoomRepository
import com.example.data.authStateFlow
import com.example.data.signOutSession
import com.example.model.UiState
import com.example.model.UserRole
import com.example.ui.screens.*
import com.example.ui.theme.AshrafChatTheme
import com.example.ui.theme.GoldRoyal
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.RoomViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AshrafChatApp()
        }
    }
}

private enum class MainTab(val route: String, val labelRes: Int, val icon: ImageVector) {
    HOME("home", R.string.nav_home, Icons.Filled.Home),
    ROOMS("rooms", R.string.nav_rooms, Icons.Filled.Forum),
    FRIENDS("friends", R.string.nav_friends, Icons.Filled.People),
    WALLET("wallet", R.string.nav_wallet, Icons.Filled.AccountBalanceWallet),
    PROFILE("profile", R.string.nav_profile, Icons.Filled.Person)
}

private enum class SubPage {
    NONE, SUPPORT, NOTIFICATIONS, OWNER_PANEL
}

@Composable
fun AshrafChatApp() {
    var showSplash by remember { mutableStateOf(true) }
    var darkThemeState by remember { mutableStateOf(true) }

    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    AshrafChatTheme(darkTheme = darkThemeState) {
        if (showSplash) {
            SplashScreen(onFinished = { showSplash = false })
        } else {
            val user = currentUser
            if (user == null) {
                AuthScreen(onAuthSuccess = {})
            } else {
                val uid = user.uid
                key(uid) {
                    AuthenticatedShell(
                        currentUserId = uid,
                        darkThemeEnabled = darkThemeState,
                        onDarkThemeChanged = { darkThemeState = it }
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthenticatedShell(
    currentUserId: String,
    darkThemeEnabled: Boolean,
    onDarkThemeChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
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
    val notifications by mainViewModel.notifications.collectAsStateWithLifecycle()
    val announcements by mainViewModel.announcements.collectAsStateWithLifecycle()
    val appConfig by mainViewModel.appConfig.collectAsStateWithLifecycle()
    val supportTickets by mainViewModel.supportTickets.collectAsStateWithLifecycle()
    val selectedTicketReplies by mainViewModel.selectedTicketReplies.collectAsStateWithLifecycle()
    val allUsersForOwner by mainViewModel.allUsersForOwner.collectAsStateWithLifecycle()
    val mainMessage by mainViewModel.actionMessage.collectAsStateWithLifecycle()
    val isMainBusy by mainViewModel.isBusy.collectAsStateWithLifecycle()

    val roomsState by roomViewModel.roomsState.collectAsStateWithLifecycle()
    val activeRoom by roomViewModel.activeRoom.collectAsStateWithLifecycle()
    val roomMessages by roomViewModel.roomMessages.collectAsStateWithLifecycle()
    val roomMembers by roomViewModel.roomMembers.collectAsStateWithLifecycle()
    val micSeats by roomViewModel.micSeats.collectAsStateWithLifecycle()
    val musicState by roomViewModel.musicState.collectAsStateWithLifecycle()
    val recentGiftBanner by roomViewModel.recentGiftBanner.collectAsStateWithLifecycle()
    val connectedVoicePeers by roomViewModel.voiceManager.connectedPeersCount.collectAsStateWithLifecycle()
    val roomMessage by roomViewModel.roomEventMessage.collectAsStateWithLifecycle()
    val isRoomBusy by roomViewModel.isRoomBusy.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(MainTab.HOME) }
    var walletInitialTab by remember { mutableIntStateOf(0) }
    var subPage by remember { mutableStateOf(SubPage.NONE) }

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

    // لا نمسح رسالة تهيئة الحساب قبل ظهور الحساب.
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
                        Text(stringResource(R.string.sign_out))
                    }
                }
            }
        }

        is UiState.Success -> {
            val account = state.data

            if (account == null) {
                // عرض خطأ إنشاء الحساب بدلاً من الدوران إلى ما لا نهاية.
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
                                Text(stringResource(R.string.sign_out))
                            }
                        } else {
                            CircularProgressIndicator(color = GoldRoyal)
                            Text("جاري تجهيز حسابك...")
                        }
                    }
                }
            } else if (account.banned) {
                BannedAccountScreen(onSignOut = performSignOut)
            } else {
                val roomsList = (roomsState as? UiState.Success)?.data ?: emptyList()
                val unreadCount = notifications.count { !it.read }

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
                            recentGiftBanner = recentGiftBanner,
                            connectedVoicePeers = connectedVoicePeers,
                            musicState = musicState,
                            onDismissGiftBanner = { roomViewModel.dismissGiftBanner() },
                            onLeaveRoom = { roomViewModel.exitActiveRoom() },
                            onSendMessage = { text -> roomViewModel.sendMessage(account, text) },
                            onDeleteMessage = { msgId -> roomViewModel.deleteMessage(msgId) },
                            onPinMessage = { sender, text -> roomViewModel.pinMessage(sender, text) },
                            onTakeMicSeat = { idx, perm -> roomViewModel.takeMicSeat(idx, account, perm) },
                            onLeaveMicSeat = { idx -> roomViewModel.leaveMicSeat(idx) },
                            onToggleSelfMicMute = { seat -> roomViewModel.toggleSelfMicMute(seat) },
                            onModAdminMuteSeat = { seat, mute -> roomViewModel.modAdminMuteSeat(seat, mute) },
                            onModToggleSeatLock = { seat -> roomViewModel.modToggleSeatLock(seat) },
                            onToggleMicsLocked = { roomViewModel.toggleMicsLocked(joinedRoom) },
                            onSendGift = { rUid, rName, gift -> roomViewModel.sendGift(account, rUid, rName, gift) },
                            onKickMember = { member -> roomViewModel.kickMember(joinedRoom, member) },
                            onBanMember = { member -> roomViewModel.banMember(joinedRoom, member) },
                            onToggleMuteMember = { member -> roomViewModel.toggleMuteMember(joinedRoom, member) },
                            onToggleRoomModerator = { member -> roomViewModel.toggleRoomModerator(joinedRoom, member) },
                            onUpdateRoomDetails = { name, desc, cover, micsLocked, locked ->
                                roomViewModel.updateRoomDetails(joinedRoom.id, name, desc, cover, micsLocked, locked)
                            },
                            onDeleteOrCloseRoom = { deletePerm ->
                                roomViewModel.deleteOrCloseRoom(joinedRoom.id, deletePerm)
                            },
                            onUpdateRoomAnnouncement = { announcement ->
                                roomViewModel.updateRoomAnnouncement(
                                    joinedRoom.id,
                                    announcement,
                                    account.displayName
                                )
                            },
                            onPlayPresetMusic = { preset ->
                                roomViewModel.playPresetMusic(
                                    preset,
                                    account,
                                    canBroadcastMusic
                                )
                            },
                            onPlayLocalMusicFile = { uri ->
                                roomViewModel.playLocalMusicFile(
                                    uri,
                                    account,
                                    canBroadcastMusic
                                )
                            },
                            onToggleMusicPlayback = {
                                roomViewModel.toggleMusicPlayback(
                                    account,
                                    canBroadcastMusic
                                )
                            },
                            onStopMusic = {
                                roomViewModel.stopMusic(
                                    account,
                                    canBroadcastMusic
                                )
                            },
                            onSetMusicVolume = { volume ->
                                roomViewModel.setMusicVolume(volume)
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
                                onGrantGems = { target, amt ->
                                    mainViewModel.ownerGrantGems(target, amt)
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
                                        NavigationBarItem(
                                            selected = currentTab == tab,
                                            onClick = { currentTab = tab },
                                            icon = {
                                                Icon(
                                                    tab.icon,
                                                    contentDescription = stringResource(tab.labelRes)
                                                )
                                            },
                                            label = { Text(stringResource(tab.labelRes)) },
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
                                        NavigationRailItem(
                                            selected = currentTab == tab,
                                            onClick = { currentTab = tab },
                                            icon = {
                                                Icon(
                                                    tab.icon,
                                                    contentDescription = stringResource(tab.labelRes)
                                                )
                                            },
                                            label = { Text(stringResource(tab.labelRes)) },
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
                                Box(
                                    modifier = Modifier
                                        .widthIn(max = 760.dp)
                                        .fillMaxSize()
                                ) {
                                    when (currentTab) {
                                        MainTab.HOME -> HomeScreen(
                                            account = account,
                                            rooms = roomsList,
                                            announcements = announcements,
                                            unreadNotificationsCount = unreadCount,
                                            baghdadDayIndex = mainViewModel.currentBaghdadDayIndex(),
                                            isBusy = isMainBusy,
                                            onClaimDailyReward = { mainViewModel.claimDailyReward() },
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
                                            currentUserId = currentUserId,
                                            friends = friends,
                                            publicProfiles = publicProfiles,
                                            onAddFriend = { mainViewModel.addFriend(it) },
                                            onRemoveFriend = { mainViewModel.removeFriend(it) }
                                        )

                                        MainTab.WALLET -> WalletRewardsStoreScreen(
                                            account = account,
                                            transactions = transactions,
                                            receivedGifts = receivedGifts,
                                            baghdadDayIndex = mainViewModel.currentBaghdadDayIndex(),
                                            isBusy = isMainBusy,
                                            initialTab = walletInitialTab,
                                            onClaimDailyReward = { mainViewModel.claimDailyReward() },
                                            onNavigateToRooms = { currentTab = MainTab.ROOMS }
                                        )

                                        MainTab.PROFILE -> ProfileAndSettingsScreen(
                                            account = account,
                                            receivedGifts = receivedGifts,
                                            friendsCount = friends.size,
                                            unreadNotificationsCount = unreadCount,
                                            fcmConnected = account.fcmToken.isNotBlank(),
                                            darkThemeEnabled = darkThemeEnabled,
                                            isBusy = isMainBusy,
                                            onUpdateProfile = { name, uname, bio, aKey, aUrl, bgKey, bgUrl ->
                                                mainViewModel.updateProfile(
                                                    name, uname, bio, aKey, aUrl, bgKey, bgUrl
                                                )
                                            },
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

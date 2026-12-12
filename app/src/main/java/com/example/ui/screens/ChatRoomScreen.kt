package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.audio.RoomMusicState
import com.example.model.*
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun ChatRoomScreen(
    room: ChatRoom,
    account: UserAccount,
    members: List<RoomMember>,
    messages: List<RoomMessage>,
    micSeats: List<MicSeat>,
    rouletteState: RoomRouletteState,
    recentGiftBanner: RoomMessage?,
    globalGiftEvent: GlobalGiftEvent?,
    joinToastName: String?,
    connectedVoicePeers: Int,
    musicState: RoomMusicState,
    musicMutedLocally: Boolean,
    micsMutedLocally: Boolean,
    isRoomBusy: Boolean,
    onDismissGiftBanner: () -> Unit,
    onDismissGlobalGift: () -> Unit,
    onDismissJoinToast: () -> Unit,
    onLeaveRoom: () -> Unit,
    onSendMessage: (String) -> Unit,
    onDeleteMessage: (String) -> Unit,
    onClearChatForMe: () -> Unit,
    onClearAllRoomMessages: () -> Unit,
    onPinMessage: (String, String) -> Unit,
    onTakeMicSeat: (Int, Boolean) -> Unit,
    onLeaveMicSeat: (Int) -> Unit,
    onToggleSelfMicMute: (MicSeat) -> Unit,
    onModAdminMuteSeat: (MicSeat, Boolean) -> Unit,
    onModToggleSeatLock: (MicSeat) -> Unit,
    onToggleMicsLocked: () -> Unit,
    onToggleMicsMutedLocally: () -> Unit,
    onToggleMusicMuteLocally: () -> Unit,
    onSendGift: (recipientUid: String, recipientName: String, gift: GiftCatalogItem) -> Unit,
    onAddFriendFromMember: (RoomMember) -> Unit,
    onJoinRoulette: () -> Unit,
    onConfigureRoulette: (entryPoints: Long, winnerPrizePoints: Long) -> Unit,
    onClaimRoomEarnings: () -> Unit,
    onClaimAppOwnerProfit: () -> Unit,
    onKickMember: (RoomMember) -> Unit,
    onBanMember: (RoomMember) -> Unit,
    onToggleMuteMember: (RoomMember) -> Unit,
    onToggleRoomModerator: (RoomMember) -> Unit,
    onUpdateRoomDetails: (name: String, desc: String, coverKey: String, coverUrl: String, micsLocked: Boolean, locked: Boolean) -> Unit,
    onUpdateRoomAnnouncement: (String) -> Unit,
    onPlayPresetMusic: (RoomMusicPreset) -> Unit,
    onPlayLocalMusicFile: (Uri) -> Unit,
    onToggleMusicPlayback: () -> Unit,
    onStopMusic: () -> Unit,
    onSetMusicVolume: (Float) -> Unit,
    onDeleteOrCloseRoom: (Boolean) -> Unit
) {
    BackHandler { onLeaveRoom() }

    val context = LocalContext.current
    var messageInput by remember { mutableStateOf("") }
    var showEmojiBar by remember { mutableStateOf(false) }
    var showGiftSheet by remember { mutableStateOf(false) }
    var giftPreselectedRecipient by remember { mutableStateOf<RoomMember?>(null) }
    var showMembersSheet by remember { mutableStateOf(false) }
    var showRoomSettingsSheet by remember { mutableStateOf(false) }
    var showAnnouncementDialog by remember { mutableStateOf(false) }
    var showMusicSheet by remember { mutableStateOf(false) }
    var showRouletteDialog by remember { mutableStateOf(false) }
    var selectedMemberPopup by remember { mutableStateOf<RoomMember?>(null) }
    var selectedSeatForMod by remember { mutableStateOf<MicSeat?>(null) }
    var pendingSeatIndex by remember { mutableStateOf<Int?>(null) }
    var permissionDeniedNote by remember { mutableStateOf(false) }
    var micNotice by remember { mutableStateOf<String?>(null) }

    val isOwner = account.parsedRole == UserRole.OWNER
    val isRoomCreatorOrMod = isOwner || room.creatorId == account.userId || account.userId in room.moderatorIds
    val isSelfMutedInRoom = !isOwner && account.userId in room.mutedUserIds
    val stageSeats = remember(micSeats) { micSeats.take(4) }
    val mySeat = stageSeats.firstOrNull { it.occupantUid == account.userId }
    val activeSpeakersCount = stageSeats.count { it.occupantUid.isNotBlank() && !it.micMuted && !it.adminMuted }

    // Ephemeral Join Toast auto-hide after 3 seconds
    LaunchedEffect(joinToastName) {
        if (joinToastName != null) {
            delay(3000)
            onDismissJoinToast()
        }
    }

    val audioFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                onPlayLocalMusicFile(uri)
            }
        }
    )

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            val seatIdx = pendingSeatIndex
            pendingSeatIndex = null
            if (granted) {
                permissionDeniedNote = false
                micNotice = null
                if (seatIdx != null) onTakeMicSeat(seatIdx, true)
            } else {
                permissionDeniedNote = true
            }
        }
    )

    val requestOrTakeSeat: (Int) -> Unit = { seatIdx ->
        micNotice = null
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            permissionDeniedNote = false
            onTakeMicSeat(seatIdx, true)
        } else {
            pendingSeatIndex = seatIdx
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }

    val emojis = listOf("😊", "❤️", "🌹", "🪻", "💎", "👑", "🦅", "🏎️", "🎉", "🏆", "✨")

    Box(modifier = Modifier.fillMaxSize()) {
        // Full-room immersive background matching the room cover/roses
        RoomCoverImage(
            coverKey = room.coverKey,
            coverUrl = room.coverUrl,
            contentDescription = room.name,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            ViolaNightDeep.copy(alpha = 0.82f),
                            ViolaRoyalBg.copy(alpha = 0.78f),
                            ViolaNightDeep.copy(alpha = 0.90f)
                        )
                    )
                )
        )

        Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
            // Room Header
            Surface(color = ViolaNightDeep.copy(alpha = 0.86f), border = BorderStroke(1.dp, MagentaNeon.copy(alpha = 0.4f))) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f).clickable {
                            // Clicking header / self preview opens own profile card
                            selectedMemberPopup = RoomMember(
                                roomId = room.id,
                                userId = account.userId,
                                displayName = account.displayName,
                                referralCode = account.referralCode,
                                avatarKey = account.avatarKey,
                                avatarUrl = account.avatarUrl,
                                avatarFrameKey = account.avatarFrameKey,
                                nameColorKey = account.nameColorKey,
                                role = account.role
                            )
                        }
                    ) {
                        RoomCoverImage(
                            coverKey = room.coverKey,
                            coverUrl = room.coverUrl,
                            contentDescription = room.name,
                            modifier = Modifier.size(46.dp).clip(RoundedCornerShape(10.dp))
                        )
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(room.name, style = MaterialTheme.typography.titleMedium, color = GoldBright, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (room.roomCode.isNotBlank()) {
                                    Text("#${room.roomCode}", style = MaterialTheme.typography.labelSmall, color = PinkBlossom, fontWeight = FontWeight.Bold)
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("${members.size.coerceAtLeast(room.memberCount.toInt())} متواجد", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                                Text("• $activeSpeakersCount متحدث", style = MaterialTheme.typography.labelSmall, color = CyanVoice)
                                if (connectedVoicePeers > 0) Text("• صوت حي", style = MaterialTheme.typography.labelSmall, color = GoldBright)
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { showRouletteDialog = true }, modifier = Modifier.testTag("room_roulette_button")) {
                            Icon(Icons.Filled.Casino, contentDescription = "روليت الغرفة", tint = GoldBright)
                        }
                        IconButton(onClick = { showMembersSheet = true }, modifier = Modifier.testTag("room_members_button")) {
                            Icon(Icons.Filled.Groups, contentDescription = "الأعضاء", tint = WhiteCrisp)
                        }
                        if (isRoomCreatorOrMod) {
                            IconButton(onClick = { showRoomSettingsSheet = true }, modifier = Modifier.testTag("room_settings_button")) {
                                Icon(Icons.Filled.Tune, contentDescription = "إدارة الغرفة", tint = PinkBlossom)
                            }
                        }
                        IconButton(onClick = onLeaveRoom, modifier = Modifier.testTag("leave_room_button")) {
                            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "مغادرة الغرفة", tint = RubyAlert)
                        }
                    }
                }
            }

            // Global Gift Broadcast across ALL rooms
            GlobalGiftBroadcastBanner(event = globalGiftEvent, onDismiss = onDismissGlobalGift)

            // Ephemeral Join Notification ("دخل [الاسم] إلى الغرفة")
            AnimatedVisibility(visible = joinToastName != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                    color = MagentaNeon.copy(alpha = 0.3f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, PinkBlossom)
                ) {
                    Text(
                        text = "✨ دخل ${joinToastName ?: ""} إلى الغرفة",
                        style = MaterialTheme.typography.labelMedium,
                        color = WhiteCrisp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            // Room Controls Strip: Announcement, Music, Mute Music, Mute Mics, Clear Messages
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isRoomCreatorOrMod) {
                    AssistChip(
                        onClick = { showAnnouncementDialog = true },
                        label = { Text(if (room.roomAnnouncement.isBlank()) "إضافة إعلان" else "تعديل/حذف إعلان") },
                        leadingIcon = { Icon(Icons.Filled.Campaign, contentDescription = null, modifier = Modifier.size(16.dp), tint = GoldBright) }
                    )
                }
                AssistChip(
                    onClick = { showMusicSheet = true },
                    label = { Text("موسيقى") },
                    leadingIcon = { Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp), tint = PinkBlossom) }
                )
                AssistChip(
                    onClick = onToggleMusicMuteLocally,
                    label = { Text(if (musicMutedLocally) "تشغيل صوت الموسيقى" else "كتم الموسيقى") },
                    leadingIcon = {
                        Icon(
                            if (musicMutedLocally) Icons.Filled.MusicOff else Icons.Filled.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = if (musicMutedLocally) RubyAlert else GoldBright
                        )
                    }
                )
                AssistChip(
                    onClick = onToggleMicsMutedLocally,
                    label = { Text(if (micsMutedLocally) "فتح سماع المايكات" else "كتم المايكات") },
                    leadingIcon = {
                        Icon(
                            if (micsMutedLocally) Icons.Filled.VolumeOff else Icons.Filled.Hearing,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = if (micsMutedLocally) RubyAlert else EmeraldOnline
                        )
                    }
                )
                AssistChip(
                    onClick = { showRouletteDialog = true },
                    label = { Text("روليت (${rouletteState.parsedParticipants().size}/4)") },
                    leadingIcon = { Icon(Icons.Filled.Casino, contentDescription = null, modifier = Modifier.size(16.dp), tint = GoldBright) }
                )
                AssistChip(
                    onClick = { if (isRoomCreatorOrMod) onClearAllRoomMessages() else onClearChatForMe() },
                    label = { Text("مسح الرسائل") },
                    leadingIcon = { Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp), tint = RubyAlert) }
                )
            }

            // Room Announcement Banner
            AnimatedVisibility(visible = room.roomAnnouncement.isNotBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp).testTag("room_announcement_banner"),
                    shape = RoundedCornerShape(14.dp),
                    color = ViolaElevated.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, GoldBright.copy(alpha = 0.7f))
                ) {
                    Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Campaign, contentDescription = null, tint = GoldBright)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("إعلان ${room.roomAnnouncementAuthor.ifBlank { "صاحب الغرفة" }}", style = MaterialTheme.typography.labelSmall, color = GoldBright, fontWeight = FontWeight.Bold)
                            Text(room.roomAnnouncement, style = MaterialTheme.typography.bodySmall, color = WhiteCrisp)
                        }
                        if (isRoomCreatorOrMod) {
                            IconButton(onClick = { showAnnouncementDialog = true }) {
                                Icon(Icons.Filled.Edit, contentDescription = "تعديل أو حذف", tint = PinkBlossom, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Pinned Message Banner
            AnimatedVisibility(visible = room.pinnedMessageText.isNotBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MagentaNeon.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, PinkBlossom.copy(alpha = 0.65f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.PushPin, contentDescription = "رسالة مثبتة", tint = GoldBright, modifier = Modifier.size(15.dp))
                        Text(
                            text = "${room.pinnedMessageSender.ifBlank { "مثبّت" }}: ${room.pinnedMessageText}",
                            style = MaterialTheme.typography.labelSmall,
                            color = WhiteCrisp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Live Music Mini-Bar
            AnimatedVisibility(visible = musicState.isPlaying || room.musicPlaying) {
                val trackLabel = musicState.title.ifBlank { room.musicTitle.ifBlank { "موسيقى الغرفة" } }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showMusicSheet = true },
                    shape = RoundedCornerShape(12.dp),
                    color = ViolaCardSurface.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, CyanVoice.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.MusicNote, contentDescription = null, tint = CyanVoice, modifier = Modifier.size(16.dp))
                            Text(
                                text = "🎵 $trackLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = WhiteCrisp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(
                            onClick = onToggleMusicMuteLocally,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text(
                                text = if (musicMutedLocally) "تشغيل الصوت" else "كتم عندي",
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldBright
                            )
                        }
                    }
                }
            }

            // Animated Moving Gift Spotlight
            RoomMovingGiftOverlay(giftMsg = recentGiftBanner, onFinished = onDismissGiftBanner)

            if (permissionDeniedNote) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    color = RubyAlert.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("اسمح بصلاحية الميكروفون للتحدث", style = MaterialTheme.typography.bodySmall, color = WhiteCrisp)
                        TextButton(onClick = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                            }
                        }) { Text("السماح", color = GoldBright) }
                    }
                }
            }

            micNotice?.let { note ->
                Surface(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp), color = GoldSoft, shape = RoundedCornerShape(10.dp)) {
                    Text(note, style = MaterialTheme.typography.bodySmall, color = GoldBright, modifier = Modifier.padding(8.dp))
                }
            }

            // 4 Voice Mic Seats Stage
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                color = ViolaNightDeep.copy(alpha = 0.85f),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MagentaNeon.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        stageSeats.forEach { seat ->
                            MicSeatTile(
                                seat = seat,
                                isMe = seat.occupantUid == account.userId,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    when {
                                        seat.occupantUid.isBlank() -> {
                                            when {
                                                seat.locked && !isRoomCreatorOrMod -> micNotice = "هذا المايك مقفل"
                                                room.micsLocked && !isRoomCreatorOrMod -> micNotice = "المايكات مقفلة مؤقتاً"
                                                else -> requestOrTakeSeat(seat.seatIndex)
                                            }
                                        }
                                        else -> {
                                            // Clicking any occupant (or self!) opens their profile popup with Add Friend + Send Gift + Referral Icon!
                                            val matchedMember = members.firstOrNull { it.userId == seat.occupantUid } ?: RoomMember(
                                                roomId = room.id,
                                                userId = seat.occupantUid,
                                                displayName = seat.occupantName,
                                                avatarKey = seat.occupantAvatarKey,
                                                avatarUrl = seat.occupantAvatarUrl,
                                                avatarFrameKey = seat.occupantFrameKey,
                                                nameColorKey = seat.occupantNameColorKey
                                            )
                                            selectedMemberPopup = matchedMember
                                        }
                                    }
                                },
                                onLongPressAdmin = {
                                    if (isRoomCreatorOrMod && seat.occupantUid.isNotBlank()) {
                                        selectedSeatForMod = seat
                                    }
                                }
                            )
                        }
                    }

                    if (mySeat != null) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onToggleSelfMicMute(mySeat) },
                                enabled = !mySeat.adminMuted,
                                modifier = Modifier.weight(1f).testTag("self_mic_toggle_button")
                            ) {
                                Icon(
                                    if (mySeat.micMuted || mySeat.adminMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                                    contentDescription = null,
                                    tint = if (mySeat.micMuted || mySeat.adminMuted) RubyAlert else EmeraldOnline,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (mySeat.micMuted) "فتح المايك" else "كتم المايك", style = MaterialTheme.typography.labelSmall)
                            }
                            if (isRoomCreatorOrMod) {
                                OutlinedButton(onClick = { selectedSeatForMod = mySeat }, modifier = Modifier.weight(0.7f)) {
                                    Text("تحكم", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            OutlinedButton(
                                onClick = { onLeaveMicSeat(mySeat.seatIndex) },
                                modifier = Modifier.weight(1f).testTag("leave_mic_seat_button"),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = RubyAlert)
                            ) {
                                Text("نزول", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    } else {
                        val openSeat = stageSeats.firstOrNull { it.occupantUid.isBlank() && (!it.locked || isRoomCreatorOrMod) }
                        OutlinedButton(
                            onClick = {
                                if (room.micsLocked && !isRoomCreatorOrMod) micNotice = "المايكات مقفلة مؤقتاً"
                                else if (openSeat != null) requestOrTakeSeat(openSeat.seatIndex)
                                else micNotice = "المايكات الأربعة مشغولة حالياً"
                            },
                            modifier = Modifier.fillMaxWidth().testTag("quick_take_mic_button"),
                            border = BorderStroke(1.dp, PinkBlossom.copy(alpha = 0.7f))
                        ) {
                            Icon(Icons.Filled.Mic, contentDescription = null, tint = GoldBright, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (openSeat != null) "صعود على المايك والتحدث الآن" else "المايكات ممتلئة", style = MaterialTheme.typography.labelMedium, color = GoldBright)
                        }
                    }
                }
            }

            // Chat Messages Stream
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    val senderAvatarUrl = members.firstOrNull { it.userId == msg.senderId }?.avatarUrl ?: ""
                    RoomMessageBubble(
                        message = msg,
                        senderAvatarUrl = senderAvatarUrl,
                        isSelf = msg.senderId == account.userId,
                        canModerate = isRoomCreatorOrMod,
                        onSenderClick = {
                            val member = members.firstOrNull { it.userId == msg.senderId } ?: RoomMember(
                                roomId = room.id,
                                userId = msg.senderId,
                                displayName = msg.senderName,
                                avatarKey = msg.senderAvatarKey,
                                nameColorKey = msg.senderNameColorKey,
                                role = msg.senderRole
                            )
                            selectedMemberPopup = member
                        },
                        onPin = { onPinMessage(msg.senderName, msg.text) },
                        onDelete = { onDeleteMessage(msg.id) }
                    )
                }
            }

            AnimatedVisibility(visible = showEmojiBar) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth().background(ViolaNightDeep.copy(alpha = 0.9f)).padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(emojis) { emoji ->
                        Surface(
                            modifier = Modifier.size(40.dp).clip(CircleShape).clickable { messageInput += emoji },
                            shape = CircleShape,
                            color = ViolaElevated
                        ) {
                            Box(contentAlignment = Alignment.Center) { Text(emoji, fontSize = 18.sp) }
                        }
                    }
                }
            }

            // Composer & Gift Button
            Surface(color = ViolaNightDeep.copy(alpha = 0.94f), border = BorderStroke(1.dp, ViolaBorder)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = { giftPreselectedRecipient = null; showGiftSheet = true },
                        modifier = Modifier.testTag("room_open_gifts_button")
                    ) {
                        Icon(Icons.Filled.CardGiftcard, contentDescription = "إرسال هدية", tint = GoldBright)
                    }
                    IconButton(onClick = { showEmojiBar = !showEmojiBar }, modifier = Modifier.testTag("room_toggle_emoji_button")) {
                        Icon(Icons.Filled.EmojiEmotions, contentDescription = "إيموجي", tint = PinkBlossom)
                    }
                    OutlinedTextField(
                        value = messageInput,
                        onValueChange = { messageInput = it },
                        enabled = !isSelfMutedInRoom,
                        placeholder = { Text(if (isSelfMutedInRoom) "أنت مكتوم" else "اكتب رسالة...", style = MaterialTheme.typography.bodyMedium) },
                        modifier = Modifier.weight(1f).testTag("room_message_input"),
                        maxLines = 2,
                        shape = RoundedCornerShape(22.dp)
                    )
                    FilledIconButton(
                        onClick = {
                            val toSend = messageInput.trim()
                            if (toSend.isNotEmpty()) {
                                onSendMessage(toSend)
                                messageInput = ""
                            }
                        },
                        enabled = !isSelfMutedInRoom && messageInput.isNotBlank(),
                        modifier = Modifier.size(48.dp).testTag("room_send_message_button"),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = VioletLight, contentColor = WhiteCrisp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "إرسال")
                    }
                }
            }
        }
    }

    selectedMemberPopup?.let { member ->
        MemberProfilePopupDialog(
            member = member,
            isSelf = member.userId == account.userId,
            onDismiss = { selectedMemberPopup = null },
            onAddFriend = onAddFriendFromMember,
            onSendGift = { target ->
                giftPreselectedRecipient = target
                showGiftSheet = true
            }
        )
    }

    if (showRouletteDialog) {
        RoomRouletteDialog(
            room = room,
            account = account,
            rouletteState = rouletteState,
            isCreatorOrOwner = isRoomCreatorOrMod,
            isAppOwner = isOwner,
            isBusy = isRoomBusy,
            onDismiss = { showRouletteDialog = false },
            onJoinRoulette = onJoinRoulette,
            onConfigureRoulette = onConfigureRoulette,
            onClaimRoomEarnings = onClaimRoomEarnings,
            onClaimAppOwnerProfit = onClaimAppOwnerProfit
        )
    }

    if (showGiftSheet) {
        RoomGiftPickerSheet(
            account = account,
            members = members,
            initialRecipient = giftPreselectedRecipient,
            onDismiss = { showGiftSheet = false },
            onSendGift = { uid, name, gift ->
                onSendGift(uid, name, gift)
                showGiftSheet = false
            }
        )
    }

    if (showMembersSheet) {
        RoomMembersSheet(
            room = room,
            currentAccount = account,
            members = members,
            canModerate = isRoomCreatorOrMod,
            onDismiss = { showMembersSheet = false },
            onViewProfile = { m -> showMembersSheet = false; selectedMemberPopup = m },
            onKick = onKickMember,
            onBan = onBanMember,
            onToggleMute = onToggleMuteMember,
            onToggleMod = onToggleRoomModerator
        )
    }

    if (showRoomSettingsSheet) {
        RoomSettingsSheet(
            room = room,
            isOwnerOrCreator = isOwner || room.creatorId == account.userId,
            onDismiss = { showRoomSettingsSheet = false },
            onSave = { name, desc, coverKey, coverUrl, micsLocked, locked ->
                onUpdateRoomDetails(name, desc, coverKey, coverUrl, micsLocked, locked)
                showRoomSettingsSheet = false
            },
            onCloseOrDelete = { deletePerm ->
                showRoomSettingsSheet = false
                onDeleteOrCloseRoom(deletePerm)
            }
        )
    }

    if (showAnnouncementDialog) {
        RoomAnnouncementDialog(
            initialAnnouncement = room.roomAnnouncement,
            onDismiss = { showAnnouncementDialog = false },
            onSave = { text ->
                onUpdateRoomAnnouncement(text)
                showAnnouncementDialog = false
            }
        )
    }

    if (showMusicSheet) {
        RoomMusicSheet(
            musicState = musicState,
            onDismiss = { showMusicSheet = false },
            onPickLocalFile = { audioFilePickerLauncher.launch(arrayOf("audio/*")) },
            onSelectPreset = onPlayPresetMusic,
            onTogglePlayPause = onToggleMusicPlayback,
            onStop = onStopMusic,
            onVolumeChange = onSetMusicVolume
        )
    }

    selectedSeatForMod?.let { seat ->
        val isTargetOwner = members.firstOrNull { it.userId == seat.occupantUid }?.role == UserRole.OWNER.name
        AlertDialog(
            onDismissRequest = { selectedSeatForMod = null },
            containerColor = ViolaNightDeep,
            title = { Text("إدارة المايك #${seat.seatIndex + 1}", color = GoldBright) },
            text = { Text(if (isTargetOwner) "لا يمكن كتم أو إنزال المالك إدارياً." else "التحكم بمقعد ${seat.occupantName}") },
            confirmButton = {
                if (!isTargetOwner) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { onModAdminMuteSeat(seat, !seat.adminMuted); selectedSeatForMod = null }) {
                            Text(if (seat.adminMuted) "رفع الكتم" else "كتم المتحدث")
                        }
                        TextButton(onClick = { onLeaveMicSeat(seat.seatIndex); selectedSeatForMod = null }) {
                            Text("إنزال من المايك", color = RubyAlert)
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { if (!isTargetOwner) onModToggleSeatLock(seat); selectedSeatForMod = null }) {
                    Text(if (seat.locked) "فتح المقعد" else "قفل المقعد")
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MicSeatTile(
    seat: MicSeat,
    isMe: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongPressAdmin: () -> Unit
) {
    val occupied = seat.occupantUid.isNotBlank()
    val isSpeaking = occupied && !seat.micMuted && !seat.adminMuted
    val speakingBorderAlpha by rememberInfiniteTransition(label = "mic_pulse_${seat.seatIndex}").animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "mic_border_alpha"
    )
    Surface(
        modifier = modifier
            .height(100.dp)
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongPressAdmin)
            .testTag("mic_seat_${seat.seatIndex}"),
        color = when {
            seat.locked -> ViolaSurface.copy(alpha = 0.6f)
            occupied -> ViolaElevated
            else -> ViolaSurface.copy(alpha = 0.8f)
        },
        border = BorderStroke(
            width = if (isSpeaking) 1.8.dp else 1.2.dp,
            color = when {
                isMe && isSpeaking -> GoldBright.copy(alpha = speakingBorderAlpha)
                isMe -> GoldBright
                isSpeaking -> PinkBlossom.copy(alpha = speakingBorderAlpha)
                else -> ViolaBorder
            }
        )
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (occupied) {
                AvatarView(
                    avatarKey = seat.occupantAvatarKey,
                    avatarUrl = seat.occupantAvatarUrl,
                    size = 46.dp,
                    hasGoldRing = isMe,
                    frameKey = seat.occupantFrameKey
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = seat.occupantName,
                    style = MaterialTheme.typography.labelSmall,
                    color = nameColorFromKey(seat.occupantNameColorKey),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = if (seat.micMuted || seat.adminMuted) Icons.Filled.MicOff else Icons.Filled.GraphicEq,
                    contentDescription = null,
                    tint = if (seat.micMuted || seat.adminMuted) RubyAlert else EmeraldOnline,
                    modifier = Modifier.size(13.dp)
                )
            } else {
                Icon(
                    imageVector = if (seat.locked) Icons.Filled.Lock else Icons.Filled.MicNone,
                    contentDescription = "مايك فارغ",
                    tint = if (seat.locked) RubyAlert else PinkBlossom,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (seat.locked) "مقفل" else "مايك ${seat.seatIndex + 1}",
                    style = MaterialTheme.typography.labelSmall,
                    color = PinkMuted
                )
            }
        }
    }
}

@Composable
private fun RoomMessageBubble(
    message: RoomMessage,
    senderAvatarUrl: String = "",
    isSelf: Boolean,
    canModerate: Boolean,
    onSenderClick: () -> Unit,
    onPin: () -> Unit,
    onDelete: () -> Unit
) {
    val bgColor = when (message.msgType) {
        "GIFT" -> MagentaNeon.copy(alpha = 0.25f)
        "ROULETTE" -> GoldDeep.copy(alpha = 0.35f)
        else -> if (isSelf) VioletLight.copy(alpha = 0.32f) else ViolaNightDeep.copy(alpha = 0.78f)
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(
            1.dp,
            when (message.msgType) {
                "GIFT" -> PinkBlossom
                "ROULETTE" -> GoldBright
                else -> ViolaBorder.copy(alpha = 0.7f)
            }
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AvatarView(
                avatarKey = message.senderAvatarKey,
                avatarUrl = senderAvatarUrl,
                size = 34.dp,
                hasGoldRing = message.senderRole == UserRole.OWNER.name,
                modifier = Modifier.clickable(onClick = onSenderClick)
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.labelMedium,
                        color = nameColorFromKey(message.senderNameColorKey),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable(onClick = onSenderClick)
                    )
                    Text(formatBaghdadTime(message.createdAt), style = MaterialTheme.typography.labelSmall, color = PinkMuted)
                }
                Text(message.text, style = MaterialTheme.typography.bodyMedium, color = WhiteCrisp)
            }
            if (canModerate || isSelf) {
                Row {
                    if (canModerate) {
                        IconButton(onClick = onPin, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Filled.PushPin, contentDescription = "تثبيت", tint = GoldBright, modifier = Modifier.size(16.dp))
                        }
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Filled.Delete, contentDescription = "حذف", tint = RubyAlert, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

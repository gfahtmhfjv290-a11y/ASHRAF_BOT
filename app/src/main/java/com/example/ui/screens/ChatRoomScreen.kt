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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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

@Composable
fun ChatRoomScreen(
    room: ChatRoom,
    account: UserAccount,
    members: List<RoomMember>,
    messages: List<RoomMessage>,
    micSeats: List<MicSeat>,
    recentGiftBanner: RoomMessage?,
    connectedVoicePeers: Int,
    musicState: RoomMusicState,
    onDismissGiftBanner: () -> Unit,
    onLeaveRoom: () -> Unit,
    onSendMessage: (String) -> Unit,
    onDeleteMessage: (String) -> Unit,
    onPinMessage: (String, String) -> Unit,
    onTakeMicSeat: (Int, Boolean) -> Unit,
    onLeaveMicSeat: (Int) -> Unit,
    onToggleSelfMicMute: (MicSeat) -> Unit,
    onModAdminMuteSeat: (MicSeat, Boolean) -> Unit,
    onModToggleSeatLock: (MicSeat) -> Unit,
    onToggleMicsLocked: () -> Unit,
    onSendGift: (recipientUid: String, recipientName: String, gift: GiftCatalogItem) -> Unit,
    onKickMember: (RoomMember) -> Unit,
    onBanMember: (RoomMember) -> Unit,
    onToggleMuteMember: (RoomMember) -> Unit,
    onToggleRoomModerator: (RoomMember) -> Unit,
    onUpdateRoomDetails: (name: String, desc: String, coverKey: String, micsLocked: Boolean, locked: Boolean) -> Unit,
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
    var showMembersSheet by remember { mutableStateOf(false) }
    var showRoomSettingsSheet by remember { mutableStateOf(false) }
    var showAnnouncementDialog by remember { mutableStateOf(false) }
    var showMusicSheet by remember { mutableStateOf(false) }
    var selectedSeatForMod by remember { mutableStateOf<MicSeat?>(null) }
    var pendingSeatIndex by remember { mutableStateOf<Int?>(null) }
    var permissionDeniedNote by remember { mutableStateOf(false) }
    var micNotice by remember { mutableStateOf<String?>(null) }

    val isOwner = account.parsedRole == UserRole.OWNER
    val isRoomCreatorOrMod = isOwner ||
        room.creatorId == account.userId ||
        account.userId in room.moderatorIds
    val isSelfMutedInRoom = !isOwner && account.userId in room.mutedUserIds
    val stageSeats = remember(micSeats) { micSeats.take(4) }
    val mySeat = stageSeats.firstOrNull { it.occupantUid == account.userId }
    val activeSpeakersCount = stageSeats.count { it.occupantUid.isNotBlank() && !it.micMuted && !it.adminMuted }

    val audioFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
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
                if (seatIdx != null) {
                    onTakeMicSeat(seatIdx, true)
                }
            } else {
                permissionDeniedNote = true
            }
        }
    )

    val requestOrTakeSeat: (Int) -> Unit = { seatIdx ->
        micNotice = null
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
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
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    val emojis = listOf("😊", "❤️", "🌹", "💎", "👑", "🔥", "👏", "😂", "🎉", "🏆", "🤲", "✨")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NavyMidnight)
            .safeDrawingPadding()
    ) {
        // Room Header
        Surface(
            color = NavyDeep,
            border = BorderStroke(1.dp, GoldRoyal.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    RoomCoverImage(
                        coverKey = room.coverKey,
                        coverUrl = room.coverUrl,
                        contentDescription = room.name,
                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                    )
                    Column {
                        Text(
                            text = room.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = GoldBright,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "${members.size.coerceAtLeast(room.memberCount.toInt())} متواجد",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldOnline
                            )
                            Text(
                                text = "• $activeSpeakersCount متحدث",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanVoice
                            )
                            if (connectedVoicePeers > 0) {
                                Text(
                                    text = "• WebRTC متصل",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GoldRoyal
                                )
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showMusicSheet = true },
                        modifier = Modifier.testTag("room_music_button")
                    ) {
                        Icon(
                            Icons.Filled.MusicNote,
                            contentDescription = "تشغيل الموسيقى",
                            tint = if (musicState.isPlaying || room.musicPlaying) GoldBright else WhiteCrisp
                        )
                    }
                    IconButton(
                        onClick = { showMembersSheet = true },
                        modifier = Modifier.testTag("room_members_button")
                    ) {
                        Icon(Icons.Filled.Groups, contentDescription = "الأعضاء", tint = WhiteCrisp)
                    }
                    if (isRoomCreatorOrMod) {
                        IconButton(
                            onClick = { showRoomSettingsSheet = true },
                            modifier = Modifier.testTag("room_settings_button")
                        ) {
                            Icon(Icons.Filled.Tune, contentDescription = "إدارة الغرفة", tint = GoldBright)
                        }
                    }
                    IconButton(
                        onClick = onLeaveRoom,
                        modifier = Modifier.testTag("leave_room_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "مغادرة الغرفة", tint = RubyAlert)
                    }
                }
            }
        }

        // Room Action Strip (Add Announcement + Music Player)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isRoomCreatorOrMod) {
                FilledTonalButton(
                    onClick = { showAnnouncementDialog = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = GoldSoft,
                        contentColor = GoldBright
                    ),
                    border = BorderStroke(1.dp, GoldRoyal.copy(alpha = 0.65f)),
                    modifier = Modifier.weight(1f).testTag("add_room_announcement_button")
                ) {
                    Icon(Icons.Filled.Campaign, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (room.roomAnnouncement.isBlank()) "إضافة إعلان" else "تعديل إعلان الغرفة",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            FilledTonalButton(
                onClick = { showMusicSheet = true },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = if (musicState.isPlaying) GoldRoyal.copy(alpha = 0.22f) else NavyElevated,
                    contentColor = GoldBright
                ),
                border = BorderStroke(1.dp, if (musicState.isPlaying) GoldBright else NavyBorder),
                modifier = Modifier.weight(1f).testTag("room_music_pill_button")
            ) {
                Icon(Icons.Filled.LibraryMusic, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (musicState.isPlaying) "الموسيقى تعمل 🎵" else "تشغيل الموسيقى",
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Room Announcement Banner (Written by Room Owner / Moderator)
        AnimatedVisibility(visible = room.roomAnnouncement.isNotBlank()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .testTag("room_announcement_banner"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.2.dp, GoldBright.copy(alpha = 0.75f))
            ) {
                Row(
                    modifier = Modifier
                        .background(
                            Brush.horizontalGradient(
                                listOf(GoldSoft, NavyDeep, NavyElevated.copy(alpha = 0.9f))
                            )
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(36.dp),
                        shape = CircleShape,
                        color = GoldRoyal.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, GoldBright)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Campaign, contentDescription = "إعلان الغرفة", tint = GoldBright, modifier = Modifier.size(20.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (room.roomAnnouncementAuthor.isNotBlank()) {
                                "إعلان الغرفة • ${room.roomAnnouncementAuthor}"
                            } else {
                                "إعلان الغرفة"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = GoldBright,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = room.roomAnnouncement,
                            style = MaterialTheme.typography.bodyMedium,
                            color = WhiteCrisp
                        )
                    }
                    if (isRoomCreatorOrMod) {
                        IconButton(
                            onClick = { showAnnouncementDialog = true },
                            modifier = Modifier.testTag("edit_room_announcement_icon")
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = "تعديل الإعلان", tint = GoldRoyal, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // Active Room Music Mini-Bar
        val activeTrackTitle = musicState.title.ifBlank { if (room.musicPlaying) room.musicTitle else "" }
        AnimatedVisibility(visible = activeTrackTitle.isNotBlank()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .testTag("room_music_mini_bar"),
                color = NavyElevated.copy(alpha = 0.92f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, GoldRoyal.copy(alpha = 0.55f))
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MusicNote,
                                contentDescription = null,
                                tint = if (musicState.isPlaying) EmeraldOnline else GoldBright,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = activeTrackTitle,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = GoldBright,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val sub = when {
                                    musicState.isCustomFile -> "ملف صوتي من جهازك"
                                    room.musicStarterName.isNotBlank() -> "بواسطة ${room.musicStarterName}"
                                    else -> "موسيقى الغرفة"
                                }
                                Text(text = sub, style = MaterialTheme.typography.labelSmall, color = SilverMuted)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onToggleMusicPlayback,
                                modifier = Modifier.testTag("music_play_pause_button")
                            ) {
                                Icon(
                                    imageVector = if (musicState.isPlaying) Icons.Filled.PauseCircle else Icons.Filled.PlayCircle,
                                    contentDescription = if (musicState.isPlaying) "إيقاف مؤقت" else "تشغيل",
                                    tint = GoldBright
                                )
                            }
                            IconButton(
                                onClick = onStopMusic,
                                modifier = Modifier.testTag("music_stop_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.StopCircle,
                                    contentDescription = "إيقاف الموسيقى",
                                    tint = RubyAlert
                                )
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.VolumeUp, contentDescription = "مستوى الصوت", tint = GoldRoyal, modifier = Modifier.size(16.dp))
                        Slider(
                            value = musicState.volume,
                            onValueChange = onSetMusicVolume,
                            modifier = Modifier.weight(1f).height(26.dp)
                        )
                    }
                    musicState.errorMessage?.let { err ->
                        Text(text = err, style = MaterialTheme.typography.labelSmall, color = RubyAlert)
                    }
                }
            }
        }

        // Pinned Message Banner
        if (room.pinnedMessageText.isNotBlank()) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                color = GoldSoft,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, GoldRoyal.copy(alpha = 0.6f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.PushPin, contentDescription = "رسالة مثبتة", tint = GoldBright, modifier = Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "مثبت بواسطة ${room.pinnedMessageSender}",
                            style = MaterialTheme.typography.labelSmall,
                            color = GoldBright
                        )
                        Text(
                            text = room.pinnedMessageText,
                            style = MaterialTheme.typography.bodySmall,
                            color = WhiteCrisp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Gift Notification Banner
        AnimatedVisibility(visible = recentGiftBanner != null) {
            recentGiftBanner?.let { giftMsg ->
                val giftItem = GiftCatalogItem.fromKey(giftMsg.giftKey)
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.5.dp, GoldBright)
                ) {
                    Row(
                        modifier = Modifier
                            .background(Brush.horizontalGradient(listOf(GoldDeep, NavyElevated, RoseGift.copy(alpha = 0.5f))))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(giftItem.emoji, fontSize = 26.sp)
                            Column {
                                Text("هدية في الغرفة!", style = MaterialTheme.typography.labelMedium, color = GoldBright)
                                Text(
                                    text = "${giftMsg.senderName}: ${giftMsg.text}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WhiteCrisp
                                )
                            }
                        }
                        IconButton(onClick = onDismissGiftBanner) {
                            Icon(Icons.Filled.Close, contentDescription = "إغلاق", tint = WhiteCrisp, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        if (permissionDeniedNote) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                color = RubyAlert.copy(alpha = 0.2f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, RubyAlert.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "يرجى السماح بصلاحية الميكروفون للتحدث على المايك.",
                        style = MaterialTheme.typography.bodySmall,
                        color = WhiteCrisp,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null)
                            )
                            runCatching { context.startActivity(intent) }
                        }
                    ) {
                        Text("الإعدادات", color = GoldBright, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        micNotice?.let { note ->
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                color = GoldSoft,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, GoldRoyal.copy(alpha = 0.5f))
            ) {
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = GoldBright,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        // 4 Voice Mic Seats Stage (1 clean row of 4)
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            color = NavyDeep.copy(alpha = 0.92f),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, GoldRoyal.copy(alpha = 0.3f))
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = GoldBright, modifier = Modifier.size(16.dp))
                        Text(
                            text = if (room.micsLocked) "المايكات مغلقة من المشرف" else "المقاعد الصوتية (4 مايكات)",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (room.micsLocked) RubyAlert else GoldBright
                        )
                    }
                    if (isRoomCreatorOrMod) {
                        TextButton(
                            onClick = onToggleMicsLocked,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("toggle_all_mics_button")
                        ) {
                            Text(
                                text = if (room.micsLocked) "فتح المايكات" else "قفل المايكات",
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldRoyal
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    stageSeats.forEach { seat ->
                        MicSeatTile(
                            seat = seat,
                            isMe = seat.occupantUid == account.userId,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                when {
                                    seat.occupantUid == account.userId -> {
                                        onToggleSelfMicMute(seat)
                                    }
                                    seat.occupantUid.isBlank() -> {
                                        when {
                                            seat.locked && !isRoomCreatorOrMod -> {
                                                micNotice = "هذا المايك مقفل من قبل المشرف."
                                            }
                                            room.micsLocked && !isRoomCreatorOrMod -> {
                                                micNotice = "المايكات مقفلة مؤقتاً من قبل المشرف."
                                            }
                                            else -> {
                                                requestOrTakeSeat(seat.seatIndex)
                                            }
                                        }
                                    }
                                    isRoomCreatorOrMod -> {
                                        selectedSeatForMod = seat
                                    }
                                    else -> {
                                        micNotice = "هذا المايك مشغول بـ ${seat.occupantName}، اختر مايكاً فارغاً."
                                    }
                                }
                            }
                        )
                    }
                }

                if (mySeat != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onToggleSelfMicMute(mySeat) },
                            enabled = !mySeat.adminMuted,
                            modifier = Modifier.weight(1f).testTag("self_mic_toggle_button")
                        ) {
                            Icon(
                                if (mySeat.micMuted || mySeat.adminMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                                contentDescription = null,
                                tint = if (mySeat.micMuted || mySeat.adminMuted) RubyAlert else EmeraldOnline,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when {
                                    mySeat.adminMuted -> "مكتوم إدارياً"
                                    mySeat.micMuted -> "تشغيل المايك"
                                    else -> "كتم المايك"
                                },
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        OutlinedButton(
                            onClick = { onLeaveMicSeat(mySeat.seatIndex) },
                            modifier = Modifier.weight(1f).testTag("leave_mic_seat_button"),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RubyAlert)
                        ) {
                            Icon(Icons.Filled.CallEnd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("النزول من المايك", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                } else {
                    val openSeat = stageSeats.firstOrNull {
                        it.occupantUid.isBlank() && (!it.locked || isRoomCreatorOrMod)
                    }
                    OutlinedButton(
                        onClick = {
                            if (room.micsLocked && !isRoomCreatorOrMod) {
                                micNotice = "المايكات مقفلة مؤقتاً من قبل المشرف."
                            } else if (openSeat != null) {
                                requestOrTakeSeat(openSeat.seatIndex)
                            } else {
                                micNotice = "جميع المايكات الأربعة مشغولة حالياً."
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("quick_take_mic_button"),
                        border = BorderStroke(1.dp, GoldRoyal.copy(alpha = 0.65f))
                    ) {
                        Icon(Icons.Filled.Mic, contentDescription = null, tint = GoldBright, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (openSeat != null) "اصعد على المايك وتحدث الآن" else "المايكات ممتلئة حالياً",
                            style = MaterialTheme.typography.labelMedium,
                            color = GoldBright
                        )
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
                RoomMessageBubble(
                    message = msg,
                    isSelf = msg.senderId == account.userId,
                    canModerate = isRoomCreatorOrMod,
                    onPin = { onPinMessage(msg.senderName, msg.text) },
                    onDelete = { onDeleteMessage(msg.id) }
                )
            }
        }

        // Emoji Strip
        AnimatedVisibility(visible = showEmojiBar) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NavyDeep)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(emojis) { emoji ->
                    Surface(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable { messageInput += emoji },
                        shape = CircleShape,
                        color = NavyElevated
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(emoji, fontSize = 20.sp)
                        }
                    }
                }
            }
        }

        // Message Composer & Gift Trigger
        Surface(
            color = NavyDeep,
            border = BorderStroke(1.dp, NavyBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = { showGiftSheet = true },
                    modifier = Modifier.testTag("room_open_gifts_button")
                ) {
                    Icon(Icons.Filled.CardGiftcard, contentDescription = "إرسال هدية", tint = GoldBright)
                }
                IconButton(
                    onClick = { showEmojiBar = !showEmojiBar },
                    modifier = Modifier.testTag("room_toggle_emoji_button")
                ) {
                    Icon(Icons.Filled.EmojiEmotions, contentDescription = "الرموز التعبيرية", tint = GoldRoyal)
                }
                OutlinedTextField(
                    value = messageInput,
                    onValueChange = { messageInput = it },
                    enabled = !isSelfMutedInRoom,
                    placeholder = {
                        Text(
                            if (isSelfMutedInRoom) "أنت مكتوم في هذه الغرفة" else "اكتب رسالتك هنا...",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    modifier = Modifier.weight(1f).testTag("room_message_input"),
                    maxLines = 3,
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
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = GoldRoyal,
                        contentColor = NavyMidnight
                    )
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "إرسال")
                }
            }
        }
    }

    // Seat Moderation Dialog
    selectedSeatForMod?.let { seat ->
        val isTargetOwner = members.firstOrNull { it.userId == seat.occupantUid }?.role == UserRole.OWNER.name
        AlertDialog(
            onDismissRequest = { selectedSeatForMod = null },
            title = { Text("إدارة المايك #${seat.seatIndex + 1}", color = GoldBright) },
            text = {
                Text(
                    if (isTargetOwner) "لا يمكن كتم أو إنزال المالك (OWNER) إدارياً."
                    else "التحكم في مقعد ${seat.occupantName}"
                )
            },
            confirmButton = {
                if (!isTargetOwner) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            onModAdminMuteSeat(seat, !seat.adminMuted)
                            selectedSeatForMod = null
                        }) {
                            Text(if (seat.adminMuted) "رفع الكتم" else "كتم المتحدث")
                        }
                        TextButton(onClick = {
                            onLeaveMicSeat(seat.seatIndex)
                            selectedSeatForMod = null
                        }) {
                            Text("إنزال من المايك", color = RubyAlert)
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    if (!isTargetOwner) onModToggleSeatLock(seat)
                    selectedSeatForMod = null
                }) {
                    Text(if (seat.locked) "فتح المقعد" else "قفل المقعد")
                }
            }
        )
    }

    if (showGiftSheet) {
        RoomGiftPickerSheet(
            account = account,
            members = members,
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
            onSave = { name, desc, cover, micsLocked, locked ->
                onUpdateRoomDetails(name, desc, cover, micsLocked, locked)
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
            onPickLocalFile = {
                audioFilePickerLauncher.launch(arrayOf("audio/*"))
            },
            onSelectPreset = { preset ->
                onPlayPresetMusic(preset)
            },
            onTogglePlayPause = onToggleMusicPlayback,
            onStop = onStopMusic,
            onVolumeChange = onSetMusicVolume
        )
    }
}

@Composable
private fun RoomAnnouncementDialog(
    initialAnnouncement: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialAnnouncement) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Campaign, contentDescription = null, tint = GoldBright)
                Text("إضافة إعلان للغرفة", color = GoldBright)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "اكتب أي إعلان أو ترحيب أو قوانين الغرفة ليظهر أعلى الغرفة لجميع المتواجدين.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SilverMuted
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= 500) text = it },
                    label = { Text("نص الإعلان (حتى 500 حرف)") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth().testTag("room_announcement_input")
                )
                if (initialAnnouncement.isNotBlank()) {
                    TextButton(
                        onClick = { onSave("") },
                        modifier = Modifier.testTag("clear_room_announcement_button"),
                        colors = ButtonDefaults.textButtonColors(contentColor = RubyAlert)
                    ) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("مسح الإعلان الحالي")
                    }
                }
            }
        },
        confirmButton = {
            GoldPrimaryButton(
                text = "نشر الإعلان",
                testTag = "save_room_announcement_button",
                onClick = { onSave(text) }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoomMusicSheet(
    musicState: RoomMusicState,
    onDismiss: () -> Unit,
    onPickLocalFile: () -> Unit,
    onSelectPreset: (RoomMusicPreset) -> Unit,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit,
    onVolumeChange: (Float) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = NavyDeep
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.LibraryMusic, contentDescription = null, tint = GoldBright)
                    Text("موسيقى غرفة الدردشة", style = MaterialTheme.typography.titleLarge, color = GoldBright)
                }
                if (musicState.title.isNotBlank()) {
                    TextButton(onClick = onStop, colors = ButtonDefaults.textButtonColors(contentColor = RubyAlert)) {
                        Text("إيقاف")
                    }
                }
            }

            // Pick audio file from storage via Google Play compliant SAF OpenDocument
            GoldPrimaryButton(
                text = "اختيار ملف موسيقى من الهاتف",
                icon = Icons.Filled.FolderOpen,
                testTag = "pick_local_music_button",
                modifier = Modifier.fillMaxWidth(),
                onClick = onPickLocalFile
            )
            Text(
                text = "يتم فتح منتقي الملفات الآمن لمنح التطبيق إذن قراءة ملف الموسيقى الذي تختاره فقط (MP3 / M4A / WAV).",
                style = MaterialTheme.typography.labelSmall,
                color = SilverMuted
            )

            Text("مقطوعات جاهزة بدون إنترنت:", style = MaterialTheme.typography.labelLarge, color = GoldRoyal)
            RoomMusicPreset.entries.forEach { preset ->
                val isSelected = musicState.activePresetKey == preset.key
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectPreset(preset) }
                        .testTag("music_preset_${preset.key}"),
                    color = if (isSelected) GoldSoft else NavyElevated,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, if (isSelected) GoldBright else NavyBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (isSelected && musicState.isPlaying) Icons.Filled.GraphicEq else Icons.Filled.MusicNote,
                                contentDescription = null,
                                tint = GoldBright
                            )
                            Column {
                                Text(preset.titleAr, style = MaterialTheme.typography.titleSmall, color = GoldBright)
                                Text(preset.subtitleAr, style = MaterialTheme.typography.bodySmall, color = SilverMuted)
                            }
                        }
                        IconButton(onClick = {
                            if (isSelected) onTogglePlayPause() else onSelectPreset(preset)
                        }) {
                            Icon(
                                imageVector = if (isSelected && musicState.isPlaying) Icons.Filled.PauseCircle else Icons.Filled.PlayCircle,
                                contentDescription = "تشغيل أو إيقاف",
                                tint = GoldRoyal
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.VolumeUp, contentDescription = null, tint = GoldBright)
                Text("الصوت", style = MaterialTheme.typography.labelMedium, color = WhiteCrisp)
                Slider(
                    value = musicState.volume,
                    onValueChange = onVolumeChange,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun MicSeatTile(
    seat: MicSeat,
    isMe: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val occupied = seat.occupantUid.isNotBlank()
    val speakingActive = occupied && !seat.micMuted && !seat.adminMuted
    val borderColor = when {
        speakingActive -> EmeraldOnline
        occupied -> GoldRoyal.copy(alpha = 0.6f)
        seat.locked -> RubyAlert.copy(alpha = 0.45f)
        else -> NavyBorder
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .background(NavyElevated.copy(alpha = 0.55f))
            .padding(vertical = 8.dp, horizontal = 4.dp)
            .testTag("mic_seat_${seat.seatIndex}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (occupied) {
                AvatarView(
                    avatarKey = seat.occupantAvatarKey,
                    size = 42.dp,
                    hasGoldRing = speakingActive || isMe
                )
            } else {
                Surface(
                    modifier = Modifier.size(42.dp),
                    shape = CircleShape,
                    color = NavyMidnight,
                    border = BorderStroke(1.2.dp, borderColor)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (seat.locked) Icons.Filled.Lock else Icons.Filled.MicNone,
                            contentDescription = "مقعد ${seat.seatIndex + 1}",
                            tint = if (seat.locked) RubyAlert else SilverMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            if (occupied) {
                Surface(
                    modifier = Modifier.align(Alignment.BottomEnd).size(18.dp),
                    shape = CircleShape,
                    color = if (seat.micMuted || seat.adminMuted) RubyAlert else EmeraldOnline
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (seat.micMuted || seat.adminMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                            contentDescription = null,
                            tint = WhiteCrisp,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (occupied) seat.occupantName else if (seat.locked) "مقفل" else "مايك ${seat.seatIndex + 1}",
            style = MaterialTheme.typography.labelSmall,
            color = if (isMe) GoldBright else WhiteCrisp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RoomMessageBubble(
    message: RoomMessage,
    isSelf: Boolean,
    canModerate: Boolean,
    onPin: () -> Unit,
    onDelete: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }

    if (message.msgType == "GIFT") {
        val gift = GiftCatalogItem.fromKey(message.giftKey)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = GoldSoft.copy(alpha = 0.8f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, GoldRoyal.copy(alpha = 0.6f))
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(gift.emoji, fontSize = 24.sp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(message.senderName, style = MaterialTheme.typography.labelMedium, color = GoldBright)
                    Text(message.text, style = MaterialTheme.typography.bodySmall, color = WhiteCrisp)
                }
                Text(formatBaghdadTime(message.createdAt), style = MaterialTheme.typography.labelSmall, color = SilverMuted)
            }
        }
        return
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isSelf) Arrangement.End else Arrangement.Start
    ) {
        if (!isSelf) {
            AvatarView(avatarKey = message.senderAvatarKey, size = 34.dp)
            Spacer(Modifier.width(8.dp))
        }
        Box {
            Surface(
                modifier = Modifier
                    .widthIn(max = 290.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(enabled = canModerate) { showMenu = true },
                color = if (isSelf) NavyElevated else NavySurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, if (isSelf) GoldRoyal.copy(alpha = 0.45f) else NavyBorder)
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = message.senderName,
                            style = MaterialTheme.typography.labelMedium,
                            color = GoldBright,
                            fontWeight = FontWeight.Bold
                        )
                        RoleBadge(UserRole.fromRaw(message.senderRole))
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = WhiteCrisp
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = formatBaghdadTime(message.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = SilverMuted
                    )
                }
            }
            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                DropdownMenuItem(
                    text = { Text("تثبيت الرسالة") },
                    leadingIcon = { Icon(Icons.Filled.PushPin, contentDescription = null) },
                    onClick = {
                        showMenu = false
                        onPin()
                    }
                )
                DropdownMenuItem(
                    text = { Text("حذف الرسالة", color = RubyAlert) },
                    leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = RubyAlert) },
                    onClick = {
                        showMenu = false
                        onDelete()
                    }
                )
            }
        }
    }
}

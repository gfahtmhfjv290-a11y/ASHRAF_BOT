package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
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
    onDeleteOrCloseRoom: (Boolean) -> Unit
) {
    BackHandler { onLeaveRoom() }

    val context = LocalContext.current
    var messageInput by remember { mutableStateOf("") }
    var showEmojiBar by remember { mutableStateOf(false) }
    var showGiftSheet by remember { mutableStateOf(false) }
    var showMembersSheet by remember { mutableStateOf(false) }
    var showRoomSettingsSheet by remember { mutableStateOf(false) }
    var selectedSeatForMod by remember { mutableStateOf<MicSeat?>(null) }
    var pendingSeatIndex by remember { mutableStateOf<Int?>(null) }
    var permissionDeniedNote by remember { mutableStateOf(false) }

    val isOwner = account.parsedRole == UserRole.OWNER
    val isRoomCreatorOrMod = isOwner ||
        room.creatorId == account.userId ||
        account.userId in room.moderatorIds
    val isSelfMutedInRoom = !isOwner && account.userId in room.mutedUserIds
    val mySeat = micSeats.firstOrNull { it.occupantUid == account.userId }
    val activeSpeakersCount = micSeats.count { it.occupantUid.isNotBlank() && !it.micMuted && !it.adminMuted }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            val seatIdx = pendingSeatIndex
            pendingSeatIndex = null
            if (granted && seatIdx != null) {
                permissionDeniedNote = false
                onTakeMicSeat(seatIdx, true)
            } else if (!granted) {
                permissionDeniedNote = true
            }
        }
    )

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
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = "يرجى السماح بصلاحية الميكروفون للتحدث في المقاعد الصوتية.",
                    style = MaterialTheme.typography.bodySmall,
                    color = WhiteCrisp,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        // 8 Voice Mic Seats Stage (2 rows of 4)
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            color = NavyDeep.copy(alpha = 0.9f),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, NavyBorder)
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
                            text = if (room.micsLocked) "المايكات مغلقة من المشرف" else "المقاعد الصوتية المباشرة",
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

                val rows = micSeats.chunked(4)
                rows.forEach { rowSeats ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowSeats.forEach { seat ->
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
                                            if (seat.locked || (room.micsLocked && !isRoomCreatorOrMod)) {
                                                // locked for non-mods
                                            } else {
                                                val granted = ContextCompat.checkSelfPermission(
                                                    context,
                                                    Manifest.permission.RECORD_AUDIO
                                                ) == PackageManager.PERMISSION_GRANTED
                                                if (granted) {
                                                    onTakeMicSeat(seat.seatIndex, true)
                                                } else {
                                                    pendingSeatIndex = seat.seatIndex
                                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                }
                                            }
                                        }
                                        isRoomCreatorOrMod -> {
                                            selectedSeatForMod = seat
                                        }
                                    }
                                }
                            )
                        }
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

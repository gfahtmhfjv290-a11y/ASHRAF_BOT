package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.audio.RoomMusicState
import com.example.data.ProfileImageStorage
import com.example.model.*
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun RoomMovingGiftOverlay(
    giftMsg: RoomMessage?,
    onFinished: () -> Unit
) {
    if (giftMsg == null) return
    val gift = GiftCatalogItem.fromKey(giftMsg.giftKey)
    val progress = remember(giftMsg.id) { Animatable(0f) }

    LaunchedEffect(giftMsg.id) {
        progress.animateTo(1f, animationSpec = tween(durationMillis = 4200, easing = LinearEasing))
        onFinished()
    }

    val p = progress.value
    val pulse by rememberInfiniteTransition(label = "gift_pulse").animateFloat(
        initialValue = 0.92f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "pulse"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(110.dp)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(18.dp),
            color = ViolaNightDeep.copy(alpha = 0.88f),
            border = BorderStroke(1.5.dp, GoldBright)
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                val widthPx = maxWidth
                val heightPx = maxHeight
                val xFraction = when (gift.motionType) {
                    GiftMotionType.DRIVE_CAR -> p
                    GiftMotionType.FLY_BIRD -> p
                    else -> 0.5f
                }
                val yOffset = when (gift.motionType) {
                    GiftMotionType.FLY_BIRD -> heightPx * (0.4f - 0.35f * kotlin.math.sin(p * kotlin.math.PI).toFloat())
                    GiftMotionType.FLOAT -> heightPx * (0.35f * (1f - p))
                    else -> heightPx * 0.25f
                }

                Text(
                    text = gift.emoji,
                    fontSize = 42.sp,
                    modifier = Modifier
                        .offset(x = (widthPx - 56.dp) * xFraction.coerceIn(0f, 1f), y = yOffset.coerceAtLeast(0.dp))
                        .scale(if (gift.motionType == GiftMotionType.FLY_BIRD || gift.motionType == GiftMotionType.BURST) pulse else 1f)
                )

                Surface(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    color = MagentaNeon.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = "${giftMsg.senderName} أرسل ${gift.arabicName} إلى ${giftMsg.recipientName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = GoldBright,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun MemberProfilePopupDialog(
    member: RoomMember,
    isSelf: Boolean,
    onDismiss: () -> Unit,
    onAddFriend: (RoomMember) -> Unit,
    onSendGift: (RoomMember) -> Unit
) {
    val hideDetails = member.hideProfileInfo && !isSelf
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ViolaNightDeep,
        title = {
            Text(
                text = if (isSelf) "ملفي في الغرفة" else "بطاقة العضو",
                color = GoldBright,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AvatarView(
                    avatarKey = if (hideDetails) AvatarPreset.DIAMOND.key else member.avatarKey,
                    avatarUrl = if (hideDetails) "" else member.avatarUrl,
                    size = 86.dp,
                    hasGoldRing = !hideDetails && member.role == UserRole.OWNER.name,
                    frameKey = if (hideDetails) AvatarFramePreset.PURPLE_ROSES.key else member.avatarFrameKey
                )

                if (hideDetails) {
                    Text(
                        text = "المعلومات مخفية للخصوصية",
                        style = MaterialTheme.typography.titleMedium,
                        color = PinkBlossom,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text(
                        text = member.displayName,
                        style = MaterialTheme.typography.titleLarge,
                        color = nameColorFromKey(member.nameColorKey),
                        fontWeight = FontWeight.Bold
                    )
                    RoleBadge(UserRole.fromRaw(member.role))
                }

                // Referral Code Icon + Number shown clearly
                Surface(
                    color = GoldSoft,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, GoldBright.copy(alpha = 0.7f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.QrCode2, contentDescription = "كود الإحالة", tint = GoldBright, modifier = Modifier.size(18.dp))
                        Text(
                            text = "كود الإحالة: ${member.referralCode.ifBlank { "---" }}",
                            style = MaterialTheme.typography.labelLarge,
                            color = GoldBright,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Under picture: Add Friend + Send Gift buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!isSelf) {
                        OutlinedButton(
                            onClick = {
                                onAddFriend(member)
                                onDismiss()
                            },
                            modifier = Modifier.weight(1f).testTag("popup_add_friend_button"),
                            border = BorderStroke(1.dp, PinkBlossom)
                        ) {
                            Icon(Icons.Filled.PersonAdd, contentDescription = null, tint = PinkBlossom, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("إضافة صديق", color = PinkBlossom, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    GoldPrimaryButton(
                        text = "إرسال هدية",
                        icon = Icons.Filled.CardGiftcard,
                        testTag = "popup_send_gift_button",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onSendGift(member)
                            onDismiss()
                        }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق", color = PinkBlossom) }
        }
    )
}

@Composable
fun RoomRouletteDialog(
    room: ChatRoom,
    account: UserAccount,
    rouletteState: RoomRouletteState,
    isCreatorOrOwner: Boolean,
    isAppOwner: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onJoinRoulette: () -> Unit,
    onConfigureRoulette: (entryPoints: Long, winnerPrizePoints: Long) -> Unit,
    onClaimRoomEarnings: () -> Unit,
    onClaimAppOwnerProfit: () -> Unit
) {
    val participants = remember(rouletteState) { rouletteState.parsedParticipants() }
    val iJoined = participants.any { it.uid == account.userId }
    val isFinished = rouletteState.status == "FINISHED"
    val didIWin = isFinished && rouletteState.winnerUid == account.userId
    val didILose = isFinished && iJoined && rouletteState.winnerUid != account.userId

    var customEntryInput by remember(rouletteState.entryPoints) { mutableStateOf(rouletteState.entryPoints.toString()) }
    var customPrizeInput by remember(rouletteState.winnerPrizePoints) { mutableStateOf(rouletteState.winnerPrizePoints.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ViolaNightDeep,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("🎡 روليت الغرفة (4 لاعبين)", color = GoldBright, fontWeight = FontWeight.Bold)
                PointsChip(points = account.points)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (didIWin) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(2.dp, GoldBright)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Image(
                                painter = painterResource(id = R.drawable.img_diwan_sapphire_glow_1797082190870),
                                contentDescription = "لقد فزت بالجولة",
                                modifier = Modifier.fillMaxWidth().height(115.dp),
                                contentScale = ContentScale.Crop
                            )
                            Text(
                                text = "🎉 لقد فزت بالجولة • I Have Won The Round!",
                                style = MaterialTheme.typography.titleSmall,
                                color = GoldBright,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(8.dp)
                            )
                            Text(
                                text = "+${formatGems(rouletteState.winnerPrizePoints)} نقطة أضيفت لرصيدك!",
                                style = MaterialTheme.typography.bodySmall,
                                color = EmeraldOnline,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }
                    }
                } else if (didILose) {
                    Surface(
                        color = RubyAlert.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.5.dp, RubyAlert)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("😔 لم يحالفك الحظ • You Were Unlucky", color = RubyAlert, fontWeight = FontWeight.Bold)
                            Text("الفائز بهذه الجولة: ${rouletteState.winnerName}", color = WhiteCrisp, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else if (isFinished && rouletteState.winnerName.isNotBlank()) {
                    Surface(
                        color = MagentaNeon.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, GoldBright)
                    ) {
                        Text(
                            text = "🏆 انتهت الجولة! الفائز: ${rouletteState.winnerName} (${formatGems(rouletteState.winnerPrizePoints)} نقطة)",
                            color = GoldBright,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                // Stake & Prize card
                Surface(
                    color = ViolaSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, PinkBlossom.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("دخول الجولة", style = MaterialTheme.typography.labelSmall, color = PinkMuted)
                            Text("${formatGems(rouletteState.entryPoints)} نقطة", color = WhiteCrisp, fontWeight = FontWeight.Bold)
                        }
                        Icon(Icons.Filled.DoubleArrow, contentDescription = null, tint = GoldBright)
                        Column(horizontalAlignment = Alignment.End) {
                            Text("جائزة الفائز", style = MaterialTheme.typography.labelSmall, color = PinkMuted)
                            Text("${formatGems(rouletteState.winnerPrizePoints)} نقطة", color = GoldBright, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // 4 Player Slots
                Text("المشاركون (${participants.size}/4):", style = MaterialTheme.typography.labelLarge, color = PinkBlossom)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (slot in 0..3) {
                        val player = participants.getOrNull(slot)
                        Surface(
                            modifier = Modifier.weight(1f).height(76.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = if (player != null) ViolaElevated else ViolaSurface.copy(alpha = 0.6f),
                            border = BorderStroke(
                                1.dp,
                                if (isFinished && player?.uid == rouletteState.winnerUid) GoldBright
                                else if (player != null) PinkBlossom
                                else ViolaBorder
                            )
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                if (player != null) {
                                    Text(
                                        text = if (isFinished && player.uid == rouletteState.winnerUid) "👑" else "🎡",
                                        fontSize = 18.sp
                                    )
                                    Text(
                                        text = player.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = WhiteCrisp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                } else {
                                    Text("${slot + 1}", color = PinkMuted, fontWeight = FontWeight.Bold)
                                    Text("مقعد متاح", style = MaterialTheme.typography.labelSmall, color = PinkMuted, fontSize = 9.sp)
                                }
                            }
                        }
                    }
                }

                if (!isFinished) {
                    GoldPrimaryButton(
                        text = if (iJoined) "تم انضمامك (${participants.size}/4) ✓" else "شارك بـ ${formatGems(rouletteState.entryPoints)} نقطة",
                        enabled = !iJoined && participants.size < 4,
                        loading = isBusy,
                        testTag = "join_roulette_button",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onJoinRoulette
                    )
                }

                if (isCreatorOrOwner) {
                    HorizontalDivider(color = ViolaBorder)
                    Text("إعدادات صاحب الغرفة (نسبتك 10% • المالك 40%):", style = MaterialTheme.typography.labelMedium, color = GoldBright)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        RouletteCatalog.tiers.forEach { tier ->
                            FilterChip(
                                selected = rouletteState.entryPoints == tier.entryPoints && rouletteState.winnerPrizePoints == tier.winnerPrizePoints,
                                onClick = { onConfigureRoulette(tier.entryPoints, tier.winnerPrizePoints) },
                                label = { Text(tier.labelAr, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = customEntryInput,
                            onValueChange = { customEntryInput = it.filter { c -> c.isDigit() } },
                            label = { Text("الدخول") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = customPrizeInput,
                            onValueChange = { customPrizeInput = it.filter { c -> c.isDigit() } },
                            label = { Text("الجائزة") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val e = customEntryInput.toLongOrNull() ?: 1000L
                            val p = customPrizeInput.toLongOrNull() ?: 3600L
                            onConfigureRoulette(e, p)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (isFinished) "بدء جولة جديدة بالإعدادات المحددة" else "حفظ / بدء جولة جديدة")
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (room.roomOwnerEarnings > 0) {
                            OutlinedButton(onClick = onClaimRoomEarnings, modifier = Modifier.weight(1f)) {
                                Text("سحب 10% (${formatGems(room.roomOwnerEarnings)})", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                            }
                        }
                        if (isAppOwner && room.appOwnerProfit > 0) {
                            OutlinedButton(onClick = onClaimAppOwnerProfit, modifier = Modifier.weight(1f)) {
                                Text("سحب 40% (${formatGems(room.appOwnerProfit)})", style = MaterialTheme.typography.labelSmall, color = GoldBright)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق", color = PinkBlossom) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomGiftPickerSheet(
    account: UserAccount,
    members: List<RoomMember>,
    initialRecipient: RoomMember? = null,
    onDismiss: () -> Unit,
    onSendGift: (recipientUid: String, recipientName: String, gift: GiftCatalogItem) -> Unit
) {
    val recipients = remember(members, account) {
        val list = members.toMutableList()
        if (list.none { it.userId == account.userId }) {
            list.add(
                0,
                RoomMember(
                    userId = account.userId,
                    displayName = "${account.displayName} (أنت)",
                    avatarKey = account.avatarKey,
                    role = account.role
                )
            )
        }
        list
    }
    var selectedRecipient by remember(initialRecipient) {
        mutableStateOf(
            initialRecipient ?: recipients.firstOrNull { it.userId != account.userId } ?: recipients.firstOrNull()
        )
    }
    var currencyTab by remember { mutableIntStateOf(0) } // 0 = Points, 1 = Gems
    val displayedGifts = remember(currencyTab) {
        GiftCatalogItem.entries.filter {
            if (currencyTab == 0) it.currency == GiftCurrency.POINTS else it.currency == GiftCurrency.GEMS
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = ViolaNightDeep) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("إرسال هدية فاخرة", style = MaterialTheme.typography.titleLarge, color = GoldBright)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PointsChip(account.points)
                    GemChip(account.gems)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = currencyTab == 0,
                    onClick = { currencyTab = 0 },
                    label = { Text("هدايا النقاط (متحركة)") },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = currencyTab == 1,
                    onClick = { currencyTab = 1 },
                    label = { Text("هدايا الجواهر") },
                    modifier = Modifier.weight(1f)
                )
            }

            Text("المستلم:", style = MaterialTheme.typography.labelLarge, color = PinkBlossom)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                recipients.forEach { member ->
                    FilterChip(
                        selected = selectedRecipient?.userId == member.userId,
                        onClick = { selectedRecipient = member },
                        label = {
                            Text(if (member.hideProfileInfo && member.userId != account.userId) "#${member.referralCode}" else member.displayName)
                        }
                    )
                }
            }

            displayedGifts.chunked(3).forEach { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { gift ->
                        val affordable = if (gift.currency == GiftCurrency.POINTS) account.points >= gift.price else account.gems >= gift.price
                        val unitLabel = if (gift.currency == GiftCurrency.POINTS) "نقطة" else "جوهرة"
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(enabled = affordable && selectedRecipient != null) {
                                    selectedRecipient?.let { target ->
                                        onSendGift(target.userId, target.displayName, gift)
                                    }
                                },
                            color = ViolaSurface,
                            border = BorderStroke(1.dp, if (affordable) MagentaNeon.copy(alpha = 0.65f) else ViolaBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(gift.emoji, fontSize = 26.sp)
                                Text(gift.arabicName, style = MaterialTheme.typography.labelMedium, color = WhiteCrisp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${formatGems(gift.price)} $unitLabel", style = MaterialTheme.typography.labelSmall, color = if (affordable) GoldBright else RubyAlert)
                                if (gift.isGlobalBroadcast) {
                                    Text("🌍 كل الغرف", fontSize = 9.sp, color = PinkBlossom)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomMembersSheet(
    room: ChatRoom,
    currentAccount: UserAccount,
    members: List<RoomMember>,
    canModerate: Boolean,
    onDismiss: () -> Unit,
    onViewProfile: (RoomMember) -> Unit,
    onKick: (RoomMember) -> Unit,
    onBan: (RoomMember) -> Unit,
    onToggleMute: (RoomMember) -> Unit,
    onToggleMod: (RoomMember) -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = ViolaNightDeep) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text("الأعضاء المتواجدون (${members.size})", style = MaterialTheme.typography.titleLarge, color = GoldBright)
            Spacer(Modifier.height(12.dp))
            LazyColumn(
                modifier = Modifier.heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(members, key = { it.userId }) { member ->
                    val isTargetOwner = member.role == UserRole.OWNER.name
                    val isMod = member.userId in room.moderatorIds
                    val isSelf = member.userId == currentAccount.userId
                    val hideDetails = member.hideProfileInfo && !isSelf

                    LuxuryCard(modifier = Modifier.fillMaxWidth().clickable { onViewProfile(member) }) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AvatarView(
                                avatarKey = if (hideDetails) AvatarPreset.DIAMOND.key else member.avatarKey,
                                avatarUrl = if (hideDetails) "" else member.avatarUrl,
                                size = 44.dp,
                                hasGoldRing = !hideDetails && isTargetOwner,
                                frameKey = member.avatarFrameKey
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = if (hideDetails) "عضو مخفي #${member.referralCode}" else member.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (hideDetails) PinkBlossom else nameColorFromKey(member.nameColorKey)
                                    )
                                    if (!hideDetails) RoleBadge(UserRole.fromRaw(member.role))
                                    if (isMod) Text("مشرف", style = MaterialTheme.typography.labelSmall, color = GoldBright)
                                }
                                if (member.referralCode.isNotBlank()) {
                                    Text("كود: ${member.referralCode}", style = MaterialTheme.typography.labelSmall, color = PinkMuted)
                                }
                            }
                        }
                        if (canModerate && !isTargetOwner && !isSelf) {
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = { onToggleMute(member) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                                    Text(if (member.muted) "فك الكتم" else "كتم", style = MaterialTheme.typography.labelSmall)
                                }
                                OutlinedButton(onClick = { onKick(member) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                                    Text("طرد", style = MaterialTheme.typography.labelSmall, color = GoldBright)
                                }
                                OutlinedButton(onClick = { onBan(member) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                                    Text("حظر بالغرفة", style = MaterialTheme.typography.labelSmall, color = RubyAlert)
                                }
                                if (room.creatorId == currentAccount.userId || currentAccount.parsedRole == UserRole.OWNER) {
                                    OutlinedButton(onClick = { onToggleMod(member) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                                        Text(if (isMod) "إزالة مشرف" else "تعيين مشرف", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
fun RoomAnnouncementDialog(
    initialAnnouncement: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialAnnouncement) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ViolaNightDeep,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Campaign, contentDescription = null, tint = GoldBright)
                Text("إعلان الغرفة", color = GoldBright)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("اكتب إعلاناً ليظهر لجميع المتواجدين، أو احذفه وأضف إعلاناً جديداً.", style = MaterialTheme.typography.bodySmall, color = PinkMuted)
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= 500) text = it },
                    label = { Text("نص الإعلان") },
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
                        Text("حذف الإعلان نهائياً")
                    }
                }
            }
        },
        confirmButton = {
            GoldPrimaryButton(text = "حفظ ونشر", testTag = "save_room_announcement_button", onClick = { onSave(text) })
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomMusicSheet(
    musicState: RoomMusicState,
    onDismiss: () -> Unit,
    onPickLocalFile: () -> Unit,
    onSelectPreset: (RoomMusicPreset) -> Unit,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit,
    onVolumeChange: (Float) -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = ViolaNightDeep) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("موسيقى الغرفة 🎵", style = MaterialTheme.typography.titleLarge, color = GoldBright)
                if (musicState.title.isNotBlank()) {
                    TextButton(onClick = onStop, colors = ButtonDefaults.textButtonColors(contentColor = RubyAlert)) {
                        Text("إيقاف")
                    }
                }
            }
            GoldPrimaryButton(
                text = "اختيار أغنية من ملفات الهاتف (السماح للملفات)",
                icon = Icons.Filled.FolderOpen,
                testTag = "pick_local_music_button",
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    onDismiss()
                    onPickLocalFile()
                }
            )
            RoomMusicPreset.entries.forEach { preset ->
                val isCurrent = musicState.activePresetKey == preset.key && musicState.isPlaying
                Surface(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onSelectPreset(preset) },
                    color = if (isCurrent) MagentaNeon.copy(alpha = 0.25f) else ViolaSurface,
                    border = BorderStroke(1.dp, if (isCurrent) GoldBright else ViolaBorder)
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(preset.titleAr, style = MaterialTheme.typography.titleSmall, color = WhiteCrisp)
                            Text(preset.subtitleAr, style = MaterialTheme.typography.labelSmall, color = PinkMuted)
                        }
                        Icon(if (isCurrent) Icons.Filled.PauseCircle else Icons.Filled.PlayCircle, contentDescription = null, tint = GoldBright)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.VolumeUp, contentDescription = null, tint = PinkBlossom)
                Slider(value = musicState.volume, onValueChange = onVolumeChange, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomSettingsSheet(
    room: ChatRoom,
    isOwnerOrCreator: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, desc: String, coverKey: String, coverUrl: String, micsLocked: Boolean, locked: Boolean) -> Unit,
    onCloseOrDelete: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember(room.id) { mutableStateOf(room.name) }
    var desc by remember(room.id) { mutableStateOf(room.description) }
    var coverKey by remember(room.id) { mutableStateOf(room.coverKey) }
    var coverUrl by remember(room.id) { mutableStateOf(room.coverUrl) }
    var micsLocked by remember(room.id) { mutableStateOf(room.micsLocked) }
    var locked by remember(room.id) { mutableStateOf(room.locked) }
    var compressing by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                compressing = true
                coverUrl = ProfileImageStorage.uriToBase64DataUrl(context, uri, 420)
                compressing = false
            }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = ViolaNightDeep) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("إعدادات الغرفة (كود #${room.roomCode})", style = MaterialTheme.typography.titleLarge, color = GoldBright)
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم الغرفة") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("وصف الغرفة") }, modifier = Modifier.fillMaxWidth())
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RoomCoverPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = coverKey == preset.key && coverUrl.isBlank(),
                        onClick = { coverKey = preset.key; coverUrl = "" },
                        label = { Text(preset.arabicName, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
            OutlinedButton(
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (compressing) "جاري التحميل..." else "تغيير خلفية وصورة الغرفة من المعرض")
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("قفل جميع المايكات", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = micsLocked, onCheckedChange = { micsLocked = it })
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("قفل دخول الغرفة", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = locked, onCheckedChange = { locked = it })
            }
            GoldPrimaryButton(
                text = "حفظ التعديلات",
                enabled = !compressing,
                modifier = Modifier.fillMaxWidth(),
                onClick = { onSave(name, desc, coverKey, coverUrl, micsLocked, locked) }
            )
            if (isOwnerOrCreator) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onCloseOrDelete(false) }, modifier = Modifier.weight(1f)) { Text("إغلاق الغرفة") }
                    OutlinedButton(
                        onClick = { onCloseOrDelete(true) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RubyAlert)
                    ) { Text("حذف نهائي") }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

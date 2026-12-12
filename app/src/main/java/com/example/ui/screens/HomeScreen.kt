package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.*
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    account: UserAccount,
    rooms: List<ChatRoom>,
    announcements: List<Announcement>,
    unreadNotificationsCount: Int,
    baghdadDayIndex: Long,
    isBusy: Boolean,
    onClaimDailyReward: () -> Unit,
    onClaimWheelPrize: (Long) -> Unit,
    onOpenRoom: (ChatRoom) -> Unit,
    onNavigateToRooms: () -> Unit,
    onNavigateToStore: () -> Unit,
    onNavigateToSupport: () -> Unit,
    onNavigateToNotifications: () -> Unit,
    onNavigateToOwnerPanel: () -> Unit
) {
    val labels = LocalAppLabels.current
    val canClaimToday = account.lastClaimDayIndex < baghdadDayIndex
    val dailyGems = if (account.parsedRole == UserRole.OWNER) 100_000L else 20_000L
    val dailyPoints = if (account.parsedRole == UserRole.OWNER) 100_000L else 20_000L
    var showWheelDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    AvatarView(
                        avatarKey = account.avatarKey,
                        avatarUrl = account.avatarUrl,
                        size = 52.dp,
                        online = account.online,
                        hasGoldRing = account.parsedRole == UserRole.OWNER,
                        frameKey = account.avatarFrameKey
                    )
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = account.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = nameColorFromKey(account.nameColorKey),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            RoleBadge(account.parsedRole)
                            VipLevelBadge(totalEarned = account.totalPointsEarned + account.totalGemsEarned)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ReferralCodeChip(code = account.referralCode)
                            Text("• متصل", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                        }
                    }
                }
                BadgedBox(
                    badge = {
                        if (unreadNotificationsCount > 0) Badge { Text(unreadNotificationsCount.toString()) }
                    }
                ) {
                    IconButton(onClick = onNavigateToNotifications, modifier = Modifier.testTag("home_notifications_button")) {
                        Icon(Icons.Filled.Notifications, contentDescription = "الإشعارات", tint = GoldBright)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PointsChip(points = account.points, modifier = Modifier.weight(1f))
                GemChip(gems = account.gems, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    color = ViolaSurface.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ViolaBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = CyanVoice, modifier = Modifier.size(16.dp))
                        Text("${rooms.size} غرفة نشطة", style = MaterialTheme.typography.labelSmall, color = WhiteCrisp)
                    }
                }
                Surface(
                    modifier = Modifier.weight(1f),
                    color = ViolaSurface.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ViolaBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            if (canClaimToday) Icons.Filled.AutoAwesome else Icons.Filled.Verified,
                            contentDescription = null,
                            tint = if (canClaimToday) GoldBright else EmeraldOnline,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            if (canClaimToday) "مكافأة اليوم متاحة" else "مكافأة اليوم مستلمة",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (canClaimToday) GoldBright else EmeraldOnline,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Daily Baghdad Reward Hero Banner (20k+20k for Users, 100k+100k for Owner)
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.3.dp, MagentaNeon.copy(alpha = 0.65f))
            ) {
                Box(
                    modifier = Modifier
                        .background(Brush.linearGradient(listOf(ViolaElevated, ViolaSurface, MagentaNeon.copy(alpha = 0.25f))))
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = labels.dailyReward,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = GoldBright,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = if (canClaimToday)
                                        "مكافأتك اليوم جاهزة: ${formatGems(dailyPoints)} نقطة + ${formatGems(dailyGems)} جوهرة!"
                                    else
                                        "تم استلام مكافأة اليوم (${formatGems(dailyPoints)} نقطة + ${formatGems(dailyGems)} جوهرة).",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            Icon(Icons.Filled.CardGiftcard, contentDescription = null, tint = GoldBright, modifier = Modifier.size(36.dp))
                        }
                        GoldPrimaryButton(
                            text = if (canClaimToday) "استلم ${formatGems(dailyPoints)} نقطة و ${formatGems(dailyGems)} جوهرة" else "تم الاستلام اليوم ✓",
                            icon = Icons.Filled.Diamond,
                            enabled = canClaimToday,
                            loading = isBusy,
                            testTag = "home_claim_daily_reward_button",
                            modifier = Modifier.fillMaxWidth(),
                            onClick = onClaimDailyReward
                        )
                    }
                }
            }
        }

        // Wheel of Fortune Banner
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .clickable { showWheelDialog = true }
                    .testTag("home_wheel_of_fortune_card"),
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.2.dp, GoldBright.copy(alpha = 0.6f))
            ) {
                Row(
                    modifier = Modifier
                        .background(Brush.horizontalGradient(listOf(ViolaCardSurface, VioletLight.copy(alpha = 0.38f), GoldDeep.copy(alpha = 0.35f))))
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "🎡 ${labels.wheelOfFortune} — ${labels.appTitle}",
                            style = MaterialTheme.typography.titleMedium,
                            color = PinkBlossom,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "أدر عجلة الحظ الآن واربح حتى 20,000 نقطة إضافية!",
                            style = MaterialTheme.typography.bodySmall,
                            color = WhiteCrisp
                        )
                    }
                    Surface(color = GoldRoyal, shape = RoundedCornerShape(50)) {
                        Text(
                            text = "إلعب الآن",
                            style = MaterialTheme.typography.labelMedium,
                            color = ViolaNightDeep,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        // Quick Actions Grid
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickActionTile(Icons.Filled.Forum, labels.navRooms, "quick_rooms_button", onNavigateToRooms, Modifier.weight(1f))
                QuickActionTile(Icons.Filled.Storefront, labels.navWallet, "quick_store_button", onNavigateToStore, Modifier.weight(1f))
                QuickActionTile(Icons.Filled.SupportAgent, "الدعم الفني", "quick_support_button", onNavigateToSupport, Modifier.weight(1f))
            }
            if (account.parsedRole == UserRole.OWNER) {
                Spacer(Modifier.height(10.dp))
                GoldPrimaryButton(
                    text = "لوحة تحكم المالك السيادية (OWNER #1)",
                    icon = Icons.Filled.AdminPanelSettings,
                    testTag = "home_owner_dashboard_button",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onNavigateToOwnerPanel
                )
            }
        }

        if (announcements.isNotEmpty()) {
            item {
                Text("الإعلانات الرسمية", style = MaterialTheme.typography.titleMedium, color = GoldBright)
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    announcements.take(3).forEach { ann ->
                        LuxuryCard(highlightGold = true, modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.Campaign, contentDescription = null, tint = GoldBright)
                                Text(ann.title, style = MaterialTheme.typography.titleSmall, color = GoldBright)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(ann.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("الغرف النشطة الآن", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                TextButton(onClick = onNavigateToRooms, modifier = Modifier.testTag("see_all_rooms_button")) {
                    Text("عرض الكل", color = PinkBlossom)
                }
            }
        }

        if (rooms.isEmpty()) {
            item {
                LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                    EmptyStateView(
                        icon = Icons.Filled.RecordVoiceOver,
                        title = "لا توجد غرف نشطة حالياً",
                        subtitle = "انتقل إلى تبويب الغرف لإنشاء أول غرفة صوتية في ديوان الأصدقاء."
                    )
                }
            }
        } else {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(rooms.take(8), key = { it.id }) { room ->
                        FeaturedRoomCard(room = room, onClick = { onOpenRoom(room) })
                    }
                }
            }
        }
    }

    if (showWheelDialog) {
        WheelOfFortuneDialog(
            onDismiss = { showWheelDialog = false },
            onPrizeWon = { prize ->
                onClaimWheelPrize(prize)
            }
        )
    }
}

@Composable
fun WheelOfFortuneDialog(
    onDismiss: () -> Unit,
    onPrizeWon: (Long) -> Unit
) {
    val prizes = remember { listOf(500L, 1_000L, 2_500L, 5_000L, 10_000L, 20_000L) }
    val sliceColors = remember {
        listOf(
            Color(0xFF0284C7),
            Color(0xFF1D4ED8),
            Color(0xFF0EA5E9),
            Color(0xFF2563EB),
            Color(0xFF0369A1),
            Color(0xFFD97706)
        )
    }
    val rotation = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var spinning by remember { mutableStateOf(false) }
    var lastWon by remember { mutableStateOf<Long?>(null) }

    AlertDialog(
        onDismissRequest = { if (!spinning) onDismiss() },
        containerColor = ViolaNightDeep,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("🎡 عجلة الحظ — ديوان الأصدقاء", color = GoldBright, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Canvas(modifier = Modifier.size(26.dp, 20.dp)) {
                    val path = androidx.compose.ui.graphics.Path().apply {
                        moveTo(0f, 0f)
                        lineTo(size.width, 0f)
                        lineTo(size.width / 2f, size.height)
                        close()
                    }
                    drawPath(path = path, color = GoldBright)
                }
                Box(
                    modifier = Modifier.size(232.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(
                            color = GoldBright.copy(alpha = 0.25f),
                            radius = size.minDimension * 0.50f
                        )
                        val lights = 12
                        val orbitRadius = size.minDimension * 0.47f
                        for (i in 0 until lights) {
                            val angle = Math.toRadians(i * (360.0 / lights))
                            val cx = size.width / 2f + (orbitRadius * kotlin.math.cos(angle)).toFloat()
                            val cy = size.height / 2f + (orbitRadius * kotlin.math.sin(angle)).toFloat()
                            drawCircle(
                                color = if (i % 2 == 0) GoldBright else PinkBlossom,
                                radius = 4.dp.toPx(),
                                center = Offset(cx, cy)
                            )
                        }
                    }
                    Canvas(
                        modifier = Modifier
                            .size(204.dp)
                            .rotate(rotation.value)
                    ) {
                        val sweep = 360f / prizes.size
                        prizes.forEachIndexed { idx, _ ->
                            drawArc(
                                color = sliceColors[idx],
                                startAngle = idx * sweep - 90f,
                                sweepAngle = sweep,
                                useCenter = true,
                                topLeft = Offset.Zero,
                                size = Size(size.width, size.height)
                            )
                        }
                        drawCircle(color = GoldBright, radius = size.minDimension * 0.14f)
                    }
                    Text("✨", style = MaterialTheme.typography.titleLarge)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    prizes.forEachIndexed { i, prize ->
                        Surface(
                            color = sliceColors[i].copy(alpha = 0.85f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (prize >= 1000) "${prize / 1000}K" else "$prize",
                                style = MaterialTheme.typography.labelSmall,
                                color = WhiteCrisp,
                                textAlign = TextAlign.Center,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                    }
                }

                lastWon?.let { won ->
                    Surface(
                        color = MagentaNeon.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, GoldBright)
                    ) {
                        Text(
                            text = "🎉 مبروك! ربحت ${formatGems(won)} نقطة!",
                            color = GoldBright,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            GoldPrimaryButton(
                text = if (spinning) "جاري الدوران..." else "أدر العجلة الآن",
                enabled = !spinning,
                testTag = "spin_wheel_button",
                onClick = {
                    if (!spinning) {
                        spinning = true
                        lastWon = null
                        val chosenIdx = prizes.indices.random()
                        val sliceAngle = 360f / prizes.size
                        val targetMod = 360f - (chosenIdx * sliceAngle + sliceAngle / 2f)
                        val totalAngle = rotation.value - (rotation.value % 360f) + 1440f + targetMod
                        scope.launch {
                            rotation.animateTo(
                                targetValue = totalAngle,
                                animationSpec = tween(durationMillis = 3200, easing = FastOutSlowInEasing)
                            )
                            val prize = prizes[chosenIdx]
                            lastWon = prize
                            spinning = false
                            onPrizeWon(prize)
                        }
                    }
                }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !spinning) {
                Text("إغلاق", color = PinkBlossom)
            }
        }
    )
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.testTag(testTag).heightIn(min = 82.dp).clip(MaterialTheme.shapes.medium).clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Surface(modifier = Modifier.size(36.dp), shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = label, tint = PinkBlossom, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun FeaturedRoomCard(room: ChatRoom, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.width(172.dp).clip(MaterialTheme.shapes.large).clickable(onClick = onClick).testTag("featured_room_card_${room.id}"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MagentaNeon.copy(alpha = 0.5f))
    ) {
        Column {
            Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {
                RoomCoverImage(
                    coverKey = room.coverKey,
                    coverUrl = room.coverUrl,
                    contentDescription = room.name,
                    modifier = Modifier.fillMaxSize()
                )
                if (room.roomCode.isNotBlank()) {
                    Surface(
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                        color = ViolaNightDeep.copy(alpha = 0.88f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = "#${room.roomCode}",
                            style = MaterialTheme.typography.labelSmall,
                            color = GoldBright,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Surface(
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                    color = ViolaNightDeep.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(50)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(Icons.Filled.Groups, contentDescription = null, tint = PinkBlossom, modifier = Modifier.size(13.dp))
                        Text("${room.memberCount}", style = MaterialTheme.typography.labelSmall, color = WhiteCrisp)
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(32.dp)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, ViolaNightDeep.copy(alpha = 0.88f))))
                )
            }
            Column(modifier = Modifier.padding(10.dp)) {
                Text(room.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(room.creatorName, style = MaterialTheme.typography.labelSmall, color = PinkBlossom, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.*
import com.example.ui.components.*
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun WalletRewardsStoreScreen(
    account: UserAccount,
    transactions: List<GemTransaction>,
    receivedGifts: List<ReceivedGift>,
    baghdadDayIndex: Long,
    isBusy: Boolean,
    initialTab: Int = 0,
    onClaimDailyReward: () -> Unit,
    onClaimWheelPrize: (Long) -> Unit,
    onNavigateToRooms: () -> Unit
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var showWheelDialog by remember { mutableStateOf(false) }
    val canClaimToday = account.lastClaimDayIndex < baghdadDayIndex
    val dailyGems = if (account.parsedRole == UserRole.OWNER) 100_000L else 20_000L
    val dailyPoints = if (account.parsedRole == UserRole.OWNER) 100_000L else 20_000L

    val baghdadClock = remember {
        val sdf = SimpleDateFormat("hh:mm a • yyyy/MM/dd", Locale("ar"))
        sdf.timeZone = TimeZone.getTimeZone("Asia/Baghdad")
        sdf.format(Date())
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Text("المحفظة والمكافآت والمتجر", style = MaterialTheme.typography.headlineSmall, color = GoldBright)
        Spacer(Modifier.height(10.dp))

        TabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("المحفظة") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("المكافآت") })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("متجر الهدايا") })
        }
        Spacer(Modifier.height(12.dp))

        when (selectedTab) {
            0 -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            border = BorderStroke(1.2.dp, MagentaNeon.copy(alpha = 0.65f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .background(Brush.linearGradient(listOf(ViolaElevated, ViolaSurface, GoldDeep.copy(alpha = 0.35f))))
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("أرصدتك الحالية في ديوان الأصدقاء", style = MaterialTheme.typography.labelLarge, color = PinkBlossom)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        color = ViolaNightDeep.copy(alpha = 0.7f),
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, PinkBlossom.copy(alpha = 0.5f))
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text("⭐ النقاط", style = MaterialTheme.typography.labelSmall, color = PinkBlossom)
                                            Text(
                                                text = formatGems(account.points),
                                                style = MaterialTheme.typography.headlineSmall,
                                                color = WhiteCrisp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        color = ViolaNightDeep.copy(alpha = 0.7f),
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, GoldBright.copy(alpha = 0.5f))
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text("💎 الجواهر", style = MaterialTheme.typography.labelSmall, color = GoldBright)
                                            Text(
                                                text = formatGems(account.gems),
                                                style = MaterialTheme.typography.headlineSmall,
                                                color = GoldBright,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("مكتسب النقاط: ${formatGems(account.totalPointsEarned)}", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                                    Text("مكتسب الجواهر: ${formatGems(account.totalGemsEarned)}", style = MaterialTheme.typography.labelSmall, color = GoldRoyal)
                                }
                            }
                        }
                    }

                    item {
                        Text("سجل الحركات المالية", style = MaterialTheme.typography.titleMedium)
                    }

                    if (transactions.isEmpty()) {
                        item {
                            LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                                EmptyStateView(
                                    icon = Icons.Filled.ReceiptLong,
                                    title = "لا توجد عمليات بعد",
                                    subtitle = "استلم مكافأتك اليومية أو أدر عجلة الحظ أو شارك في الروليت ليظهر السجل هنا."
                                )
                            }
                        }
                    } else {
                        items(transactions, key = { it.id }) { tx ->
                            val unit = if (tx.currency == GiftCurrency.POINTS.name) "⭐" else "💎"
                            LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(tx.title, style = MaterialTheme.typography.titleSmall)
                                        Text(formatBaghdadDateTime(tx.createdAt), style = MaterialTheme.typography.labelSmall, color = SilverMuted)
                                    }
                                    Text(
                                        text = if (tx.amount >= 0) "+${formatGems(tx.amount)} $unit" else "${formatGems(tx.amount)} $unit",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (tx.amount >= 0) EmeraldOnline else RubyAlert,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    item {
                        LuxuryCard(highlightGold = true, modifier = Modifier.fillMaxWidth()) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Filled.CardGiftcard, contentDescription = null, tint = GoldBright, modifier = Modifier.size(54.dp))
                                Text("المكافأة اليومية بتوقيت بغداد", style = MaterialTheme.typography.titleLarge, color = GoldBright)
                                Text("التوقيت في بغداد: $baghdadClock", style = MaterialTheme.typography.bodySmall, color = SilverMuted)
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text(
                                        text = if (account.parsedRole == UserRole.OWNER)
                                            "مكافأة المالك (#1): ${formatGems(100_000L)} نقطة + ${formatGems(100_000L)} جوهرة يومياً"
                                        else
                                            "مكافأة العضو: ${formatGems(dailyPoints)} نقطة + ${formatGems(dailyGems)} جوهرة يومياً",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = GoldBright,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                    )
                                }
                                GoldPrimaryButton(
                                    text = if (canClaimToday) "استلام المكافأة اليومية الآن" else "تم استلام مكافأة اليوم ✓",
                                    enabled = canClaimToday,
                                    loading = isBusy,
                                    icon = Icons.Filled.Diamond,
                                    testTag = "daily_reward_claim_button",
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = onClaimDailyReward
                                )
                            }
                        }
                    }

                    item {
                        LuxuryCard(highlightGold = true, modifier = Modifier.fillMaxWidth()) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("🎡 عجلة الحظ الإضافية", style = MaterialTheme.typography.titleLarge, color = PinkBlossom, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "أدر عجلة الحظ واربح نقاطاً مجانية فورية لدخول الروليت وإرسال الطيور والسيارات الفاخرة!",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WhiteCrisp
                                )
                                GoldPrimaryButton(
                                    text = "فتح عجلة الحظ",
                                    icon = Icons.Filled.Casino,
                                    testTag = "wallet_open_wheel_button",
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = { showWheelDialog = true }
                                )
                            }
                        }
                    }
                }
            }

            2 -> {
                val pointsGifts = remember { GiftCatalogItem.entries.filter { it.currency == GiftCurrency.POINTS } }
                val gemsGifts = remember { GiftCatalogItem.entries.filter { it.currency == GiftCurrency.GEMS } }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    item {
                        LuxuryCard(highlightGold = true, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("متجر الهدايا المتحركة والعابرة للغرف", style = MaterialTheme.typography.titleMedium, color = GoldBright)
                                    Text(
                                        text = "هدايا النقاط القيمة (السيارة، الصقر، الطائر) تطير وتظهر للجميع في كل الغرف!",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SilverMuted
                                    )
                                }
                                TextButton(onClick = onNavigateToRooms) {
                                    Text("أرسل داخل غرفة", color = PinkBlossom)
                                }
                            }
                        }
                    }

                    item { Text("هدايا النقاط المتحركة ⭐", style = MaterialTheme.typography.titleMedium, color = PinkBlossom) }
                    items(pointsGifts, key = { it.key }) { gift ->
                        GiftCatalogRowCard(gift)
                    }

                    item { Text("هدايا الجواهر الفاخرة 💎", style = MaterialTheme.typography.titleMedium, color = GoldBright) }
                    items(gemsGifts, key = { it.key }) { gift ->
                        GiftCatalogRowCard(gift)
                    }

                    item {
                        Text("سجل الهدايا المستلمة (${receivedGifts.size})", style = MaterialTheme.typography.titleMedium)
                    }
                    if (receivedGifts.isEmpty()) {
                        item {
                            LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                                Text("لم تستلم هدايا بعد.", style = MaterialTheme.typography.bodyMedium, color = SilverMuted)
                            }
                        }
                    } else {
                        items(receivedGifts, key = { it.id }) { rg ->
                            val item = GiftCatalogItem.fromKey(rg.giftKey)
                            val unit = if (rg.currency == GiftCurrency.POINTS.name) "⭐" else "💎"
                            LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(item.emoji, fontSize = 24.sp)
                                        Column {
                                            Text("${item.arabicName} من ${rg.senderName}", style = MaterialTheme.typography.titleSmall)
                                            Text("غرفة: ${rg.roomName} • ${formatBaghdadDateTime(rg.createdAt)}", style = MaterialTheme.typography.labelSmall, color = SilverMuted)
                                        }
                                    }
                                    Text("${formatGems(rg.cost)} $unit", color = GoldBright, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showWheelDialog) {
        WheelOfFortuneDialog(
            onDismiss = { showWheelDialog = false },
            onPrizeWon = onClaimWheelPrize
        )
    }
}

@Composable
private fun GiftCatalogRowCard(gift: GiftCatalogItem) {
    LuxuryCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    modifier = Modifier.size(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = ViolaElevated
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(gift.emoji, fontSize = 28.sp)
                    }
                }
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(gift.arabicName, style = MaterialTheme.typography.titleMedium)
                        if (gift.isGlobalBroadcast) {
                            Text("🌍", fontSize = 13.sp)
                        }
                    }
                    Text(gift.descriptionAr, style = MaterialTheme.typography.bodySmall, color = SilverMuted)
                }
            }
            if (gift.currency == GiftCurrency.POINTS) {
                PointsChip(points = gift.price)
            } else {
                GemChip(gems = gift.price)
            }
        }
    }
}

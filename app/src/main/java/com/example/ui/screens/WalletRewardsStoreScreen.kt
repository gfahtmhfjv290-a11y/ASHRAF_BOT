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
    onNavigateToRooms: () -> Unit
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    val canClaimToday = account.lastClaimDayIndex < baghdadDayIndex
    val dailyReward = if (account.parsedRole == UserRole.OWNER) 100_000L else 300L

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
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("المكافأة") })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("الهدايا") })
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
                            border = BorderStroke(1.2.dp, GoldRoyal.copy(alpha = 0.65f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .background(Brush.linearGradient(listOf(NavyElevated, NavyDeep, GoldDeep.copy(alpha = 0.35f))))
                                    .padding(20.dp)
                            ) {
                                Text("الرصيد الحالي", style = MaterialTheme.typography.labelLarge, color = SilverMuted)
                                Spacer(Modifier.height(6.dp))
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Filled.Diamond, contentDescription = null, tint = GoldBright, modifier = Modifier.size(34.dp))
                                    Text(
                                        text = "${formatGems(account.gems)} جوهرة",
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = GoldBright,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("إجمالي المكتسب: ${formatGems(account.totalGemsEarned)}", style = MaterialTheme.typography.bodySmall, color = EmeraldOnline)
                                    Text("إجمالي المصروف: ${formatGems(account.totalGemsSpent)}", style = MaterialTheme.typography.bodySmall, color = GoldRoyal)
                                }
                            }
                        }
                    }

                    item {
                        Text("سجل عمليات الجواهر", style = MaterialTheme.typography.titleMedium)
                    }

                    if (transactions.isEmpty()) {
                        item {
                            LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                                EmptyStateView(
                                    icon = Icons.Filled.ReceiptLong,
                                    title = "لا توجد عمليات بعد",
                                    subtitle = "استلم مكافأتك اليومية أو أرسل الهدايا ليظهر السجل الكامل هنا."
                                )
                            }
                        }
                    } else {
                        items(transactions, key = { it.id }) { tx ->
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
                                        text = if (tx.amount >= 0) "+${formatGems(tx.amount)} 💎" else "${formatGems(tx.amount)} 💎",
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
                                Icon(Icons.Filled.CardGiftcard, contentDescription = null, tint = GoldBright, modifier = Modifier.size(56.dp))
                                Text("المكافأة اليومية بتوقيت بغداد", style = MaterialTheme.typography.titleLarge, color = GoldBright)
                                Text("التوقيت الحالي في بغداد: $baghdadClock", style = MaterialTheme.typography.bodySmall, color = SilverMuted)
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text(
                                        text = if (account.parsedRole == UserRole.OWNER)
                                            "مكافأة المالك (OWNER): ${formatGems(100_000L)} جوهرة يومياً"
                                        else
                                            "مكافأة العضو اليومية: ${formatGems(dailyReward)} جوهرة يومياً",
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
                }
            }

            2 -> {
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
                                    Text("متجر الهدايا الفاخرة", style = MaterialTheme.typography.titleMedium, color = GoldBright)
                                    Text(
                                        text = "هدايا ثابتة أنيقة يمكنك إرسالها للأعضاء داخل الغرف.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SilverMuted
                                    )
                                }
                                TextButton(onClick = onNavigateToRooms) {
                                    Text("اختر غرفة للإرسال", color = GoldRoyal)
                                }
                            }
                        }
                    }
                    items(GiftCatalogItem.entries, key = { it.key }) { gift ->
                        LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Surface(
                                        modifier = Modifier.size(52.dp),
                                        shape = RoundedCornerShape(14.dp),
                                        color = NavyElevated
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(gift.emoji, fontSize = 28.sp)
                                        }
                                    }
                                    Column {
                                        Text(gift.arabicName, style = MaterialTheme.typography.titleMedium)
                                        Text(gift.descriptionAr, style = MaterialTheme.typography.bodySmall, color = SilverMuted)
                                    }
                                }
                                GemChip(gems = gift.priceGems)
                            }
                        }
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
                                    Text("${formatGems(rg.cost)} 💎", color = GoldBright, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

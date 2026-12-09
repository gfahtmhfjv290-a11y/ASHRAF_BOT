package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.*
import com.example.ui.components.*
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldDeep
import com.example.ui.theme.GoldRoyal
import com.example.ui.theme.NavyElevated
import com.example.ui.theme.NavyMidnight

@Composable
fun HomeScreen(
    account: UserAccount,
    rooms: List<ChatRoom>,
    announcements: List<Announcement>,
    unreadNotificationsCount: Int,
    baghdadDayIndex: Long,
    isBusy: Boolean,
    onClaimDailyReward: () -> Unit,
    onOpenRoom: (ChatRoom) -> Unit,
    onNavigateToRooms: () -> Unit,
    onNavigateToStore: () -> Unit,
    onNavigateToSupport: () -> Unit,
    onNavigateToNotifications: () -> Unit,
    onNavigateToOwnerPanel: () -> Unit
) {
    val canClaimToday = account.lastClaimDayIndex < baghdadDayIndex
    val dailyRewardAmount = if (account.parsedRole == UserRole.OWNER) 100_000L else 300L

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    AvatarView(
                        avatarKey = account.avatarKey,
                        avatarUrl = account.avatarUrl,
                        size = 50.dp,
                        online = account.online,
                        hasGoldRing = account.parsedRole == UserRole.OWNER
                    )
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "أهلاً، ${account.displayName}",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            RoleBadge(account.parsedRole)
                        }
                        Text(
                            text = "@${account.username} • متصل الآن",
                            style = MaterialTheme.typography.bodySmall,
                            color = EmeraldOnline
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BadgedBox(
                        badge = {
                            if (unreadNotificationsCount > 0) {
                                Badge { Text(unreadNotificationsCount.toString()) }
                            }
                        }
                    ) {
                        IconButton(
                            onClick = onNavigateToNotifications,
                            modifier = Modifier.testTag("home_notifications_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Notifications,
                                contentDescription = "الإشعارات",
                                tint = GoldBright
                            )
                        }
                    }
                    GemChip(gems = account.gems)
                }
            }
        }

        // Daily Baghdad Reward Hero Banner
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.2.dp, GoldRoyal.copy(alpha = 0.65f))
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            Brush.linearGradient(
                                listOf(NavyElevated, MaterialTheme.colorScheme.surface, GoldDeep.copy(alpha = 0.35f))
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "المكافأة اليومية • توقيت بغداد",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = GoldBright,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = if (canClaimToday)
                                        "مكافأتك اليومية جاهزة الآن: ${formatGems(dailyRewardAmount)} جوهرة!"
                                    else
                                        "تم استلام مكافأة اليوم (${formatGems(dailyRewardAmount)} جوهرة). عد غداً بتوقيت بغداد.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.CardGiftcard,
                                contentDescription = null,
                                tint = GoldBright,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                        GoldPrimaryButton(
                            text = if (canClaimToday) "استلم ${formatGems(dailyRewardAmount)} جوهرة الآن" else "تم الاستلام اليوم ✓",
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

        // Quick Actions Grid
        item {
            Text(
                text = "الوصول السريع",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickActionTile(
                    icon = Icons.Filled.Forum,
                    label = "غرف الدردشة",
                    testTag = "quick_rooms_button",
                    onClick = onNavigateToRooms,
                    modifier = Modifier.weight(1f)
                )
                QuickActionTile(
                    icon = Icons.Filled.Storefront,
                    label = "متجر الهدايا",
                    testTag = "quick_store_button",
                    onClick = onNavigateToStore,
                    modifier = Modifier.weight(1f)
                )
                QuickActionTile(
                    icon = Icons.Filled.SupportAgent,
                    label = "الدعم الفني",
                    testTag = "quick_support_button",
                    onClick = onNavigateToSupport,
                    modifier = Modifier.weight(1f)
                )
            }
            if (account.parsedRole == UserRole.OWNER) {
                Spacer(Modifier.height(10.dp))
                GoldPrimaryButton(
                    text = "لوحة تحكم المالك (OWNER)",
                    icon = Icons.Filled.AdminPanelSettings,
                    testTag = "home_owner_dashboard_button",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onNavigateToOwnerPanel
                )
            }
        }

        // Official Announcements
        if (announcements.isNotEmpty()) {
            item {
                Text(
                    text = "الإعلانات الرسمية",
                    style = MaterialTheme.typography.titleMedium,
                    color = GoldBright
                )
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    announcements.take(3).forEach { ann ->
                        LuxuryCard(highlightGold = true, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.Campaign, contentDescription = null, tint = GoldBright)
                                Text(
                                    text = ann.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = GoldBright
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = ann.body,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }
            }
        }

        // Live Featured Rooms
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "الغرف النشطة الآن",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                TextButton(onClick = onNavigateToRooms, modifier = Modifier.testTag("see_all_rooms_button")) {
                    Text("عرض الكل", color = GoldRoyal)
                }
            }
        }

        if (rooms.isEmpty()) {
            item {
                LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                    EmptyStateView(
                        icon = Icons.Filled.RecordVoiceOver,
                        title = "لا توجد غرف نشطة حالياً",
                        subtitle = "انتقل إلى صفحة الغرف لإنشاء أول غرفة صوتية فاخرة في ASHRAF CHAT."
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
        modifier = modifier
            .testTag(testTag)
            .heightIn(min = 84.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                modifier = Modifier.size(38.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = label, tint = GoldBright, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FeaturedRoomCard(room: ChatRoom, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .width(230.dp)
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag("featured_room_card_${room.id}"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, GoldRoyal.copy(alpha = 0.45f))
    ) {
        Column {
            Box(modifier = Modifier.fillMaxWidth().height(115.dp)) {
                RoomCoverImage(
                    coverKey = room.coverKey,
                    coverUrl = room.coverUrl,
                    contentDescription = room.name,
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                    color = NavyMidnight.copy(alpha = 0.8f),
                    shape = RoundedCornerShape(50)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Filled.Groups, contentDescription = null, tint = GoldBright, modifier = Modifier.size(14.dp))
                        Text("${room.memberCount}", style = MaterialTheme.typography.labelSmall, color = GoldBright)
                    }
                }
            }
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = room.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = room.description.ifBlank { "غرفة صوتية عامة" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

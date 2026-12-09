package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.*
import com.example.ui.components.*
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldRoyal
import com.example.ui.theme.RubyAlert
import com.example.ui.theme.SilverMuted

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerDashboardScreen(
    ownerAccount: UserAccount,
    allUsers: List<UserAccount>,
    allRooms: List<ChatRoom>,
    supportTickets: List<SupportTicket>,
    appConfig: AppConfig,
    isBusy: Boolean,
    onGrantGems: (UserAccount, Long) -> Unit,
    onSetBanned: (UserAccount, Boolean) -> Unit,
    onSetModerator: (UserAccount, Boolean) -> Unit,
    onCloseOrDeleteRoom: (String, Boolean) -> Unit,
    onPublishAnnouncement: (String, String) -> Unit,
    onUpdateAppConfig: (Long, Long, Long, Boolean) -> Unit,
    onOpenSupport: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    if (ownerAccount.parsedRole != UserRole.OWNER) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("غير مصرح") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                        }
                    }
                )
            }
        ) { padding ->
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("هذه اللوحة مخصصة للمالك (OWNER) فقط.")
            }
        }
        return
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var gemTargetUser by remember { mutableStateOf<UserAccount?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.WorkspacePremium, contentDescription = null, tint = GoldBright)
                        Text("لوحة تحكم المالك", color = GoldBright)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("owner_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            ScrollableTabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("الأعضاء (${allUsers.size})") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("الغرف (${allRooms.size})") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("الإعلانات والإعدادات") })
                Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("تذاكر الدعم (${supportTickets.size})") })
            }
            Spacer(Modifier.height(12.dp))

            when (selectedTab) {
                0 -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(allUsers, key = { it.userId }) { user ->
                            val isOwnerTarget = user.parsedRole == UserRole.OWNER
                            LuxuryCard(highlightGold = isOwnerTarget, modifier = Modifier.fillMaxWidth()) {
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
                                        AvatarView(avatarKey = user.avatarKey, avatarUrl = user.avatarUrl, size = 44.dp, online = user.online)
                                        Column {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(user.displayName, style = MaterialTheme.typography.titleSmall)
                                                RoleBadge(user.parsedRole)
                                            }
                                            Text("${user.email} • ${formatGems(user.gems)} 💎", style = MaterialTheme.typography.bodySmall, color = GoldRoyal)
                                            if (user.banned) {
                                                Text("محظور دائماً", style = MaterialTheme.typography.labelSmall, color = RubyAlert)
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { gemTargetUser = user },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("الجواهر", style = MaterialTheme.typography.labelSmall)
                                    }
                                    if (!isOwnerTarget) {
                                        OutlinedButton(
                                            onClick = { onSetModerator(user, user.parsedRole != UserRole.MODERATOR) },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                if (user.parsedRole == UserRole.MODERATOR) "عزل مشرف" else "تعيين مشرف",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { onSetBanned(user, !user.banned) },
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = if (user.banned) EmeraldOnline else RubyAlert
                                            )
                                        ) {
                                            Text(
                                                if (user.banned) "فك الحظر" else "حظر دائم",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(allRooms, key = { it.id }) { room ->
                            LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(room.name, style = MaterialTheme.typography.titleMedium, color = GoldBright)
                                        Text("المنشئ: ${room.creatorName} • الأعضاء: ${room.memberCount}", style = MaterialTheme.typography.bodySmall, color = SilverMuted)
                                    }
                                    Row {
                                        TextButton(onClick = { onCloseOrDeleteRoom(room.id, false) }) {
                                            Text("إغلاق")
                                        }
                                        TextButton(onClick = { onCloseOrDeleteRoom(room.id, true) }) {
                                            Text("حذف", color = RubyAlert)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    var annTitle by remember { mutableStateOf("") }
                    var annBody by remember { mutableStateOf("") }
                    var roomFee by remember(appConfig.roomCreationCost) { mutableStateOf(appConfig.roomCreationCost.toString()) }
                    var ownerReward by remember(appConfig.ownerDailyReward) { mutableStateOf(appConfig.ownerDailyReward.toString()) }
                    var userReward by remember(appConfig.userDailyReward) { mutableStateOf(appConfig.userDailyReward.toString()) }
                    var maintenance by remember(appConfig.maintenanceMode) { mutableStateOf(appConfig.maintenanceMode) }

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        item {
                            LuxuryCard(highlightGold = true, modifier = Modifier.fillMaxWidth()) {
                                Text("إرسال إعلان رسمي لجميع المستخدمين", style = MaterialTheme.typography.titleMedium, color = GoldBright)
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = annTitle,
                                    onValueChange = { annTitle = it },
                                    label = { Text("عنوان الإعلان") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("owner_announcement_title")
                                )
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = annBody,
                                    onValueChange = { annBody = it },
                                    label = { Text("نص الإعلان") },
                                    minLines = 2,
                                    modifier = Modifier.fillMaxWidth().testTag("owner_announcement_body")
                                )
                                Spacer(Modifier.height(10.dp))
                                GoldPrimaryButton(
                                    text = "نشر الإعلان",
                                    loading = isBusy,
                                    enabled = annTitle.trim().length >= 2 && annBody.trim().length >= 2,
                                    testTag = "owner_publish_announcement_button",
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        onPublishAnnouncement(annTitle, annBody)
                                        annTitle = ""
                                        annBody = ""
                                    }
                                )
                            }
                        }

                        item {
                            LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                                Text("إعدادات التطبيق العامة", style = MaterialTheme.typography.titleMedium, color = GoldBright)
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = roomFee,
                                    onValueChange = { roomFee = it.filter(Char::isDigit) },
                                    label = { Text("تكلفة إنشاء غرفة (جواهر)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = ownerReward,
                                    onValueChange = { ownerReward = it.filter(Char::isDigit) },
                                    label = { Text("مكافأة المالك اليومية") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = userReward,
                                    onValueChange = { userReward = it.filter(Char::isDigit) },
                                    label = { Text("مكافأة العضو اليومية") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("وضع الصيانة")
                                    Switch(checked = maintenance, onCheckedChange = { maintenance = it })
                                }
                                Spacer(Modifier.height(10.dp))
                                GoldPrimaryButton(
                                    text = "حفظ إعدادات التطبيق",
                                    loading = isBusy,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        onUpdateAppConfig(
                                            roomFee.toLongOrNull() ?: 50_000L,
                                            ownerReward.toLongOrNull() ?: 100_000L,
                                            userReward.toLongOrNull() ?: 300L,
                                            maintenance
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                3 -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        GoldPrimaryButton(
                            text = "فتح صندوق الرد على التذاكر",
                            icon = Icons.Filled.SupportAgent,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = onOpenSupport
                        )
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 24.dp)
                        ) {
                            items(supportTickets, key = { it.id }) { ticket ->
                                LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                                    Text("${ticket.subject} (${ticket.userName})", style = MaterialTheme.typography.titleSmall, color = GoldBright)
                                    Text(ticket.description, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    gemTargetUser?.let { target ->
        var amountText by remember { mutableStateOf("1000") }
        AlertDialog(
            onDismissRequest = { gemTargetUser = null },
            title = { Text("إدارة جواهر ${target.displayName}", color = GoldBright) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("الرصيد الحالي: ${formatGems(target.gems)} جوهرة")
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == '-' } },
                        label = { Text("الكمية (+ للمنح أو - للخصم)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                GoldPrimaryButton(
                    text = "تأكيد",
                    onClick = {
                        val amt = amountText.toLongOrNull() ?: 0L
                        if (amt != 0L) onGrantGems(target, amt)
                        gemTargetUser = null
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { gemTargetUser = null }) { Text("إلغاء") }
            }
        )
    }
}

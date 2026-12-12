package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.*
import com.example.ui.components.*
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerDashboardScreen(
    ownerAccount: UserAccount,
    allUsers: List<UserAccount>,
    allRooms: List<ChatRoom>,
    supportTickets: List<SupportTicket>,
    appConfig: AppConfig,
    isBusy: Boolean,
    onGrantBalance: (UserAccount, gemsDelta: Long, pointsDelta: Long) -> Unit,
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
                Text("هذه اللوحة مخصصة للمالك (OWNER #1) فقط.")
            }
        }
        return
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var balanceTargetUser by remember { mutableStateOf<UserAccount?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.WorkspacePremium, contentDescription = null, tint = GoldBright)
                        Text("لوحة تحكم المالك (#1)", color = GoldBright)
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
                                        AvatarView(
                                            avatarKey = user.avatarKey,
                                            avatarUrl = user.avatarUrl,
                                            size = 44.dp,
                                            online = user.online,
                                            frameKey = user.avatarFrameKey
                                        )
                                        Column {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(user.displayName, style = MaterialTheme.typography.titleSmall, color = nameColorFromKey(user.nameColorKey))
                                                RoleBadge(user.parsedRole)
                                            }
                                            Text(
                                                text = "كود #${user.referralCode.ifBlank { "---" }} • ⭐ ${formatGems(user.points)} • 💎 ${formatGems(user.gems)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = GoldBright
                                            )
                                            if (user.phoneNumber.isNotBlank() || user.email.isNotBlank()) {
                                                Text(
                                                    text = user.phoneNumber.ifBlank { user.email },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SilverMuted
                                                )
                                            }
                                            if (user.banned) {
                                                Text("محظور نهائياً من التطبيق", style = MaterialTheme.typography.labelSmall, color = RubyAlert)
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
                                        onClick = { balanceTargetUser = user },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("النقاط والجواهر", style = MaterialTheme.typography.labelSmall)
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
                                        Text("${room.name} (#${room.roomCode})", style = MaterialTheme.typography.titleMedium, color = GoldBright)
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
                                            userReward.toLongOrNull() ?: 20_000L,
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

    balanceTargetUser?.let { target ->
        var gemsDeltaText by remember { mutableStateOf("0") }
        var pointsDeltaText by remember { mutableStateOf("5000") }
        AlertDialog(
            onDismissRequest = { balanceTargetUser = null },
            containerColor = ViolaNightDeep,
            title = { Text("إدارة رصيد ${target.displayName}", color = GoldBright) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("النقاط الحالية: ⭐ ${formatGems(target.points)} • الجواهر: 💎 ${formatGems(target.gems)}")
                    OutlinedTextField(
                        value = pointsDeltaText,
                        onValueChange = { pointsDeltaText = it.filter { ch -> ch.isDigit() || ch == '-' } },
                        label = { Text("تعديل النقاط (+ للمنح أو - للخصم)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = gemsDeltaText,
                        onValueChange = { gemsDeltaText = it.filter { ch -> ch.isDigit() || ch == '-' } },
                        label = { Text("تعديل الجواهر (+ للمنح أو - للخصم)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                GoldPrimaryButton(
                    text = "تأكيد التحديث",
                    onClick = {
                        val gDelta = gemsDeltaText.toLongOrNull() ?: 0L
                        val pDelta = pointsDeltaText.toLongOrNull() ?: 0L
                        if (gDelta != 0L || pDelta != 0L) {
                            onGrantBalance(target, gDelta, pDelta)
                        }
                        balanceTargetUser = null
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { balanceTargetUser = null }) { Text("إلغاء") }
            }
        )
    }
}

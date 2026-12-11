package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.example.BuildConfig
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.ProfileImageStorage
import com.example.model.*
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun ProfileAndSettingsScreen(
    account: UserAccount,
    receivedGifts: List<ReceivedGift>,
    friendsCount: Int,
    unreadNotificationsCount: Int,
    fcmConnected: Boolean,
    darkThemeEnabled: Boolean,
    isBusy: Boolean,
    onUpdateProfile: (
        displayName: String,
        username: String,
        bio: String,
        avatarKey: String,
        avatarUrl: String,
        profileBgKey: String,
        profileBgUrl: String
    ) -> Unit,
    onUpdateNotificationSettings: (Boolean, Boolean, Boolean, Boolean, Boolean) -> Unit,
    onSendTestPushNotification: () -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenSupport: () -> Unit,
    onOpenOwnerPanel: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    var showEditDialog by remember { mutableStateOf(false) }
    var showQuickBioDialog by remember { mutableStateOf(false) }

    var notifPermissionGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        )
    }
    var micPermissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var persistedFilesCount by remember {
        mutableIntStateOf(
            runCatching { context.contentResolver.persistedUriPermissions.size }.getOrDefault(0)
        )
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted -> notifPermissionGranted = granted }
    )
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted -> micPermissionGranted = granted }
    )
    val folderPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
        onResult = { uri ->
            if (uri != null) {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                persistedFilesCount = runCatching { context.contentResolver.persistedUriPermissions.size }.getOrDefault(1)
            }
        }
    )
    val audioDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                persistedFilesCount = runCatching { context.contentResolver.persistedUriPermissions.size }.getOrDefault(1)
            }
        }
    )

    val badges = remember(account, receivedGifts, friendsCount) {
        computeUserBadges(account, receivedGifts, friendsCount)
    }
    val unlockedBadgesCount = remember(badges) { badges.count { it.unlocked } }
    val totalReceivedValue = remember(receivedGifts) { receivedGifts.sumOf { it.cost } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Luxury Navy & Gold Profile Hero Banner Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = NavySurface,
                border = BorderStroke(1.5.dp, Brush.linearGradient(listOf(GoldBright, GoldDeep)))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Custom Profile Backdrop Area
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(176.dp)
                    ) {
                        ProfileBackdropBanner(
                            bgKey = account.profileBgKey,
                            bgUrl = account.profileBgUrl,
                            modifier = Modifier.fillMaxSize()
                        )
                        // Top bar inside banner
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = NavyMidnight.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, GoldRoyal.copy(alpha = 0.55f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(if (account.online) EmeraldOnline else SilverMuted)
                                    )
                                    Text(
                                        text = if (account.online) "متصل الآن" else "غير متصل",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = WhiteCrisp
                                    )
                                }
                            }
                            FilledTonalButton(
                                onClick = { showEditDialog = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = NavyMidnight.copy(alpha = 0.8f),
                                    contentColor = GoldBright
                                ),
                                border = BorderStroke(1.dp, GoldRoyal.copy(alpha = 0.7f)),
                                modifier = Modifier.testTag("edit_profile_button")
                            ) {
                                Icon(Icons.Filled.Palette, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("تخصيص الملف والخلفية", style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        // Avatar + Name overlapping bottom of backdrop
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            AvatarView(
                                avatarKey = account.avatarKey,
                                avatarUrl = account.avatarUrl,
                                size = 78.dp,
                                online = account.online,
                                hasGoldRing = true
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = account.displayName,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = GoldBright,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    RoleBadge(account.parsedRole)
                                }
                                Text(
                                    text = "@${account.username}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SilverMuted
                                )
                            }
                        }
                    }

                    // Bio & Wallet Metrics Strip
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(NavyDeep.copy(alpha = 0.9f))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { showQuickBioDialog = true }
                                .testTag("quick_edit_bio_card"),
                            color = NavyElevated.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, GoldRoyal.copy(alpha = 0.28f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "النبذة الشخصية",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = GoldRoyal
                                    )
                                    Text(
                                        text = account.bio.ifBlank { "أضف نبذة شخصية تعبر عنك في مجتمع ASHRAF CHAT..." },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = WhiteCrisp
                                    )
                                }
                                IconButton(
                                    onClick = { showQuickBioDialog = true },
                                    modifier = Modifier.testTag("quick_edit_bio_button")
                                ) {
                                    Icon(Icons.Filled.EditNote, contentDescription = "تعديل النبذة", tint = GoldBright)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GemChip(gems = account.gems)
                            ProfileStatPill(emoji = "🏅", value = "$unlockedBadgesCount/${badges.size}", label = "أوسمة")
                            ProfileStatPill(emoji = "🎁", value = "${receivedGifts.size}", label = "هدايا")
                        }
                    }
                }
            }
        }

        // 2. Earned Badges & Achievements Showcase
        item {
            LuxuryCard(highlightGold = true, modifier = Modifier.fillMaxWidth().testTag("profile_badges_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.MilitaryTech, contentDescription = null, tint = GoldBright)
                        Text("الأوسمة والإنجازات", style = MaterialTheme.typography.titleMedium, color = GoldBright)
                    }
                    Surface(
                        color = GoldSoft,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, GoldRoyal.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = "$unlockedBadgesCount من ${badges.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = GoldBright,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(badges, key = { it.id }) { badge ->
                        BadgeShowcaseCard(badge = badge)
                    }
                }
            }
        }

        // 3. Luxury Received Gifts Showcase
        item {
            LuxuryCard(modifier = Modifier.fillMaxWidth().testTag("profile_gifts_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.CardGiftcard, contentDescription = null, tint = GoldBright)
                        Text("سجل الهدايا الفاخرة المستلمة", style = MaterialTheme.typography.titleMedium, color = GoldBright)
                    }
                    Text(
                        text = "${formatGems(totalReceivedValue)} 💎",
                        style = MaterialTheme.typography.labelLarge,
                        color = GoldRoyal,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(10.dp))

                // Per-gift luxury tally strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GiftCatalogItem.entries.forEach { catalogGift ->
                        val count = receivedGifts.count { it.giftKey == catalogGift.key }
                        Surface(
                            modifier = Modifier.weight(1f),
                            color = if (count > 0) GoldSoft.copy(alpha = 0.85f) else NavyElevated.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (count > 0) GoldRoyal.copy(alpha = 0.65f) else NavyBorder
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(catalogGift.emoji, fontSize = 18.sp)
                                Text(
                                    text = "×$count",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (count > 0) GoldBright else SilverMuted,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                if (receivedGifts.isEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = NavyElevated.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            text = "لم تتلقَّ هدايا في الغرف بعد. شارك في المقاعد الصوتية لتتلألأ هدايا الأعضاء هنا!",
                            style = MaterialTheme.typography.bodySmall,
                            color = SilverMuted,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        receivedGifts.take(8).forEach { gift ->
                            val item = GiftCatalogItem.fromKey(gift.giftKey)
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = NavyElevated.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, GoldRoyal.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        modifier = Modifier.size(42.dp),
                                        shape = CircleShape,
                                        color = GoldSoft,
                                        border = BorderStroke(1.dp, GoldRoyal.copy(alpha = 0.5f))
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(item.emoji, fontSize = 20.sp)
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "${item.arabicName} من ${gift.senderName}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = GoldBright,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (gift.roomName.isNotBlank()) "في غرفة: ${gift.roomName}" else "داخل غرفة الدردشة",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SilverMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "+${formatGems(gift.cost)} 💎",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = GoldRoyal,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = formatBaghdadDateTime(gift.createdAt),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SilverMuted
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Quick Links
        item {
            LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                SettingsActionRow(
                    icon = Icons.Filled.NotificationsActive,
                    title = "صندوق الإشعارات",
                    badgeText = if (unreadNotificationsCount > 0) unreadNotificationsCount.toString() else null,
                    testTag = "profile_notifications_button",
                    onClick = onOpenNotifications
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                SettingsActionRow(
                    icon = Icons.Filled.SupportAgent,
                    title = "الدعم الفني والتواصل مع الإدارة",
                    testTag = "profile_support_button",
                    onClick = onOpenSupport
                )
                if (account.parsedRole == UserRole.OWNER) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    SettingsActionRow(
                        icon = Icons.Filled.AdminPanelSettings,
                        title = "لوحة تحكم المالك (OWNER)",
                        highlight = true,
                        testTag = "profile_owner_panel_button",
                        onClick = onOpenOwnerPanel
                    )
                }
            }
        }

        // 4.5 File Access & System Permissions Card (Play Policy Compliant SAF + Photo Picker)
        item {
            LuxuryCard(modifier = Modifier.fillMaxWidth().testTag("file_permissions_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.FolderShared, contentDescription = null, tint = GoldBright)
                        Text("أذونات السماح للملفات والصوت", style = MaterialTheme.typography.titleMedium, color = GoldBright)
                    }
                    Surface(
                        color = if (persistedFilesCount > 0) EmeraldOnline.copy(alpha = 0.18f) else GoldSoft,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, if (persistedFilesCount > 0) EmeraldOnline else GoldRoyal.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = if (persistedFilesCount > 0) "مصرّح ($persistedFilesCount)" else "SAF آمن",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (persistedFilesCount > 0) EmeraldOnline else GoldBright,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "امنح التطبيق إذن الوصول لمجلداتك أو ملفات الموسيقى لتشغيلها داخل الغرف واختيار خلفياتك بأمان تام.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SilverMuted
                )
                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { folderPermissionLauncher.launch(null) },
                        modifier = Modifier.weight(1f).testTag("grant_files_permission_button"),
                        border = BorderStroke(1.dp, GoldRoyal.copy(alpha = 0.65f))
                    ) {
                        Icon(Icons.Filled.CreateNewFolder, contentDescription = null, tint = GoldBright, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("إذن المجلدات", color = GoldBright, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { audioDocumentLauncher.launch(arrayOf("audio/*")) },
                        modifier = Modifier.weight(1f).testTag("grant_audio_file_button"),
                        border = BorderStroke(1.dp, GoldRoyal.copy(alpha = 0.65f))
                    ) {
                        Icon(Icons.Filled.AudioFile, contentDescription = null, tint = GoldBright, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("ملف موسيقى", color = GoldBright, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Mic, contentDescription = null, tint = if (micPermissionGranted) EmeraldOnline else AmberWarn, modifier = Modifier.size(18.dp))
                        Text("إذن الميكروفون للصوت المباشر", style = MaterialTheme.typography.bodySmall)
                    }
                    if (micPermissionGranted) {
                        Text("مفعّل ✓", style = MaterialTheme.typography.labelMedium, color = EmeraldOnline)
                    } else {
                        TextButton(
                            onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                            modifier = Modifier.testTag("grant_mic_permission_button")
                        ) {
                            Text("سماح", color = GoldBright, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 5. Firebase Cloud Messaging & Notification Preferences
        item {
            LuxuryCard(modifier = Modifier.fillMaxWidth().testTag("notification_settings_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("إعدادات الإشعارات الفورية (FCM)", style = MaterialTheme.typography.titleMedium, color = GoldBright)
                    Surface(
                        color = if (fcmConnected) EmeraldOnline.copy(alpha = 0.18f) else AmberWarn.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, if (fcmConnected) EmeraldOnline else AmberWarn)
                    ) {
                        Text(
                            text = if (fcmConnected) "FCM متصل ✓" else "بانتظار المزامنة",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (fcmConnected) EmeraldOnline else AmberWarn,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))

                if (!notifPermissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        color = AmberWarn.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, AmberWarn.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "قم بالسماح بإشعارات النظام لتظهر التنبيهات الفورية.",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                                modifier = Modifier.testTag("grant_notification_permission_button")
                            ) {
                                Text("تفعيل الآن", color = GoldBright, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                SettingSwitchRow("الوضع الداكن (كحلي وذهبي)", darkThemeEnabled) {
                    onToggleDarkTheme(it)
                }
                SettingSwitchRow("إشعارات الرسائل الجديدة في الغرف", account.notifyMessages) {
                    onUpdateNotificationSettings(it, account.notifyGifts, account.notifyRewards, account.notifySupport, account.notifyAnnouncements)
                }
                SettingSwitchRow("إشعارات استلام الهدايا الفاخرة", account.notifyGifts) {
                    onUpdateNotificationSettings(account.notifyMessages, it, account.notifyRewards, account.notifySupport, account.notifyAnnouncements)
                }
                SettingSwitchRow("إشعارات المكافآت اليومية للجواهر", account.notifyRewards) {
                    onUpdateNotificationSettings(account.notifyMessages, account.notifyGifts, it, account.notifySupport, account.notifyAnnouncements)
                }
                SettingSwitchRow("إشعارات ردود الدعم الفني", account.notifySupport) {
                    onUpdateNotificationSettings(account.notifyMessages, account.notifyGifts, account.notifyRewards, it, account.notifyAnnouncements)
                }
                SettingSwitchRow("الإعلانات الرسمية", account.notifyAnnouncements) {
                    onUpdateNotificationSettings(account.notifyMessages, account.notifyGifts, account.notifyRewards, account.notifySupport, it)
                }

                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        if (!notifPermissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onSendTestPushNotification()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("test_fcm_notification_button"),
                    border = BorderStroke(1.dp, GoldRoyal.copy(alpha = 0.65f))
                ) {
                    Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = GoldBright, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("إرسال إشعار تجريبي فوري", color = GoldBright)
                }
            }
        }

        // 6. Sign Out & Version 4.1 Card
        item {
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("sign_out_button"),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = RubyAlert),
                border = BorderStroke(1.dp, RubyAlert.copy(alpha = 0.6f))
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.sign_out), fontWeight = FontWeight.Bold)
            }
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth().testTag("app_version_footer_card"),
                color = NavyDeep.copy(alpha = 0.75f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, GoldRoyal.copy(alpha = 0.35f))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "ASHRAF CHAT • الإصدار ${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelLarge,
                        color = GoldBright,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "غرف بـ 4 مايكات • موسيقى الغرف • إعلانات صاحب الغرفة • أذونات الملفات الآمنة",
                        style = MaterialTheme.typography.labelSmall,
                        color = SilverMuted
                    )
                }
            }
        }
    }

    if (showEditDialog) {
        EditProfileDialog(
            account = account,
            isBusy = isBusy,
            onDismiss = { showEditDialog = false },
            onSave = { name, user, bio, avatarKey, avatarUrl, bgKey, bgUrl ->
                onUpdateProfile(name, user, bio, avatarKey, avatarUrl, bgKey, bgUrl)
                showEditDialog = false
            }
        )
    }

    if (showQuickBioDialog) {
        QuickEditBioDialog(
            initialBio = account.bio,
            isBusy = isBusy,
            onDismiss = { showQuickBioDialog = false },
            onSave = { newBio ->
                onUpdateProfile(
                    account.displayName,
                    account.username,
                    newBio,
                    account.avatarKey,
                    account.avatarUrl,
                    account.profileBgKey,
                    account.profileBgUrl
                )
                showQuickBioDialog = false
            }
        )
    }
}

@Composable
private fun ProfileStatPill(emoji: String, value: String, label: String) {
    Surface(
        color = NavyElevated.copy(alpha = 0.7f),
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, NavyBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(emoji, fontSize = 14.sp)
            Text(value, style = MaterialTheme.typography.labelLarge, color = GoldBright, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = SilverMuted)
        }
    }
}

@Composable
private fun BadgeShowcaseCard(badge: UserBadge) {
    Surface(
        modifier = Modifier
            .width(154.dp)
            .alpha(if (badge.unlocked) 1f else 0.52f),
        shape = RoundedCornerShape(16.dp),
        color = if (badge.unlocked) NavyElevated else NavyDeep,
        border = BorderStroke(
            width = if (badge.unlocked) 1.3.dp else 1.dp,
            color = if (badge.unlocked) GoldRoyal.copy(alpha = 0.75f) else NavyBorder
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.size(38.dp),
                    shape = CircleShape,
                    color = if (badge.unlocked) GoldSoft else NavySurface,
                    border = BorderStroke(1.dp, if (badge.unlocked) GoldBright else NavyBorder)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(badge.emoji, fontSize = 19.sp)
                    }
                }
                Surface(
                    color = if (badge.unlocked) GoldRoyal.copy(alpha = 0.22f) else NavySurface,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = if (badge.unlocked) badge.tierLabel else "مقفل",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (badge.unlocked) GoldBright else SilverMuted,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                text = badge.titleAr,
                style = MaterialTheme.typography.titleSmall,
                color = if (badge.unlocked) GoldBright else WhiteCrisp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = badge.descriptionAr,
                style = MaterialTheme.typography.labelSmall,
                color = SilverMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    badgeText: String? = null,
    highlight: Boolean = false,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, contentDescription = title, tint = if (highlight) GoldBright else GoldRoyal)
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (highlight) GoldBright else MaterialTheme.colorScheme.onBackground
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (badgeText != null) {
                Badge { Text(badgeText) }
            }
            Icon(Icons.Filled.ChevronLeft, contentDescription = null, tint = SilverMuted)
        }
    }
}

@Composable
private fun SettingSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun QuickEditBioDialog(
    initialBio: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var bioText by remember { mutableStateOf(initialBio) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تعديل النبذة الشخصية", color = GoldBright) },
        text = {
            OutlinedTextField(
                value = bioText,
                onValueChange = { if (it.length <= 240) bioText = it },
                label = { Text("النبذة الشخصية (حتى 240 حرفاً)") },
                maxLines = 4,
                modifier = Modifier.fillMaxWidth().testTag("quick_bio_input")
            )
        },
        confirmButton = {
            GoldPrimaryButton(
                text = "حفظ النبذة",
                loading = isBusy,
                testTag = "quick_bio_save_button",
                onClick = { onSave(bioText) }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
private fun EditProfileDialog(
    account: UserAccount,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, String, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var displayName by remember { mutableStateOf(account.displayName) }
    var username by remember { mutableStateOf(account.username) }
    var bio by remember { mutableStateOf(account.bio) }
    var avatarKey by remember { mutableStateOf(account.avatarKey) }
    var avatarUrl by remember { mutableStateOf(account.avatarUrl) }
    var profileBgKey by remember { mutableStateOf(account.profileBgKey) }
    var profileBgUrl by remember { mutableStateOf(account.profileBgUrl) }
    var isEncodingMedia by remember { mutableStateOf(false) }
    var mediaError by remember { mutableStateOf<String?>(null) }

    val avatarPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                isEncodingMedia = true
                mediaError = null
                scope.launch {
                    ProfileImageStorage.encodePickedImageForProfile(context, uri, isAvatar = true)
                        .onSuccess { encoded -> avatarUrl = encoded }
                        .onFailure { mediaError = "تعذر معالجة الصورة المختارة" }
                    isEncodingMedia = false
                }
            }
        }
    )
    val bgPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                isEncodingMedia = true
                mediaError = null
                scope.launch {
                    ProfileImageStorage.encodePickedImageForProfile(context, uri, isAvatar = false)
                        .onSuccess { encoded -> profileBgUrl = encoded }
                        .onFailure { mediaError = "تعذر معالجة الخلفية المختارة" }
                    isEncodingMedia = false
                }
            }
        }
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تخصيص الملف الشخصي والخلفية", color = GoldBright) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Live Miniature Preview of Navy & Gold Backdrop
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, GoldRoyal.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                ) {
                    ProfileBackdropBanner(
                        bgKey = profileBgKey,
                        bgUrl = profileBgUrl,
                        modifier = Modifier.fillMaxSize()
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AvatarView(avatarKey = avatarKey, avatarUrl = avatarUrl, size = 40.dp, hasGoldRing = true)
                        Text(
                            text = displayName.ifBlank { account.displayName },
                            style = MaterialTheme.typography.titleSmall,
                            color = GoldBright
                        )
                    }
                }

                if (isEncodingMedia) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = GoldBright)
                }
                mediaError?.let { err ->
                    Text(err, style = MaterialTheme.typography.bodySmall, color = RubyAlert)
                }

                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("الاسم الظاهر") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_display_name_input")
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("اسم المستخدم") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_username_input")
                )
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text("النبذة الشخصية") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("edit_bio_input")
                )

                Text("خلفية الملف الشخصي (كحلي وذهبي):", style = MaterialTheme.typography.labelLarge, color = GoldRoyal)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ProfileBgPreset.entries) { preset ->
                        FilterChip(
                            selected = profileBgKey == preset.key && profileBgUrl.isBlank(),
                            onClick = {
                                profileBgKey = preset.key
                                profileBgUrl = ""
                            },
                            label = { Text(preset.arabicName, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        bgPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = !isEncodingMedia,
                    modifier = Modifier.fillMaxWidth().testTag("pick_profile_bg_button")
                ) {
                    Icon(Icons.Filled.Wallpaper, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (profileBgUrl.isBlank()) "اختيار خلفية مخصصة من المعرض" else "تم حفظ الخلفية المختارة ✓")
                }

                Text("الصورة الشخصية:", style = MaterialTheme.typography.labelLarge, color = GoldRoyal)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AvatarPreset.entries) { preset ->
                        FilterChip(
                            selected = avatarKey == preset.key && avatarUrl.isBlank(),
                            onClick = {
                                avatarKey = preset.key
                                avatarUrl = ""
                            },
                            label = { Text(preset.emoji, fontSize = 18.sp) }
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        avatarPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = !isEncodingMedia,
                    modifier = Modifier.fillMaxWidth().testTag("pick_avatar_photo_button")
                ) {
                    Icon(Icons.Filled.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (avatarUrl.isBlank()) "اختيار صورة شخصية من المعرض" else "تم تثبيت الصورة الشخصية ✓")
                }
            }
        },
        confirmButton = {
            GoldPrimaryButton(
                text = "حفظ",
                loading = isBusy || isEncodingMedia,
                testTag = "save_profile_button",
                onClick = { onSave(displayName, username, bio, avatarKey, avatarUrl, profileBgKey, profileBgUrl) }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    notifications: List<AppNotification>,
    onMarkRead: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("صندوق الإشعارات", color = GoldBright) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("notifications_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                }
            )
        }
    ) { padding ->
        if (notifications.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                EmptyStateView(
                    icon = Icons.Filled.NotificationsNone,
                    title = "لا توجد إشعارات حالياً",
                    subtitle = "ستظهر هنا إشعارات الرسائل والهدايا والمكافآت وردود الدعم والإعلانات."
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 12.dp)
            ) {
                items(notifications, key = { it.id }) { notif ->
                    LuxuryCard(
                        highlightGold = !notif.read,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { if (!notif.read) onMarkRead(notif.id) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = notif.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (!notif.read) GoldBright else MaterialTheme.colorScheme.onBackground
                            )
                            if (!notif.read) {
                                Badge { Text("جديد") }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(notif.body, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(formatBaghdadDateTime(notif.createdAt), style = MaterialTheme.typography.labelSmall, color = SilverMuted)
                    }
                }
            }
        }
    }
}

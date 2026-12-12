package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.R
import com.example.audio.AlarmManagerHelper
import com.example.audio.AlarmPlaybackController
import com.example.data.ProfileImageStorage
import com.example.model.*
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ProfileAndSettingsScreen(
    account: UserAccount,
    receivedGifts: List<ReceivedGift>,
    friendsCount: Int,
    unreadNotificationsCount: Int,
    fcmConnected: Boolean,
    darkThemeEnabled: Boolean,
    languagePrefs: LanguagePrefs,
    isBusy: Boolean,
    onUpdateProfile: (
        displayName: String,
        username: String,
        bio: String,
        avatarKey: String,
        avatarUrl: String,
        avatarFrameKey: String,
        nameColorKey: String,
        profileBgKey: String,
        profileBgUrl: String
    ) -> Unit,
    onUpdatePrivacyAndDeviceSettings: (
        disableFriendRequests: Boolean,
        hideProfileInfo: Boolean,
        vibrationEnabled: Boolean
    ) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSetIncludeArabic: (Boolean) -> Unit,
    onSetIncludeEnglish: (Boolean) -> Unit,
    onUpdateNotificationSettings: (Boolean, Boolean, Boolean, Boolean, Boolean) -> Unit,
    onSendTestPushNotification: () -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenSupport: () -> Unit,
    onOpenOwnerPanel: () -> Unit,
    onUpdatePassword: (String) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val labels = LocalAppLabels.current
    var showEditDialog by remember { mutableStateOf(false) }
    var showQuickBioDialog by remember { mutableStateOf(false) }
    var showPasswordDialog by remember { mutableStateOf(false) }

    val isAlarmRinging by AlarmPlaybackController.isRinging.collectAsState()
    var alarmTriggerAtMs by remember { mutableLongStateOf(AlarmManagerHelper.getScheduledTriggerMs(context)) }
    var alarmSongTitle by remember { mutableStateOf(AlarmManagerHelper.getSavedSongTitle(context)) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(alarmTriggerAtMs, isAlarmRinging) {
        while (alarmTriggerAtMs > 0L || isAlarmRinging) {
            nowMs = System.currentTimeMillis()
            if (alarmTriggerAtMs > 0L && nowMs >= alarmTriggerAtMs && AlarmManagerHelper.getScheduledTriggerMs(context) == 0L) {
                alarmTriggerAtMs = 0L
            }
            delay(1000L)
        }
    }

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
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                persistedFilesCount = runCatching { context.contentResolver.persistedUriPermissions.size }.getOrDefault(1)
            }
        }
    )
    val alarmSongPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                alarmSongTitle = AlarmManagerHelper.saveSongSelection(context, uri)
                persistedFilesCount = runCatching { context.contentResolver.persistedUriPermissions.size }.getOrDefault(1)
            }
        }
    )

    val badges = remember(account, receivedGifts, friendsCount) {
        computeUserBadges(account, receivedGifts, friendsCount)
    }
    val unlockedBadgesCount = remember(badges) { badges.count { it.unlocked } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Viola Hero Profile Banner Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = ViolaSurface,
                border = BorderStroke(1.5.dp, Brush.linearGradient(listOf(GoldBright, MagentaNeon)))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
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
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ReferralCodeChip(code = account.referralCode)
                            FilledTonalButton(
                                onClick = { showEditDialog = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = ViolaNightDeep.copy(alpha = 0.85f),
                                    contentColor = GoldBright
                                ),
                                border = BorderStroke(1.dp, PinkBlossom.copy(alpha = 0.7f)),
                                modifier = Modifier.testTag("edit_profile_button")
                            ) {
                                Icon(Icons.Filled.Palette, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("تعديل الملف والإطار واللون", style = MaterialTheme.typography.labelMedium)
                            }
                        }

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
                                hasGoldRing = account.parsedRole == UserRole.OWNER,
                                frameKey = account.avatarFrameKey
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = account.displayName,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = nameColorFromKey(account.nameColorKey),
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    RoleBadge(account.parsedRole)
                                    VipLevelBadge(totalEarned = account.totalPointsEarned + account.totalGemsEarned)
                                }
                                Text(
                                    text = account.phoneNumber.ifBlank { "@${account.username}" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PinkMuted
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ViolaNightDeep.copy(alpha = 0.92f))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { showQuickBioDialog = true }
                                .testTag("quick_edit_bio_card"),
                            color = ViolaElevated.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MagentaNeon.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("النبذة الشخصية", style = MaterialTheme.typography.labelSmall, color = PinkBlossom)
                                    Text(
                                        text = account.bio.ifBlank { "أضف نبذة شخصية تعبر عنك في ديوان الأصدقاء..." },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = WhiteCrisp
                                    )
                                }
                                IconButton(onClick = { showQuickBioDialog = true }) {
                                    Icon(Icons.Filled.EditNote, contentDescription = "تعديل النبذة", tint = GoldBright)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PointsChip(points = account.points, modifier = Modifier.weight(1f))
                            GemChip(gems = account.gems, modifier = Modifier.weight(1f))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            ProfileStatPill(emoji = "🏅", value = "$unlockedBadgesCount/${badges.size}", label = "أوسمة")
                            ProfileStatPill(emoji = "🎁", value = "${receivedGifts.size}", label = "هدايا")
                            ProfileStatPill(emoji = "🤝", value = "$friendsCount", label = "أصدقاء")
                        }
                    }
                }
            }
        }

        // 2. Privacy & Vibration Controls Card
        item {
            LuxuryCard(highlightGold = true, modifier = Modifier.fillMaxWidth().testTag("privacy_settings_card")) {
                Text("الخصوصية والصداقة والاهتزاز", style = MaterialTheme.typography.titleMedium, color = GoldBright)
                Spacer(Modifier.height(6.dp))
                SettingSwitchRow(
                    label = "تعطيل الصداقة (من يرسل لك طلباً لا يستلم أي رد أو إشعار)",
                    checked = account.disableFriendRequests
                ) { next ->
                    onUpdatePrivacyAndDeviceSettings(next, account.hideProfileInfo, account.vibrationEnabled)
                }
                SettingSwitchRow(
                    label = "إخفاء المعلومات (يظهر للناس كود الإحالة الخاص بك فقط)",
                    checked = account.hideProfileInfo
                ) { next ->
                    onUpdatePrivacyAndDeviceSettings(account.disableFriendRequests, next, account.vibrationEnabled)
                }
                SettingSwitchRow(
                    label = "الاهتزاز داخل التطبيق (مُعطّل افتراضياً)",
                    checked = account.vibrationEnabled
                ) { next ->
                    onUpdatePrivacyAndDeviceSettings(account.disableFriendRequests, account.hideProfileInfo, next)
                }
            }
        }

        // 3. 24-Hour Alarm & Direct Song Player Card
        item {
            val remainingMs = (alarmTriggerAtMs - nowMs).coerceAtLeast(0L)
            val hrs = remainingMs / 3_600_000L
            val mins = (remainingMs % 3_600_000L) / 60_000L
            val secs = (remainingMs % 60_000L) / 1000L

            LuxuryCard(highlightGold = isAlarmRinging, modifier = Modifier.fillMaxWidth().testTag("alarm_24h_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Alarm, contentDescription = null, tint = GoldBright)
                        Text("منبه مؤقت 24 ساعة + أغنية", style = MaterialTheme.typography.titleMedium, color = GoldBright)
                    }
                    if (isAlarmRinging) {
                        Badge(containerColor = RubyAlert) { Text("يرن الآن", color = WhiteCrisp) }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "الأغنية المختارة: $alarmSongTitle",
                    style = MaterialTheme.typography.bodySmall,
                    color = PinkBlossom
                )
                if (remainingMs > 0L) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = String.format("الوقت المتبقي للرنين: %02d:%02d:%02d", hrs, mins, secs),
                        style = MaterialTheme.typography.titleSmall,
                        color = EmeraldOnline,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(10.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { alarmSongPicker.launch(arrayOf("audio/*")) },
                        modifier = Modifier.weight(1f).testTag("pick_alarm_song_button"),
                        border = BorderStroke(1.dp, PinkBlossom.copy(alpha = 0.7f))
                    ) {
                        Icon(Icons.Filled.LibraryMusic, contentDescription = null, modifier = Modifier.size(16.dp), tint = PinkBlossom)
                        Spacer(Modifier.width(4.dp))
                        Text("اختيار أغنية", color = PinkBlossom, style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = {
                            if (!notifPermissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            alarmTriggerAtMs = AlarmManagerHelper.scheduleAlarm(
                                context = context,
                                delayMillis = AlarmManagerHelper.HOURS_24_MS
                            )
                        },
                        modifier = Modifier.weight(1f).testTag("start_24h_alarm_button"),
                        border = BorderStroke(1.dp, GoldBright)
                    ) {
                        Icon(Icons.Filled.Timer, contentDescription = null, modifier = Modifier.size(16.dp), tint = GoldBright)
                        Spacer(Modifier.width(4.dp))
                        Text("تشغيل 24 ساعة", color = GoldBright, style = MaterialTheme.typography.labelSmall)
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            if (!notifPermissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            alarmTriggerAtMs = AlarmManagerHelper.scheduleAlarm(context, delayMillis = 5_000L)
                        },
                        modifier = Modifier.weight(1f).testTag("test_alarm_5s_button")
                    ) {
                        Text("تشغيل فوري بعد 5 ثوانٍ", style = MaterialTheme.typography.labelSmall)
                    }
                    if (isAlarmRinging || remainingMs > 0L) {
                        Button(
                            onClick = {
                                AlarmManagerHelper.cancelScheduledAlarm(context)
                                alarmTriggerAtMs = 0L
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RubyAlert),
                            modifier = Modifier.weight(1f).testTag("stop_alarm_button")
                        ) {
                            Icon(Icons.Filled.AlarmOff, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("إيقاف الأغنية", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        // 4. Language Settings Card (Can remove Arabic and English or switch between any available language)
        item {
            val availableLangs = remember(languagePrefs) { languagePrefs.availableLanguages() }
            LuxuryCard(modifier = Modifier.fillMaxWidth().testTag("language_settings_card")) {
                Text("إعدادات اللغة (${languagePrefs.selected.nativeLabel})", style = MaterialTheme.typography.titleMedium, color = GoldBright)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "يمكنك إزالة العربية أو الإنجليزية من قائمة اللغات أو التبديل بين اللغات المتاحة فوراً.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SilverMuted
                )
                Spacer(Modifier.height(8.dp))

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(availableLangs, key = { it.code }) { lang ->
                        FilterChip(
                            selected = languagePrefs.selected == lang,
                            onClick = { onSelectLanguage(lang) },
                            label = { Text("${lang.flag} ${lang.nativeLabel}") }
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                SettingSwitchRow(
                    label = "إظهار اللغة العربية في الإعدادات (أوقفها لإزالة العربية)",
                    checked = languagePrefs.includeArabic
                ) { onSetIncludeArabic(it) }
                SettingSwitchRow(
                    label = "إظهار اللغة الإنجليزية في الإعدادات (أوقفها لإزالة الإنجليزية)",
                    checked = languagePrefs.includeEnglish
                ) { onSetIncludeEnglish(it) }
            }
        }

        // 5. In-App File & Microphone Permissions Card
        item {
            LuxuryCard(modifier = Modifier.fillMaxWidth().testTag("file_permissions_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.FolderShared, contentDescription = null, tint = GoldBright)
                        Text("أذونات الملفات والمايك من داخل التطبيق", style = MaterialTheme.typography.titleMedium, color = GoldBright)
                    }
                    Surface(
                        color = if (persistedFilesCount > 0) EmeraldOnline.copy(alpha = 0.18f) else GoldSoft,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = if (persistedFilesCount > 0) "مصرّح ($persistedFilesCount)" else "SAF آمن",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (persistedFilesCount > 0) EmeraldOnline else GoldBright,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { folderPermissionLauncher.launch(null) },
                        modifier = Modifier.weight(1f).testTag("grant_files_permission_button"),
                        border = BorderStroke(1.dp, GoldBright.copy(alpha = 0.7f))
                    ) {
                        Icon(Icons.Filled.CreateNewFolder, contentDescription = null, tint = GoldBright, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("السماح للملفات", color = GoldBright, style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        modifier = Modifier.weight(1f).testTag("grant_mic_permission_button"),
                        border = BorderStroke(1.dp, if (micPermissionGranted) EmeraldOnline else PinkBlossom)
                    ) {
                        Icon(Icons.Filled.Mic, contentDescription = null, tint = if (micPermissionGranted) EmeraldOnline else PinkBlossom, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (micPermissionGranted) "المايك مفعّل ✓" else "السماح للمايك", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // 6. Badges Showcase
        item {
            LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                Text("الأوسمة ($unlockedBadgesCount / ${badges.size})", style = MaterialTheme.typography.titleMedium, color = GoldBright)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(badges, key = { it.id }) { badge -> BadgeShowcaseCard(badge = badge) }
                }
            }
        }

        // 7. Links & FCM Notification Settings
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
                    icon = Icons.Filled.Lock,
                    title = "كلمة مرور حفظ معلومات الحساب",
                    badgeText = if (account.passwordHash.isNotBlank()) "محفوظة ✓" else "تعيين",
                    testTag = "profile_password_button",
                    onClick = { showPasswordDialog = true }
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
                        title = "لوحة تحكم المالك (#1 OWNER)",
                        highlight = true,
                        testTag = "profile_owner_panel_button",
                        onClick = onOpenOwnerPanel
                    )
                }
            }
        }

        item {
            LuxuryCard(modifier = Modifier.fillMaxWidth().testTag("notification_settings_card")) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("إشعارات التطبيق (FCM)", style = MaterialTheme.typography.titleMedium, color = GoldBright)
                    Text(if (fcmConnected) "متصل ✓" else "مزامنة", style = MaterialTheme.typography.labelSmall, color = if (fcmConnected) EmeraldOnline else PinkMuted)
                }
                SettingSwitchRow("الوضع الليلي البنفسجي", darkThemeEnabled) { onToggleDarkTheme(it) }
                SettingSwitchRow("إشعارات الرسائل", account.notifyMessages) {
                    onUpdateNotificationSettings(it, account.notifyGifts, account.notifyRewards, account.notifySupport, account.notifyAnnouncements)
                }
                SettingSwitchRow("إشعارات الهدايا", account.notifyGifts) {
                    onUpdateNotificationSettings(account.notifyMessages, it, account.notifyRewards, account.notifySupport, account.notifyAnnouncements)
                }
                SettingSwitchRow("إشعارات المكافآت", account.notifyRewards) {
                    onUpdateNotificationSettings(account.notifyMessages, account.notifyGifts, it, account.notifySupport, account.notifyAnnouncements)
                }
                OutlinedButton(
                    onClick = {
                        if (!notifPermissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onSendTestPushNotification()
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("إرسال إشعار تجريبي فوري", color = GoldBright)
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("sign_out_button"),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = RubyAlert),
                border = BorderStroke(1.dp, RubyAlert.copy(alpha = 0.6f))
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(labels.signOut, fontWeight = FontWeight.Bold)
            }
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = ViolaNightDeep.copy(alpha = 0.8f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MagentaNeon.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${labels.appTitle} • v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelLarge,
                        color = GoldBright,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "عجلة الحظ • الروليت • إطارات الورود • منبه 24 ساعة",
                        style = MaterialTheme.typography.labelSmall,
                        color = PinkMuted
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
            onSave = { name, user, bio, aKey, aUrl, fKey, cKey, bgKey, bgUrl ->
                onUpdateProfile(name, user, bio, aKey, aUrl, fKey, cKey, bgKey, bgUrl)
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
                    account.avatarFrameKey,
                    account.nameColorKey,
                    account.profileBgKey,
                    account.profileBgUrl
                )
                showQuickBioDialog = false
            }
        )
    }

    if (showPasswordDialog) {
        UpdateAccountPasswordDialog(
            hasPassword = account.passwordHash.isNotBlank(),
            linkedContact = account.phoneNumber.ifBlank { account.email },
            onDismiss = { showPasswordDialog = false },
            onSave = { newPwd ->
                onUpdatePassword(newPwd)
                showPasswordDialog = false
            }
        )
    }
}

@Composable
private fun UpdateAccountPasswordDialog(
    hasPassword: Boolean,
    linkedContact: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var pwd by remember { mutableStateOf("") }
    var confirmPwd by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ViolaNightDeep,
        title = {
            Text(
                if (hasPassword) "تحديث كلمة مرور الحساب" else "تعيين كلمة مرور الحساب",
                color = GoldBright
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "تُستخدم كلمة المرور لحفظ واسترجاع معلومات دخولك عند تسجيل الدخول للتطبيق.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PinkMuted
                )
                if (linkedContact.isNotBlank()) {
                    Text(
                        text = "المرتبط باسترجاع الحساب: $linkedContact",
                        style = MaterialTheme.typography.labelSmall,
                        color = GoldBright
                    )
                }
                OutlinedTextField(
                    value = pwd,
                    onValueChange = { pwd = it.take(64) },
                    label = { Text("كلمة المرور الجديدة (6 أحرف+)") },
                    visualTransformation = if (visible) androidx.compose.ui.text.input.VisualTransformation.None
                    else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(
                                if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = "إظهار أو إخفاء كلمة المرور"
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("update_password_input")
                )
                OutlinedTextField(
                    value = confirmPwd,
                    onValueChange = { confirmPwd = it.take(64) },
                    label = { Text("تأكيد كلمة المرور الجديدة") },
                    visualTransformation = if (visible) androidx.compose.ui.text.input.VisualTransformation.None
                    else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("update_confirm_password_input")
                )
                if (err != null) {
                    Text(err ?: "", style = MaterialTheme.typography.labelSmall, color = RubyAlert)
                }
            }
        },
        confirmButton = {
            GoldPrimaryButton(
                text = "حفظ كلمة المرور",
                onClick = {
                    when {
                        pwd.length < 6 -> err = "كلمة المرور يجب أن تكون 6 أحرف أو أرقام على الأقل"
                        pwd != confirmPwd -> err = "كلمتا المرور غير متطابقتين"
                        else -> onSave(pwd)
                    }
                }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
private fun ProfileStatPill(emoji: String, value: String, label: String) {
    Surface(color = ViolaElevated.copy(alpha = 0.7f), shape = RoundedCornerShape(50), border = BorderStroke(1.dp, ViolaBorder)) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(emoji, fontSize = 14.sp)
            Text(value, style = MaterialTheme.typography.labelLarge, color = GoldBright, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = PinkMuted)
        }
    }
}

@Composable
private fun BadgeShowcaseCard(badge: UserBadge) {
    Surface(
        modifier = Modifier.width(150.dp).alpha(if (badge.unlocked) 1f else 0.55f),
        shape = RoundedCornerShape(16.dp),
        color = if (badge.unlocked) ViolaElevated else ViolaNightDeep,
        border = BorderStroke(1.dp, if (badge.unlocked) GoldBright.copy(alpha = 0.7f) else ViolaBorder)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(badge.emoji, fontSize = 22.sp)
                Text(if (badge.unlocked) badge.tierLabel else "مقفل", style = MaterialTheme.typography.labelSmall, color = if (badge.unlocked) GoldBright else SilverMuted)
            }
            Text(badge.titleAr, style = MaterialTheme.typography.titleSmall, color = if (badge.unlocked) GoldBright else WhiteCrisp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(badge.descriptionAr, style = MaterialTheme.typography.labelSmall, color = SilverMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
            Icon(icon, contentDescription = title, tint = if (highlight) GoldBright else PinkBlossom)
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (highlight) GoldBright else MaterialTheme.colorScheme.onBackground)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (badgeText != null) Badge { Text(badgeText) }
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
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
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
        containerColor = ViolaNightDeep,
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
            GoldPrimaryButton(text = "حفظ النبذة", loading = isBusy, testTag = "quick_bio_save_button", onClick = { onSave(bioText) })
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
private fun EditProfileDialog(
    account: UserAccount,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, String, String, String, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var displayName by remember { mutableStateOf(account.displayName) }
    var username by remember { mutableStateOf(account.username) }
    var bio by remember { mutableStateOf(account.bio) }
    var avatarKey by remember { mutableStateOf(account.avatarKey) }
    var avatarUrl by remember { mutableStateOf(account.avatarUrl) }
    var avatarFrameKey by remember { mutableStateOf(account.avatarFrameKey) }
    var nameColorKey by remember { mutableStateOf(account.nameColorKey) }
    var profileBgKey by remember { mutableStateOf(account.profileBgKey) }
    var profileBgUrl by remember { mutableStateOf(account.profileBgUrl) }
    var isEncodingMedia by remember { mutableStateOf(false) }
    var mediaError by remember { mutableStateOf<String?>(null) }

    // 12-day Display Name lock check
    val remainingLockDays = remember(account.lastNameChangeAt) {
        val lastMs = account.lastNameChangeAt?.toDate()?.time ?: 0L
        if (lastMs == 0L) 0L
        else {
            val twelveDaysMs = 12L * 86_400_000L
            val elapsed = System.currentTimeMillis() - lastMs
            if (elapsed < twelveDaysMs) ((twelveDaysMs - elapsed) / 86_400_000L) + 1L else 0L
        }
    }
    val nameLocked = remainingLockDays > 0L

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
        containerColor = ViolaNightDeep,
        title = { Text("تخصيص الملف والإطارات والألوان", color = GoldBright) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, MagentaNeon.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                ) {
                    ProfileBackdropBanner(bgKey = profileBgKey, bgUrl = profileBgUrl, modifier = Modifier.fillMaxSize())
                    Row(
                        modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AvatarView(avatarKey = avatarKey, avatarUrl = avatarUrl, size = 44.dp, frameKey = avatarFrameKey)
                        Text(
                            text = displayName.ifBlank { account.displayName },
                            style = MaterialTheme.typography.titleSmall,
                            color = nameColorFromKey(nameColorKey),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (isEncodingMedia) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = PinkBlossom)
                mediaError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = RubyAlert) }

                OutlinedTextField(
                    value = displayName,
                    onValueChange = { if (!nameLocked) displayName = it },
                    readOnly = nameLocked,
                    label = { Text("الاسم الظاهر (تغيير كل 12 يوماً)") },
                    supportingText = {
                        if (nameLocked) {
                            Text(
                                text = "لا يمكنك تغيير اسمك. انتظر 12 يوماً (المتبقي $remainingLockDays يوم)",
                                color = RubyAlert
                            )
                        }
                    },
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
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("edit_bio_input")
                )

                Text("لون اسمك داخل الغرف:", style = MaterialTheme.typography.labelLarge, color = PinkBlossom)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(NameColorPreset.entries) { preset ->
                        FilterChip(
                            selected = nameColorKey == preset.key,
                            onClick = { nameColorKey = preset.key },
                            label = {
                                Text(
                                    preset.arabicName,
                                    color = Color(preset.colorHex),
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }

                Text("إطار الورود للصورة:", style = MaterialTheme.typography.labelLarge, color = GoldBright)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AvatarFramePreset.entries) { preset ->
                        FilterChip(
                            selected = avatarFrameKey == preset.key,
                            onClick = { avatarFrameKey = preset.key },
                            label = { Text("${preset.emoji} ${preset.arabicName}", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                Text("خلفية الزهور والأناقة:", style = MaterialTheme.typography.labelLarge, color = GoldBright)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ProfileBgPreset.entries) { preset ->
                        FilterChip(
                            selected = profileBgKey == preset.key && profileBgUrl.isBlank(),
                            onClick = { profileBgKey = preset.key; profileBgUrl = "" },
                            label = { Text(preset.arabicName, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedButton(
                    onClick = { bgPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    enabled = !isEncodingMedia,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Wallpaper, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (profileBgUrl.isBlank()) "خلفية مخصصة من المعرض" else "تم حفظ الخلفية ✓")
                }

                Text("الصورة الشخصية:", style = MaterialTheme.typography.labelLarge, color = PinkBlossom)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AvatarPreset.entries) { preset ->
                        FilterChip(
                            selected = avatarKey == preset.key && avatarUrl.isBlank(),
                            onClick = { avatarKey = preset.key; avatarUrl = "" },
                            label = { Text(preset.emoji, fontSize = 18.sp) }
                        )
                    }
                }
                OutlinedButton(
                    onClick = { avatarPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    enabled = !isEncodingMedia,
                    modifier = Modifier.fillMaxWidth().testTag("pick_avatar_photo_button")
                ) {
                    Icon(Icons.Filled.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (avatarUrl.isBlank()) "اختيار صورتك من المعرض (تثبيت دائم)" else "تم تثبيت الصورة الشخصية ✓")
                }
            }
        },
        confirmButton = {
            GoldPrimaryButton(
                text = "حفظ",
                loading = isBusy || isEncodingMedia,
                testTag = "save_profile_button",
                onClick = {
                    onSave(
                        if (nameLocked) account.displayName else displayName,
                        username, bio, avatarKey, avatarUrl,
                        avatarFrameKey, nameColorKey, profileBgKey, profileBgUrl
                    )
                }
            )
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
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
                        modifier = Modifier.fillMaxWidth().clickable { if (!notif.read) onMarkRead(notif.id) }
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(notif.title, style = MaterialTheme.typography.titleSmall, color = if (!notif.read) GoldBright else MaterialTheme.colorScheme.onBackground)
                            if (!notif.read) Badge { Text("جديد") }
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

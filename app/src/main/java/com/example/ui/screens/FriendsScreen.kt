package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.ProfileImageStorage
import com.example.model.*
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun FriendsScreen(
    currentAccount: UserAccount,
    friends: List<FriendLink>,
    incomingRequests: List<FriendRequest>,
    outgoingRequests: List<FriendRequest>,
    publicProfiles: List<PublicProfile>,
    referralSearchResult: PublicProfile?,
    activeDmMessages: List<DirectMessage>,
    isBusy: Boolean,
    onSearchByReferralCode: (String) -> Unit,
    onClearReferralSearch: () -> Unit,
    onSendFriendRequest: (PublicProfile) -> Unit,
    onAcceptFriendRequest: (FriendRequest) -> Unit,
    onDeleteFriendRequest: (String) -> Unit,
    onRemoveFriend: (String) -> Unit,
    onOpenDmChat: (String?) -> Unit,
    onSendDirectMessage: (recipientUid: String, text: String, imageUrl: String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var referralQuery by remember { mutableStateOf("") }
    var activeChatFriend by remember { mutableStateOf<FriendLink?>(null) }

    val friendUidSet = remember(friends) { friends.map { it.friendUid }.toSet() }
    val profileByUid = remember(publicProfiles) { publicProfiles.associateBy { it.userId } }
    val pendingIncomingCount = incomingRequests.count { it.status == "PENDING" }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("الأصدقاء والمجتمع", style = MaterialTheme.typography.headlineSmall, color = GoldBright)
            ReferralCodeChip(code = currentAccount.referralCode)
        }
        Spacer(Modifier.height(10.dp))

        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("أصدقائي (${friends.size})") }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = {
                    Text(if (pendingIncomingCount > 0) "الطلبات ($pendingIncomingCount)" else "الطلبات")
                }
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("بحث بالكود") }
            )
        }
        Spacer(Modifier.height(12.dp))

        when (selectedTab) {
            0 -> {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("ابحث بين أصدقائك بالاسم أو كود الإحالة...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "بحث") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("friends_search_input")
                )
                Spacer(Modifier.height(10.dp))

                val filteredFriends = remember(friends, searchQuery) {
                    val q = searchQuery.trim().removePrefix("#")
                    if (q.isEmpty()) friends
                    else friends.filter {
                        it.friendName.contains(q, ignoreCase = true) ||
                            it.friendUsername.contains(q, ignoreCase = true) ||
                            it.friendReferralCode.contains(q, ignoreCase = true)
                    }
                }
                if (filteredFriends.isEmpty()) {
                    LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                        EmptyStateView(
                            icon = Icons.Filled.PeopleOutline,
                            title = "قائمة الأصدقاء فارغة",
                            subtitle = "ابحث بكود الإحالة (مثل 1 أو 0803946) لإرسال طلب صداقة وبدء الدردشة بالصور!"
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(filteredFriends, key = { it.friendUid }) { friend ->
                            val live = profileByUid[friend.friendUid]
                            val isOnline = live?.online ?: false
                            val hideInfo = live?.hideProfileInfo == true
                            LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        AvatarView(
                                            avatarKey = if (hideInfo) AvatarPreset.DIAMOND.key else (live?.avatarKey ?: friend.friendAvatarKey),
                                            avatarUrl = if (hideInfo) "" else (live?.avatarUrl ?: ""),
                                            size = 46.dp,
                                            online = isOnline,
                                            frameKey = live?.avatarFrameKey ?: AvatarFramePreset.PURPLE_ROSES.key
                                        )
                                        Column {
                                            Text(
                                                text = if (hideInfo) "عضو مخفي #${friend.friendReferralCode}" else (live?.displayName ?: friend.friendName),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = if (hideInfo) PinkBlossom else nameColorFromKey(live?.nameColorKey ?: NameColorPreset.PINK.key),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "كود: #${friend.friendReferralCode.ifBlank { "---" }} • ${if (isOnline) "متصل" else "غير متصل"}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isOnline) EmeraldOnline else SilverMuted
                                            )
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        FilledTonalIconButton(
                                            onClick = {
                                                activeChatFriend = friend
                                                onOpenDmChat(friend.friendUid)
                                            },
                                            modifier = Modifier.testTag("chat_friend_${friend.friendUid}")
                                        ) {
                                            Icon(Icons.Filled.Chat, contentDescription = "دردشة وإرسال صور", tint = PinkBlossom)
                                        }
                                        IconButton(
                                            onClick = { onRemoveFriend(friend.friendUid) },
                                            modifier = Modifier.testTag("remove_friend_${friend.friendUid}")
                                        ) {
                                            Icon(Icons.Filled.PersonRemove, contentDescription = "إزالة", tint = RubyAlert)
                                        }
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
                    item {
                        Text("الطلبات الواردة (${incomingRequests.size})", style = MaterialTheme.typography.titleMedium, color = GoldBright)
                    }
                    if (incomingRequests.isEmpty()) {
                        item {
                            LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                                Text("لا توجد طلبات صداقة واردة حالياً.", style = MaterialTheme.typography.bodySmall, color = SilverMuted)
                            }
                        }
                    } else {
                        items(incomingRequests, key = { it.id }) { req ->
                            LuxuryCard(highlightGold = req.status == "PENDING", modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        AvatarView(avatarKey = req.fromAvatarKey, avatarUrl = req.fromAvatarUrl, size = 44.dp)
                                        Column {
                                            Text(req.fromName, style = MaterialTheme.typography.titleSmall, color = WhiteCrisp)
                                            Text(
                                                text = "كود: #${req.fromReferralCode.ifBlank { "---" }} • ${if (req.status == "PENDING") "طلب معلق" else "تم التواصل"}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (req.status == "PENDING") GoldBright else EmeraldOnline
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        if (req.status == "PENDING") {
                                            FilledTonalButton(onClick = { onAcceptFriendRequest(req) }) {
                                                Text("قبول")
                                            }
                                        }
                                        // Delete request button works both before AND after contacting a friend!
                                        IconButton(
                                            onClick = { onDeleteFriendRequest(req.id) },
                                            modifier = Modifier.testTag("delete_incoming_req_${req.id}")
                                        ) {
                                            Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف الطلب", tint = RubyAlert)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Spacer(Modifier.height(6.dp))
                        Text("الطلبات المرسلة (${outgoingRequests.size})", style = MaterialTheme.typography.titleMedium, color = PinkBlossom)
                    }
                    if (outgoingRequests.isEmpty()) {
                        item {
                            LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                                Text("لم ترسل طلبات صداقة بعد.", style = MaterialTheme.typography.bodySmall, color = SilverMuted)
                            }
                        }
                    } else {
                        items(outgoingRequests, key = { it.id }) { req ->
                            val targetProfile = profileByUid[req.toUid]
                            LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = targetProfile?.let {
                                                if (it.hideProfileInfo) "#${it.referralCode}" else it.displayName
                                            } ?: "طلب إلى ${req.toUid.take(8)}",
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = if (req.status == "CONTACTED") "تم القبول والتواصل — يمكنك حذف الطلب" else "بانتظار الموافقة",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (req.status == "CONTACTED") EmeraldOnline else PinkMuted
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { onDeleteFriendRequest(req.id) },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RubyAlert),
                                        modifier = Modifier.testTag("delete_outgoing_req_${req.id}")
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("حذف الطلب", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = referralQuery,
                        onValueChange = {
                            referralQuery = it.filter { ch -> ch.isLetterOrDigit() }.take(12)
                            if (referralQuery.isEmpty()) onClearReferralSearch()
                        },
                        placeholder = { Text("أدخل كود الإحالة (مثل 1 أو 0803946)...") },
                        leadingIcon = { Icon(Icons.Filled.QrCode2, contentDescription = null, tint = GoldBright) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).testTag("referral_code_search_input")
                    )
                    FilledTonalButton(
                        onClick = { onSearchByReferralCode(referralQuery) },
                        enabled = referralQuery.isNotBlank() && !isBusy,
                        modifier = Modifier.height(52.dp).testTag("referral_code_search_button")
                    ) {
                        Text("بحث")
                    }
                }
                Spacer(Modifier.height(10.dp))

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    if (referralSearchResult != null && referralSearchResult.userId != currentAccount.userId) {
                        item(key = "found_${referralSearchResult.userId}") {
                            Text("نتيجة البحث بالكود:", style = MaterialTheme.typography.labelLarge, color = GoldBright)
                            Spacer(Modifier.height(6.dp))
                            DiscoverMemberCard(
                                profile = referralSearchResult,
                                isFriend = referralSearchResult.userId in friendUidSet,
                                onSendRequest = { onSendFriendRequest(referralSearchResult) },
                                onRemoveFriend = { onRemoveFriend(referralSearchResult.userId) }
                            )
                        }
                    }

                    item {
                        Text("أعضاء ديوان الأصدقاء", style = MaterialTheme.typography.titleMedium, color = PinkBlossom)
                    }
                    val others = publicProfiles.filter { it.userId != currentAccount.userId }.filter {
                        val q = referralQuery.trim()
                        q.isEmpty() || it.referralCode.contains(q, ignoreCase = true) ||
                            (!it.hideProfileInfo && it.displayName.contains(q, ignoreCase = true))
                    }
                    items(others, key = { it.userId }) { profile ->
                        DiscoverMemberCard(
                            profile = profile,
                            isFriend = profile.userId in friendUidSet,
                            onSendRequest = { onSendFriendRequest(profile) },
                            onRemoveFriend = { onRemoveFriend(profile.userId) }
                        )
                    }
                }
            }
        }
    }

    activeChatFriend?.let { friend ->
        DirectChatDialog(
            currentUid = currentAccount.userId,
            friend = friend,
            messages = activeDmMessages,
            onDismiss = {
                activeChatFriend = null
                onOpenDmChat(null)
            },
            onSendText = { txt -> onSendDirectMessage(friend.friendUid, txt, "") },
            onSendImage = { imgUrl, caption -> onSendDirectMessage(friend.friendUid, caption, imgUrl) }
        )
    }
}

@Composable
private fun DiscoverMemberCard(
    profile: PublicProfile,
    isFriend: Boolean,
    onSendRequest: () -> Unit,
    onRemoveFriend: () -> Unit
) {
    // Privacy: when hideProfileInfo is ON, show ONLY the referral code!
    val hideInfo = profile.hideProfileInfo
    LuxuryCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                AvatarView(
                    avatarKey = if (hideInfo) AvatarPreset.DIAMOND.key else profile.avatarKey,
                    avatarUrl = if (hideInfo) "" else profile.avatarUrl,
                    size = 46.dp,
                    online = if (hideInfo) null else profile.online,
                    hasGoldRing = !hideInfo && profile.parsedRole == UserRole.OWNER,
                    frameKey = if (hideInfo) AvatarFramePreset.PURPLE_ROSES.key else profile.avatarFrameKey
                )
                Column {
                    if (hideInfo) {
                        Text("معلومات مخفية", style = MaterialTheme.typography.titleSmall, color = PinkBlossom)
                        ReferralCodeChip(code = profile.referralCode)
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = profile.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = nameColorFromKey(profile.nameColorKey),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            RoleBadge(profile.parsedRole)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ReferralCodeChip(code = profile.referralCode)
                            Text(
                                text = if (profile.online) "متصل" else "غير متصل",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (profile.online) EmeraldOnline else SilverMuted
                            )
                        }
                    }
                }
            }
            if (isFriend) {
                AssistChip(onClick = onRemoveFriend, label = { Text("صديق ✓") })
            } else {
                FilledTonalButton(
                    onClick = onSendRequest,
                    modifier = Modifier.testTag("add_friend_${profile.userId}")
                ) {
                    Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("إضافة")
                }
            }
        }
    }
}

@Composable
private fun DirectChatDialog(
    currentUid: String,
    friend: FriendLink,
    messages: List<DirectMessage>,
    onDismiss: () -> Unit,
    onSendText: (String) -> Unit,
    onSendImage: (imageUrl: String, caption: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var isUploading by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val appStickers = remember { listOf("💐", "🌹", "🪻", "💖", "👑", "🦅", "🏎️") }

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                scope.launch {
                    isUploading = true
                    val encoded = ProfileImageStorage.uriToBase64DataUrl(context, uri, maxDimension = 480)
                    isUploading = false
                    if (encoded.isNotBlank()) {
                        onSendImage(encoded, "📷 صورة")
                    }
                }
            }
        }
    )

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ViolaNightDeep,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AvatarView(avatarKey = friend.friendAvatarKey, size = 36.dp)
                Column {
                    Text(friend.friendName, color = GoldBright, style = MaterialTheme.typography.titleMedium)
                    Text("كود #${friend.friendReferralCode}", color = PinkMuted, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().height(380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (messages.isEmpty()) {
                        item {
                            Text(
                                text = "ابدأ المحادثة بإرسال رسالة أو صورة من التطبيق أو معرض جهازك!",
                                style = MaterialTheme.typography.bodySmall,
                                color = SilverMuted
                            )
                        }
                    } else {
                        items(messages, key = { it.id }) { msg ->
                            val isMine = msg.senderId == currentUid
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isMine) VioletLight.copy(alpha = 0.4f) else ViolaSurface,
                                border = BorderStroke(1.dp, if (isMine) PinkBlossom.copy(alpha = 0.6f) else ViolaBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = if (isMine) "أنت" else msg.senderName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isMine) GoldBright else PinkBlossom,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (msg.imageUrl.isNotBlank()) {
                                        val model = remember(msg.imageUrl) {
                                            ProfileImageStorage.resolveCoilModel(context, msg.imageUrl)
                                        }
                                        if (model != null) {
                                            AsyncImage(
                                                model = model,
                                                contentDescription = "صورة مرسلة",
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(140.dp)
                                                    .clip(RoundedCornerShape(10.dp)),
                                                contentScale = ContentScale.Crop
                                            )
                                        }
                                    }
                                    if (msg.text.isNotBlank()) {
                                        Text(msg.text, style = MaterialTheme.typography.bodyMedium, color = WhiteCrisp)
                                    }
                                }
                            }
                        }
                    }
                }

                if (isUploading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = PinkBlossom)
                }

                // Built-in App Pictures / Stickers Strip
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    appStickers.forEach { sticker ->
                        Surface(
                            modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onSendText(sticker) },
                            color = ViolaElevated,
                            border = BorderStroke(1.dp, PinkBlossom.copy(alpha = 0.4f))
                        ) {
                            Text(sticker, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = {
                            galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        enabled = !isUploading,
                        modifier = Modifier.testTag("dm_pick_gallery_photo_button")
                    ) {
                        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = "صورة من المعرض", tint = GoldBright)
                    }
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        placeholder = { Text("رسالة...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            val clean = input.trim()
                            if (clean.isNotEmpty()) {
                                onSendText(clean)
                                input = ""
                            }
                        },
                        enabled = input.isNotBlank()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "إرسال", tint = PinkBlossom)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق", color = PinkBlossom) }
        }
    )
}

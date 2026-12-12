package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ProfileImageStorage
import com.example.model.*
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun RoomsListScreen(
    account: UserAccount,
    roomsState: UiState<List<ChatRoom>>,
    roomCreationCost: Long,
    isBusy: Boolean,
    onEnterRoom: (ChatRoom) -> Unit,
    onCreateRoom: (name: String, desc: String, coverKey: String, coverUrl: String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableIntStateOf(0) } // 0 = All, 1 = Active with members, 2 = Open/Unlocked
    var showCreateDialog by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("غرف ديوان الأصدقاء", style = MaterialTheme.typography.headlineSmall, color = GoldBright)
                    Text(
                        text = "ابحث بكود الغرفة (#1 أو 4599) أو الاسم",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                GemChip(gems = account.gems)
            }

            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth().testTag("rooms_search_input"),
                placeholder = { Text("ابحث بكود الغرفة (مثال: 1 أو 4599) أو الاسم...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "بحث") },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "مسح البحث")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp)
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = filterMode == 0,
                    onClick = { filterMode = 0 },
                    label = { Text("الكل") },
                    leadingIcon = { Icon(Icons.Filled.GridView, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                FilterChip(
                    selected = filterMode == 1,
                    onClick = { filterMode = 1 },
                    label = { Text("نشطة الآن") },
                    leadingIcon = { Icon(Icons.Filled.Groups, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                FilterChip(
                    selected = filterMode == 2,
                    onClick = { filterMode = 2 },
                    label = { Text("مفتوحة للجميع") },
                    leadingIcon = { Icon(Icons.Filled.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
            }
            Spacer(Modifier.height(10.dp))

            when (roomsState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = PinkBlossom)
                    }
                }
                is UiState.Error -> {
                    LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                        EmptyStateView(icon = Icons.Filled.WifiOff, title = "تعذر تحميل الغرف", subtitle = roomsState.message)
                    }
                }
                is UiState.Success -> {
                    val cleanQuery = searchQuery.trim().removePrefix("#")
                    val exactCodeMatch = remember(roomsState.data, cleanQuery) {
                        if (cleanQuery.isBlank()) null
                        else roomsState.data.firstOrNull { it.roomCode.equals(cleanQuery, ignoreCase = true) }
                    }
                    val filtered = remember(roomsState.data, cleanQuery, filterMode) {
                        val base = when (filterMode) {
                            1 -> roomsState.data.filter { it.memberCount > 0 || it.musicPlaying }
                            2 -> roomsState.data.filter { !it.locked }
                            else -> roomsState.data
                        }
                        if (cleanQuery.isEmpty()) base
                        else base.filter {
                            it.roomCode.equals(cleanQuery, ignoreCase = true) ||
                                it.roomCode.contains(cleanQuery, ignoreCase = true) ||
                                it.name.contains(cleanQuery, ignoreCase = true) ||
                                it.description.contains(cleanQuery, ignoreCase = true) ||
                                it.creatorName.contains(cleanQuery, ignoreCase = true)
                        }
                    }

                    if (exactCodeMatch != null) {
                        GoldPrimaryButton(
                            text = "دخول سريع إلى غرفة #${exactCodeMatch.roomCode} (${exactCodeMatch.name})",
                            icon = Icons.Filled.Bolt,
                            testTag = "quick_join_code_room_button",
                            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                            onClick = { onEnterRoom(exactCodeMatch) }
                        )
                    }

                    if (filtered.isEmpty()) {
                        LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                            EmptyStateView(
                                icon = Icons.Filled.MeetingRoom,
                                title = "لا توجد غرف مطابقة",
                                subtitle = "جرّب البحث بكود غرفة آخر أو أنشئ غرفتك الجديدة الآن."
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 88.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(filtered, key = { it.id }) { room ->
                                RoomDirectoryCard(room = room, onClick = { onEnterRoom(room) })
                            }
                        }
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { showCreateDialog = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).testTag("create_room_fab"),
            containerColor = VioletLight,
            contentColor = WhiteCrisp,
            icon = { Icon(Icons.Filled.AddCircle, contentDescription = null, tint = GoldBright) },
            text = { Text("إنشاء غرفة", fontWeight = FontWeight.Bold) }
        )
    }

    if (showCreateDialog) {
        CreateRoomDialog(
            account = account,
            creationCost = roomCreationCost,
            isBusy = isBusy,
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, desc, coverKey, coverUrl ->
                onCreateRoom(name, desc, coverKey, coverUrl)
                showCreateDialog = false
            }
        )
    }
}

@Composable
private fun RoomDirectoryCard(room: ChatRoom, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag("room_card_${room.id}"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MagentaNeon.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Square room cover photo
            RoomCoverImage(
                coverKey = room.coverKey,
                coverUrl = room.coverUrl,
                contentDescription = room.name,
                modifier = Modifier.size(92.dp).clip(RoundedCornerShape(14.dp))
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = room.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (room.roomCode.isNotBlank()) {
                        Surface(
                            color = GoldSoft,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, GoldBright.copy(alpha = 0.6f))
                        ) {
                            Text(
                                text = "كود ${room.roomCode}",
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldBright,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = room.description.ifBlank { "غرفة دردشة صوتية • روليت وموسيقى" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("بواسطة: ${room.creatorName}", style = MaterialTheme.typography.labelSmall, color = PinkBlossom)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (room.musicPlaying) Icon(Icons.Filled.MusicNote, contentDescription = "موسيقى", tint = CyanVoice, modifier = Modifier.size(14.dp))
                        if (room.micsLocked) Icon(Icons.Filled.MicOff, contentDescription = null, tint = RubyAlert, modifier = Modifier.size(14.dp))
                        if (room.locked) Icon(Icons.Filled.Lock, contentDescription = null, tint = GoldBright, modifier = Modifier.size(14.dp))
                        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(50)) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(Icons.Filled.Groups, contentDescription = null, tint = GoldBright, modifier = Modifier.size(13.dp))
                                Text("${room.memberCount}", style = MaterialTheme.typography.labelSmall, color = GoldBright)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateRoomDialog(
    account: UserAccount,
    creationCost: Long,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (name: String, desc: String, coverKey: String, coverUrl: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedCover by remember { mutableStateOf(RoomCoverPreset.ROSES_GARDEN) }
    var customCoverBase64 by remember { mutableStateOf("") }
    var compressing by remember { mutableStateOf(false) }

    val isOwner = account.parsedRole == UserRole.OWNER
    val hasEnoughGems = isOwner || account.gems >= creationCost

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                scope.launch {
                    compressing = true
                    customCoverBase64 = ProfileImageStorage.uriToBase64DataUrl(context, uri, maxDimension = 420)
                    compressing = false
                }
            }
        }
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إنشاء غرفة جديدة", color = GoldBright, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    color = if (hasEnoughGems) MaterialTheme.colorScheme.primaryContainer else RubyAlert.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = if (isOwner)
                            "إنشاء الغرفة مجاني للمالك وستحصل تلقائياً على كود الغرفة #1."
                        else
                            "رسوم الإنشاء: ${formatGems(creationCost)} جوهرة • ستحصل على كود غرفة من 4 أرقام للبحث.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (hasEnoughGems) GoldBright else RubyAlert,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("اسم الغرفة") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("create_room_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("وصف الغرفة") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("create_room_desc_input")
                )
                Text("غلاف وخلفية الغرفة:", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RoomCoverPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = selectedCover == preset && customCoverBase64.isBlank(),
                            onClick = {
                                selectedCover = preset
                                customCoverBase64 = ""
                            },
                            label = { Text(preset.arabicName, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedButton(
                    onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        when {
                            compressing -> "جاري تجهيز الصورة..."
                            customCoverBase64.isNotBlank() -> "تم اختيار غلاف مخصص ✓"
                            else -> "أو اختر صورة مربعة من المعرض"
                        }
                    )
                }
            }
        },
        confirmButton = {
            GoldPrimaryButton(
                text = "إنشاء الغرفة",
                enabled = hasEnoughGems && name.trim().length >= 2 && !compressing,
                loading = isBusy,
                testTag = "confirm_create_room_button",
                onClick = { onConfirm(name, description, selectedCover.key, customCoverBase64) }
            )
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

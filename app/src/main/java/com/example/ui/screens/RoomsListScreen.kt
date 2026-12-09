package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.*
import com.example.ui.components.*
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldRoyal
import com.example.ui.theme.NavyMidnight
import com.example.ui.theme.RubyAlert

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
    var showCreateDialog by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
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
                Column {
                    Text(
                        text = "غرف الدردشة العامة",
                        style = MaterialTheme.typography.headlineSmall,
                        color = GoldBright
                    )
                    Text(
                        text = "انضم إلى المجالس الصوتية أو أنشئ غرفتك الخاصة",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                GemChip(gems = account.gems)
            }

            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth().testTag("rooms_search_input"),
                placeholder = { Text("ابحث عن غرفة بالاسم أو الوصف...") },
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
            Spacer(Modifier.height(12.dp))

            when (roomsState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = GoldRoyal)
                    }
                }
                is UiState.Error -> {
                    LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                        EmptyStateView(
                            icon = Icons.Filled.WifiOff,
                            title = "تعذر تحميل الغرف",
                            subtitle = roomsState.message
                        )
                    }
                }
                is UiState.Success -> {
                    val filtered = remember(roomsState.data, searchQuery) {
                        val q = searchQuery.trim()
                        if (q.isEmpty()) roomsState.data
                        else roomsState.data.filter {
                            it.name.contains(q, ignoreCase = true) ||
                                it.description.contains(q, ignoreCase = true) ||
                                it.creatorName.contains(q, ignoreCase = true)
                        }
                    }
                    if (filtered.isEmpty()) {
                        LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                            EmptyStateView(
                                icon = Icons.Filled.MeetingRoom,
                                title = "لا توجد غرف مطابقة",
                                subtitle = "جرّب البحث بكلمة أخرى أو أنشئ غرفتك الجديدة الآن."
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 88.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(filtered, key = { it.id }) { room ->
                                RoomDirectoryCard(
                                    room = room,
                                    onClick = { onEnterRoom(room) }
                                )
                            }
                        }
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { showCreateDialog = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("create_room_fab"),
            containerColor = GoldRoyal,
            contentColor = NavyMidnight,
            icon = { Icon(Icons.Filled.AddCircle, contentDescription = null) },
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
private fun RoomDirectoryCard(
    room: ChatRoom,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag("room_card_${room.id}"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, GoldRoyal.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RoomCoverImage(
                coverKey = room.coverKey,
                coverUrl = room.coverUrl,
                contentDescription = room.name,
                modifier = Modifier
                    .size(84.dp)
                    .clip(RoundedCornerShape(14.dp))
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
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(50)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Filled.Groups, contentDescription = null, tint = GoldBright, modifier = Modifier.size(14.dp))
                            Text("${room.memberCount}", style = MaterialTheme.typography.labelSmall, color = GoldBright)
                        }
                    }
                }
                Text(
                    text = room.description.ifBlank { "غرفة دردشة صوتية عامة" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "المشرف: ${room.creatorName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = GoldRoyal
                    )
                    if (room.micsLocked) {
                        Icon(Icons.Filled.MicOff, contentDescription = "المايكات مقفلة", tint = RubyAlert, modifier = Modifier.size(14.dp))
                    }
                    if (room.locked) {
                        Icon(Icons.Filled.Lock, contentDescription = "غرفة مقفلة", tint = GoldBright, modifier = Modifier.size(14.dp))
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
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedCover by remember { mutableStateOf(RoomCoverPreset.MAJLIS) }
    var pickedPhotoUri by remember { mutableStateOf("") }

    val isOwner = account.parsedRole == UserRole.OWNER
    val hasEnoughGems = isOwner || account.gems >= creationCost

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> if (uri != null) pickedPhotoUri = uri.toString() }
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("إنشاء غرفة جديدة", color = GoldBright, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    color = if (hasEnoughGems) MaterialTheme.colorScheme.primaryContainer else RubyAlert.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = if (isOwner)
                            "إنشاء الغرفة مجاني للمالك (OWNER) وتصبح مشرفاً عليها."
                        else
                            "رسوم إنشاء الغرفة: ${formatGems(creationCost)} جوهرة (رصيدك: ${formatGems(account.gems)})",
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
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("create_room_desc_input")
                )
                Text("اختر غلاف الغرفة:", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RoomCoverPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = selectedCover == preset && pickedPhotoUri.isBlank(),
                            onClick = {
                                selectedCover = preset
                                pickedPhotoUri = ""
                            },
                            label = { Text(preset.arabicName, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (pickedPhotoUri.isBlank()) "أو اختر صورة من الهاتف" else "تم اختيار صورة مخصصة ✓")
                }
            }
        },
        confirmButton = {
            GoldPrimaryButton(
                text = "إنشاء الغرفة",
                enabled = hasEnoughGems && name.trim().length >= 2,
                loading = isBusy,
                testTag = "confirm_create_room_button",
                onClick = { onConfirm(name, description, selectedCover.key, pickedPhotoUri) }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

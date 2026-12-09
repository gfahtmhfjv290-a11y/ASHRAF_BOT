package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.*
import com.example.ui.components.*
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldRoyal
import com.example.ui.theme.NavyElevated
import com.example.ui.theme.RubyAlert

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomGiftPickerSheet(
    account: UserAccount,
    members: List<RoomMember>,
    onDismiss: () -> Unit,
    onSendGift: (recipientUid: String, recipientName: String, gift: GiftCatalogItem) -> Unit
) {
    val recipients = remember(members, account.userId) {
        members.filter { it.userId != account.userId }
    }
    var selectedRecipient by remember(recipients) { mutableStateOf(recipients.firstOrNull()) }
    var selectedGift by remember { mutableStateOf(GiftCatalogItem.ROSE) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("إرسال هدية فاخرة", style = MaterialTheme.typography.titleLarge, color = GoldBright)
                GemChip(gems = account.gems)
            }

            if (recipients.isEmpty()) {
                Text(
                    text = "لا يوجد أعضاء آخرون داخل الغرفة حالياً لاختيار مستلم.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text("اختر المستلم:", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(recipients, key = { it.userId }) { member ->
                        FilterChip(
                            selected = selectedRecipient?.userId == member.userId,
                            onClick = { selectedRecipient = member },
                            label = { Text(member.displayName) },
                            leadingIcon = { AvatarView(avatarKey = member.avatarKey, size = 22.dp) }
                        )
                    }
                }
            }

            Text("اختر الهدية:", style = MaterialTheme.typography.labelLarge)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GiftCatalogItem.entries.chunked(3).forEach { rowGifts ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowGifts.forEach { gift ->
                            val selected = selectedGift == gift
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { selectedGift = gift }
                                    .testTag("room_gift_${gift.key}"),
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else NavyElevated,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) GoldBright else MaterialTheme.colorScheme.outline
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(gift.emoji, fontSize = 26.sp)
                                    Text(gift.arabicName, style = MaterialTheme.typography.labelMedium)
                                    Text(
                                        text = "${formatGems(gift.priceGems)} 💎",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = GoldBright,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val canAfford = account.gems >= selectedGift.priceGems
            GoldPrimaryButton(
                text = if (!canAfford)
                    "رصيد الجواهر غير كافٍ (${formatGems(selectedGift.priceGems)})"
                else
                    "إرسال ${selectedGift.emoji} ${selectedGift.arabicName}",
                enabled = canAfford && selectedRecipient != null,
                testTag = "confirm_send_gift_button",
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val target = selectedRecipient ?: return@GoldPrimaryButton
                    onSendGift(target.userId, target.displayName, selectedGift)
                }
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomMembersSheet(
    room: ChatRoom,
    currentAccount: UserAccount,
    members: List<RoomMember>,
    canModerate: Boolean,
    onDismiss: () -> Unit,
    onKick: (RoomMember) -> Unit,
    onBan: (RoomMember) -> Unit,
    onToggleMute: (RoomMember) -> Unit,
    onToggleMod: (RoomMember) -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "المتواجدون في الغرفة (${members.size})",
                style = MaterialTheme.typography.titleLarge,
                color = GoldBright
            )
            LazyColumn(
                modifier = Modifier.heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(members, key = { it.userId }) { member ->
                    val isTargetOwner = member.role == UserRole.OWNER.name
                    val isRoomMod = member.userId in room.moderatorIds || member.userId == room.creatorId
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
                                AvatarView(avatarKey = member.avatarKey, size = 40.dp, online = true)
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(member.displayName, style = MaterialTheme.typography.titleSmall)
                                        RoleBadge(UserRole.fromRaw(member.role))
                                    }
                                    Text(
                                        text = when {
                                            member.userId == room.creatorId -> "صاحب الغرفة"
                                            isRoomMod -> "مشرف الغرفة"
                                            member.muted -> "مكتوم في الغرفة"
                                            else -> "عضو"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (member.muted) RubyAlert else GoldRoyal
                                    )
                                }
                            }
                            if (canModerate && member.userId != currentAccount.userId && !isTargetOwner) {
                                Row {
                                    IconButton(onClick = { onToggleMute(member) }) {
                                        Icon(
                                            if (member.muted) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
                                            contentDescription = "كتم أو فك كتم",
                                            tint = GoldBright
                                        )
                                    }
                                    if (currentAccount.parsedRole == UserRole.OWNER || room.creatorId == currentAccount.userId) {
                                        IconButton(onClick = { onToggleMod(member) }) {
                                            Icon(
                                                Icons.Filled.Shield,
                                                contentDescription = "ترقية مشرف غرفة",
                                                tint = if (isRoomMod) GoldBright else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    IconButton(onClick = { onKick(member) }) {
                                        Icon(Icons.Filled.PersonRemove, contentDescription = "طرد", tint = RubyAlert)
                                    }
                                    IconButton(onClick = { onBan(member) }) {
                                        Icon(Icons.Filled.Block, contentDescription = "حظر", tint = RubyAlert)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomSettingsSheet(
    room: ChatRoom,
    isOwnerOrCreator: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, desc: String, coverKey: String, micsLocked: Boolean, locked: Boolean) -> Unit,
    onCloseOrDelete: (deletePermanently: Boolean) -> Unit
) {
    var name by remember(room.id) { mutableStateOf(room.name) }
    var description by remember(room.id) { mutableStateOf(room.description) }
    var coverKey by remember(room.id) { mutableStateOf(room.coverKey) }
    var micsLocked by remember(room.id) { mutableStateOf(room.micsLocked) }
    var roomLocked by remember(room.id) { mutableStateOf(room.locked) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("إعدادات الغرفة وإدارتها", style = MaterialTheme.typography.titleLarge, color = GoldBright)
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("اسم الغرفة") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("وصف الغرفة") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RoomCoverPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = coverKey == preset.key,
                        onClick = { coverKey = preset.key },
                        label = { Text(preset.arabicName, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("قفل المايكات أمام الأعضاء")
                Switch(checked = micsLocked, onCheckedChange = { micsLocked = it })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("قفل دخول الغرفة")
                Switch(checked = roomLocked, onCheckedChange = { roomLocked = it })
            }

            GoldPrimaryButton(
                text = "حفظ التعديلات",
                modifier = Modifier.fillMaxWidth(),
                onClick = { onSave(name, description, coverKey, micsLocked, roomLocked) }
            )
            if (isOwnerOrCreator) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onCloseOrDelete(false) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("إغلاق الغرفة")
                    }
                    OutlinedButton(
                        onClick = { onCloseOrDelete(true) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RubyAlert)
                    ) {
                        Text("حذف نهائي")
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

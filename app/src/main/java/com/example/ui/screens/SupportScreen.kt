package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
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
import com.example.ui.theme.SilverMuted

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupportScreen(
    account: UserAccount,
    tickets: List<SupportTicket>,
    selectedReplies: List<SupportReply>,
    isBusy: Boolean,
    onSelectTicket: (String?) -> Unit,
    onCreateTicket: (subject: String, description: String) -> Unit,
    onSendReply: (ticket: SupportTicket, message: String, fromAdmin: Boolean) -> Unit,
    onBack: () -> Unit
) {
    var activeTicket by remember { mutableStateOf<SupportTicket?>(null) }
    var showNewDialog by remember { mutableStateOf(false) }
    var replyText by remember { mutableStateOf("") }

    BackHandler {
        if (activeTicket != null) {
            activeTicket = null
            onSelectTicket(null)
        } else {
            onBack()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = activeTicket?.subject ?: "الدعم الفني",
                        color = GoldBright
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (activeTicket != null) {
                                activeTicket = null
                                onSelectTicket(null)
                            } else {
                                onBack()
                            }
                        },
                        modifier = Modifier.testTag("support_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                }
            )
        },
        floatingActionButton = {
            if (activeTicket == null) {
                ExtendedFloatingActionButton(
                    onClick = { showNewDialog = true },
                    containerColor = GoldRoyal,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("new_support_ticket_fab"),
                    icon = { Icon(Icons.Filled.AddComment, contentDescription = null) },
                    text = { Text("تذكرة جديدة") }
                )
            }
        }
    ) { padding ->
        val currentTicket = activeTicket
        if (currentTicket == null) {
            if (tickets.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    EmptyStateView(
                        icon = Icons.Filled.SupportAgent,
                        title = "صندوق الدعم الفني فارغ",
                        subtitle = "أرسل رسالتك أو وصف مشكلتك إلى الإدارة وسنرد عليك في أسرع وقت."
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 88.dp)
                ) {
                    items(tickets, key = { it.id }) { ticket ->
                        LuxuryCard(
                            highlightGold = ticket.status == "REPLIED",
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(ticket.subject, style = MaterialTheme.typography.titleMedium, color = GoldBright)
                                    AssistChip(
                                        onClick = {},
                                        label = {
                                            Text(
                                                when (ticket.status) {
                                                    "REPLIED" -> "تم الرد"
                                                    "CLOSED" -> "مغلقة"
                                                    else -> "قيد المراجعة"
                                                },
                                                color = if (ticket.status == "REPLIED") EmeraldOnline else GoldRoyal
                                            )
                                        }
                                    )
                                }
                                Text(ticket.description, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                                if (ticket.lastReplyText.isNotBlank()) {
                                    Text(
                                        text = "آخر رد: ${ticket.lastReplyText}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = EmeraldOnline,
                                        maxLines = 1
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(formatBaghdadDateTime(ticket.updatedAt), style = MaterialTheme.typography.labelSmall, color = SilverMuted)
                                    TextButton(
                                        onClick = {
                                            activeTicket = ticket
                                            onSelectTicket(ticket.id)
                                        },
                                        modifier = Modifier.testTag("open_ticket_${ticket.id}")
                                    ) {
                                        Text("فتح المحادثة", color = GoldRoyal)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)
            ) {
                LuxuryCard(highlightGold = true, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Text("وصف المشكلة (${currentTicket.userName})", style = MaterialTheme.typography.labelMedium, color = GoldBright)
                    Spacer(Modifier.height(4.dp))
                    Text(currentTicket.description, style = MaterialTheme.typography.bodyMedium)
                }
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    items(selectedReplies, key = { it.id }) { reply ->
                        LuxuryCard(
                            highlightGold = reply.fromAdmin,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (reply.fromAdmin) "الإدارة • ${reply.senderName}" else reply.senderName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (reply.fromAdmin) GoldBright else EmeraldOnline
                                )
                                Text(formatBaghdadTime(reply.createdAt), style = MaterialTheme.typography.labelSmall, color = SilverMuted)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(reply.message, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = replyText,
                        onValueChange = { replyText = it },
                        placeholder = { Text("اكتب ردك...") },
                        modifier = Modifier.weight(1f).testTag("support_reply_input"),
                        shape = RoundedCornerShape(18.dp)
                    )
                    FilledIconButton(
                        onClick = {
                            val msg = replyText.trim()
                            if (msg.isNotEmpty()) {
                                val isAdmin = account.parsedRole == UserRole.OWNER || account.parsedRole == UserRole.MODERATOR
                                onSendReply(currentTicket, msg, isAdmin)
                                replyText = ""
                            }
                        },
                        enabled = replyText.isNotBlank() && !isBusy,
                        modifier = Modifier.size(48.dp).testTag("support_send_reply_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "إرسال")
                    }
                }
            }
        }
    }

    if (showNewDialog) {
        var subject by remember { mutableStateOf("") }
        var description by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewDialog = false },
            title = { Text("إرسال رسالة إلى الدعم الفني", color = GoldBright) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it },
                        label = { Text("عنوان المشكلة") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("ticket_subject_input")
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("وصف المشكلة بالتفصيل") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("ticket_desc_input")
                    )
                }
            },
            confirmButton = {
                GoldPrimaryButton(
                    text = "إرسال",
                    loading = isBusy,
                    enabled = subject.trim().length >= 2 && description.trim().length >= 3,
                    testTag = "submit_ticket_button",
                    onClick = {
                        onCreateTicket(subject, description)
                        showNewDialog = false
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { showNewDialog = false }) { Text("إلغاء") }
            }
        )
    }
}

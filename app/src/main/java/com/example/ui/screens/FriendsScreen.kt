package com.example.ui.screens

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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.*
import com.example.ui.components.*
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldRoyal
import com.example.ui.theme.RubyAlert

@Composable
fun FriendsScreen(
    currentUserId: String,
    friends: List<FriendLink>,
    publicProfiles: List<PublicProfile>,
    onAddFriend: (PublicProfile) -> Unit,
    onRemoveFriend: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedTab by remember { mutableIntStateOf(0) }
    val friendUidSet = remember(friends) { friends.map { it.friendUid }.toSet() }
    val profileByUid = remember(publicProfiles) { publicProfiles.associateBy { it.userId } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Text("الأصدقاء والمجتمع", style = MaterialTheme.typography.headlineSmall, color = GoldBright)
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
                text = { Text("اكتشف الأعضاء") }
            )
        }
        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("ابحث بالاسم أو المعرّف...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "بحث") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().testTag("friends_search_input")
        )
        Spacer(Modifier.height(12.dp))

        if (selectedTab == 0) {
            val filteredFriends = remember(friends, searchQuery) {
                val q = searchQuery.trim()
                if (q.isEmpty()) friends
                else friends.filter {
                    it.friendName.contains(q, ignoreCase = true) || it.friendUsername.contains(q, ignoreCase = true)
                }
            }
            if (filteredFriends.isEmpty()) {
                LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                    EmptyStateView(
                        icon = Icons.Filled.PeopleOutline,
                        title = "قائمة الأصدقاء فارغة",
                        subtitle = "انتقل إلى تبويب اكتشف الأعضاء لإضافة أصدقاء جدد ومتابعة حالة اتصالهم."
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(filteredFriends, key = { it.friendUid }) { friend ->
                        val liveProfile = profileByUid[friend.friendUid]
                        val isOnline = liveProfile?.online ?: false
                        LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    AvatarView(
                                        avatarKey = liveProfile?.avatarKey ?: friend.friendAvatarKey,
                                        avatarUrl = liveProfile?.avatarUrl ?: "",
                                        size = 46.dp,
                                        online = isOnline
                                    )
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(liveProfile?.displayName ?: friend.friendName, style = MaterialTheme.typography.titleMedium)
                                            liveProfile?.let { RoleBadge(it.parsedRole) }
                                        }
                                        Text(
                                            text = "@${friend.friendUsername} • ${if (isOnline) "متصل الآن" else "غير متصل"}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isOnline) EmeraldOnline else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onRemoveFriend(friend.friendUid) },
                                    modifier = Modifier.testTag("remove_friend_${friend.friendUid}")
                                ) {
                                    Icon(Icons.Filled.PersonRemove, contentDescription = "إزالة صديق", tint = RubyAlert)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val others = remember(publicProfiles, searchQuery, currentUserId) {
                val q = searchQuery.trim()
                publicProfiles.filter { it.userId != currentUserId }.filter {
                    q.isEmpty() || it.displayName.contains(q, ignoreCase = true) || it.username.contains(q, ignoreCase = true)
                }
            }
            if (others.isEmpty()) {
                LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                    EmptyStateView(
                        icon = Icons.Filled.PersonSearch,
                        title = "لا يوجد أعضاء مطابقون",
                        subtitle = "جرب البحث باسم آخر."
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(others, key = { it.userId }) { profile ->
                        val isFriend = profile.userId in friendUidSet
                        LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    AvatarView(
                                        avatarKey = profile.avatarKey,
                                        avatarUrl = profile.avatarUrl,
                                        size = 46.dp,
                                        online = profile.online,
                                        hasGoldRing = profile.parsedRole == UserRole.OWNER
                                    )
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(profile.displayName, style = MaterialTheme.typography.titleMedium)
                                            RoleBadge(profile.parsedRole)
                                        }
                                        Text(
                                            text = "@${profile.username} • ${if (profile.online) "متصل" else "غير متصل"}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (profile.online) EmeraldOnline else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (profile.bio.isNotBlank()) {
                                            Text(
                                                text = profile.bio,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                                if (isFriend) {
                                    AssistChip(
                                        onClick = { onRemoveFriend(profile.userId) },
                                        label = { Text("صديق ✓") }
                                    )
                                } else {
                                    FilledTonalButton(
                                        onClick = { onAddFriend(profile) },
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
                }
            }
        }
    }
}

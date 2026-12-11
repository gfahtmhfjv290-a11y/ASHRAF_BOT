package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class UserRole(val arabicLabel: String) {
    OWNER("المالك"),
    MODERATOR("مشرف عام"),
    USER("عضو");

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.name == raw } ?: USER
    }
}

enum class RoomRole(val arabicLabel: String) {
    OWNER("صاحب الغرفة"),
    MOD("مشرف"),
    MEMBER("عضو");

    companion object {
        fun fromRaw(raw: String?): RoomRole =
            entries.firstOrNull { it.name == raw } ?: MEMBER
    }
}

enum class GiftCatalogItem(
    val key: String,
    val arabicName: String,
    val emoji: String,
    val priceGems: Long,
    val descriptionAr: String
) {
    ROSE("ROSE", "الوردة", "🌹", 10L, "تحية رقيقة وبداية أنيقة"),
    HEART("HEART", "القلب", "❤️", 50L, "تعبير دافئ عن التقدير"),
    DIAMOND("DIAMOND", "الألماسة", "💎", 100L, "بريق فاخر للأصدقاء المميزين"),
    CROWN("CROWN", "التاج", "👑", 500L, "إهداء ملكي رفيع المستوى"),
    TROPHY("TROPHY", "الكأس", "🏆", 1000L, "تكريم الأبطال ونجوم المجلس"),
    CAR("CAR", "السيارة", "🚗", 5000L, "أفخم هدية استعراضية في الغرفة");

    companion object {
        fun fromKey(key: String?): GiftCatalogItem =
            entries.firstOrNull { it.key == key } ?: ROSE
    }
}

enum class AvatarPreset(val key: String, val label: String, val emoji: String) {
    CROWN_GOLD("crown_gold", "التاج الذهبي", "👑"),
    FALCON("falcon", "الصقر", "🦅"),
    CRESCENT("crescent", "الهلال", "🌙"),
    DIAMOND("diamond", "الألماسة", "💎"),
    LION("lion", "الأسد", "🦁"),
    STAR("star", "النجم", "⭐")
}

enum class RoomCoverPreset(val key: String, val arabicName: String) {
    MAJLIS("majlis", "المجلس الملكي"),
    VIP("vip", "صالة VIP"),
    BAGHDAD_NIGHT("baghdad_night", "ليالي بغداد")
}

enum class RoomMusicPreset(
    val key: String,
    val titleAr: String,
    val subtitleAr: String,
    val baseFreqHz: Double
) {
    BAGHDAD_CALM("baghdad_calm", "أوتار بغداد الهادئة", "مقام هادئ وأجواء دافئة", 220.0),
    ROYAL_MAJLIS("royal_majlis", "موسيقى المجلس الملكي", "إيقاع عربي فخم للمجالس", 261.63),
    NIGHT_LOUNGE("night_lounge", "ليالي الفخامة", "ألحان ليلية هادئة للدردشة", 196.0);

    companion object {
        fun fromKey(key: String?): RoomMusicPreset? =
            entries.firstOrNull { it.key == key }
    }
}

enum class ProfileBgPreset(val key: String, val arabicName: String, val subtitleAr: String) {
    ROYAL_NAVY_GOLD("royal_navy_gold", "الشعار الملكي الذهبي", "كحلي عميق مع زخارف ذهبية"),
    NAVY_GEOMETRIC("navy_geometric", "هندسة النخبة", "تدرج كحلي مع خطوط ذهبية"),
    MAJLIS_HALL("majlis_hall", "قاعة المجلس", "فخامة عربية أصيلة"),
    VIP_PALACE("vip_palace", "جناح VIP", "إضاءة ذهبية فاخرة"),
    BAGHDAD_NIGHTS("baghdad_nights", "ليالي بغداد", "أجواء ليلية ساحرة");

    companion object {
        fun fromKey(key: String?): ProfileBgPreset =
            entries.firstOrNull { it.key == key } ?: ROYAL_NAVY_GOLD
    }
}

data class UserBadge(
    val id: String,
    val emoji: String,
    val titleAr: String,
    val descriptionAr: String,
    val unlocked: Boolean,
    val tierLabel: String
)

fun computeUserBadges(
    account: UserAccount,
    receivedGifts: List<ReceivedGift>,
    friendsCount: Int
): List<UserBadge> {
    val totalGiftValue = receivedGifts.sumOf { it.cost }
    return listOf(
        UserBadge(
            id = "founder_owner",
            emoji = "👑",
            titleAr = "وسام المالك المؤسس",
            descriptionAr = "الوسام السيادي الأعلى لمالك ASHRAF CHAT",
            unlocked = account.parsedRole == UserRole.OWNER,
            tierLabel = if (account.parsedRole == UserRole.OWNER) "سيادي" else "حصري للمالك"
        ),
        UserBadge(
            id = "trusted_mod",
            emoji = "🛡️",
            titleAr = "وسام القيادة والإشراف",
            descriptionAr = "يُمنح للمالك والمشرفين المعتمدين في المجتمع",
            unlocked = account.parsedRole == UserRole.OWNER || account.parsedRole == UserRole.MODERATOR,
            tierLabel = if (account.parsedRole != UserRole.USER) "مفعّل" else "إداري"
        ),
        UserBadge(
            id = "vip_wealth",
            emoji = "💎",
            titleAr = "ثري النخبة",
            descriptionAr = "الوصول إلى 50,000 جوهرة أو أكثر في الرصيد أو الأرباح",
            unlocked = account.gems >= 50_000L || account.totalGemsEarned >= 50_000L,
            tierLabel = if (account.totalGemsEarned >= 100_000L) "ماسي" else "ذهبي"
        ),
        UserBadge(
            id = "gift_star",
            emoji = "🏆",
            titleAr = "نجم الغرف والهدايا",
            descriptionAr = "تلقي هدية فاخرة واحدة على الأقل داخل الغرف",
            unlocked = receivedGifts.isNotEmpty(),
            tierLabel = when {
                receivedGifts.size >= 10 || totalGiftValue >= 5000L -> "أسطوري"
                receivedGifts.size >= 3 -> "متألق"
                receivedGifts.isNotEmpty() -> "مكتسب"
                else -> "0 هدايا"
            }
        ),
        UserBadge(
            id = "generous_giver",
            emoji = "🚗",
            titleAr = "كريم العطاء",
            descriptionAr = "إرسال هدايا أو إنشاء غرف بقيمة 100 جوهرة فأكثر",
            unlocked = account.totalGemsSpent >= 100L,
            tierLabel = if (account.totalGemsSpent >= 50_000L) "ملكي" else "سخي"
        ),
        UserBadge(
            id = "social_circle",
            emoji = "🤝",
            titleAr = "محبوب المجتمع",
            descriptionAr = "إضافة صديق واحد أو أكثر إلى قائمة الأصدقاء",
            unlocked = friendsCount >= 1,
            tierLabel = if (friendsCount >= 5) "شعبية عالية" else "$friendsCount أصدقاء"
        ),
        UserBadge(
            id = "daily_loyal",
            emoji = "🌙",
            titleAr = "حضور بغداد اليومي",
            descriptionAr = "استلام المكافأة اليومية بتوقيت بغداد",
            unlocked = account.lastClaimDayIndex > 0L,
            tierLabel = if (account.lastClaimDayIndex > 0L) "نشط" else "بانتظار المطالبة"
        )
    )
}

@Keep
@IgnoreExtraProperties
data class UserAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val username: String = "",
    val bio: String = "",
    val avatarKey: String = AvatarPreset.CROWN_GOLD.key,
    val avatarUrl: String = "",
    val profileBgKey: String = ProfileBgPreset.ROYAL_NAVY_GOLD.key,
    val profileBgUrl: String = "",
    val fcmToken: String = "",
    val role: String = UserRole.USER.name,
    val banned: Boolean = false,
    val online: Boolean = true,
    val gems: Long = 0L,
    val totalGemsEarned: Long = 0L,
    val totalGemsSpent: Long = 0L,
    val lastClaimDayIndex: Long = 0L,
    @ServerTimestamp val lastClaimAt: Timestamp? = null,
    val notifyMessages: Boolean = true,
    val notifyGifts: Boolean = true,
    val notifyRewards: Boolean = true,
    val notifySupport: Boolean = true,
    val notifyAnnouncements: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedRole: UserRole get() = UserRole.fromRaw(role)
}

@Keep
@IgnoreExtraProperties
data class PublicProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val username: String = "",
    val bio: String = "",
    val avatarKey: String = AvatarPreset.CROWN_GOLD.key,
    val avatarUrl: String = "",
    val profileBgKey: String = ProfileBgPreset.ROYAL_NAVY_GOLD.key,
    val profileBgUrl: String = "",
    val role: String = UserRole.USER.name,
    val online: Boolean = false,
    val banned: Boolean = false,
    val discoverable: Boolean = true,
    val giftsReceivedCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedRole: UserRole get() = UserRole.fromRaw(role)
}

@Keep
@IgnoreExtraProperties
data class GemTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val txType: String = "DAILY_REWARD",
    val amount: Long = 0L,
    val title: String = "",
    val relatedUserId: String = "",
    val relatedRoomId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ReceivedGift(
    @DocumentId val id: String = "",
    val recipientId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val roomId: String = "",
    val roomName: String = "",
    val giftKey: String = GiftCatalogItem.ROSE.key,
    val giftName: String = GiftCatalogItem.ROSE.arabicName,
    val cost: Long = 10L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FriendLink(
    @DocumentId val id: String = "",
    val userId: String = "",
    val friendUid: String = "",
    val friendName: String = "",
    val friendUsername: String = "",
    val friendAvatarKey: String = AvatarPreset.CROWN_GOLD.key,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val notifType: String = "ANNOUNCEMENT",
    val title: String = "",
    val body: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatRoom(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val coverKey: String = RoomCoverPreset.MAJLIS.key,
    val coverUrl: String = "",
    val creatorId: String = "",
    val creatorName: String = "",
    val active: Boolean = true,
    val locked: Boolean = false,
    val micsLocked: Boolean = false,
    val memberCount: Long = 0L,
    val moderatorIds: List<String> = emptyList(),
    val bannedUserIds: List<String> = emptyList(),
    val mutedUserIds: List<String> = emptyList(),
    val pinnedMessageText: String = "",
    val pinnedMessageSender: String = "",
    val roomAnnouncement: String = "",
    val roomAnnouncementAuthor: String = "",
    val musicTitle: String = "",
    val musicPlaying: Boolean = false,
    val musicStarterName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RoomMessage(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderAvatarKey: String = AvatarPreset.CROWN_GOLD.key,
    val senderRole: String = UserRole.USER.name,
    val msgType: String = "TEXT",
    val text: String = "",
    val giftKey: String = "",
    val recipientName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RoomMember(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val userId: String = "",
    val displayName: String = "",
    val avatarKey: String = AvatarPreset.CROWN_GOLD.key,
    val role: String = UserRole.USER.name,
    val roomRole: String = RoomRole.MEMBER.name,
    val muted: Boolean = false,
    @ServerTimestamp val joinedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MicSeat(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val seatIndex: Int = 0,
    val occupantUid: String = "",
    val occupantName: String = "",
    val occupantAvatarKey: String = AvatarPreset.CROWN_GOLD.key,
    val micMuted: Boolean = false,
    val adminMuted: Boolean = false,
    val speaking: Boolean = false,
    val locked: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WebRtcSignal(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val fromUid: String = "",
    val toUid: String = "",
    val signalType: String = "OFFER",
    val sdpOrCandidate: String = "",
    val sdpMid: String = "",
    val sdpMLineIndex: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SupportTicket(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userName: String = "",
    val subject: String = "",
    val description: String = "",
    val status: String = "OPEN",
    val lastReplyText: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SupportReply(
    @DocumentId val id: String = "",
    val ticketId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val fromAdmin: Boolean = false,
    val message: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Announcement(
    @DocumentId val id: String = "",
    val title: String = "",
    val body: String = "",
    val authorUid: String = "",
    val published: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppConfig(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val roomCreationCost: Long = 50_000L,
    val ownerDailyReward: Long = 100_000L,
    val userDailyReward: Long = 300L,
    val maintenanceMode: Boolean = false,
    val publicConfig: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

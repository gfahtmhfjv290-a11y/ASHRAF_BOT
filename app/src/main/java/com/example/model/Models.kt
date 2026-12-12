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

enum class GiftCurrency { POINTS, GEMS }

enum class GiftMotionType { FLOAT, FLY_BIRD, DRIVE_CAR, BURST }

enum class GiftCatalogItem(
    val key: String,
    val arabicName: String,
    val emoji: String,
    val price: Long,
    val currency: GiftCurrency,
    val descriptionAr: String,
    val motionType: GiftMotionType = GiftMotionType.FLOAT,
    val isGlobalBroadcast: Boolean = false
) {
    // Points Gifts (Requested: valuable animated gifts like Car, Bird, Falcon sent with Points + global room broadcast)
    BOUQUET("BOUQUET", "باقة ورد وردية", "💐", 300L, GiftCurrency.POINTS, "باقة زهور أرجوانية ناعمة", GiftMotionType.FLOAT, false),
    DOVE_BIRD("DOVE_BIRD", "الطائر الساحر", "🕊️", 800L, GiftCurrency.POINTS, "يطير في الغرفة ويظهر للجميع", GiftMotionType.FLY_BIRD, true),
    PURPLE_GEM("PURPLE_GEM", "ماسة البنفسج", "🔮", 1500L, GiftCurrency.POINTS, "بريق أرجواني ساحر", GiftMotionType.BURST, false),
    FALCON("FALCON", "الصقر الملكي", "🦅", 2500L, GiftCurrency.POINTS, "صقر يحلّق في كل الغرف", GiftMotionType.FLY_BIRD, true),
    SUPER_CAR("SUPER_CAR", "السيارة الفاخرة", "🏎️", 5000L, GiftCurrency.POINTS, "سيارة سباق تتحرك وتظهر بكل الغرف", GiftMotionType.DRIVE_CAR, true),
    ROYAL_CASTLE("ROYAL_CASTLE", "القصر البنفسجي", "🏰", 10000L, GiftCurrency.POINTS, "أفخم قصر إهداء عبر كل الغرف", GiftMotionType.BURST, true),

    // Gems Gifts (Classic & VIP Gems Gifts)
    ROSE("ROSE", "الوردة", "🌹", 10L, GiftCurrency.GEMS, "تحية رقيقة وبداية أنيقة", GiftMotionType.FLOAT, false),
    HEART("HEART", "القلب", "❤️", 50L, GiftCurrency.GEMS, "تعبير دافئ عن التقدير", GiftMotionType.FLOAT, false),
    DIAMOND("DIAMOND", "الألماسة", "💎", 100L, GiftCurrency.GEMS, "بريق فاخر للأصدقاء المميزين", GiftMotionType.BURST, false),
    CROWN("CROWN", "التاج", "👑", 500L, GiftCurrency.GEMS, "إهداء ملكي رفيع المستوى", GiftMotionType.BURST, true),
    TROPHY("TROPHY", "الكأس", "🏆", 1000L, GiftCurrency.GEMS, "تكريم الأبطال ونجوم المجلس", GiftMotionType.BURST, true),
    CAR("CAR", "سيارة VIP", "🚗", 5000L, GiftCurrency.GEMS, "سيارة ذهبية عابرة للغرف", GiftMotionType.DRIVE_CAR, true);

    companion object {
        fun fromKey(key: String?): GiftCatalogItem =
            entries.firstOrNull { it.key == key } ?: BOUQUET
    }
}

enum class AvatarPreset(val key: String, val label: String, val emoji: String) {
    CROWN_GOLD("crown_gold", "التاج الملكي", "👑"),
    ROSE_PURPLE("rose_purple", "الوردة البنفسجية", "🪻"),
    FALCON("falcon", "الصقر", "🦅"),
    BUTTERFLY("butterfly", "الفراشة", "🦋"),
    DIAMOND("diamond", "الألماسة", "💎"),
    PINK_HEART("pink_heart", "القلب الوردي", "💖")
}

enum class AvatarFramePreset(val key: String, val arabicName: String, val emoji: String) {
    PURPLE_ROSES("purple_roses", "إطار الورود البنفسجية", "🪻"),
    PINK_BLOSSOM("pink_blossom", "إطار الزهر الوردي", "🌸"),
    ROYAL_CROWN("royal_crown", "الإطار الملكي الذهبي", "👑"),
    NEON_HEART("neon_heart", "إطار النيون الوردي", "💖"),
    NONE("none", "بدون إطار", "⭕");

    companion object {
        fun fromKey(key: String?): AvatarFramePreset =
            entries.firstOrNull { it.key == key } ?: PURPLE_ROSES
    }
}

enum class NameColorPreset(val key: String, val arabicName: String, val colorHex: Long) {
    PINK("pink", "وردي ساحر", 0xFFF472B6),
    PURPLE("purple", "بنفسجي ملكي", 0xFFC084FC),
    GOLD("gold", "ذهبي لامع", 0xFFFFE082),
    CYAN("cyan", "أزرق سماوي", 0xFF67E8F9),
    ROSE("rose", "أحمر قرمزي", 0xFFFB7185),
    WHITE("white", "أبيض نقي", 0xFFFAF5FF);

    companion object {
        fun fromKey(key: String?): NameColorPreset =
            entries.firstOrNull { it.key == key } ?: PINK
    }
}

enum class RoomCoverPreset(val key: String, val arabicName: String) {
    ROSES_GARDEN("roses_garden", "الورود الزرقاء"),
    VIOLET_PRINCESS("violet_princess", "إشراقة الياقوت"),
    PINK_PETALS("pink_petals", "شعار الديوان الأزرق"),
    MAJLIS("majlis", "المجلس الملكي"),
    VIP("vip", "صالة VIP"),
    BAGHDAD_NIGHT("baghdad_night", "ليالي السهر");

    companion object {
        fun fromKey(key: String?): RoomCoverPreset =
            entries.firstOrNull { it.key == key } ?: ROSES_GARDEN
    }
}

enum class RoomMusicPreset(
    val key: String,
    val titleAr: String,
    val subtitleAr: String,
    val baseFreqHz: Double
) {
    VIOLET_CHILL("violet_chill", "نغمات ديوان الهادئة", "موسيقى زرقاء هادئة للغرف", 246.94),
    BAGHDAD_CALM("baghdad_calm", "أوتار بغداد الهادئة", "مقام هادئ وأجواء دافئة", 220.0),
    ROYAL_MAJLIS("royal_majlis", "موسيقى المجلس الملكي", "إيقاع عربي فخم للمجالس", 261.63),
    NIGHT_LOUNGE("night_lounge", "ليالي الفخامة", "ألحان ليلية هادئة للدردشة", 196.0);

    companion object {
        fun fromKey(key: String?): RoomMusicPreset? =
            entries.firstOrNull { it.key == key }
    }
}

enum class ProfileBgPreset(val key: String, val arabicName: String, val subtitleAr: String) {
    VIOLET_ROSES("violet_roses", "الورود الزرقاء", "زهور زرقاء لامعة وذهب ملكي"),
    VIOLET_BEAUTY("violet_beauty", "إشراقة الياقوت", "أمواج زرقاء متألقة مع أضواء سماوية"),
    ROYAL_NAVY_GOLD("royal_navy_gold", "الشعار الأزرق الملكي", "أزرق ملكي عميق مع تاج الألماس"),
    NAVY_GEOMETRIC("navy_geometric", "هندسة الديوان", "تدرج أزرق ملكي مع خطوط ذهبية"),
    VIP_PALACE("vip_palace", "جناح VIP", "إضاءة احتفالية فاخرة"),
    BAGHDAD_NIGHTS("baghdad_nights", "ليالي السهر", "أجواء ليلية ساحرة");

    companion object {
        fun fromKey(key: String?): ProfileBgPreset =
            entries.firstOrNull { it.key == key } ?: VIOLET_ROSES
    }
}

data class RouletteTier(
    val entryPoints: Long,
    val winnerPrizePoints: Long,
    val labelAr: String
)

object RouletteCatalog {
    val tiers = listOf(
        RouletteTier(1_000L, 3_600L, "جولة 1,000 ← ربح 3,600"),
        RouletteTier(2_000L, 8_000L, "جولة 2,000 ← ربح 8,000"),
        RouletteTier(3_000L, 10_800L, "جولة 3,000 ← ربح 10,800"),
        RouletteTier(10_000L, 36_000L, "جولة 10,000 ← ربح 36,000"),
        RouletteTier(50_000L, 100_000L, "جولة 50,000 ← ربح 100,000")
    )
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
            descriptionAr = "كود #1 السيادي الحصري لمالك ديوان الأصدقاء",
            unlocked = account.parsedRole == UserRole.OWNER,
            tierLabel = if (account.parsedRole == UserRole.OWNER) "سيادي #1" else "حصري للمالك"
        ),
        UserBadge(
            id = "trusted_mod",
            emoji = "🛡️",
            titleAr = "وسام القيادة والإشراف",
            descriptionAr = "يُمنح للمالك والمشرفين المعتمدين",
            unlocked = account.parsedRole == UserRole.OWNER || account.parsedRole == UserRole.MODERATOR,
            tierLabel = if (account.parsedRole != UserRole.USER) "مفعّل" else "إداري"
        ),
        UserBadge(
            id = "vip_wealth",
            emoji = "💎",
            titleAr = "ثري النخبة",
            descriptionAr = "الوصول إلى 50,000 نقطة أو جوهرة",
            unlocked = account.gems >= 50_000L || account.points >= 50_000L,
            tierLabel = if (account.totalPointsEarned >= 100_000L) "ماسي" else "بنفسجي"
        ),
        UserBadge(
            id = "gift_star",
            emoji = "🏆",
            titleAr = "نجم الغرف والهدايا",
            descriptionAr = "تلقي هدية فاخرة داخل الغرف",
            unlocked = receivedGifts.isNotEmpty(),
            tierLabel = when {
                receivedGifts.size >= 10 || totalGiftValue >= 5000L -> "أسطوري"
                receivedGifts.size >= 3 -> "متألق"
                receivedGifts.isNotEmpty() -> "مكتسب"
                else -> "0 هدايا"
            }
        ),
        UserBadge(
            id = "social_circle",
            emoji = "🤝",
            titleAr = "محبوب المجتمع",
            descriptionAr = "إضافة صديق واحد أو أكثر",
            unlocked = friendsCount >= 1,
            tierLabel = if (friendsCount >= 5) "شعبية عالية" else "$friendsCount أصدقاء"
        ),
        UserBadge(
            id = "daily_loyal",
            emoji = "🪻",
            titleAr = "حضور ديوان الأصدقاء اليومي",
            descriptionAr = "استلام مكافأة النقاط والجواهر اليومية",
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
    val phoneNumber: String = "",
    val countryCode: String = "+964",
    val referralCode: String = "",
    val referredByCode: String = "",
    val passwordHash: String = "",
    val registrationCompleted: Boolean = false,
    val displayName: String = "",
    val username: String = "",
    val bio: String = "",
    val avatarKey: String = AvatarPreset.CROWN_GOLD.key,
    val avatarUrl: String = "",
    val avatarFrameKey: String = AvatarFramePreset.PURPLE_ROSES.key,
    val nameColorKey: String = NameColorPreset.PINK.key,
    val profileBgKey: String = ProfileBgPreset.VIOLET_ROSES.key,
    val profileBgUrl: String = "",
    val fcmToken: String = "",
    val role: String = UserRole.USER.name,
    val banned: Boolean = false,
    val online: Boolean = true,
    val gems: Long = 0L,
    val totalGemsEarned: Long = 0L,
    val totalGemsSpent: Long = 0L,
    val points: Long = 0L,
    val totalPointsEarned: Long = 0L,
    val totalPointsSpent: Long = 0L,
    val lastClaimDayIndex: Long = 0L,
    @ServerTimestamp val lastClaimAt: Timestamp? = null,
    val lastNameChangeAt: Timestamp? = null,
    val disableFriendRequests: Boolean = false,
    val hideProfileInfo: Boolean = false,
    val vibrationEnabled: Boolean = false,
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
    val referralCode: String = "",
    val displayName: String = "",
    val username: String = "",
    val bio: String = "",
    val avatarKey: String = AvatarPreset.CROWN_GOLD.key,
    val avatarUrl: String = "",
    val avatarFrameKey: String = AvatarFramePreset.PURPLE_ROSES.key,
    val nameColorKey: String = NameColorPreset.PINK.key,
    val profileBgKey: String = ProfileBgPreset.VIOLET_ROSES.key,
    val profileBgUrl: String = "",
    val role: String = UserRole.USER.name,
    val online: Boolean = false,
    val banned: Boolean = false,
    val discoverable: Boolean = true,
    val disableFriendRequests: Boolean = false,
    val hideProfileInfo: Boolean = false,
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
    val currency: String = GiftCurrency.GEMS.name,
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
    val currency: String = GiftCurrency.GEMS.name,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GlobalGiftEvent(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val recipientName: String = "",
    val roomId: String = "",
    val roomName: String = "",
    val giftKey: String = GiftCatalogItem.SUPER_CAR.key,
    val giftName: String = "",
    val cost: Long = 0L,
    val currency: String = GiftCurrency.POINTS.name,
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
    val friendReferralCode: String = "",
    val friendAvatarKey: String = AvatarPreset.CROWN_GOLD.key,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FriendRequest(
    @DocumentId val id: String = "",
    val fromUid: String = "",
    val toUid: String = "",
    val fromName: String = "",
    val fromUsername: String = "",
    val fromReferralCode: String = "",
    val fromAvatarKey: String = AvatarPreset.CROWN_GOLD.key,
    val fromAvatarUrl: String = "",
    val status: String = "PENDING", // PENDING, ACCEPTED, CONTACTED
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DirectMessage(
    @DocumentId val id: String = "",
    val threadId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val recipientId: String = "",
    val text: String = "",
    val imageUrl: String = "",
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
    val roomCode: String = "",
    val name: String = "",
    val description: String = "",
    val coverKey: String = RoomCoverPreset.ROSES_GARDEN.key,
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
    val roomOwnerEarnings: Long = 0L,
    val appOwnerProfit: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RouletteSlotEntry(
    val uid: String = "",
    val displayName: String = "",
    val avatarKey: String = AvatarPreset.CROWN_GOLD.key,
    val referralCode: String = ""
)

@Keep
@IgnoreExtraProperties
data class RoomRouletteState(
    @DocumentId val id: String = "current",
    val roomId: String = "",
    val roundId: Long = 1L,
    val status: String = "WAITING", // WAITING, FINISHED
    val entryPoints: Long = 1000L,
    val winnerPrizePoints: Long = 3600L,
    val participants: List<Map<String, Any>> = emptyList(),
    val winnerUid: String = "",
    val winnerName: String = "",
    val winnerPrizeClaimed: Boolean = false,
    val updatedByUid: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedParticipants(): List<RouletteSlotEntry> = participants.mapNotNull { map ->
        val uid = map["uid"] as? String ?: return@mapNotNull null
        RouletteSlotEntry(
            uid = uid,
            displayName = map["displayName"] as? String ?: "لاعب",
            avatarKey = map["avatarKey"] as? String ?: AvatarPreset.CROWN_GOLD.key,
            referralCode = map["referralCode"] as? String ?: ""
        )
    }
}

@Keep
@IgnoreExtraProperties
data class RoomMessage(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderAvatarKey: String = AvatarPreset.CROWN_GOLD.key,
    val senderRole: String = UserRole.USER.name,
    val senderNameColorKey: String = NameColorPreset.PINK.key,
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
    val referralCode: String = "",
    val avatarKey: String = AvatarPreset.CROWN_GOLD.key,
    val avatarUrl: String = "",
    val avatarFrameKey: String = AvatarFramePreset.PURPLE_ROSES.key,
    val nameColorKey: String = NameColorPreset.PINK.key,
    val role: String = UserRole.USER.name,
    val roomRole: String = RoomRole.MEMBER.name,
    val muted: Boolean = false,
    val hideProfileInfo: Boolean = false,
    val disableFriendRequests: Boolean = false,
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
    val occupantAvatarUrl: String = "",
    val occupantFrameKey: String = AvatarFramePreset.PURPLE_ROSES.key,
    val occupantNameColorKey: String = NameColorPreset.PINK.key,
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
    val userDailyReward: Long = 20_000L,
    val ownerDailyPointsReward: Long = 100_000L,
    val userDailyPointsReward: Long = 20_000L,
    val maintenanceMode: Boolean = false,
    val publicConfig: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

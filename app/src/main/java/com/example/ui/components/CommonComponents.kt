package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ProfileImageStorage
import com.example.model.*
import com.example.ui.theme.*
import com.google.firebase.Timestamp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

fun formatGems(amount: Long): String =
    NumberFormat.getNumberInstance(Locale.US).format(amount)

fun formatBaghdadTime(timestamp: Timestamp?): String {
    if (timestamp == null) return "الآن"
    val sdf = SimpleDateFormat("hh:mm a", Locale.forLanguageTag("ar"))
    sdf.timeZone = TimeZone.getTimeZone("Asia/Baghdad")
    return sdf.format(timestamp.toDate())
}

fun formatBaghdadDateTime(timestamp: Timestamp?): String {
    if (timestamp == null) return "الآن"
    val sdf = SimpleDateFormat("dd/MM hh:mm a", Locale.forLanguageTag("ar"))
    sdf.timeZone = TimeZone.getTimeZone("Asia/Baghdad")
    return sdf.format(timestamp.toDate())
}

fun nameColorFromKey(key: String): Color =
    Color(NameColorPreset.fromKey(key).colorHex)

@Composable
fun AvatarView(
    avatarKey: String,
    avatarUrl: String = "",
    size: Dp = 48.dp,
    online: Boolean? = null,
    hasGoldRing: Boolean = false,
    frameKey: String = AvatarFramePreset.PURPLE_ROSES.key,
    modifier: Modifier = Modifier
) {
    val preset = AvatarPreset.entries.firstOrNull { it.key == avatarKey } ?: AvatarPreset.CROWN_GOLD
    val frame = AvatarFramePreset.fromKey(frameKey)
    val ringColors = when {
        hasGoldRing || frame == AvatarFramePreset.ROYAL_CROWN -> listOf(GoldBright, GoldDeep, MagentaNeon)
        frame == AvatarFramePreset.PINK_BLOSSOM -> listOf(PinkBlossom, MagentaNeon, PinkSoft)
        frame == AvatarFramePreset.NEON_HEART -> listOf(MagentaNeon, CyanVoice, PinkBlossom)
        frame == AvatarFramePreset.PURPLE_ROSES -> listOf(VioletLight, MagentaNeon, GoldBright)
        else -> null
    }

    Box(modifier = modifier.size(size)) {
        val ringModifier = if (ringColors != null) {
            Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .border(width = 2.4.dp, brush = Brush.linearGradient(ringColors), shape = CircleShape)
                .padding(3.dp)
        } else {
            Modifier.fillMaxSize()
        }
        Box(
            modifier = ringModifier
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(ViolaElevated, ViolaSurface))),
            contentAlignment = Alignment.Center
        ) {
            val context = LocalContext.current
            val imageModel = remember(avatarUrl) { ProfileImageStorage.resolveCoilModel(context, avatarUrl) }
            var loadFailed by remember(avatarUrl) { mutableStateOf(false) }
            if (imageModel != null && !loadFailed) {
                AsyncImage(
                    model = imageModel,
                    contentDescription = "صورة المستخدم",
                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                    contentScale = ContentScale.Crop,
                    onError = { loadFailed = true }
                )
            } else {
                Text(text = preset.emoji, fontSize = (size.value * 0.42f).sp)
            }
        }
        if (frame != AvatarFramePreset.NONE && size >= 44.dp) {
            Text(
                text = frame.emoji,
                fontSize = (size.value * 0.24f).coerceAtLeast(11f).sp,
                modifier = Modifier.align(Alignment.TopStart).offset(x = (-2).dp, y = (-2).dp)
            )
        }
        if (online != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size((size.value * 0.26f).coerceAtLeast(10f).dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(if (online) EmeraldOnline else MaterialTheme.colorScheme.onSurfaceVariant)
            )
        }
    }
}

@Composable
fun RoleBadge(role: UserRole, modifier: Modifier = Modifier) {
    val (bg, fg, icon) = when (role) {
        UserRole.OWNER -> Triple(GoldRoyal.copy(alpha = 0.24f), GoldBright, Icons.Filled.WorkspacePremium)
        UserRole.MODERATOR -> Triple(MagentaNeon.copy(alpha = 0.22f), PinkBlossom, Icons.Filled.Shield)
        UserRole.USER -> return
    }
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = role.arabicLabel, tint = fg, modifier = Modifier.size(12.dp))
            Text(
                text = role.arabicLabel,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun GemChip(gems: Long, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, MagentaNeon.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(Icons.Filled.Diamond, contentDescription = "الجواهر", tint = GoldBright, modifier = Modifier.size(15.dp))
            Text(
                text = formatGems(gems),
                style = MaterialTheme.typography.labelMedium,
                color = GoldBright,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun PointsChip(points: Long, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = ViolaCardSurface,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, PinkBlossom.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(Icons.Filled.Stars, contentDescription = "النقاط", tint = PinkBlossom, modifier = Modifier.size(15.dp))
            Text(
                text = formatGems(points),
                style = MaterialTheme.typography.labelMedium,
                color = PinkBlossom,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun ReferralCodeChip(code: String, modifier: Modifier = Modifier) {
    if (code.isBlank()) return
    Surface(
        modifier = modifier,
        color = GoldSoft,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, GoldRoyal.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(Icons.Filled.QrCode2, contentDescription = "كود الإحالة", tint = GoldBright, modifier = Modifier.size(13.dp))
            Text(
                text = "#$code",
                style = MaterialTheme.typography.labelSmall,
                color = GoldBright,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

fun computeVipLevel(totalEarned: Long): Int = when {
    totalEarned >= 5_000_000L -> 10
    totalEarned >= 2_500_000L -> 9
    totalEarned >= 1_200_000L -> 8
    totalEarned >= 600_000L -> 7
    totalEarned >= 300_000L -> 6
    totalEarned >= 150_000L -> 5
    totalEarned >= 80_000L -> 4
    totalEarned >= 40_000L -> 3
    totalEarned >= 10_000L -> 2
    else -> 1
}

@Composable
fun VipLevelBadge(totalEarned: Long, modifier: Modifier = Modifier) {
    val vip = computeVipLevel(totalEarned)
    Surface(
        modifier = modifier,
        color = GoldDeep.copy(alpha = 0.28f),
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, GoldBright.copy(alpha = 0.78f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = "مستوى VIP", tint = GoldBright, modifier = Modifier.size(11.dp))
            Text(
                text = "VIP $vip",
                style = MaterialTheme.typography.labelSmall,
                color = GoldBright,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun GlobalGiftBroadcastBanner(
    event: GlobalGiftEvent?,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(
        visible = event != null,
        enter = slideInVertically { -it } + fadeIn(tween(240)),
        exit = fadeOut(tween(180))
    ) {
        if (event != null) {
            val gift = GiftCatalogItem.fromKey(event.giftKey)
            val unit = if (event.currency == GiftCurrency.POINTS.name) "نقطة" else "جوهرة"
            val pulse by rememberInfiniteTransition(label = "global_gift").animateFloat(
                initialValue = 0.94f,
                targetValue = 1.12f,
                animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
                label = "gift_pulse"
            )
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .testTag("global_gift_broadcast_banner"),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.5.dp, GoldBright),
                shadowElevation = 10.dp
            ) {
                Row(
                    modifier = Modifier
                        .background(Brush.horizontalGradient(listOf(ViolaElevated, MagentaNeon.copy(alpha = 0.58f), GoldDeep.copy(alpha = 0.70f))))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(gift.emoji, fontSize = 26.sp, modifier = Modifier.scale(pulse))
                        Column {
                            Text(
                                text = "✨ إهداء فاخر عابر لكل الغرف!",
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldBright,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "أرسل ${event.senderName} ${gift.arabicName} (${formatGems(event.cost)} $unit) إلى ${event.recipientName} في غرفة ${event.roomName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = WhiteCrisp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "إغلاق", tint = WhiteCrisp, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun RoomCoverImage(
    coverKey: String,
    coverUrl: String = "",
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coverModel = remember(coverUrl) { ProfileImageStorage.resolveCoilModel(context, coverUrl) }
    var loadFailed by remember(coverUrl) { mutableStateOf(false) }

    if (coverModel != null && !loadFailed) {
        AsyncImage(
            model = coverModel,
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = ContentScale.Crop,
            onError = { loadFailed = true }
        )
    } else {
        val resId = when (coverKey) {
            RoomCoverPreset.ROSES_GARDEN.key -> R.drawable.img_diwan_blue_roses_1797082193507
            RoomCoverPreset.VIOLET_PRINCESS.key -> R.drawable.img_diwan_sapphire_glow_1797082190870
            RoomCoverPreset.PINK_PETALS.key -> R.drawable.img_diwan_blue_entry_1797081762531
            RoomCoverPreset.VIP.key -> R.drawable.img_room_vip
            RoomCoverPreset.BAGHDAD_NIGHT.key -> R.drawable.img_room_music
            else -> R.drawable.img_diwan_blue_roses_1797082193507
        }
        Image(
            painter = painterResource(id = resId),
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = ContentScale.Crop
        )
    }
}

@Composable
fun ProfileBackdropBanner(
    bgKey: String,
    bgUrl: String = "",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val bgModel = remember(bgUrl) { ProfileImageStorage.resolveCoilModel(context, bgUrl) }
    var bgLoadFailed by remember(bgUrl) { mutableStateOf(false) }

    Box(modifier = modifier.background(ViolaNightDeep)) {
        if (bgModel != null && !bgLoadFailed) {
            AsyncImage(
                model = bgModel,
                contentDescription = "خلفية الملف الشخصي",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                onError = { bgLoadFailed = true }
            )
        } else {
            when (ProfileBgPreset.fromKey(bgKey)) {
                ProfileBgPreset.VIOLET_ROSES -> {
                    Image(
                        painter = painterResource(id = R.drawable.img_diwan_blue_roses_1797082193507),
                        contentDescription = "الورود الزرقاء الملكية",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
                ProfileBgPreset.VIOLET_BEAUTY -> {
                    Image(
                        painter = painterResource(id = R.drawable.img_diwan_sapphire_glow_1797082190870),
                        contentDescription = "إشراقة الياقوت الأزرق",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
                ProfileBgPreset.ROYAL_NAVY_GOLD -> {
                    Image(
                        painter = painterResource(id = R.drawable.img_diwan_blue_entry_1797081762531),
                        contentDescription = "الشعار الأزرق الملكي",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
                ProfileBgPreset.VIP_PALACE -> {
                    Image(
                        painter = painterResource(id = R.drawable.img_room_vip),
                        contentDescription = "خلفية VIP",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
                ProfileBgPreset.BAGHDAD_NIGHTS -> {
                    Image(
                        painter = painterResource(id = R.drawable.img_room_music),
                        contentDescription = "خلفية ليالي السهر",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
                ProfileBgPreset.NAVY_GEOMETRIC -> {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRect(brush = Brush.linearGradient(listOf(ViolaNightDeep, ViolaElevated, ViolaRoyalBg)))
                        val pinkLine = PinkBlossom.copy(alpha = 0.25f)
                        val goldAccent = GoldBright.copy(alpha = 0.18f)
                        val step = size.width / 6f
                        for (i in -2..8) {
                            val x = i * step
                            drawLine(pinkLine, Offset(x, 0f), Offset(x + size.height * 0.7f, size.height), strokeWidth = 2f)
                            drawLine(goldAccent, Offset(x + size.height * 0.7f, 0f), Offset(x, size.height), strokeWidth = 1.5f)
                        }
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            ViolaNightDeep.copy(alpha = 0.2f),
                            ViolaRoyalBg.copy(alpha = 0.68f),
                            ViolaNightDeep.copy(alpha = 0.94f)
                        )
                    )
                )
        )
    }
}

@Composable
fun GoldPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
    testTag: String = ""
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !loading) 0.97f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "btn_scale"
    )
    val finalModifier = (if (testTag.isNotBlank()) modifier.testTag(testTag) else modifier)
        .scale(scale)
        .heightIn(min = 50.dp)

    Surface(
        onClick = onClick,
        enabled = enabled && !loading,
        interactionSource = interactionSource,
        modifier = finalModifier,
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        contentColor = WhiteCrisp,
        border = BorderStroke(
            width = 1.dp,
            color = if (enabled) GoldBright.copy(alpha = 0.6f) else VioletBorder.copy(alpha = 0.35f)
        ),
        shadowElevation = if (enabled) 6.dp else 0.dp
    ) {
        Box(
            modifier = Modifier
                .defaultMinSize(minHeight = 50.dp)
                .background(
                    if (enabled && !loading) {
                        Brush.horizontalGradient(
                            listOf(VioletLight, MagentaNeon.copy(alpha = 0.88f), VioletElevated)
                        )
                    } else {
                        Brush.horizontalGradient(
                            listOf(VioletLight.copy(alpha = 0.35f), VioletElevated.copy(alpha = 0.35f))
                        )
                    }
                )
                .padding(horizontal = 18.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            if (loading) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = WhiteCrisp, strokeWidth = 2.dp)
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (icon != null) {
                        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = GoldBright)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun LuxuryCard(
    modifier: Modifier = Modifier,
    highlightGold: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.94f),
        border = BorderStroke(
            width = if (highlightGold) 1.35.dp else 1.dp,
            color = if (highlightGold) GoldBright.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.68f)
        ),
        tonalElevation = 5.dp,
        shadowElevation = if (highlightGold) 6.dp else 2.dp
    ) {
        Box(
            modifier = Modifier.background(
                Brush.verticalGradient(
                    listOf(
                        if (highlightGold) MagentaNeon.copy(alpha = 0.10f) else VioletLight.copy(alpha = 0.06f),
                        Color.Transparent
                    )
                )
            )
        ) {
            Column(modifier = Modifier.padding(16.dp), content = content)
        }
    }
}

@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            modifier = Modifier.size(72.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = title, tint = PinkBlossom, modifier = Modifier.size(34.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

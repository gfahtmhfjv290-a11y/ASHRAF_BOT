package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.model.AvatarPreset
import com.example.model.RoomCoverPreset
import com.example.model.UserRole
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldDeep
import com.example.ui.theme.GoldRoyal
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyElevated
import com.example.ui.theme.NavyMidnight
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

@Composable
fun AvatarView(
    avatarKey: String,
    avatarUrl: String = "",
    size: Dp = 48.dp,
    online: Boolean? = null,
    hasGoldRing: Boolean = false,
    modifier: Modifier = Modifier
) {
    val preset = AvatarPreset.entries.firstOrNull { it.key == avatarKey } ?: AvatarPreset.CROWN_GOLD
    Box(modifier = modifier.size(size)) {
        val ringModifier = if (hasGoldRing) {
            Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .border(
                    width = 2.dp,
                    brush = Brush.linearGradient(listOf(GoldBright, GoldDeep)),
                    shape = CircleShape
                )
                .padding(2.dp)
        } else {
            Modifier.fillMaxSize()
        }
        Box(
            modifier = ringModifier
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(NavyElevated, MaterialTheme.colorScheme.surface)
                    )
                ),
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
                Text(
                    text = preset.emoji,
                    fontSize = (size.value * 0.44f).sp
                )
            }
        }
        if (online != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size((size.value * 0.28f).coerceAtLeast(10f).dp)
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
        UserRole.OWNER -> Triple(GoldRoyal.copy(alpha = 0.22f), GoldBright, Icons.Filled.WorkspacePremium)
        UserRole.MODERATOR -> Triple(MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f), MaterialTheme.colorScheme.secondary, Icons.Filled.Shield)
        UserRole.USER -> return
    }
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.5f))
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
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Diamond,
                contentDescription = "رصيد الجواهر",
                tint = GoldBright,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = formatGems(gems),
                style = MaterialTheme.typography.labelLarge,
                color = GoldBright,
                fontWeight = FontWeight.Bold
            )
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
    if (coverUrl.isNotBlank()) {
        AsyncImage(
            model = coverUrl,
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = ContentScale.Crop
        )
    } else {
        val resId = when (coverKey) {
            RoomCoverPreset.VIP.key -> R.drawable.img_room_vip
            RoomCoverPreset.BAGHDAD_NIGHT.key -> R.drawable.img_room_music
            else -> R.drawable.img_room_majlis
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

    Box(modifier = modifier.background(NavyMidnight)) {
        if (bgModel != null && !bgLoadFailed) {
            AsyncImage(
                model = bgModel,
                contentDescription = "خلفية الملف الشخصي",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                onError = { bgLoadFailed = true }
            )
        } else {
            when (com.example.model.ProfileBgPreset.fromKey(bgKey)) {
                com.example.model.ProfileBgPreset.ROYAL_NAVY_GOLD -> {
                    Image(
                        painter = painterResource(id = R.drawable.img_splash_crest),
                        contentDescription = "خلفية الشعار الملكي الذهبي",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
                com.example.model.ProfileBgPreset.MAJLIS_HALL -> {
                    Image(
                        painter = painterResource(id = R.drawable.img_room_majlis),
                        contentDescription = "خلفية المجلس",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
                com.example.model.ProfileBgPreset.VIP_PALACE -> {
                    Image(
                        painter = painterResource(id = R.drawable.img_room_vip),
                        contentDescription = "خلفية VIP",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
                com.example.model.ProfileBgPreset.BAGHDAD_NIGHTS -> {
                    Image(
                        painter = painterResource(id = R.drawable.img_room_music),
                        contentDescription = "خلفية ليالي بغداد",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
                com.example.model.ProfileBgPreset.NAVY_GEOMETRIC -> {
                    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(NavyMidnight, NavyElevated, NavyDeep)
                            )
                        )
                        val goldLine = GoldRoyal.copy(alpha = 0.28f)
                        val brightAccent = GoldBright.copy(alpha = 0.16f)
                        val step = size.width / 6f
                        for (i in -2..8) {
                            val x = i * step
                            drawLine(
                                color = goldLine,
                                start = androidx.compose.ui.geometry.Offset(x, 0f),
                                end = androidx.compose.ui.geometry.Offset(x + size.height * 0.7f, size.height),
                                strokeWidth = 2f
                            )
                            drawLine(
                                color = brightAccent,
                                start = androidx.compose.ui.geometry.Offset(x + size.height * 0.7f, 0f),
                                end = androidx.compose.ui.geometry.Offset(x, size.height),
                                strokeWidth = 1.5f
                            )
                        }
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(GoldRoyal.copy(alpha = 0.25f), Color.Transparent),
                                center = androidx.compose.ui.geometry.Offset(size.width * 0.8f, size.height * 0.25f),
                                radius = size.height * 0.9f
                            )
                        )
                    }
                }
            }
        }
        // Cohesive navy-to-gold dark luxury vignette for crisp text readability
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            NavyMidnight.copy(alpha = 0.28f),
                            NavyDeep.copy(alpha = 0.72f),
                            NavyMidnight.copy(alpha = 0.96f)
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
    val finalModifier = if (testTag.isNotBlank()) {
        modifier.testTag(testTag).heightIn(min = 50.dp)
    } else {
        modifier.heightIn(min = 50.dp)
    }
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = finalModifier,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = GoldRoyal,
            contentColor = NavyMidnight,
            disabledContainerColor = GoldRoyal.copy(alpha = 0.35f),
            disabledContentColor = NavyMidnight.copy(alpha = 0.6f)
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp)
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = NavyMidnight,
                strokeWidth = 2.dp
            )
        } else {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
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

@Composable
fun LuxuryCard(
    modifier: Modifier = Modifier,
    highlightGold: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f),
        border = BorderStroke(
            width = if (highlightGold) 1.25.dp else 1.dp,
            color = if (highlightGold) GoldRoyal.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
        ),
        tonalElevation = 4.dp
    ) {
        Column(modifier = Modifier.padding(16.dp), content = content)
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
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            modifier = Modifier.size(72.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = GoldBright,
                    modifier = Modifier.size(34.dp)
                )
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

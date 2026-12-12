package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.example.BuildConfig
import com.example.R
import com.example.data.AccountPasswordHelper
import com.example.data.attemptAutoSignIn
import com.example.data.onGoogleSignInClicked
import com.example.data.startPhoneVerification
import com.example.data.verifyPhoneOtpCode
import com.example.model.CountryDialCode
import com.example.model.LocalAppLabels
import com.example.model.WorldCountries
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.LuxuryCard
import com.example.ui.theme.*

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val labels = LocalAppLabels.current
    val scale = remember { Animatable(0.84f) }
    val alpha = remember { Animatable(0f) }
    val haloTransition = androidx.compose.animation.core.rememberInfiniteTransition(label = "splash_halo")
    val haloPulse by haloTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.09f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = tween(1100),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "halo_scale"
    )

    val entryBlueDeep = Color(0xFF040E29)
    val entryBlueRoyal = Color(0xFF0A2158)
    val entryBlueGlow = Color(0xFF123A88)
    val entryCyanHalo = Color(0xFF38BDF8)
    val entrySkyText = Color(0xFFBAE6FD)

    LaunchedEffect(Unit) {
        scale.animateTo(1f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy))
        alpha.animateTo(1f, animationSpec = tween(420))
        kotlinx.coroutines.delay(950)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(entryBlueDeep, entryBlueRoyal, entryBlueGlow)
                )
            )
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .scale(scale.value)
                .alpha(alpha.value)
                .padding(24.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(196.dp)
                        .scale(haloPulse)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    entryCyanHalo.copy(alpha = 0.42f),
                                    Color(0xFF60A5FA).copy(alpha = 0.14f),
                                    Color.Transparent
                                )
                            )
                        )
                )
                Surface(
                    modifier = Modifier.size(170.dp),
                    shape = CircleShape,
                    color = entryBlueDeep,
                    border = BorderStroke(
                        3.dp,
                        Brush.linearGradient(listOf(entryCyanHalo, GoldBright, Color(0xFF60A5FA)))
                    ),
                    shadowElevation = 22.dp
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_diwan_blue_entry_1797081762531),
                        contentDescription = labels.appTitle,
                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            Text(
                text = "ديوان الأصدقاء",
                style = MaterialTheme.typography.displaySmall,
                color = GoldBright,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "DIWAN AL-ASDIQA",
                style = MaterialTheme.typography.titleMedium,
                color = entrySkyText,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.brand_tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = entrySkyText.copy(alpha = 0.88f),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(14.dp))
            Surface(
                color = entryCyanHalo.copy(alpha = 0.18f),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.2.dp, entryCyanHalo.copy(alpha = 0.78f))
            ) {
                Text(
                    text = "👑 الإصدار الذهبي • v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelMedium,
                    color = GoldBright,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
    onOpenForgotPassword: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val authScope = lifecycleOwner.lifecycleScope
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var isLoading by remember { mutableStateOf(false) }
    var isCheckingAuto by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var authTabIndex by remember { mutableIntStateOf(0) } // 0 = Phone (All Countries), 1 = Google
    var selectedCountry by remember { mutableStateOf(WorldCountries.all.first()) }
    var showCountryPicker by remember { mutableStateOf(false) }
    var phoneInput by remember { mutableStateOf("") }
    var verificationId by remember { mutableStateOf<String?>(null) }
    var otpCode by remember { mutableStateOf("") }
    val savedCreds = remember(context) { AccountPasswordHelper.getSavedAccountCredentials(context) }
    var savedPasswordInput by remember { mutableStateOf("") }
    var savedPasswordVisible by remember { mutableStateOf(false) }
    var savedPasswordStatus by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isCheckingAuto = false
                onAuthSuccess()
            },
            onUnauthenticated = {
                isCheckingAuto = false
            },
            scope = authScope
        )
    }

    val entryBlueDeep = Color(0xFF040E29)
    val entryBlueRoyal = Color(0xFF0A2158)
    val entryBlueGlow = Color(0xFF123A88)
    val entryCyanHalo = Color(0xFF38BDF8)
    val entrySkyText = Color(0xFFBAE6FD)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(entryBlueDeep, entryBlueRoyal, entryBlueGlow)
                )
            )
            .safeDrawingPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(136.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(entryCyanHalo.copy(alpha = 0.34f), Color.Transparent)
                            )
                        )
                )
                Surface(
                    modifier = Modifier.size(118.dp),
                    shape = CircleShape,
                    color = entryBlueDeep,
                    border = BorderStroke(
                        2.5.dp,
                        Brush.linearGradient(listOf(entryCyanHalo, GoldRoyal, Color(0xFF60A5FA)))
                    ),
                    shadowElevation = 14.dp
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_diwan_blue_entry_1797081762531),
                        contentDescription = "ديوان الأصدقاء",
                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "ديوان الأصدقاء",
                style = MaterialTheme.typography.headlineMedium,
                color = GoldBright,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "DIWAN AL-ASDIQA • مجالس الصوت والروليت • v${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodyMedium,
                color = entrySkyText,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(18.dp))

            LuxuryCard(highlightGold = true, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = authTabIndex == 0,
                        onClick = { authTabIndex = 0; errorMessage = null },
                        label = { Text("برقم الهاتف (كل الدول)") },
                        leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.weight(1f).testTag("auth_tab_phone")
                    )
                    FilterChip(
                        selected = authTabIndex == 1,
                        onClick = { authTabIndex = 1; errorMessage = null },
                        label = { Text("حساب Google") },
                        leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.weight(1f).testTag("auth_tab_google")
                    )
                }

                Spacer(Modifier.height(14.dp))

                if (authTabIndex == 0) {
                    Text(
                        text = "الدخول برقم الهاتف لجميع دول العالم",
                        style = MaterialTheme.typography.titleMedium,
                        color = GoldBright
                    )
                    Spacer(Modifier.height(8.dp))

                    OutlinedCard(
                        onClick = { showCountryPicker = true },
                        modifier = Modifier.fillMaxWidth().testTag("country_picker_button"),
                        border = BorderStroke(1.dp, MagentaNeon.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(selectedCountry.flag, style = MaterialTheme.typography.titleLarge)
                                Column {
                                    Text(selectedCountry.nameAr, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                    Text("رمز الدولة: ${selectedCountry.dialCode}", style = MaterialTheme.typography.labelSmall, color = PinkBlossom)
                                }
                            }
                            Icon(Icons.Filled.ArrowDropDown, contentDescription = "اختر الدولة", tint = GoldBright)
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    if (verificationId == null) {
                        OutlinedTextField(
                            value = phoneInput,
                            onValueChange = { phoneInput = it.filter { ch -> ch.isDigit() } },
                            label = { Text("رقم الهاتف بدون الصفر الأول") },
                            placeholder = { Text("7701234567") },
                            prefix = { Text("${selectedCountry.dialCode} ", color = GoldBright, fontWeight = FontWeight.Bold) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("phone_number_input")
                        )
                        Spacer(Modifier.height(14.dp))
                        GoldPrimaryButton(
                            text = if (isCheckingAuto) "جارٍ التحقق..." else "إرسال رمز التحقق SMS",
                            icon = Icons.Filled.Sms,
                            loading = isLoading || isCheckingAuto,
                            testTag = "send_phone_code_button",
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val digits = phoneInput.trimStart('0').trim()
                                if (digits.length < 6) {
                                    errorMessage = "أدخل رقم هاتف صحيح"
                                    return@GoldPrimaryButton
                                }
                                errorMessage = null
                                isLoading = true
                                val fullE164 = "${selectedCountry.dialCode}$digits"
                                startPhoneVerification(
                                    context = context,
                                    phoneNumberE164 = fullE164,
                                    scope = authScope,
                                    onCodeSent = { vid ->
                                        isLoading = false
                                        verificationId = vid
                                    },
                                    onAutoVerified = {
                                        isLoading = false
                                        onAuthSuccess()
                                    },
                                    onError = { msg ->
                                        isLoading = false
                                        errorMessage = msg
                                    }
                                )
                            }
                        )
                    } else {
                        OutlinedTextField(
                            value = otpCode,
                            onValueChange = { otpCode = it.filter { ch -> ch.isDigit() }.take(6) },
                            label = { Text("رمز التحقق المكون من 6 أرقام") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("otp_code_input")
                        )
                        Spacer(Modifier.height(12.dp))
                        GoldPrimaryButton(
                            text = "تأكيد الرمز والدخول",
                            icon = Icons.Filled.Verified,
                            loading = isLoading,
                            testTag = "verify_otp_button",
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val vid = verificationId ?: return@GoldPrimaryButton
                                if (otpCode.length < 6) {
                                    errorMessage = "أدخل رمز التحقق كاملاً"
                                    return@GoldPrimaryButton
                                }
                                isLoading = true
                                errorMessage = null
                                verifyPhoneOtpCode(
                                    verificationId = vid,
                                    smsCode = otpCode,
                                    scope = authScope,
                                    onSuccess = {
                                        isLoading = false
                                        onAuthSuccess()
                                    },
                                    onError = { msg ->
                                        isLoading = false
                                        errorMessage = msg
                                    }
                                )
                            }
                        )
                        TextButton(
                            onClick = { verificationId = null; otpCode = ""; errorMessage = null },
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Text("تغيير رقم الهاتف", color = PinkBlossom)
                        }
                    }
                } else {
                    Text(
                        text = "الدخول السريع بحساب Google",
                        style = MaterialTheme.typography.titleMedium,
                        color = GoldBright
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "سجّل دخولك عبر حساب Google، ثم أكمل اسمك وكود الإحالة الخاص بك.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))
                    GoldPrimaryButton(
                        text = if (isCheckingAuto) "جارٍ التحقق من الجلسة..." else stringResource(R.string.sign_in_google),
                        icon = Icons.Filled.Login,
                        loading = isLoading || isCheckingAuto,
                        testTag = "google_sign_in_button",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            errorMessage = null
                            isLoading = true
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                onAuthSuccess = {
                                    isLoading = false
                                    onAuthSuccess()
                                },
                                onAuthError = { msg ->
                                    isLoading = false
                                    errorMessage = msg
                                },
                                scope = authScope,
                                onAuthCancelled = { msg ->
                                    isLoading = false
                                    errorMessage = msg
                                }
                            )
                        }
                    )
                }

                if (errorMessage != null) {
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        color = RubyAlert.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, RubyAlert.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = errorMessage ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                TextButton(
                    onClick = onOpenForgotPassword,
                    modifier = Modifier.fillMaxWidth().testTag("forgot_password_button")
                ) {
                    Icon(Icons.Filled.LockReset, contentDescription = null, tint = GoldBright, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "لقد نسيت كلمة المرور؟ استرجاع الحساب وتغييرها",
                        color = GoldBright,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (savedCreds != null) {
                Spacer(Modifier.height(14.dp))
                LuxuryCard(modifier = Modifier.fillMaxWidth().testTag("saved_password_login_card")) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Key, contentDescription = null, tint = GoldBright)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "الدخول بالحساب المحفوظ بكلمة المرور",
                                style = MaterialTheme.typography.titleSmall,
                                color = GoldBright
                            )
                            Text(
                                text = "${savedCreds.displayName.ifBlank { "حسابك" }} • كود #${savedCreds.referralCode} • ${savedCreds.contact}",
                                style = MaterialTheme.typography.labelSmall,
                                color = PinkBlossom
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = savedPasswordInput,
                        onValueChange = { savedPasswordInput = it.take(64) },
                        label = { Text("أدخل كلمة المرور لاستعادة بياناتك") },
                        leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = PinkBlossom) },
                        trailingIcon = {
                            IconButton(onClick = { savedPasswordVisible = !savedPasswordVisible }) {
                                Icon(
                                    if (savedPasswordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = "إظهار أو إخفاء كلمة المرور"
                                )
                            }
                        },
                        visualTransformation = if (savedPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("saved_login_password_input")
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            if (AccountPasswordHelper.verifyPassword(savedPasswordInput, savedCreds.passwordHash)) {
                                if (savedCreds.contact.contains("@")) {
                                    authTabIndex = 1
                                    savedPasswordStatus = "✓ تم التحقق من كلمة المرور لـ ${savedCreds.contact} — اضغط زر Google بالأسفل لإكمال الدخول"
                                } else {
                                    authTabIndex = 0
                                    WorldCountries.all.firstOrNull { it.dialCode == savedCreds.countryCode }?.let {
                                        selectedCountry = it
                                    }
                                    val stripped = savedCreds.contact
                                        .removePrefix(savedCreds.countryCode)
                                        .filter { ch -> ch.isDigit() }
                                    phoneInput = stripped.ifBlank { savedCreds.contact.filter { ch -> ch.isDigit() } }
                                    savedPasswordStatus = "✓ تم التحقق من كلمة المرور وتعبئة رقم هاتفك — اضغط إرسال رمز SMS"
                                }
                                errorMessage = null
                            } else {
                                savedPasswordStatus = null
                                errorMessage = "كلمة المرور المدخلة غير صحيحة"
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("unlock_saved_credentials_button")
                    ) {
                        Text("تعبئة معلومات الدخول المحفوظة", color = GoldBright, fontWeight = FontWeight.Bold)
                    }
                    if (savedPasswordStatus != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = savedPasswordStatus ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = EmeraldOnline
                        )
                    }
                    TextButton(
                        onClick = onOpenForgotPassword,
                        modifier = Modifier.align(Alignment.CenterHorizontally).testTag("saved_forgot_password_button")
                    ) {
                        Text("نسيت كلمة المرور؟ استرجاع برقم الهاتف أو البريد", color = PinkBlossom)
                    }
                }
            }
        }
    }

    if (showCountryPicker) {
        CountryPickerDialog(
            onDismiss = { showCountryPicker = false },
            onSelect = {
                selectedCountry = it
                showCountryPicker = false
            }
        )
    }
}

@Composable
fun CountryPickerDialog(
    onDismiss: () -> Unit,
    onSelect: (CountryDialCode) -> Unit
) {
    var search by remember { mutableStateOf("") }
    val filtered = remember(search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) WorldCountries.all
        else WorldCountries.all.filter {
            it.nameAr.lowercase().contains(q) ||
                it.nameEn.lowercase().contains(q) ||
                it.dialCode.contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("اختر الدولة", color = GoldBright) },
        text = {
            Column(modifier = Modifier.heightIn(max = 420.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("ابحث باسم الدولة أو الرمز") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(filtered, key = { "${it.nameEn}_${it.dialCode}" }) { country ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelect(country) }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(country.flag, style = MaterialTheme.typography.titleMedium)
                                Text("${country.nameAr} (${country.nameEn})", style = MaterialTheme.typography.bodyMedium)
                            }
                            Text(country.dialCode, color = GoldBright, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}

@Composable
fun BannedAccountScreen(onSignOut: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ViolaNightDeep)
            .safeDrawingPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        LuxuryCard(highlightGold = false, modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Icon(
                    imageVector = Icons.Filled.Block,
                    contentDescription = "حساب محظور",
                    tint = RubyAlert,
                    modifier = Modifier.size(56.dp)
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.error_banned_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = RubyAlert,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.error_banned_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(20.dp))
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("banned_sign_out_button")
                ) {
                    Text(stringResource(R.string.sign_out))
                }
            }
        }
    }
}

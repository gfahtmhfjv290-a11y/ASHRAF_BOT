package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.data.AccountPasswordHelper
import com.example.data.OWNER_REFERRAL_CODE
import com.example.model.UserAccount
import com.example.model.UserRole
import com.example.model.WorldCountries
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.LuxuryCard
import com.example.ui.theme.*
import kotlin.random.Random

@Composable
fun RegistrationCompletionScreen(
    account: UserAccount,
    isSubmitting: Boolean,
    errorText: String?,
    onCompleteRegistration: (
        displayName: String,
        emailOrPhone: String,
        countryCode: String,
        referredByCode: String,
        newAccountCode: String,
        password: String
    ) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val isOwner = account.parsedRole == UserRole.OWNER
    var displayName by remember(account.userId) { mutableStateOf(account.displayName.takeIf { it != "مستخدم" } ?: "") }
    var contactInfo by remember(account.userId) {
        mutableStateOf(
            when {
                account.phoneNumber.isNotBlank() -> account.phoneNumber
                account.email.isNotBlank() -> account.email
                else -> ""
            }
        )
    }
    var selectedCountry by remember { mutableStateOf(WorldCountries.all.first()) }
    var showCountryPicker by remember { mutableStateOf(false) }
    var referredByCode by remember { mutableStateOf(if (isOwner) OWNER_REFERRAL_CODE else "") }
    var myNewCode by remember(account.userId, isOwner) {
        mutableStateOf(
            if (isOwner) OWNER_REFERRAL_CODE
            else account.referralCode.takeIf { it.isNotBlank() && it != OWNER_REFERRAL_CODE }
                ?: Random.nextInt(1000000, 9999999).toString().padStart(7, '0')
        )
    }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(ViolaNightDeep, ViolaRoyalBg, ViolaSurface)))
            .safeDrawingPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 500.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            LuxuryCard(highlightGold = true, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "إكمال بيانات حسابك في ديوان الأصدقاء",
                            style = MaterialTheme.typography.titleLarge,
                            color = GoldBright,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isOwner) "حساب المالك السيادي — كودك الحصري #1" else "أدخل اسمك ورمز إحالة المالك (1) وكلمة المرور لحفظ حسابك",
                            style = MaterialTheme.typography.bodySmall,
                            color = PinkBlossom
                        )
                    }
                    IconButton(onClick = onSignOut) {
                        Icon(Icons.Filled.Logout, contentDescription = "خروج", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Spacer(Modifier.height(14.dp))

                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it.take(40) },
                    label = { Text("الاسم الكامل / اسم الظهور *") },
                    leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("reg_name_input")
                )

                Spacer(Modifier.height(10.dp))

                OutlinedCard(
                    onClick = { showCountryPicker = true },
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(selectedCountry.flag)
                            Text("${selectedCountry.nameAr} (${selectedCountry.dialCode})", style = MaterialTheme.typography.bodySmall)
                        }
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = GoldBright)
                    }
                }

                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = contactInfo,
                    onValueChange = { contactInfo = it.take(120) },
                    label = { Text("البريد الإلكتروني أو رقم الهاتف *") },
                    leadingIcon = { Icon(Icons.Filled.AlternateEmail, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("reg_contact_input")
                )

                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it.take(64) },
                    label = { Text("كلمة المرور لحفظ معلومات الدخول *") },
                    leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = GoldBright) },
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = "إظهار أو إخفاء كلمة المرور"
                            )
                        }
                    },
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    supportingText = {
                        Text(
                            "لحفظ بيانات دخولك بأمان (6 أحرف أو أرقام على الأقل)",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("reg_password_input")
                )

                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = referredByCode,
                    onValueChange = { referredByCode = it.filter { c -> c.isLetterOrDigit() }.take(12) },
                    label = { Text("رمز إحالة المالك المطلوب (اكتب 1) *") },
                    placeholder = { Text("1") },
                    leadingIcon = { Icon(Icons.Filled.CardMembership, contentDescription = null, tint = GoldBright) },
                    supportingText = {
                        Text(
                            "مطلوب للتسجيل: أدخل رمز إحالة المالك (1)",
                            color = if (referredByCode.trim() == OWNER_REFERRAL_CODE) GoldBright else PinkBlossom
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("reg_inviter_code_input")
                )

                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = myNewCode,
                    onValueChange = {
                        if (!isOwner) {
                            myNewCode = it.filter { c -> c.isDigit() || c.isLetter() }.take(12)
                        }
                    },
                    readOnly = isOwner,
                    label = { Text(if (isOwner) "كود المالك الثابت" else "كود حسابك الجديد الفريد (7 أرقام مثلاً)") },
                    leadingIcon = { Icon(Icons.Filled.QrCode2, contentDescription = null, tint = GoldBright) },
                    trailingIcon = {
                        if (!isOwner) {
                            IconButton(
                                onClick = {
                                    myNewCode = Random.nextInt(1000000, 9999999).toString()
                                }
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = "توليد كود عشوائي", tint = PinkBlossom)
                            }
                        }
                    },
                    supportingText = {
                        Text(
                            if (isOwner) "كود 1 مخصص لحساب المالك فقط"
                            else "يجب أن يكون مختلفاً عن كود المالك (1) ليتمكن الأصدقاء من إضافتك",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("reg_my_code_input")
                )

                val displayError = localError ?: errorText
                if (displayError != null) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        color = RubyAlert.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RubyAlert.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = displayError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                GoldPrimaryButton(
                    text = "تأكيد التسجيل وحفظ الحساب",
                    icon = Icons.Filled.CheckCircle,
                    loading = isSubmitting,
                    testTag = "complete_registration_button",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val cleanName = displayName.trim()
                        val cleanContact = contactInfo.trim()
                        val cleanCode = myNewCode.trim()
                        val cleanInviter = referredByCode.trim()
                        val cleanPassword = password

                        when {
                            cleanName.length < 2 -> localError = "يرجى كتابة اسمك (حرفين على الأقل)"
                            cleanContact.length < 4 -> localError = "يرجى كتابة البريد الإلكتروني أو رقم الهاتف"
                            cleanPassword.length < 6 -> localError = "يرجى إدخال كلمة مرور لا تقل عن 6 أحرف لحفظ الحساب"
                            !isOwner && cleanInviter != OWNER_REFERRAL_CODE ->
                                localError = "يجب كتابة رمز إحالة المالك (1) لإتمام التسجيل"
                            !isOwner && cleanCode == OWNER_REFERRAL_CODE ->
                                localError = "الكود 1 مخصص للمالك فقط، اختر كوداً آخر لحسابك"
                            cleanCode.length < 4 && !isOwner ->
                                localError = "كود حسابك الجديد يجب أن يكون 4 خانات على الأقل (مثلاً 7 أرقام)"
                            else -> {
                                localError = null
                                AccountPasswordHelper.saveSystemPasswordCredential(
                                    context = context,
                                    credentialManager = credentialManager,
                                    accountId = cleanContact,
                                    rawPassword = cleanPassword,
                                    scope = scope
                                )
                                onCompleteRegistration(
                                    cleanName,
                                    cleanContact,
                                    selectedCountry.dialCode,
                                    if (isOwner && cleanInviter.isBlank()) OWNER_REFERRAL_CODE else cleanInviter,
                                    if (isOwner) OWNER_REFERRAL_CODE else cleanCode,
                                    cleanPassword
                                )
                            }
                        }
                    }
                )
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

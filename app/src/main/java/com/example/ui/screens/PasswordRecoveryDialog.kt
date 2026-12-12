package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.AccountPasswordHelper
import com.example.data.AshrafRepository
import com.example.data.friendlyArabicError
import com.example.data.onGoogleSignInClicked
import com.example.data.startPhoneVerification
import com.example.data.verifyPhoneOtpCode
import com.example.model.UserAccount
import com.example.model.WorldCountries
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.theme.*
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private enum class RecoveryMethodTab { PHONE, EMAIL }
private enum class RecoveryStep { VERIFY_OWNERSHIP, SET_NEW_PASSWORD }

@Composable
fun ForgotPasswordRecoveryDialog(
    startedSignedOut: Boolean = true,
    onDismiss: () -> Unit,
    onRecoveryComplete: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val db = remember(context) {
        FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id))
    }
    val repository = remember(db) { AshrafRepository(db) }
    val savedCreds = remember(context) { AccountPasswordHelper.getSavedAccountCredentials(context) }

    var methodTab by remember {
        mutableStateOf(
            if (savedCreds?.contact?.contains("@") == true) RecoveryMethodTab.EMAIL else RecoveryMethodTab.PHONE
        )
    }
    var step by remember { mutableStateOf(RecoveryStep.VERIFY_OWNERSHIP) }

    var selectedCountry by remember {
        mutableStateOf(
            WorldCountries.all.firstOrNull { it.dialCode == savedCreds?.countryCode }
                ?: WorldCountries.all.first()
        )
    }
    var showCountryPicker by remember { mutableStateOf(false) }

    var phoneInput by remember {
        mutableStateOf(
            savedCreds?.takeIf { !it.contact.contains("@") }?.let { creds ->
                creds.contact.removePrefix(creds.countryCode).filter { ch -> ch.isDigit() }
            } ?: ""
        )
    }
    var emailInput by remember {
        mutableStateOf(savedCreds?.contact?.takeIf { it.contains("@") } ?: "")
    }
    var verificationId by remember { mutableStateOf<String?>(null) }
    var otpCode by remember { mutableStateOf("") }

    var recoveredAccount by remember { mutableStateOf<UserAccount?>(null) }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var newPwdVisible by remember { mutableStateOf(false) }
    var confirmPwdVisible by remember { mutableStateOf(false) }

    var isBusy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }

    fun loadVerifiedAccount(expectedEmail: String?) {
        scope.launch {
            isBusy = true
            errorMessage = null
            val authUser = Firebase.auth.currentUser
            if (expectedEmail != null) {
                val signedEmail = authUser?.email.orEmpty().trim()
                if (!signedEmail.equals(expectedEmail.trim(), ignoreCase = true)) {
                    val fetched = repository.fetchAccountForRecovery().getOrNull()
                    val firestoreEmail = fetched?.email.orEmpty().trim()
                    if (!firestoreEmail.equals(expectedEmail.trim(), ignoreCase = true)) {
                        if (startedSignedOut) Firebase.auth.signOut()
                        isBusy = false
                        errorMessage = if (signedEmail.isNotBlank()) {
                            "الحساب الذي تم التحقق منه ($signedEmail) لا يطابق البريد المدخل ($expectedEmail). اختر الحساب الصحيح."
                        } else {
                            "تعذر مطابقة البريد الإلكتروني المدخل مع حسابك."
                        }
                        return@launch
                    }
                }
            }

            repository.fetchAccountForRecovery()
                .onSuccess { account ->
                    when {
                        account == null || !account.registrationCompleted -> {
                            if (startedSignedOut && account == null) {
                                Firebase.auth.signOut()
                            }
                            errorMessage = "لا يوجد حساب مكتمل مرتبط بهذه البيانات بعد. تأكد من الرقم أو البريد، أو أنشئ حساباً جديداً."
                        }
                        account.banned -> {
                            Firebase.auth.signOut()
                            errorMessage = "هذا الحساب محظور نهائياً من التطبيق ولا يمكن استرجاعه."
                        }
                        else -> {
                            recoveredAccount = account
                            step = RecoveryStep.SET_NEW_PASSWORD
                            infoMessage = null
                        }
                    }
                }
                .onFailure { err ->
                    if (startedSignedOut) Firebase.auth.signOut()
                    errorMessage = err.message ?: friendlyArabicError(err)
                }
            isBusy = false
        }
    }

    AlertDialog(
        onDismissRequest = {
            if (!isBusy) {
                if (startedSignedOut && step == RecoveryStep.SET_NEW_PASSWORD) {
                    Firebase.auth.signOut()
                }
                onDismiss()
            }
        },
        containerColor = ViolaNightDeep,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.LockReset, contentDescription = null, tint = GoldBright)
                Text(
                    text = if (step == RecoveryStep.VERIFY_OWNERSHIP) {
                        "نسيت كلمة المرور • استرجاع الحساب"
                    } else {
                        "تعيين كلمة مرور جديدة"
                    },
                    color = GoldBright,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (step == RecoveryStep.VERIFY_OWNERSHIP) {
                    Text(
                        text = "أدخل رقم الهاتف أو البريد الإلكتروني المرتبط بحسابك للتحقق من ملكيته ثم تغيير كلمة المرور.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PinkBlossom
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = methodTab == RecoveryMethodTab.PHONE,
                            onClick = {
                                methodTab = RecoveryMethodTab.PHONE
                                errorMessage = null
                                infoMessage = null
                            },
                            label = { Text("برقم الهاتف") },
                            leadingIcon = {
                                Icon(Icons.Filled.Phone, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.weight(1f).testTag("recovery_tab_phone")
                        )
                        FilterChip(
                            selected = methodTab == RecoveryMethodTab.EMAIL,
                            onClick = {
                                methodTab = RecoveryMethodTab.EMAIL
                                verificationId = null
                                otpCode = ""
                                errorMessage = null
                                infoMessage = null
                            },
                            label = { Text("بالبريد الإلكتروني") },
                            leadingIcon = {
                                Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.weight(1f).testTag("recovery_tab_email")
                        )
                    }

                    if (methodTab == RecoveryMethodTab.PHONE) {
                        OutlinedCard(
                            onClick = { showCountryPicker = true },
                            modifier = Modifier.fillMaxWidth().testTag("recovery_country_picker"),
                            border = BorderStroke(1.dp, MagentaNeon.copy(alpha = 0.55f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(selectedCountry.flag, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${selectedCountry.nameAr} (${selectedCountry.dialCode})",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                Icon(Icons.Filled.ArrowDropDown, contentDescription = "اختر الدولة", tint = GoldBright)
                            }
                        }

                        if (verificationId == null) {
                            OutlinedTextField(
                                value = phoneInput,
                                onValueChange = { phoneInput = it.filter { ch -> ch.isDigit() } },
                                label = { Text("رقم الهاتف المرتبط بالحساب") },
                                placeholder = { Text("7701234567") },
                                prefix = {
                                    Text("${selectedCountry.dialCode} ", color = GoldBright, fontWeight = FontWeight.Bold)
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("recovery_phone_input")
                            )

                            GoldPrimaryButton(
                                text = "إرسال رمز التحقق لاسترجاع الحساب",
                                icon = Icons.Filled.Sms,
                                loading = isBusy,
                                testTag = "recovery_send_sms_button",
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    val digits = phoneInput.trimStart('0').trim()
                                    if (digits.length < 6) {
                                        errorMessage = "أدخل رقم الهاتف المرتبط بالحساب بشكل صحيح"
                                        return@GoldPrimaryButton
                                    }
                                    errorMessage = null
                                    isBusy = true
                                    val fullE164 = AccountPasswordHelper.buildE164Phone(selectedCountry.dialCode, digits)
                                    startPhoneVerification(
                                        context = context,
                                        phoneNumberE164 = fullE164,
                                        scope = scope,
                                        onCodeSent = { vid ->
                                            isBusy = false
                                            verificationId = vid
                                            infoMessage = "تم إرسال رمز التحقق SMS إلى $fullE164"
                                        },
                                        onAutoVerified = {
                                            loadVerifiedAccount(expectedEmail = null)
                                        },
                                        onError = { msg ->
                                            isBusy = false
                                            errorMessage = msg
                                        }
                                    )
                                }
                            )
                        } else {
                            OutlinedTextField(
                                value = otpCode,
                                onValueChange = { otpCode = it.filter { ch -> ch.isDigit() }.take(6) },
                                label = { Text("أدخل رمز التحقق (6 أرقام)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("recovery_otp_input")
                            )
                            GoldPrimaryButton(
                                text = "تأكيد الرمز واسترجاع الحساب",
                                icon = Icons.Filled.Verified,
                                loading = isBusy,
                                testTag = "recovery_verify_otp_button",
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    val vid = verificationId ?: return@GoldPrimaryButton
                                    if (otpCode.length < 6) {
                                        errorMessage = "أدخل رمز التحقق كاملاً"
                                        return@GoldPrimaryButton
                                    }
                                    errorMessage = null
                                    isBusy = true
                                    verifyPhoneOtpCode(
                                        verificationId = vid,
                                        smsCode = otpCode,
                                        scope = scope,
                                        onSuccess = {
                                            loadVerifiedAccount(expectedEmail = null)
                                        },
                                        onError = { msg ->
                                            isBusy = false
                                            errorMessage = msg
                                        }
                                    )
                                }
                            )
                            TextButton(
                                onClick = { verificationId = null; otpCode = ""; errorMessage = null; infoMessage = null },
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            ) {
                                Text("تعديل رقم الهاتف", color = PinkBlossom)
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = emailInput,
                            onValueChange = { emailInput = it.trim().take(200) },
                            label = { Text("البريد الإلكتروني المرتبط بالحساب") },
                            placeholder = { Text("name@gmail.com") },
                            leadingIcon = { Icon(Icons.Filled.AlternateEmail, contentDescription = null, tint = PinkBlossom) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("recovery_email_input")
                        )

                        GoldPrimaryButton(
                            text = "التحقق عبر Google واسترجاع الحساب",
                            icon = Icons.Filled.MarkEmailRead,
                            loading = isBusy,
                            testTag = "recovery_verify_email_button",
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val cleanEmail = emailInput.trim()
                                if (!AccountPasswordHelper.isValidEmailFormat(cleanEmail)) {
                                    errorMessage = "أدخل بريداً إلكترونياً صحيحاً مرتبطاً بحسابك"
                                    return@GoldPrimaryButton
                                }
                                errorMessage = null
                                isBusy = true
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = {
                                        loadVerifiedAccount(expectedEmail = cleanEmail)
                                    },
                                    onAuthError = { msg ->
                                        isBusy = false
                                        errorMessage = msg
                                    },
                                    scope = scope,
                                    onAuthCancelled = { msg ->
                                        isBusy = false
                                        errorMessage = msg
                                    }
                                )
                            }
                        )
                    }
                } else {
                    val account = recoveredAccount
                    if (account != null) {
                        Surface(
                            color = EmeraldOnline.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, EmeraldOnline.copy(alpha = 0.55f))
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = EmeraldOnline, modifier = Modifier.size(18.dp))
                                    Text("تم استرجاع الحساب بنجاح ✓", color = EmeraldOnline, fontWeight = FontWeight.Bold)
                                }
                                Text(
                                    text = "${account.displayName} • كود #${account.referralCode}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = GoldBright,
                                    fontWeight = FontWeight.Bold
                                )
                                val linkedContact = account.phoneNumber.ifBlank { account.email }
                                if (linkedContact.isNotBlank()) {
                                    Text(
                                        text = "المرتبط بـ: $linkedContact",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PinkBlossom
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = newPassword,
                        onValueChange = { newPassword = it.take(64) },
                        label = { Text("كلمة المرور الجديدة (6 أحرف+)") },
                        leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = GoldBright) },
                        trailingIcon = {
                            IconButton(onClick = { newPwdVisible = !newPwdVisible }) {
                                Icon(
                                    if (newPwdVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = "إظهار أو إخفاء كلمة المرور"
                                )
                            }
                        },
                        visualTransformation = if (newPwdVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("recovery_new_password_input")
                    )

                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it.take(64) },
                        label = { Text("تأكيد كلمة المرور الجديدة") },
                        leadingIcon = { Icon(Icons.Filled.LockReset, contentDescription = null, tint = PinkBlossom) },
                        trailingIcon = {
                            IconButton(onClick = { confirmPwdVisible = !confirmPwdVisible }) {
                                Icon(
                                    if (confirmPwdVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = "إظهار أو إخفاء التأكيد"
                                )
                            }
                        },
                        visualTransformation = if (confirmPwdVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("recovery_confirm_password_input")
                    )

                    GoldPrimaryButton(
                        text = "تغيير كلمة المرور والدخول للحساب",
                        icon = Icons.Filled.CheckCircle,
                        loading = isBusy,
                        testTag = "recovery_save_password_button",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val accountObj = recoveredAccount ?: return@GoldPrimaryButton
                            when {
                                newPassword.length < 6 -> {
                                    errorMessage = "كلمة المرور الجديدة يجب أن تكون 6 أحرف أو أرقام على الأقل"
                                }
                                newPassword != confirmPassword -> {
                                    errorMessage = "كلمتا المرور غير متطابقتين"
                                }
                                else -> {
                                    errorMessage = null
                                    isBusy = true
                                    scope.launch {
                                        val hash = AccountPasswordHelper.hashPassword(newPassword)
                                        repository.updatePasswordHash(hash)
                                            .onSuccess {
                                                val contact = accountObj.phoneNumber.ifBlank { accountObj.email }
                                                AccountPasswordHelper.saveAccountCredentials(
                                                    context = context,
                                                    userId = accountObj.userId,
                                                    displayName = accountObj.displayName,
                                                    contact = contact,
                                                    countryCode = accountObj.countryCode,
                                                    referralCode = accountObj.referralCode,
                                                    passwordHash = hash
                                                )
                                                if (contact.isNotBlank()) {
                                                    AccountPasswordHelper.saveSystemPasswordCredential(
                                                        context = context,
                                                        credentialManager = credentialManager,
                                                        accountId = contact,
                                                        rawPassword = newPassword,
                                                        scope = scope
                                                    )
                                                }
                                                isBusy = false
                                                onRecoveryComplete(accountObj.displayName)
                                            }
                                            .onFailure { err ->
                                                isBusy = false
                                                errorMessage = err.message ?: friendlyArabicError(err)
                                            }
                                    }
                                }
                            }
                        }
                    )
                }

                if (infoMessage != null) {
                    Text(
                        text = infoMessage ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldOnline
                    )
                }

                if (errorMessage != null) {
                    Surface(
                        color = RubyAlert.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RubyAlert.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = errorMessage ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                enabled = !isBusy,
                onClick = {
                    if (startedSignedOut && step == RecoveryStep.SET_NEW_PASSWORD) {
                        Firebase.auth.signOut()
                    }
                    onDismiss()
                },
                modifier = Modifier.testTag("recovery_cancel_button")
            ) {
                Text(
                    if (step == RecoveryStep.SET_NEW_PASSWORD && startedSignedOut) "إلغاء وتسجيل الخروج"
                    else "إغلاق"
                )
            }
        }
    )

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

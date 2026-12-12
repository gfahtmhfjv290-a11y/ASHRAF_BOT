package com.example.data

import android.content.Context
import android.util.Log
import androidx.credentials.CreatePasswordRequest
import androidx.credentials.CredentialManager
import androidx.credentials.exceptions.CreateCredentialCancellationException
import androidx.credentials.exceptions.CreateCredentialException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.security.SecureRandom

data class SavedAccountCredentials(
    val userId: String,
    val displayName: String,
    val contact: String,
    val countryCode: String,
    val referralCode: String,
    val passwordHash: String
)

object AccountPasswordHelper {
    private const val PREFS_NAME = "viola_saved_credentials"
    private const val KEY_UID = "saved_uid"
    private const val KEY_DISPLAY_NAME = "saved_display_name"
    private const val KEY_CONTACT = "saved_contact"
    private const val KEY_COUNTRY_CODE = "saved_country_code"
    private const val KEY_REFERRAL_CODE = "saved_referral_code"
    private const val KEY_PASSWORD_HASH = "saved_password_hash"

    fun hashPassword(rawPassword: String): String {
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        val saltHex = salt.joinToString("") { "%02x".format(it) }
        val digestHex = sha256Hex(saltHex + rawPassword)
        return "$saltHex:$digestHex"
    }

    fun verifyPassword(rawPassword: String, storedSaltedHash: String): Boolean {
        val parts = storedSaltedHash.split(":")
        if (parts.size != 2) return false
        val (saltHex, expectedHex) = parts
        if (saltHex.isBlank() || expectedHex.isBlank()) return false
        val actualHex = sha256Hex(saltHex + rawPassword)
        return MessageDigest.isEqual(
            actualHex.toByteArray(Charsets.UTF_8),
            expectedHex.toByteArray(Charsets.UTF_8)
        )
    }

    private fun sha256Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun saveAccountCredentials(
        context: Context,
        userId: String,
        displayName: String,
        contact: String,
        countryCode: String,
        referralCode: String,
        passwordHash: String
    ) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_UID, userId)
            .putString(KEY_DISPLAY_NAME, displayName)
            .putString(KEY_CONTACT, contact)
            .putString(KEY_COUNTRY_CODE, countryCode)
            .putString(KEY_REFERRAL_CODE, referralCode)
            .putString(KEY_PASSWORD_HASH, passwordHash)
            .apply()
    }

    fun getSavedAccountCredentials(context: Context): SavedAccountCredentials? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val uid = prefs.getString(KEY_UID, null).orEmpty()
        val contact = prefs.getString(KEY_CONTACT, null).orEmpty()
        val hash = prefs.getString(KEY_PASSWORD_HASH, null).orEmpty()
        if (uid.isBlank() || contact.isBlank() || hash.isBlank()) return null
        return SavedAccountCredentials(
            userId = uid,
            displayName = prefs.getString(KEY_DISPLAY_NAME, "").orEmpty(),
            contact = contact,
            countryCode = prefs.getString(KEY_COUNTRY_CODE, "+964").orEmpty(),
            referralCode = prefs.getString(KEY_REFERRAL_CODE, "").orEmpty(),
            passwordHash = hash
        )
    }

    fun saveSystemPasswordCredential(
        context: Context,
        credentialManager: CredentialManager,
        accountId: String,
        rawPassword: String,
        scope: CoroutineScope
    ) {
        val activity = context.findActivity() ?: return
        val cleanId = accountId.trim()
        if (cleanId.isBlank() || rawPassword.length < 6) return
        scope.launch {
            try {
                val request = CreatePasswordRequest(id = cleanId, password = rawPassword)
                credentialManager.createCredential(activity, request)
            } catch (e: CancellationException) {
                throw e
            } catch (_: CreateCredentialCancellationException) {
                Log.d("Auth", "User dismissed saving password in Android Credential Manager")
            } catch (e: CreateCredentialException) {
                Log.d("Auth", "Credential Manager password save unavailable: ${e.message}")
            } catch (e: Exception) {
                Log.w("Auth", "Could not invoke password save dialog: ${e.message}")
            }
        }
    }

    fun isValidEmailFormat(email: String): Boolean {
        val trimmed = email.trim()
        if (trimmed.length < 5 || trimmed.length > 200 || trimmed.contains(" ")) return false
        val atIdx = trimmed.indexOf('@')
        if (atIdx <= 0) return false
        val domain = trimmed.substring(atIdx + 1)
        val dotIdx = domain.indexOf('.')
        return dotIdx > 0 && dotIdx < domain.length - 1
    }

    fun buildE164Phone(dialCode: String, localDigits: String): String {
        val cleanDial = if (dialCode.startsWith("+")) dialCode.trim() else "+${dialCode.filter { it.isDigit() }}"
        val digits = localDigits.filter { it.isDigit() }.trimStart('0')
        return "$cleanDial$digits"
    }

    fun phonesMatch(a: String, b: String): Boolean {
        val da = a.filter { it.isDigit() }.trimStart('0')
        val db = b.filter { it.isDigit() }.trimStart('0')
        if (da.length < 6 || db.length < 6) return false
        return da == db || da.endsWith(db) || db.endsWith(da)
    }
}


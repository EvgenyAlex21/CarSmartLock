package com.novadrive.security

import android.content.Context
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Local app-entry lock. It is independent from StarLine/TENET credentials and sessions. */
class AppLockManager(context: Context, private val vault: AndroidSecretVault) {
    private val prefs = context.getSharedPreferences("novadrive.app_lock", Context.MODE_PRIVATE)

    val isConfigured: Boolean get() = prefs.getBoolean(KEY_CONFIGURED, false)
    val biometricEnabled: Boolean get() = prefs.getBoolean(KEY_BIOMETRIC, false)
    val lockoutUntilMillis: Long get() = prefs.getLong(KEY_LOCKOUT_UNTIL, 0L)
    val failedAttempts: Int get() = prefs.getInt(KEY_FAILED_ATTEMPTS, 0)

    fun configurePin(pin: String) {
        require(AppPinPolicy.isValid(pin)) { AppPinPolicy.validationError(pin) ?: "Invalid PIN" }
        val salt = ByteArray(16).also(SecureRandom()::nextBytes)
        vault.put(KEY_SALT, android.util.Base64.encodeToString(salt, android.util.Base64.NO_WRAP))
        vault.put(KEY_HASH, android.util.Base64.encodeToString(derive(pin, salt), android.util.Base64.NO_WRAP))
        prefs.edit()
            .putBoolean(KEY_CONFIGURED, true)
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKOUT_UNTIL, 0L)
            .apply()
    }

    fun verifyPin(pin: String): Boolean {
        if (!isConfigured || !pin.matches(Regex("\\d{6}"))) return false
        val saltText = vault.get(KEY_SALT) ?: return false
        val hashText = vault.get(KEY_HASH) ?: return false
        val salt = android.util.Base64.decode(saltText, android.util.Base64.NO_WRAP)
        val expected = android.util.Base64.decode(hashText, android.util.Base64.NO_WRAP)
        val actual = derive(pin, salt)
        val valid = MessageDigest.isEqual(expected, actual)
        if (valid) {
            prefs.edit().putInt(KEY_FAILED_ATTEMPTS, 0).putLong(KEY_LOCKOUT_UNTIL, 0L).apply()
        } else {
            val attempts = failedAttempts + 1
            val delay = if (attempts >= 5) 30_000L else 0L
            prefs.edit()
                .putInt(KEY_FAILED_ATTEMPTS, if (attempts >= 5) 0 else attempts)
                .putLong(KEY_LOCKOUT_UNTIL, if (delay > 0) System.currentTimeMillis() + delay else 0L)
                .apply()
        }
        return valid
    }

    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC, enabled).apply()
    }

    fun resetAfterDeviceCredential() {
        vault.remove(KEY_SALT)
        vault.remove(KEY_HASH)
        prefs.edit()
            .putBoolean(KEY_CONFIGURED, false)
            .putBoolean(KEY_BIOMETRIC, false)
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKOUT_UNTIL, 0L)
            .apply()
    }

    private fun derive(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, HASH_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private companion object {
        const val KEY_CONFIGURED = "pin_configured"
        const val KEY_BIOMETRIC = "biometric_enabled"
        const val KEY_FAILED_ATTEMPTS = "failed_attempts"
        const val KEY_LOCKOUT_UNTIL = "lockout_until"
        const val KEY_SALT = "app_lock.pin_salt"
        const val KEY_HASH = "app_lock.pin_hash"
        const val PBKDF2_ITERATIONS = 180_000
        const val HASH_BITS = 256
    }
}

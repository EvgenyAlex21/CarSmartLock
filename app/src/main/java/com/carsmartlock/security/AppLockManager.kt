package com.carsmartlock.security

import android.content.Context
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Local app-entry lock. It is independent from StarLine/TENET credentials and sessions. */
class AppLockManager(context: Context, private val vault: AndroidSecretVault) {
    private val prefs = context.getSharedPreferences("carsmartlock.app_lock", Context.MODE_PRIVATE)

    val isConfigured: Boolean get() = prefs.getBoolean(KEY_CONFIGURED, false)
    val biometricEnabled: Boolean get() = prefs.getBoolean(KEY_BIOMETRIC, false)
    val lockoutUntilMillis: Long get() = prefs.getLong(KEY_LOCKOUT_UNTIL, 0L)
    val failedAttempts: Int get() = prefs.getInt(KEY_FAILED_ATTEMPTS, 0)

    data class BackgroundSession(val atMillis: Long, val wasUnlocked: Boolean)

    /** Store the moment the app leaves foreground and whether it was already locked. */
    fun recordBackgrounded(wasUnlocked: Boolean, nowMillis: Long = System.currentTimeMillis()) {
        prefs.edit()
            .putLong(KEY_BACKGROUNDED_AT, nowMillis)
            .putBoolean(KEY_WAS_UNLOCKED_AT_BACKGROUND, wasUnlocked)
            .commit()
    }

    /**
     * Restores a running session only if it was unlocked before backgrounding and returned
     * within the one-minute grace period. A missing timestamp stays locked (cold start).
     */
    fun restoreSessionWithinGrace(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val backgroundSession = consumeBackgroundedSession() ?: return false
        val elapsed = nowMillis - backgroundSession.atMillis
        return backgroundSession.wasUnlocked && elapsed in 0 until BACKGROUND_GRACE_MILLIS
    }

    /** Consumes the timestamp on foreground; null means there was no recorded backgrounding. */
    fun consumeBackgroundedSession(): BackgroundSession? {
        val timestamp = prefs.getLong(KEY_BACKGROUNDED_AT, 0L)
        val wasUnlocked = prefs.getBoolean(KEY_WAS_UNLOCKED_AT_BACKGROUND, false)
        prefs.edit().remove(KEY_BACKGROUNDED_AT).remove(KEY_WAS_UNLOCKED_AT_BACKGROUND).commit()
        return if (timestamp > 0L) BackgroundSession(timestamp, wasUnlocked) else null
    }

    fun clearBackgroundedAt() {
        prefs.edit().remove(KEY_BACKGROUNDED_AT).remove(KEY_WAS_UNLOCKED_AT_BACKGROUND).apply()
    }

    fun configurePin(pin: String) {
        require(AppPinPolicy.isValid(pin)) { AppPinPolicy.validationError(pin) ?: "Invalid PIN" }
        val salt = ByteArray(16).also(SecureRandom()::nextBytes)
        vault.put(KEY_SALT, android.util.Base64.encodeToString(salt, android.util.Base64.NO_WRAP))
        vault.put(KEY_HASH, android.util.Base64.encodeToString(derive(pin, salt), android.util.Base64.NO_WRAP))
        prefs.edit()
            .putBoolean(KEY_CONFIGURED, true)
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putInt(KEY_LOCKOUT_LEVEL, 0)
            .putLong(KEY_LOCKOUT_UNTIL, 0L)
            .remove(KEY_BACKGROUNDED_AT)
            .remove(KEY_WAS_UNLOCKED_AT_BACKGROUND)
            .apply()
    }

    fun verifyPin(pin: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (!isConfigured || !pin.matches(Regex("\\d{6}"))) return false
        if (nowMillis < lockoutUntilMillis) return false
        val saltText = vault.get(KEY_SALT) ?: return false
        val hashText = vault.get(KEY_HASH) ?: return false
        val salt = android.util.Base64.decode(saltText, android.util.Base64.NO_WRAP)
        val expected = android.util.Base64.decode(hashText, android.util.Base64.NO_WRAP)
        val actual = derive(pin, salt)
        val valid = MessageDigest.isEqual(expected, actual)
        if (valid) {
            prefs.edit()
                .putInt(KEY_FAILED_ATTEMPTS, 0)
                .putInt(KEY_LOCKOUT_LEVEL, 0)
                .putLong(KEY_LOCKOUT_UNTIL, 0L)
                .remove(KEY_BACKGROUNDED_AT)
                .remove(KEY_WAS_UNLOCKED_AT_BACKGROUND)
                .apply()
        } else {
            val attempts = failedAttempts + 1
            if (attempts >= FAILED_ATTEMPTS_BEFORE_LOCKOUT) {
                val level = prefs.getInt(KEY_LOCKOUT_LEVEL, 0).coerceIn(0, LOCKOUT_DURATIONS.size - 1)
                val delayMillis = LOCKOUT_DURATIONS[level]
                prefs.edit()
                    .putInt(KEY_FAILED_ATTEMPTS, 0)
                    .putInt(KEY_LOCKOUT_LEVEL, (level + 1).coerceAtMost(LOCKOUT_DURATIONS.size - 1))
                    .putLong(KEY_LOCKOUT_UNTIL, nowMillis + delayMillis)
                    .apply()
            } else {
                prefs.edit().putInt(KEY_FAILED_ATTEMPTS, attempts).apply()
            }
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
            .putInt(KEY_LOCKOUT_LEVEL, 0)
            .putLong(KEY_LOCKOUT_UNTIL, 0L)
            .remove(KEY_BACKGROUNDED_AT)
            .remove(KEY_WAS_UNLOCKED_AT_BACKGROUND)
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

    companion object {
        const val BACKGROUND_GRACE_MILLIS = 60_000L
        const val FAILED_ATTEMPTS_BEFORE_LOCKOUT = 3
        val LOCKOUT_DURATIONS = longArrayOf(30_000L, 60_000L, 300_000L)

        private const val KEY_CONFIGURED = "pin_configured"
        private const val KEY_BIOMETRIC = "biometric_enabled"
        private const val KEY_FAILED_ATTEMPTS = "failed_attempts"
        private const val KEY_LOCKOUT_LEVEL = "lockout_level"
        private const val KEY_LOCKOUT_UNTIL = "lockout_until"
        private const val KEY_BACKGROUNDED_AT = "backgrounded_at"
        private const val KEY_WAS_UNLOCKED_AT_BACKGROUND = "was_unlocked_at_background"
        private const val KEY_SALT = "app_lock.pin_salt"
        private const val KEY_HASH = "app_lock.pin_hash"
        private const val PBKDF2_ITERATIONS = 180_000
        private const val HASH_BITS = 256
    }
}

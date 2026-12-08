package com.example.jarvisoffline.security

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Handles secure storage and verification of the user's PIN using
 * PBKDF2WithHmacSHA256, plus a 3-strikes / 30-second lockout policy.
 */
class PinSecurityManager(context: Context) {

    companion object {
        private const val PREFS_NAME = "jarvis_pin_vault"
        private const val KEY_SALT = "pin_salt"
        private const val KEY_HASH = "pin_hash"
        private const val KEY_FAIL_COUNT = "pin_fail_count"
        private const val KEY_LOCK_UNTIL = "pin_lock_until"

        private const val DEFAULT_PIN = "1234"
        private const val ITERATIONS = 100_000
        private const val KEY_LENGTH_BITS = 256
        private const val MAX_ATTEMPTS = 3
        private const val LOCKOUT_MILLIS = 30_000L
    }

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        if (!prefs.contains(KEY_HASH)) {
            setPin(DEFAULT_PIN)
        }
    }

    sealed class PinResult {
        object Success : PinResult()
        data class Failure(val attemptsRemaining: Int) : PinResult()
        data class LockedOut(val millisRemaining: Long) : PinResult()
    }

    fun isLockedOut(): Boolean = lockRemainingMillis() > 0L

    fun lockRemainingMillis(): Long {
        val lockUntil = prefs.getLong(KEY_LOCK_UNTIL, 0L)
        val remaining = lockUntil - System.currentTimeMillis()
        return if (remaining > 0) remaining else 0L
    }

    fun setPin(newPin: String) {
        val salt = generateSalt()
        val hash = hashPin(newPin, salt)
        prefs.edit()
            .putString(KEY_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
            .putInt(KEY_FAIL_COUNT, 0)
            .putLong(KEY_LOCK_UNTIL, 0L)
            .apply()
    }

    fun verifyPin(candidate: String): PinResult {
        val remainingLock = lockRemainingMillis()
        if (remainingLock > 0L) {
            return PinResult.LockedOut(remainingLock)
        }

        val saltB64 = prefs.getString(KEY_SALT, null)
        val hashB64 = prefs.getString(KEY_HASH, null)
        if (saltB64 == null || hashB64 == null) {
            // Should not happen because of init{} seeding, but guard anyway.
            setPin(DEFAULT_PIN)
            return verifyPin(candidate)
        }

        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val expectedHash = Base64.decode(hashB64, Base64.NO_WRAP)
        val candidateHash = hashPin(candidate, salt)

        val matches = constantTimeEquals(expectedHash, candidateHash)
        return if (matches) {
            prefs.edit().putInt(KEY_FAIL_COUNT, 0).putLong(KEY_LOCK_UNTIL, 0L).apply()
            PinResult.Success
        } else {
            val failCount = prefs.getInt(KEY_FAIL_COUNT, 0) + 1
            if (failCount >= MAX_ATTEMPTS) {
                val lockUntil = System.currentTimeMillis() + LOCKOUT_MILLIS
                prefs.edit().putInt(KEY_FAIL_COUNT, 0).putLong(KEY_LOCK_UNTIL, lockUntil).apply()
                PinResult.LockedOut(LOCKOUT_MILLIS)
            } else {
                prefs.edit().putInt(KEY_FAIL_COUNT, failCount).apply()
                PinResult.Failure(MAX_ATTEMPTS - failCount)
            }
        }
    }

    private fun generateSalt(): ByteArray {
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        return salt
    }

    private fun hashPin(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return factory.generateSecret(spec).encoded
    }

    private fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
        if (a.size != b.size) return false
        var result = 0
        for (i in a.indices) {
            result = result or (a[i].toInt() xor b[i].toInt())
        }
        return result == 0
    }
}

// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.textremote.data

import android.content.Context
import android.content.SharedPreferences
import java.security.SecureRandom
import java.security.spec.KeySpec
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** The app's own settings, and its lock. */
class AppSettings(context: Context) {
    val prefs: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Whether opening the app asks for its PIN (or fingerprint). */
    val lockEnabled get() = prefs.getString(PIN_HASH, null) != null

    var biometric: Boolean
        get() = prefs.getBoolean("biometric", false)
        set(value) = prefs.edit().putBoolean("biometric", value).apply()

    /** Seconds in the background before the app locks again. */
    var lockAfter: Int
        get() = prefs.getInt("lock_after", 60)
        set(value) = prefs.edit().putInt("lock_after", value).apply()

    /** Whether widget buttons work without unlocking the app. */
    var widgetsSkipLock: Boolean
        get() = prefs.getBoolean("widgets_skip_lock", false)
        set(value) = prefs.edit().putBoolean("widgets_skip_lock", value).apply()

    /** Whether commands from widgets and the control screens are confirmed first. */
    var confirmCommands: Boolean
        get() = prefs.getBoolean("confirm_commands", true)
        set(value) = prefs.edit().putBoolean("confirm_commands", value).apply()

    /** Whether every command is confirmed first (not only those taking several SMS). */
    var confirmAll: Boolean
        get() = prefs.getBoolean("confirm_all", false)
        set(value) = prefs.edit().putBoolean("confirm_all", value).apply()

    /**
     * Simple mode: only the everyday controls, without device settings, editing, and the
     * thermostat's night setback switch.
     */
    var simpleMode: Boolean
        get() = simpleModeState.value
        set(value) {
            prefs.edit().putBoolean("simple_mode", value).apply()
            simpleModeState.value = value
        }

    /** [simpleMode], for the screens to follow. */
    val simpleModeState = androidx.compose.runtime.mutableStateOf(prefs.getBoolean("simple_mode", false))

    /** Whether the app opens straight into the device when there's only one. */
    var openSingleDevice: Boolean
        get() = prefs.getBoolean("open_single", true)
        set(value) = prefs.edit().putBoolean("open_single", value).apply()

    fun setPin(pin: String?) {
        if (pin == null) {
            prefs.edit().remove(PIN_HASH).remove(PIN_SALT).putBoolean("biometric", false).apply()
            return
        }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs.edit().putString(PIN_SALT, salt.hex()).putString(PIN_HASH, hash(pin, salt).hex()).apply()
    }

    fun checkPin(pin: String): Boolean {
        val salt = prefs.getString(PIN_SALT, null)?.unhex() ?: return false
        val stored = prefs.getString(PIN_HASH, null) ?: return false
        return java.security.MessageDigest.isEqual(hash(pin, salt).hex().toByteArray(), stored.toByteArray())
    }

    /** Wrong PINs in a row, and until when entering one is blocked. */
    var failures: Int
        get() = prefs.getInt("failures", 0)
        set(value) = prefs.edit().putInt("failures", value).apply()

    var blockedUntil: Long
        get() = prefs.getLong("blocked_until", 0)
        set(value) = prefs.edit().putLong("blocked_until", value).apply()

    private fun hash(pin: String, salt: ByteArray): ByteArray {
        val spec: KeySpec = PBEKeySpec(pin.toCharArray(), salt, 20_000, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }
    private fun String.unhex() = chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    private companion object {
        const val PIN_HASH = "pin_hash"
        const val PIN_SALT = "pin_salt"
    }
}

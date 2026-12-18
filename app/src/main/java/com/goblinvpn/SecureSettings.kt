package com.goblinvpn

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.security.MessageDigest
import java.security.SecureRandom

object SecureSettings {
    private const val PREFS_NAME = "goblin_secure"

    private fun preferences(context: Context) = EncryptedSharedPreferences.create(
        context,
        PREFS_NAME,
        MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun getSocksUsername(context: Context): String =
        preferences(context).getString("socks_username", "").orEmpty()

    fun getSocksPassword(context: Context): String =
        preferences(context).getString("socks_password", "").orEmpty()

    fun setSocksUsername(context: Context, value: String) {
        preferences(context).edit().putString("socks_username", value).apply()
    }

    fun setSocksPassword(context: Context, value: String) {
        preferences(context).edit().putString("socks_password", value).apply()
    }

    fun hasAppPin(context: Context): Boolean =
        preferences(context).getBoolean("app_pin_enabled", false)

    fun setAppPin(context: Context, pin: String) {
        require(pin.matches(Regex("[0-9]{4,6}"))) { "PIN must contain 4 to 6 digits" }
        val salt = ByteArray(16).also(SecureRandom()::nextBytes)
        val hash = hashPin(pin, salt)
        try {
            preferences(context).edit()
                .putString("app_pin_salt", Base64Codec.encode(salt))
                .putString("app_pin_hash", Base64Codec.encode(hash))
                .putBoolean("app_pin_enabled", true)
                .apply()
        } finally {
            salt.fill(0)
            hash.fill(0)
        }
    }

    fun verifyAppPin(context: Context, pin: String): Boolean {
        val securePreferences = preferences(context)
        val salt = Base64Codec.decode(securePreferences.getString("app_pin_salt", "").orEmpty())
            ?: return false
        val expected = Base64Codec.decode(securePreferences.getString("app_pin_hash", "").orEmpty())
            ?: run {
                salt.fill(0)
                return false
            }
        val actual = hashPin(pin, salt)
        return try {
            MessageDigest.isEqual(expected, actual)
        } finally {
            salt.fill(0)
            expected.fill(0)
            actual.fill(0)
        }
    }

    fun clearAppPin(context: Context) {
        preferences(context).edit()
            .remove("app_pin_salt")
            .remove("app_pin_hash")
            .remove("app_pin_enabled")
            .apply()
    }

    fun clear(context: Context) {
        preferences(context).edit()
            .remove("socks_username")
            .remove("socks_password")
            .apply()
    }

    private fun hashPin(pin: String, salt: ByteArray): ByteArray {
        val pinBytes = pin.toByteArray(Charsets.UTF_8)
        return try {
            MessageDigest.getInstance("SHA-256").run {
                update(salt)
                digest(pinBytes)
            }
        } finally {
            pinBytes.fill(0)
        }
    }

    fun migrateSocksCredentials(context: Context, plainPreferences: android.content.SharedPreferences) {
        val securePreferences = preferences(context)
        if (!securePreferences.contains("socks_username")) {
            val username = plainPreferences.getString("socks_username", "").orEmpty()
            if (username.isNotBlank()) securePreferences.edit().putString("socks_username", username).apply()
        }
        if (!securePreferences.contains("socks_password")) {
            val password = plainPreferences.getString("socks_password", "").orEmpty()
            if (password.isNotBlank()) securePreferences.edit().putString("socks_password", password).apply()
        }
        plainPreferences.edit()
            .remove("socks_username")
            .remove("socks_password")
            .apply()
    }
}

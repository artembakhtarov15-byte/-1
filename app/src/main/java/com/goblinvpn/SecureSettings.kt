package com.goblinvpn

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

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

    fun clear(context: Context) {
        preferences(context).edit()
            .remove("socks_username")
            .remove("socks_password")
            .apply()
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

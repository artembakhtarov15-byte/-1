package com.goblinvpn.settings

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.StateFlow

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    val repository = SettingsRepository(application)
    val state: StateFlow<SettingsUiState> = repository.state

    fun setBoolean(key: String, value: Boolean) = repository.setBoolean(key, value)
    fun setString(key: String, value: String) = repository.setString(key, value)
    fun setInt(key: String, value: Int) = repository.setInt(key, value)
    fun reset() = repository.reset()

    fun setTheme(value: String) {
        setString("theme", value)
        AppCompatDelegate.setDefaultNightMode(
            if (value == "Светлая") AppCompatDelegate.MODE_NIGHT_NO
            else if (value == "Авто") AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            else AppCompatDelegate.MODE_NIGHT_YES
        )
    }
    fun setProxyApps(value: Boolean) = setBoolean("proxy_apps", value)
    fun setMaterialYou(value: Boolean) = setBoolean("material_you", value)
    fun setAmoled(value: Boolean) = setBoolean("amoled", value)
    fun setTextSize(value: Int) = setInt("text_size", value)
    fun setConnectionStyle(value: String) = setString("connection_style", value)
    fun setPinConnection(value: Boolean) = setBoolean("pin_connection", value)
    fun setLanguage(value: String) = setString("language", value)
    fun setAppIcon(value: String) = setString("app_icon", value)
    fun setVibration(value: Boolean) = setBoolean("vibration", value)
    fun setDisableOnScreenLock(value: Boolean) = setBoolean("disable_on_screen_lock", value)
    fun setMemoryMonitor(value: Boolean) = setBoolean("memory_monitor", value)
}

package com.goblinvpn

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val MAIN_PREFS = "goblin_app"
private const val SELECTED_PROFILE = "selected_profile_uri"

data class MainUiState(
    val profiles: List<VlessProfile> = emptyList(),
    val selectedUri: String = "",
    val connected: Boolean = false,
    val status: String = "Отсоединён",
    val ping: String = "Пинг: не проверялся",
    val traffic: String = "Трафик: —"
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val profileStore = ProfileStore(application)
    private val preferences = application.getSharedPreferences(MAIN_PREFS, Context.MODE_PRIVATE)
    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        refreshProfiles()
    }

    fun refreshProfiles() {
        viewModelScope.launch(Dispatchers.IO) {
            val profiles = profileStore.all()
            val selectedUri = preferences.getString(SELECTED_PROFILE, "").orEmpty()
                .takeIf { uri -> profiles.any { it.rawUri == uri } }
                ?: profiles.firstOrNull()?.rawUri
                ?: ""
            _uiState.value = _uiState.value.copy(
                profiles = profiles,
                selectedUri = selectedUri
            )
        }
    }

    fun selectProfile(uri: String) {
        preferences.edit().putString(SELECTED_PROFILE, uri).apply()
        _uiState.value = _uiState.value.copy(selectedUri = uri)
    }

    fun importProfile(rawUri: String): VlessProfile? {
        val profile = VlessProfile.parse(rawUri) ?: return null
        profileStore.add(profile)
        profileStore.recordQr(rawUri)
        selectProfile(profile.rawUri)
        refreshProfiles()
        return profile
    }

    fun deleteSelectedProfile(): Boolean {
        val selected = selectedProfile() ?: return false
        profileStore.remove(selected)
        preferences.edit().remove(SELECTED_PROFILE).apply()
        _uiState.value = _uiState.value.copy(selectedUri = "")
        refreshProfiles()
        return true
    }

    fun selectedProfile(): VlessProfile? {
        val state = _uiState.value
        return state.profiles.firstOrNull { it.rawUri == state.selectedUri }
            ?: state.profiles.firstOrNull()
    }

    fun setVpnStatus(connected: Boolean, message: String) {
        _uiState.value = _uiState.value.copy(
            connected = connected,
            status = if (connected) "Подключено" else message.takeIf { it.isNotBlank() } ?: "Отсоединён"
        )
    }

    fun setPing(text: String) {
        _uiState.value = _uiState.value.copy(ping = text)
    }

    fun setTraffic(text: String) {
        _uiState.value = _uiState.value.copy(traffic = text)
    }
}

package com.goblinvpn

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.google.gson.JsonParser
import okhttp3.OkHttpClient
import okhttp3.Request

private const val MAIN_PREFS = "goblin_app"
private const val SELECTED_PROFILE = "selected_profile_uri"

data class MainUiState(
    val profiles: List<VlessProfile> = emptyList(),
    val selectedUri: String = "",
    val connected: Boolean = false,
    val status: String = "Отсоединён",
    val ping: String = "Пинг: не проверялся",
    val traffic: String = "Трафик: —",
    val subscriptionProfiles: List<SubscriptionProfile> = emptyList(),
    val expandedSubscriptionIds: Set<String> = emptySet(),
    val updateAvailable: Boolean = false,
    val updateTag: String = "",
    val updateUrl: String = "",
    val updateChecking: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val profileStore = ProfileStore(application)
    private val preferences = application.getSharedPreferences(MAIN_PREFS, Context.MODE_PRIVATE)
    private val _uiState = MutableStateFlow(MainUiState())
    private val vpnRestartChannel = Channel<String>(Channel.BUFFERED)
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()
    val vpnRestartRequests = vpnRestartChannel.receiveAsFlow()

    init {
        refreshProfiles()
        val subscriptions = SubscriptionStore.load(application)
        _uiState.value = _uiState.value.copy(subscriptionProfiles = subscriptions)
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

    fun toggleSubscriptionExpand(profileId: String) {
        val expanded = _uiState.value.expandedSubscriptionIds
        _uiState.value = _uiState.value.copy(
            expandedSubscriptionIds = if (profileId in expanded) expanded - profileId else expanded + profileId
        )
    }

    fun collapseAllSubscriptions() {
        _uiState.value = _uiState.value.copy(expandedSubscriptionIds = emptySet())
    }

    fun reloadSubscriptions() {
        val subscriptions = SubscriptionStore.load(getApplication())
        val validIds = subscriptions.mapTo(mutableSetOf()) { it.id }
        _uiState.value = _uiState.value.copy(
            subscriptionProfiles = subscriptions,
            expandedSubscriptionIds = _uiState.value.expandedSubscriptionIds.intersect(validIds)
        )
    }

    fun importSubscription(name: String, url: String?, payload: String, autoUpdateHours: Int? = null): Int {
        val servers = SubscriptionParser.decodeAndParse(payload)
        if (servers.isEmpty()) return 0
        val activeUri = preferences.getString(SELECTED_PROFILE, "").orEmpty()
        val existing = _uiState.value.subscriptionProfiles.firstOrNull { it.url == url }
        val activeServerId = servers.firstOrNull { it.rawConfig == activeUri }?.id
            ?: existing?.activeServerId?.takeIf { id -> servers.any { it.id == id } }
            ?: servers.first().id
        val profile = SubscriptionProfile(
            id = existing?.id ?: java.util.UUID.nameUUIDFromBytes((url ?: name).toByteArray()).toString(),
            name = name,
            url = url,
            servers = servers,
            activeServerId = activeServerId,
            expiresAt = existing?.expiresAt,
            autoUpdateHours = autoUpdateHours ?: existing?.autoUpdateHours
        )
        val profiles = (_uiState.value.subscriptionProfiles.filterNot { it.id == profile.id } + profile)
        _uiState.value = _uiState.value.copy(subscriptionProfiles = profiles)
        SubscriptionStore.save(getApplication(), profiles)

        servers.forEach { profileStore.add(VlessProfile.parse(it.rawConfig) ?: return@forEach) }
        refreshProfiles()
        selectServer(profile.id, activeServerId)
        return servers.size
    }

    fun refreshSubscription(name: String, url: String?, payload: String) {
        importSubscription(name, url, payload)
    }

    fun selectServer(profileId: String, serverId: String) {
        val profiles = _uiState.value.subscriptionProfiles
        val profile = profiles.firstOrNull { it.id == profileId } ?: return
        val server = profile.servers.firstOrNull { it.id == serverId } ?: return
        val shouldRestartVpn = _uiState.value.connected

        val updatedProfile = profile.copy(activeServerId = server.id)
        val updatedProfiles = profiles.map { if (it.id == profileId) updatedProfile else it }
        _uiState.value = _uiState.value.copy(subscriptionProfiles = updatedProfiles)
        SubscriptionStore.save(getApplication(), updatedProfiles)
        profileStore.add(VlessProfile.parse(server.rawConfig) ?: return)
        selectProfile(server.rawConfig)
        if (shouldRestartVpn) {
            viewModelScope.launch { vpnRestartChannel.send(server.rawConfig) }
        }
    }

    fun checkForUpdate(force: Boolean = false) {
        if (_uiState.value.updateChecking) return
        val preferences = getApplication<Application>().getSharedPreferences(MAIN_PREFS, Context.MODE_PRIVATE)
        val lastTag = preferences.getString("latest_tag", "").orEmpty()
        val now = System.currentTimeMillis()
        val lastCheck = preferences.getLong("last_update_check_millis", 0L)
        if (!force && lastTag.isNotBlank() && now - lastCheck < 6 * 60 * 60 * 1000L) {
            val current = getApplication<Application>().packageManager
                .getPackageInfo(getApplication<Application>().packageName, 0)
                .versionName.orEmpty()
            if (isNewerVersion(lastTag.removePrefix("v"), current)) {
                val apkUrl = preferences.getString("latest_apk_url", "").orEmpty()
                _uiState.value = _uiState.value.copy(
                    updateAvailable = true,
                    updateTag = lastTag,
                    updateUrl = apkUrl
                )
            }
            return
        }

        _uiState.value = _uiState.value.copy(updateChecking = true)
        viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching {
                val response = OkHttpClient().newCall(
                    Request.Builder()
                        .url("https://api.github.com/repos/artembakhtarov15-byte/-1/releases/latest")
                        .header("Accept", "application/vnd.github+json")
                        .build()
                ).execute()
                val body = response.use { it.body.string() }
                if (!response.isSuccessful) throw IllegalStateException("GitHub ответил ${response.code}")
                val root = JsonParser.parseString(body).asJsonObject
                val tag = root.get("tag_name")?.asString.orEmpty()
                val assets = root.getAsJsonArray("assets")
                val apkUrl = assets?.firstOrNull { asset ->
                    asset.asJsonObject.get("name")?.asString?.endsWith(".apk") == true
                }?.asJsonObject?.get("browser_download_url")?.asString.orEmpty()

                val current = getApplication<Application>().packageManager
                    .getPackageInfo(getApplication<Application>().packageName, 0)
                    .versionName.orEmpty()
                preferences.edit()
                    .putString("latest_tag", tag)
                    .putString("latest_apk_url", apkUrl)
                    .putLong("last_update_check_millis", System.currentTimeMillis())
                    .apply()
                if (isNewerVersion(tag.removePrefix("v"), current)) tag to apkUrl else "" to ""
            }.getOrElse { "" to "" }

            withContext(Dispatchers.Main) {
                _uiState.value = _uiState.value.copy(
                    updateChecking = false,
                    updateAvailable = result.first.isNotBlank() && result.second.isNotBlank(),
                    updateTag = result.first,
                    updateUrl = result.second
                )
            }
        }
    }

    fun dismissUpdate() {
        _uiState.value = _uiState.value.copy(updateAvailable = false)
    }

    private fun isNewerVersion(latest: String, current: String): Boolean {
        val latestParts = latest.split('.').mapNotNull { it.toIntOrNull() }
        val currentParts = current.split('.').mapNotNull { it.toIntOrNull() }
        for (index in 0 until maxOf(latestParts.size, currentParts.size)) {
            val left = latestParts.getOrElse(index) { 0 }
            val right = currentParts.getOrElse(index) { 0 }
            if (left != right) return left > right
        }
        return false
    }

    fun updateServerPing(profileId: String, serverId: String, pingMs: Int) {
        val profiles = _uiState.value.subscriptionProfiles.map { profile ->
            if (profile.id != profileId) profile else profile.copy(
                servers = profile.servers.map { server ->
                    if (server.id == serverId) server.copy(pingMs = pingMs) else server
                }
            )
        }
        _uiState.value = _uiState.value.copy(subscriptionProfiles = profiles)
        SubscriptionStore.save(getApplication(), profiles)
    }
}

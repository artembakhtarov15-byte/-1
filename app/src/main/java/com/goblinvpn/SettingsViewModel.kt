package com.goblinvpn

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SettingsViewModel(private val repository: SettingsRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.settings.collect { _uiState.value = it }
        }
    }

    fun setAppProxyEnabled(enabled: Boolean) = repository.setAppProxyEnabled(enabled)
    fun setProxiedApps(packages: Set<String>) = repository.setProxiedApps(packages)
    fun setTheme(theme: String) = repository.setTheme(theme)
    fun setBooleanOption(key: String, value: Boolean) = repository.setBooleanOption(key, value)
    fun setStringOption(key: String, value: String) = repository.setStringOption(key, value)
    fun setIntOption(key: String, value: Int) = repository.setIntOption(key, value)
    fun addExcludedRoutes(routes: List<String>, applyNow: Boolean) =
        repository.addExcludedRoutes(routes, applyNow)
    fun setAutoConnect(enabled: Boolean) = repository.setAutoConnect(enabled)
    fun setBlockIpv6(enabled: Boolean) = repository.setBlockIpv6(enabled)
    fun setAutoRefreshSubscription(enabled: Boolean) = repository.setAutoRefreshSubscription(enabled)
    fun setSubscriptionRefreshHours(hours: Int) = repository.setSubscriptionRefreshHours(hours)
    fun setDns(primary: String, secondary: String) = repository.setDns(primary, secondary)
    fun setProvider(provider: String) = repository.setProvider(provider)
    fun setPingProvider(provider: String) = repository.setPingProvider(provider)
    fun setDisconnectOnLock(enabled: Boolean) = repository.setDisconnectOnLock(enabled)
    fun setMemoryMonitoring(enabled: Boolean) = repository.setMemoryMonitoring(enabled)
    fun setCore(core: String) = repository.setCore(core)
    fun setLogLevel(level: String) = repository.setLogLevel(level)
    fun setLogDuration(duration: String) = repository.setLogDuration(duration)
    fun reset() = repository.reset()
}

class SettingsViewModelFactory(
    private val repository: SettingsRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (!modelClass.isAssignableFrom(SettingsViewModel::class.java)) {
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
        return SettingsViewModel(repository) as T
    }
}

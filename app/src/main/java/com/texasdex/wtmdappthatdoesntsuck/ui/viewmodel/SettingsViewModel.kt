package com.texasdex.wtmdappthatdoesntsuck.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.texasdex.wtmdappthatdoesntsuck.data.repository.SongRepository
import com.texasdex.wtmdappthatdoesntsuck.data.sync.WebDavSyncManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class SettingsViewModel(private val repository: SongRepository, private val syncManager: WebDavSyncManager) : ViewModel() {

    private val _apiUrl = MutableStateFlow(repository.getApiUrl())
    val apiUrl: StateFlow<String> = _apiUrl

    private val _preferredService = MutableStateFlow(repository.getPreferredService())
    val preferredService: StateFlow<String> = _preferredService

    private val _webDavEnabled = MutableStateFlow(repository.isWebDavEnabled())
    val webDavEnabled: StateFlow<Boolean> = _webDavEnabled

    private val _webDavUrl = MutableStateFlow(repository.getWebDavUrl())
    val webDavUrl: StateFlow<String> = _webDavUrl

    private val _webDavUser = MutableStateFlow(repository.getWebDavUser())
    val webDavUser: StateFlow<String> = _webDavUser

    private val _webDavPass = MutableStateFlow(repository.getWebDavPass())
    val webDavPass: StateFlow<String> = _webDavPass

    private val _webDavEncryptionKey = MutableStateFlow(repository.getWebDavEncryptionKey())
    val webDavEncryptionKey: StateFlow<String> = _webDavEncryptionKey

    private val _webDavCertAlias = MutableStateFlow(repository.getWebDavCertAlias())
    val webDavCertAlias: StateFlow<String?> = _webDavCertAlias

    private val _webDavInfoExpanded = MutableStateFlow(repository.isWebDavInfoExpanded())
    val webDavInfoExpanded: StateFlow<Boolean> = _webDavInfoExpanded

    fun setApiUrl(url: String) {
        _apiUrl.value = url
        repository.setApiUrl(url)
    }

    fun setPreferredService(service: String) {
        _preferredService.value = service
        repository.setPreferredService(service)
    }

    fun setWebDavUrl(url: String) {
        _webDavUrl.value = url
        repository.setWebDavUrl(url)
        repository.setWebDavError(null)
    }

    fun setWebDavUser(user: String) {
        _webDavUser.value = user
        repository.setWebDavUser(user)
        repository.setWebDavError(null)
    }

    fun setWebDavPass(pass: String) {
        _webDavPass.value = pass
        repository.setWebDavPass(pass)
        repository.setWebDavError(null)
    }

    fun setWebDavEncryptionKey(key: String) {
        _webDavEncryptionKey.value = key
        repository.setWebDavEncryptionKey(key)
        repository.setWebDavError(null)
    }

    fun setWebDavCertAlias(alias: String?) {
        _webDavCertAlias.value = alias
        repository.setWebDavCertAlias(alias)
        repository.setWebDavError(null)
    }

    fun setWebDavEnabled(enabled: Boolean) {
        _webDavEnabled.value = enabled
        repository.setWebDavEnabled(enabled)
        repository.setWebDavError(null)
    }

    fun setWebDavInfoExpanded(expanded: Boolean) {
        _webDavInfoExpanded.value = expanded
        repository.setWebDavInfoExpanded(expanded)
    }

    fun testWebDav(onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val result = syncManager.testConnection()
            onResult(result)
        }
    }

    fun exportBackup(onResult: (String) -> Unit) {
        viewModelScope.launch {
            val json = repository.exportLikedSongsToJson()
            onResult(json)
        }
    }

    fun importBackup(json: String, onComplete: () -> Unit) {
        viewModelScope.launch {
            try {
                repository.importLikedSongsFromJson(json)
                onComplete()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    companion object {
        val MUSIC_SERVICES = listOf("None", "Spotify", "YouTube Music", "Apple Music", "Tidal", "Amazon Music")
    }

    class Factory(
        private val repository: SongRepository,
        private val syncManager: WebDavSyncManager
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(repository, syncManager) as T
        }
    }
}

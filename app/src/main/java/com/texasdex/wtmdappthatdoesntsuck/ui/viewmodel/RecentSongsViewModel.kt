package com.texasdex.wtmdappthatdoesntsuck.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.texasdex.wtmdappthatdoesntsuck.data.repository.SongRepository
import com.texasdex.wtmdappthatdoesntsuck.data.sync.WebDavSyncManager
import com.texasdex.wtmdappthatdoesntsuck.domain.model.Song
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class RecentSongsViewModel(
    private val repository: SongRepository,
    private val syncManager: WebDavSyncManager
) : ViewModel() {

    private val _songs = MutableStateFlow<List<Song>>(emptyList())
    val songs: StateFlow<List<Song>> = _songs

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _isIdle = MutableStateFlow(false)
    val isIdle: StateFlow<Boolean> = _isIdle

    private val _webDavError = MutableStateFlow(repository.getWebDavError())
    val webDavError: StateFlow<String?> = _webDavError

    val isSyncing: StateFlow<Boolean> = syncManager.isSyncing

    private var isRefreshing = false

    fun isWebDavEnabled() = repository.isWebDavEnabled()

    private var lastActivityTime = System.currentTimeMillis()

    init {
        loadRecentSongs(isUserInitiated = true)
        startAutoRefresh()
    }

    fun loadRecentSongs(isUserInitiated: Boolean = false) {
        if (isUserInitiated) {
            lastActivityTime = System.currentTimeMillis()
            _isIdle.value = false
            _isLoading.value = true
        }
        if (isRefreshing) return

        isRefreshing = true
        viewModelScope.launch {
            try {
                syncManager.sync()
                _webDavError.value = repository.getWebDavError()
                _songs.value = repository.getRecentSongs()
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                isRefreshing = false
                _isLoading.value = false
            }
        }
    }

    private fun startAutoRefresh() {
        viewModelScope.launch {
            while (true) {
                delay(60000)
                // Stop refreshing if inactive for more than 1 hour (3,600,000 ms)
                if (System.currentTimeMillis() - lastActivityTime > 3600000) {
                    _isIdle.value = true
                    continue
                }
                _isIdle.value = false
                loadRecentSongs(isUserInitiated = false)
            }
        }
    }

    fun toggleLike(song: Song) {
        lastActivityTime = System.currentTimeMillis()
        _isIdle.value = false

        // Optimistic update
        _songs.value = _songs.value.map {
            if (it.artist == song.artist && it.title == song.title && it.timestamp == song.timestamp) {
                val newLiked = !it.isLiked
                it.copy(
                    isLiked = newLiked,
                    likeCount = if (newLiked) it.likeCount + 1 else (it.likeCount - 1).coerceAtLeast(0)
                )
            } else it
        }

        viewModelScope.launch {
            syncManager.downloadAndMerge()
            repository.toggleLike(song)
            syncManager.upload()
            _webDavError.value = repository.getWebDavError()
            _songs.value = repository.getRecentSongs()
        }
    }

    fun addManualLike(artist: String, title: String) {
        lastActivityTime = System.currentTimeMillis()
        _isIdle.value = false
        viewModelScope.launch {
            syncManager.downloadAndMerge()
            repository.addManualLike(artist, title)
            syncManager.upload()
            _webDavError.value = repository.getWebDavError()
            _songs.value = repository.getRecentSongs()
        }
    }

    fun refreshWebDavError() {
        _webDavError.value = repository.getWebDavError()
    }

    fun dismissError() {
        _webDavError.value = null
    }

    class Factory(
        private val repository: SongRepository,
        private val syncManager: WebDavSyncManager
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return RecentSongsViewModel(repository, syncManager) as T
        }
    }
}

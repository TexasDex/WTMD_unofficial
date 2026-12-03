package com.texasdex.wtmdappthatdoesntsuck.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.texasdex.wtmdappthatdoesntsuck.data.repository.SongRepository
import com.texasdex.wtmdappthatdoesntsuck.data.sync.WebDavSyncManager
import com.texasdex.wtmdappthatdoesntsuck.domain.model.Song
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.Calendar

data class ArtistGroup(
    val artist: String,
    val totalLikes: Int,
    val songs: List<Song>
)

class LikedSongsViewModel(
    private val repository: SongRepository,
    private val syncManager: WebDavSyncManager
) : ViewModel() {

    enum class SortOrder { ARTIST, TITLE, RECENT, MOST_LIKED, MOST_LIKED_ARTIST }

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery

    private val _sortOrder = MutableStateFlow(SortOrder.RECENT)
    val sortOrder: StateFlow<SortOrder> = _sortOrder

    private val _selectedYear = MutableStateFlow<Int?>(null)
    val selectedYear: StateFlow<Int?> = _selectedYear

    val availableYears: StateFlow<List<Int>> = repository.getLikedSongs()
        .map { songs -> songs.mapNotNull { it.likedAtYear }.distinct().sortedDescending() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            repository.getLikedSongs().first().let { allSongs ->
                val currentYear = Calendar.getInstance().get(Calendar.YEAR)
                if (allSongs.any { it.likedAtYear == currentYear }) {
                    _selectedYear.value = currentYear
                }
            }
        }
    }

    val likedSongs: StateFlow<List<Song>> = combine(
        repository.getLikedSongs(),
        _searchQuery,
        _sortOrder,
        _selectedYear
    ) { songs, query, sort, year ->
        songs.filter {
            (it.artist.contains(query, ignoreCase = true) || it.title.contains(query, ignoreCase = true)) &&
                    (year == null || it.likedAtYear == year)
        }.let { filtered ->
            when (sort) {
                SortOrder.ARTIST -> filtered.sortedWith(
                    compareBy(String.CASE_INSENSITIVE_ORDER, Song::artist)
                        .thenBy(String.CASE_INSENSITIVE_ORDER, Song::title)
                        .thenByDescending { it.addedAt }
                )
                SortOrder.TITLE -> filtered.sortedWith(
                    compareBy(String.CASE_INSENSITIVE_ORDER, Song::title)
                        .thenBy(String.CASE_INSENSITIVE_ORDER, Song::artist)
                        .thenByDescending { it.addedAt }
                )
                SortOrder.RECENT -> filtered.sortedWith(
                    compareByDescending<Song> { it.addedAt }
                        .thenBy(String.CASE_INSENSITIVE_ORDER, Song::artist)
                        .thenBy(String.CASE_INSENSITIVE_ORDER, Song::title)
                )
                SortOrder.MOST_LIKED -> filtered.sortedWith(
                    compareByDescending<Song> { it.likeCount }
                        .thenBy(String.CASE_INSENSITIVE_ORDER, Song::artist)
                        .thenBy(String.CASE_INSENSITIVE_ORDER, Song::title)
                )
                SortOrder.MOST_LIKED_ARTIST -> filtered.sortedWith(
                    compareBy(String.CASE_INSENSITIVE_ORDER, Song::artist)
                        .thenBy(String.CASE_INSENSITIVE_ORDER, Song::title)
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val artistGroups: StateFlow<List<ArtistGroup>> = combine(
        repository.getLikedSongs(),
        _searchQuery,
        _selectedYear
    ) { songs, query, year ->
        songs.filter {
            (it.artist.contains(query, ignoreCase = true) || it.title.contains(query, ignoreCase = true)) &&
                    (year == null || it.likedAtYear == year)
        }
        .groupBy { it.artist }
        .map { (artist, artistSongs) ->
            val sortedSongs = artistSongs.sortedWith(
                compareByDescending<Song> { it.likeCount }
                    .thenBy(String.CASE_INSENSITIVE_ORDER, Song::title)
            )
            val totalLikes = sortedSongs.sumOf { it.likeCount }
            ArtistGroup(
                artist = artist,
                totalLikes = totalLikes,
                songs = sortedSongs
            )
        }
        .sortedWith(
            compareByDescending<ArtistGroup> { it.totalLikes }
                .thenBy(String.CASE_INSENSITIVE_ORDER, ArtistGroup::artist)
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setSelectedYear(year: Int?) {
        _selectedYear.value = year
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSortOrder(order: SortOrder) {
        _sortOrder.value = order
    }

    fun removeLike(song: Song) {
        viewModelScope.launch {
            repository.removeAllLikes(song.artist, song.title)
            syncManager.upload()
        }
    }

    class Factory(
        private val repository: SongRepository,
        private val syncManager: WebDavSyncManager
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LikedSongsViewModel(repository, syncManager) as T
        }
    }
}

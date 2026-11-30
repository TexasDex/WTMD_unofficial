package com.texasdex.wtmdappthatdoesntsuck.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.texasdex.wtmdappthatdoesntsuck.data.api.WTMDService
import com.texasdex.wtmdappthatdoesntsuck.data.local.PreferenceManager
import com.texasdex.wtmdappthatdoesntsuck.data.local.SongDao
import com.texasdex.wtmdappthatdoesntsuck.data.local.SongEntity
import com.texasdex.wtmdappthatdoesntsuck.domain.model.Song
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.*

class SongRepository(
    private val context: Context,
    private val apiService: WTMDService,
    private val songDao: SongDao,
    private val preferenceManager: PreferenceManager
) {
    private val gson = Gson()

    private val _preferredService = MutableStateFlow(preferenceManager.getPreferredService())
    val preferredServiceFlow: Flow<String> = _preferredService

    private fun getLocalArtPath(songId: String): String? {
        val directory = File(context.filesDir, "album_art")
        val file = File(directory, "$songId.webp")
        return if (file.exists()) file.absolutePath else null
    }

    suspend fun getRecentSongs(): List<Song> = withContext(Dispatchers.IO) {
        val url = preferenceManager.getApiUrl()
        val response = apiService.getRecentSongs(url)
        response.items.map { item ->
            val cleanTimestamp = item.timestamp.replace(" (et)", "")
            val isLikedSpecific = songDao.isLikedFuzzy(item.artist, item.title, cleanTimestamp)
            val isLikedEver = songDao.isLikedEverFuzzy(item.artist, item.title)
            
            val count = songDao.getLikeCountFuzzy(item.artist, item.title)
            val existing = songDao.getSongByMetadata(item.artist, item.title)
            
            Song(
                id = item.songId,
                title = item.title,
                artist = item.artist,
                timestamp = cleanTimestamp,
                coverArt = item.coverArt?.replace("http://", "https://"),
                isLiked = isLikedSpecific,
                isLikedBefore = isLikedEver && !isLikedSpecific,
                likeCount = count,
                localCoverArtPath = getLocalArtPath(item.songId),
                addedAt = existing?.addedAt ?: 0L
            )
        }
    }

    fun getLikedSongs(): Flow<List<Song>> {
        return songDao.getAllLikedSongs().map { entities ->
            entities.groupBy { it.artist + "|" + it.title }.map { (_, instances) ->
                val first = instances.first()
                val mostRecentAddedAt = instances.maxOf { it.addedAt }
                Song(
                    id = first.songId,
                    title = first.title,
                    artist = first.artist,
                    timestamp = first.timestamp,
                    coverArt = first.coverArt?.replace("http://", "https://"),
                    isLiked = true,
                    likeCount = instances.size,
                    likedAtYear = first.likedAtYear,
                    localCoverArtPath = getLocalArtPath(first.songId),
                    addedAt = mostRecentAddedAt
                )
            }
        }
    }

    suspend fun toggleLike(song: Song) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val isLikedSpecific = songDao.isLikedFuzzy(song.artist, song.title, song.timestamp)
        if (isLikedSpecific) {
            songDao.markAsDeletedFuzzy(song.artist, song.title, song.timestamp, now)
        } else {
            val existing = songDao.getSongByMetadataExact(song.artist, song.title, song.timestamp)
            if (existing == null || getLocalArtPath(song.id) == null) {
                downloadAndSaveArt(song.id, song.coverArt)
            }
            songDao.insertSong(
                SongEntity(
                    id = existing?.id ?: 0,
                    songId = song.id,
                    title = song.title,
                    artist = song.artist,
                    timestamp = song.timestamp,
                    coverArt = song.coverArt,
                    likedAtYear = Calendar.getInstance().get(Calendar.YEAR),
                    addedAt = existing?.addedAt ?: now,
                    isDeleted = false,
                    updatedAt = now
                )
            )
        }
    }

    suspend fun removeAllLikes(artist: String, title: String) = withContext(Dispatchers.IO) {
        songDao.markAllAsDeletedFuzzy(artist, title, System.currentTimeMillis())
    }

    suspend fun addManualLike(artist: String, title: String) = withContext(Dispatchers.IO) {
        val allLiked = songDao.getAllLikedSongs().first()
        
        fun normalize(s: String) = s.lowercase().replace(Regex("[^a-z0-9]"), "")
        
        val normalizedArtist = normalize(artist)
        val normalizedTitle = normalize(title)
        
        val existingMatch = allLiked.find { 
            normalize(it.artist) == normalizedArtist && normalize(it.title) == normalizedTitle 
        }
        
        val finalArtist = existingMatch?.artist ?: artist
        val finalTitle = existingMatch?.title ?: title
        val finalCoverArt = existingMatch?.coverArt
        val now = System.currentTimeMillis()
        
        songDao.insertSong(
            SongEntity(
                songId = existingMatch?.songId ?: "manual_${UUID.randomUUID()}",
                title = finalTitle,
                artist = finalArtist,
                timestamp = "Manual entry - ${java.text.SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()).format(Date())}",
                coverArt = finalCoverArt,
                likedAtYear = Calendar.getInstance().get(Calendar.YEAR),
                updatedAt = now
            )
        )
    }

    private suspend fun downloadAndSaveArt(songId: String, url: String?): String? = withContext(Dispatchers.IO) {
        if (url == null) return@withContext null
        val loader = ImageLoader(context)
        val request = ImageRequest.Builder(context)
            .data(url)
            .build()
        val result = loader.execute(request)
        if (result is SuccessResult) {
            val drawable = result.drawable
            if (drawable is BitmapDrawable) {
                val bitmap = drawable.bitmap
                val directory = File(context.filesDir, "album_art")
                if (!directory.exists()) directory.mkdirs()
                val file = File(directory, "$songId.webp")
                try {
                    FileOutputStream(file).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.WEBP, 90, out)
                    }
                    return@withContext file.absolutePath
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
        return@withContext null
    }

    suspend fun exportLikedSongsToJson(): String = withContext(Dispatchers.IO) {
        val entities = songDao.getAllSyncRecords()
        gson.toJson(entities)
    }

    suspend fun importLikedSongsFromJson(json: String) = withContext(Dispatchers.IO) {
        val type = object : TypeToken<List<SongEntity>>() {}.type
        val importedEntities: List<SongEntity> = gson.fromJson(json, type)
        importedEntities.forEach { remote ->
            val local = songDao.getSongByMetadataExact(remote.artist, remote.title, remote.timestamp)
            if (local == null) {
                // Only import if not deleted remotely, or import anyway and keep as deleted?
                // Standard CRDT says keep everything to be safe.
                if (!remote.isDeleted) downloadAndSaveArt(remote.songId, remote.coverArt)
                songDao.insertSong(remote.copy(id = 0))
            } else if (remote.updatedAt > local.updatedAt) {
                // Remote is newer, update local
                songDao.insertSong(remote.copy(id = local.id))
            }
        }
    }

    fun getApiUrl() = preferenceManager.getApiUrl()
    fun setApiUrl(url: String) = preferenceManager.setApiUrl(url)

    fun getPreferredService() = preferenceManager.getPreferredService()
    fun setPreferredService(service: String) {
        preferenceManager.setPreferredService(service)
        _preferredService.value = service
    }

    fun getWebDavUrl() = preferenceManager.getWebDavUrl()
    fun setWebDavUrl(url: String) = preferenceManager.setWebDavUrl(url)

    fun getWebDavUser() = preferenceManager.getWebDavUser()
    fun setWebDavUser(user: String) = preferenceManager.setWebDavUser(user)

    fun getWebDavPass() = preferenceManager.getWebDavPass()
    fun setWebDavPass(pass: String) = preferenceManager.setWebDavPass(pass)

    fun getWebDavEncryptionKey() = preferenceManager.getWebDavEncryptionKey()
    fun setWebDavEncryptionKey(key: String) = preferenceManager.setWebDavEncryptionKey(key)

    fun getWebDavCertAlias() = preferenceManager.getWebDavCertAlias()
    fun setWebDavCertAlias(alias: String?) = preferenceManager.setWebDavCertAlias(alias)

    fun isWebDavEnabled() = preferenceManager.isWebDavEnabled()
    fun setWebDavEnabled(enabled: Boolean) = preferenceManager.setWebDavEnabled(enabled)

    fun isWebDavInfoExpanded() = preferenceManager.isWebDavInfoExpanded()
    fun setWebDavInfoExpanded(expanded: Boolean) = preferenceManager.setWebDavInfoExpanded(expanded)

    fun getWebDavError() = preferenceManager.getWebDavError()
    fun setWebDavError(error: String?) = preferenceManager.setWebDavError(error)

    fun hasAcceptedUrlLookupWarning() = preferenceManager.hasAcceptedUrlLookupWarning()
    fun setHasAcceptedUrlLookupWarning(accepted: Boolean) = preferenceManager.setHasAcceptedUrlLookupWarning(accepted)
}

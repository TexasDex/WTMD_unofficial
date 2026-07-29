package com.texasdex.wtmdappthatdoesntsuck.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface SongDao {
    @Query("SELECT * FROM liked_songs WHERE isDeleted = 0 ORDER BY id DESC")
    fun getAllLikedSongs(): Flow<List<SongEntity>>

    @Query("SELECT * FROM liked_songs")
    suspend fun getAllSyncRecords(): List<SongEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSong(song: SongEntity)

    @Delete
    suspend fun deleteSong(song: SongEntity)

    @Query("UPDATE liked_songs SET isDeleted = 1, updatedAt = :now WHERE artist = :artist AND title = :title AND timestamp = :timestamp")
    suspend fun markAsDeletedFuzzy(artist: String, title: String, timestamp: String, now: Long)

    @Query("UPDATE liked_songs SET isDeleted = 1, updatedAt = :now WHERE artist = :artist AND title = :title")
    suspend fun markAllAsDeletedFuzzy(artist: String, title: String, now: Long)

    @Query("SELECT COUNT(*) FROM liked_songs WHERE artist = :artist AND title = :title AND isDeleted = 0")
    suspend fun getLikeCountFuzzy(artist: String, title: String): Int

    @Query("SELECT EXISTS(SELECT 1 FROM liked_songs WHERE artist = :artist AND title = :title AND timestamp = :timestamp AND isDeleted = 0)")
    suspend fun isLikedFuzzy(artist: String, title: String, timestamp: String): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM liked_songs WHERE artist = :artist AND title = :title AND isDeleted = 0)")
    suspend fun isLikedEverFuzzy(artist: String, title: String): Boolean

    @Query("SELECT * FROM liked_songs WHERE artist = :artist AND title = :title AND isDeleted = 0 LIMIT 1")
    suspend fun getSongByMetadata(artist: String, title: String): SongEntity?

    @Query("SELECT * FROM liked_songs WHERE artist = :artist AND title = :title AND timestamp = :timestamp LIMIT 1")
    suspend fun getSongByMetadataExact(artist: String, title: String, timestamp: String): SongEntity?

    @Query("SELECT * FROM liked_songs WHERE songId = :songId LIMIT 1")
    suspend fun getSongById(songId: String): SongEntity?
}

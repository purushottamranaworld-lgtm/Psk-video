package com.psk.videoplayer.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.psk.videoplayer.core.database.entity.VideoEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface VideoDao {
    @Query("SELECT * FROM videos WHERE isPrivate = 0 ORDER BY dateAdded DESC")
    fun observeAllVideos(): Flow<List<VideoEntity>>

    @Query("SELECT * FROM videos WHERE isPrivate = 0")
    suspend fun getAllVideosOnce(): List<VideoEntity>

    @Query("SELECT * FROM videos WHERE mediaId = :mediaId LIMIT 1")
    fun observeVideoById(mediaId: String): Flow<VideoEntity?>

    @Query("SELECT * FROM videos WHERE mediaId = :mediaId LIMIT 1")
    suspend fun getVideoById(mediaId: String): VideoEntity?

    @Query("SELECT * FROM videos WHERE contentUri = :uri LIMIT 1")
    suspend fun getVideoByUri(uri: String): VideoEntity?

    @Query(
        """
        SELECT * FROM videos
        WHERE isPrivate = 0 AND lastPositionMs > 0 AND isWatched = 0
        ORDER BY lastPlayedAt DESC LIMIT 20
        """
    )
    fun observeContinueWatching(): Flow<List<VideoEntity>>

    @Query("SELECT * FROM videos WHERE isPrivate = 0 AND lastPlayedAt > 0 ORDER BY lastPlayedAt DESC LIMIT 20")
    fun observeRecentlyPlayed(): Flow<List<VideoEntity>>

    @Query("SELECT * FROM videos WHERE isPrivate = 0 ORDER BY dateAdded DESC LIMIT 20")
    fun observeRecentlyAdded(): Flow<List<VideoEntity>>

    @Query("SELECT * FROM videos WHERE isPrivate = 0 AND isFavourite = 1 ORDER BY displayName ASC")
    fun observeFavourites(): Flow<List<VideoEntity>>

    @Query("SELECT * FROM videos WHERE isPrivate = 0 AND fileSizeBytes >= :minBytes ORDER BY fileSizeBytes DESC LIMIT 20")
    fun observeLargeVideos(minBytes: Long = 500L * 1024L * 1024L): Flow<List<VideoEntity>>

    @Query("SELECT * FROM videos WHERE isPrivate = 0 AND isWatched = 1 AND lastPlayedAt > 0 ORDER BY lastPlayedAt DESC LIMIT 20")
    fun observeRecentlyCompleted(): Flow<List<VideoEntity>>

    @Query("SELECT * FROM videos WHERE isPrivate = 0 AND isDownload = 1 ORDER BY dateAdded DESC")
    fun observeDownloads(): Flow<List<VideoEntity>>

    @Query("SELECT * FROM videos WHERE isPrivate = 0 AND durationMs > 0 AND durationMs <= :maxDurationMs ORDER BY dateAdded DESC")
    fun observeShortVideos(maxDurationMs: Long): Flow<List<VideoEntity>>

    @Query("SELECT * FROM videos WHERE isPrivate = 0 AND folderId = :folderId ORDER BY displayName ASC")
    fun observeVideosInFolder(folderId: String): Flow<List<VideoEntity>>

    @Query("SELECT * FROM videos WHERE isPrivate = 0 AND collectionId = :collectionId ORDER BY seasonNumber ASC, episodeNumber ASC, displayName ASC")
    fun observeVideosInCollection(collectionId: String): Flow<List<VideoEntity>>

    @Query(
        """
        SELECT * FROM videos
        WHERE isPrivate = 0 AND (
            displayName LIKE '%' || :query || '%'
            OR title LIKE '%' || :query || '%'
            OR folderName LIKE '%' || :query || '%'
            OR seriesName LIKE '%' || :query || '%'
        )
        ORDER BY lastPlayedAt DESC, displayName ASC
        """
    )
    fun searchVideos(query: String): Flow<List<VideoEntity>>

    @Upsert
    suspend fun upsertVideos(videos: List<VideoEntity>)

    @Upsert
    suspend fun upsertVideo(video: VideoEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVideo(video: VideoEntity)

    @Query("UPDATE videos SET lastPositionMs = :positionMs, lastPlayedAt = :playedAt, isWatched = :isWatched WHERE mediaId = :mediaId")
    suspend fun updatePlaybackProgress(mediaId: String, positionMs: Long, playedAt: Long, isWatched: Boolean)

    @Query("UPDATE videos SET isFavourite = :isFavourite WHERE mediaId = :mediaId")
    suspend fun updateFavourite(mediaId: String, isFavourite: Boolean)

    @Query("UPDATE videos SET isWatched = :isWatched, lastPositionMs = CASE WHEN :isWatched = 0 THEN 0 ELSE lastPositionMs END WHERE mediaId = :mediaId")
    suspend fun updateWatched(mediaId: String, isWatched: Boolean)

    @Query("UPDATE videos SET title = :title, displayName = :displayName WHERE mediaId = :mediaId")
    suspend fun updateTitle(mediaId: String, title: String, displayName: String)

    @Query("UPDATE videos SET isPrivate = :isPrivate WHERE mediaId = :mediaId")
    suspend fun updatePrivateStatus(mediaId: String, isPrivate: Boolean)

    @Query("UPDATE videos SET thumbnailPath = :path WHERE mediaId = :mediaId")
    suspend fun updateThumbnailPath(mediaId: String, path: String)

    @Query("UPDATE videos SET collectionId = :collectionId, seriesName = :seriesName, seasonNumber = :season, episodeNumber = :episode WHERE mediaId = :mediaId")
    suspend fun updateSeriesAndCollection(
        mediaId: String,
        collectionId: String?,
        seriesName: String?,
        season: Int?,
        episode: Int?
    )

    @Query("UPDATE videos SET title = :title, releaseYear = :year, userDescription = :description, customPosterPath = :posterUrl WHERE mediaId = :mediaId")
    suspend fun updateUserMetadata(
        mediaId: String,
        title: String,
        year: Int?,
        description: String?,
        posterUrl: String?
    )

    @Query("DELETE FROM videos WHERE mediaId IN (:mediaIds)")
    suspend fun deleteByIds(mediaIds: List<String>)

    @Query("DELETE FROM videos WHERE mediaId = :mediaId")
    suspend fun deleteById(mediaId: String)
}

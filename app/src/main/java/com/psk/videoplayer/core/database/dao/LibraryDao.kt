package com.psk.videoplayer.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.psk.videoplayer.core.database.entity.BookmarkEntity
import com.psk.videoplayer.core.database.entity.CollectionEntity
import com.psk.videoplayer.core.database.entity.FolderEntity
import com.psk.videoplayer.core.database.entity.PlaybackHistoryEntity
import com.psk.videoplayer.core.database.entity.PlaybackProgressEntity
import com.psk.videoplayer.core.database.entity.PlaylistEntity
import com.psk.videoplayer.core.database.entity.PlaylistVideoEntity
import com.psk.videoplayer.core.database.entity.VideoEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryDao {
    // Folders
    @Query("SELECT * FROM folders WHERE isExcluded = 0 ORDER BY isFavourite DESC, name ASC")
    fun observeVisibleFolders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders ORDER BY name ASC")
    fun observeAllFolders(): Flow<List<FolderEntity>>

    @Upsert
    suspend fun upsertFolders(folders: List<FolderEntity>)

    @Query("UPDATE folders SET isFavourite = :isFav WHERE folderId = :folderId")
    suspend fun setFolderFavourite(folderId: String, isFav: Boolean)

    @Query("UPDATE folders SET isExcluded = :excluded WHERE folderId = :folderId")
    suspend fun setFolderExcluded(folderId: String, excluded: Boolean)

    @Query("DELETE FROM folders WHERE folderId NOT IN (:activeIds) AND storageType = 'INTERNAL'")
    suspend fun deleteMissingInternalFolders(activeIds: List<String>)

    // Collections
    @Query("SELECT * FROM collections ORDER BY name ASC")
    fun observeCollections(): Flow<List<CollectionEntity>>

    @Upsert
    suspend fun upsertCollection(collection: CollectionEntity)

    @Query("DELETE FROM collections WHERE collectionId = :collectionId")
    suspend fun deleteCollection(collectionId: String)

    // Playlists
    @Query("SELECT * FROM playlists ORDER BY updatedAt DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Upsert
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Query("DELETE FROM playlists WHERE playlistId = :playlistId")
    suspend fun deletePlaylist(playlistId: String)

    @Query(
        """
        SELECT v.* FROM videos v
        INNER JOIN playlist_videos pv ON v.mediaId = pv.mediaId
        WHERE pv.playlistId = :playlistId
        ORDER BY pv.positionOrder ASC
        """
    )
    fun observeVideosInPlaylist(playlistId: String): Flow<List<VideoEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylistVideo(entry: PlaylistVideoEntity)

    @Query("DELETE FROM playlist_videos WHERE playlistId = :playlistId AND mediaId = :mediaId")
    suspend fun removeVideoFromPlaylist(playlistId: String, mediaId: String)

    @Query("SELECT COALESCE(MAX(positionOrder), -1) + 1 FROM playlist_videos WHERE playlistId = :playlistId")
    suspend fun nextPlaylistOrder(playlistId: String): Int

    // History & Progress
    @Query("SELECT * FROM playback_history ORDER BY playedAt DESC LIMIT 100")
    fun observeHistory(): Flow<List<PlaybackHistoryEntity>>

    @Insert
    suspend fun insertHistory(entry: PlaybackHistoryEntity)

    @Query("DELETE FROM playback_history WHERE id = :id")
    suspend fun deleteHistoryItem(id: Long)

    @Query("DELETE FROM playback_history")
    suspend fun clearHistory()

    @Upsert
    suspend fun upsertProgress(progress: PlaybackProgressEntity)

    @Query("SELECT * FROM playback_progress WHERE mediaId = :mediaId LIMIT 1")
    suspend fun getProgress(mediaId: String): PlaybackProgressEntity?

    // Bookmarks
    @Query("SELECT * FROM bookmarks WHERE mediaId = :mediaId ORDER BY timestampMs ASC")
    fun observeBookmarksForVideo(mediaId: String): Flow<List<BookmarkEntity>>

    @Insert
    suspend fun insertBookmark(bookmark: BookmarkEntity): Long

    @Query("UPDATE bookmarks SET label = :label, description = :description, timestampMs = :timestampMs WHERE id = :id")
    suspend fun updateBookmark(id: Long, label: String, description: String, timestampMs: Long)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteBookmark(id: Long)

    @Query("UPDATE playlists SET name = :name, updatedAt = :updatedAt WHERE playlistId = :playlistId")
    suspend fun renamePlaylist(playlistId: String, name: String, updatedAt: Long)

    @Query("DELETE FROM playlist_videos WHERE playlistId = :playlistId")
    suspend fun clearPlaylistVideos(playlistId: String)

    @Transaction
    suspend fun replacePlaylistVideos(playlistId: String, orderedMediaIds: List<String>, now: Long) {
        clearPlaylistVideos(playlistId)
        orderedMediaIds.forEachIndexed { index, mediaId ->
            insertPlaylistVideo(
                PlaylistVideoEntity(
                    playlistId = playlistId,
                    mediaId = mediaId,
                    positionOrder = index,
                    addedAt = now
                )
            )
        }
    }
}

package com.psk.videoplayer.data.repository

import android.content.Context
import android.net.Uri
import com.psk.videoplayer.core.database.PskDatabase
import com.psk.videoplayer.core.database.dao.LibraryDao
import com.psk.videoplayer.core.database.dao.MediaConfigDao
import com.psk.videoplayer.core.database.dao.VideoDao
import com.psk.videoplayer.core.database.entity.BookmarkEntity
import com.psk.videoplayer.core.database.entity.CollectionEntity
import com.psk.videoplayer.core.database.entity.FolderEntity
import com.psk.videoplayer.core.database.entity.NetworkStreamEntity
import com.psk.videoplayer.core.database.entity.PlaybackHistoryEntity
import com.psk.videoplayer.core.database.entity.PlaybackProgressEntity
import com.psk.videoplayer.core.database.entity.PlaylistEntity
import com.psk.videoplayer.core.database.entity.PlaylistVideoEntity
import com.psk.videoplayer.core.database.entity.SubtitleEntity
import com.psk.videoplayer.core.database.entity.SubtitlePreferenceEntity
import com.psk.videoplayer.core.database.entity.AudioTrackPreferenceEntity
import com.psk.videoplayer.core.database.entity.VideoEntity
import com.psk.videoplayer.core.database.entity.VideoPreferenceEntity
import com.psk.videoplayer.core.datastore.VideoSortField
import com.psk.videoplayer.core.storage.FileOperationResult
import com.psk.videoplayer.core.storage.SafStorageManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class VideoFilterOptions(
    val minHeight: Int? = null,
    val format: String? = null,
    val folderId: String? = null,
    val watchedOnly: Boolean? = null,
    val favouritesOnly: Boolean = false
)

@Singleton
class LibraryRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: PskDatabase,
    private val videoDao: VideoDao,
    private val libraryDao: LibraryDao,
    private val mediaConfigDao: MediaConfigDao,
    private val safStorageManager: SafStorageManager
) {
    fun observeAllVideos(): Flow<List<VideoEntity>> = videoDao.observeAllVideos()
    fun observeVideo(mediaId: String): Flow<VideoEntity?> = videoDao.observeVideoById(mediaId)
    fun observeContinueWatching(): Flow<List<VideoEntity>> = videoDao.observeContinueWatching()
    fun observeRecentlyPlayed(): Flow<List<VideoEntity>> = videoDao.observeRecentlyPlayed()
    fun observeRecentlyAdded(): Flow<List<VideoEntity>> = videoDao.observeRecentlyAdded()
    fun observeFavourites(): Flow<List<VideoEntity>> = videoDao.observeFavourites()
    fun observeLargeVideos(): Flow<List<VideoEntity>> = videoDao.observeLargeVideos()
    fun observeRecentlyCompleted(): Flow<List<VideoEntity>> = videoDao.observeRecentlyCompleted()
    fun observeDownloads(): Flow<List<VideoEntity>> = videoDao.observeDownloads()
    fun observeShortVideos(maxSeconds: Int): Flow<List<VideoEntity>> =
        videoDao.observeShortVideos(maxSeconds * 1000L)

    fun observeVideosInFolder(folderId: String): Flow<List<VideoEntity>> =
        videoDao.observeVideosInFolder(folderId)

    fun observeVideosInCollection(collectionId: String): Flow<List<VideoEntity>> =
        videoDao.observeVideosInCollection(collectionId)

    fun observeVisibleFolders(): Flow<List<FolderEntity>> = libraryDao.observeVisibleFolders()
    fun observeAllFolders(): Flow<List<FolderEntity>> = libraryDao.observeAllFolders()
    fun observeCollections(): Flow<List<CollectionEntity>> = libraryDao.observeCollections()
    fun observePlaylists(): Flow<List<PlaylistEntity>> = libraryDao.observePlaylists()
    fun observePlaylistVideos(playlistId: String): Flow<List<VideoEntity>> =
        libraryDao.observeVideosInPlaylist(playlistId)
    fun observeHistory(): Flow<List<PlaybackHistoryEntity>> = libraryDao.observeHistory()
    fun observeBookmarks(mediaId: String): Flow<List<BookmarkEntity>> =
        libraryDao.observeBookmarksForVideo(mediaId)
    fun observeSubtitles(mediaId: String): Flow<List<SubtitleEntity>> =
        mediaConfigDao.observeSubtitles(mediaId)
    fun observeRecentStreams(): Flow<List<NetworkStreamEntity>> = mediaConfigDao.observeRecentStreams()
    fun observePrivateMedia(): Flow<List<com.psk.videoplayer.core.database.entity.PrivateMediaEntity>> =
        mediaConfigDao.observePrivateMedia()

    fun searchVideos(query: String): Flow<List<VideoEntity>> {
        val clean = query.trim()
        if (clean.isEmpty()) return videoDao.observeAllVideos()
        return videoDao.searchVideos(clean).map { direct ->
            if (direct.isNotEmpty()) direct
            else emptyList()
        }
    }

    suspend fun getVideo(mediaId: String): VideoEntity? = videoDao.getVideoById(mediaId)

    suspend fun savePlaybackProgress(
        mediaId: String,
        title: String,
        contentUri: String,
        positionMs: Long,
        durationMs: Long,
        completionThresholdPct: Int
    ) {
        val now = System.currentTimeMillis()
        val ratio = if (durationMs > 0) (positionMs * 100.0 / durationMs) else 0.0
        val completed = durationMs > 0 && ratio >= completionThresholdPct
        val storedPos = if (completed) 0L else positionMs

        videoDao.updatePlaybackProgress(
            mediaId = mediaId,
            positionMs = storedPos,
            playedAt = now,
            isWatched = completed
        )
        libraryDao.upsertProgress(
            PlaybackProgressEntity(
                mediaId = mediaId,
                positionMs = storedPos,
                durationMs = durationMs,
                isCompleted = completed,
                updatedAt = now
            )
        )
        libraryDao.insertHistory(
            PlaybackHistoryEntity(
                mediaId = mediaId,
                title = title,
                contentUri = contentUri,
                playedAt = now,
                positionMs = positionMs,
                durationMs = durationMs
            )
        )
    }

    suspend fun toggleFavourite(video: VideoEntity) {
        videoDao.updateFavourite(video.mediaId, !video.isFavourite)
    }

    suspend fun setWatched(mediaId: String, watched: Boolean) {
        videoDao.updateWatched(mediaId, watched)
    }

    suspend fun removeFromLibraryOnly(mediaIds: List<String>) {
        videoDao.deleteByIds(mediaIds)
    }

    suspend fun deletePhysicalFile(video: VideoEntity): FileOperationResult {
        val res = safStorageManager.deleteUri(Uri.parse(video.contentUri))
        if (res is FileOperationResult.Success) {
            videoDao.deleteById(video.mediaId)
        }
        return res
    }

    suspend fun renameVideoFile(video: VideoEntity, newName: String): FileOperationResult {
        val res = safStorageManager.renameUri(Uri.parse(video.contentUri), newName)
        if (res is FileOperationResult.Success) {
            videoDao.updateTitle(video.mediaId, newName.substringBeforeLast('.'), newName)
        }
        return res
    }

    suspend fun setFolderFavourite(folderId: String, isFav: Boolean) =
        libraryDao.setFolderFavourite(folderId, isFav)

    suspend fun setFolderExcluded(folderId: String, excluded: Boolean) =
        libraryDao.setFolderExcluded(folderId, excluded)

    suspend fun createPlaylist(name: String, description: String? = null): String {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        libraryDao.upsertPlaylist(
            PlaylistEntity(id, name.trim(), description?.trim(), createdAt = now, updatedAt = now)
        )
        return id
    }

    suspend fun deletePlaylist(playlistId: String) = libraryDao.deletePlaylist(playlistId)

    suspend fun renamePlaylist(playlistId: String, newName: String) {
        libraryDao.renamePlaylist(playlistId, newName.trim(), System.currentTimeMillis())
    }

    suspend fun reorderPlaylistVideos(playlistId: String, orderedMediaIds: List<String>) {
        libraryDao.replacePlaylistVideos(playlistId, orderedMediaIds, System.currentTimeMillis())
    }

    suspend fun duplicatePlaylist(sourcePlaylistId: String, newName: String): String {
        val id = createPlaylist(newName)
        val existing = libraryDao.observeVideosInPlaylist(sourcePlaylistId).first()
        if (existing.isNotEmpty()) {
            libraryDao.replacePlaylistVideos(
                playlistId = id,
                orderedMediaIds = existing.map { it.mediaId },
                now = System.currentTimeMillis()
            )
        }
        return id
    }

    suspend fun addVideoToPlaylist(playlistId: String, mediaId: String) {
        val nextOrder = libraryDao.nextPlaylistOrder(playlistId)
        libraryDao.insertPlaylistVideo(
            PlaylistVideoEntity(
                playlistId = playlistId,
                mediaId = mediaId,
                positionOrder = nextOrder,
                addedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun removeVideoFromPlaylist(playlistId: String, mediaId: String) =
        libraryDao.removeVideoFromPlaylist(playlistId, mediaId)

    suspend fun createCollection(name: String, type: String): String {
        val id = UUID.randomUUID().toString()
        libraryDao.upsertCollection(
            CollectionEntity(
                collectionId = id,
                name = name.trim(),
                type = type,
                createdAt = System.currentTimeMillis()
            )
        )
        return id
    }

    suspend fun deleteCollection(collectionId: String) = libraryDao.deleteCollection(collectionId)

    suspend fun assignVideoOrganization(
        mediaId: String,
        collectionId: String?,
        seriesName: String?,
        season: Int?,
        episode: Int?
    ) = videoDao.updateSeriesAndCollection(mediaId, collectionId, seriesName, season, episode)

    suspend fun updateUserMetadata(
        mediaId: String,
        title: String,
        year: Int?,
        description: String?,
        posterUrl: String?
    ) = videoDao.updateUserMetadata(mediaId, title, year, description, posterUrl)

    suspend fun addBookmark(mediaId: String, timestampMs: Long, label: String, description: String = "") {
        libraryDao.insertBookmark(
            BookmarkEntity(
                mediaId = mediaId,
                timestampMs = timestampMs,
                label = label.ifBlank { "Bookmark" },
                description = description,
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateBookmark(id: Long, label: String, description: String, timestampMs: Long) =
        libraryDao.updateBookmark(id, label.ifBlank { "Bookmark" }, description, timestampMs)

    suspend fun deleteBookmark(id: Long) = libraryDao.deleteBookmark(id)
    suspend fun deleteHistoryItem(id: Long) = libraryDao.deleteHistoryItem(id)
    suspend fun clearHistory() = libraryDao.clearHistory()

    suspend fun saveIntroOutroMarkers(mediaId: String, introEndMs: Long?, outroStartMs: Long?) {
        val existing = mediaConfigDao.getVideoPreference(mediaId) ?: VideoPreferenceEntity(mediaId)
        mediaConfigDao.upsertVideoPreference(
            existing.copy(
                introEndMs = introEndMs,
                outroStartMs = outroStartMs
            )
        )
    }

    suspend fun clearAllLocalData() = withContext(Dispatchers.IO) {
        database.clearAllTables()
    }

    suspend fun addExternalSubtitle(
        mediaId: String,
        uri: String,
        displayName: String,
        language: String?,
        format: String,
        sourceType: String
    ) {
        mediaConfigDao.insertSubtitle(
            SubtitleEntity(
                mediaId = mediaId,
                uri = uri,
                displayName = displayName,
                language = language,
                format = format,
                isEmbedded = false,
                sourceType = sourceType
            )
        )
    }

    suspend fun removeSubtitle(id: Long) = mediaConfigDao.deleteSubtitle(id)

    suspend fun saveSubtitlePref(pref: SubtitlePreferenceEntity) =
        mediaConfigDao.upsertSubtitlePreference(pref)
    suspend fun getSubtitlePref(mediaId: String): SubtitlePreferenceEntity? =
        mediaConfigDao.getSubtitlePreference(mediaId)

    suspend fun saveAudioPref(pref: AudioTrackPreferenceEntity) =
        mediaConfigDao.upsertAudioPreference(pref)
    suspend fun getAudioPref(mediaId: String): AudioTrackPreferenceEntity? =
        mediaConfigDao.getAudioPreference(mediaId)

    suspend fun saveVideoPref(pref: VideoPreferenceEntity) =
        mediaConfigDao.upsertVideoPreference(pref)
    suspend fun getVideoPref(mediaId: String): VideoPreferenceEntity? =
        mediaConfigDao.getVideoPreference(mediaId)

    suspend fun recordNetworkStream(url: String, title: String, protocol: String, save: Boolean) {
        mediaConfigDao.upsertStream(
            NetworkStreamEntity(
                url = url,
                title = title.ifBlank { url },
                protocol = protocol,
                isSaved = save,
                lastOpenedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteNetworkStream(id: Long) = mediaConfigDao.deleteStream(id)

    companion object {
        fun sortAndFilter(
            videos: List<VideoEntity>,
            sortField: VideoSortField,
            ascending: Boolean,
            filter: VideoFilterOptions
        ): List<VideoEntity> {
            val filtered = videos.filter { v ->
                val resolutionTier = if (v.width > 0 && v.height > 0) minOf(v.width, v.height) else maxOf(v.width, v.height)
                (filter.minHeight == null || resolutionTier >= filter.minHeight) &&
                    (filter.format == null || v.container.equals(filter.format, ignoreCase = true)) &&
                    (filter.folderId == null || v.folderId == filter.folderId) &&
                    (filter.watchedOnly == null || v.isWatched == filter.watchedOnly) &&
                    (!filter.favouritesOnly || v.isFavourite)
            }
            val comparator: Comparator<VideoEntity> = when (sortField) {
                VideoSortField.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.displayName }
                VideoSortField.DATE_ADDED -> compareBy { it.dateAdded }
                VideoSortField.DATE_MODIFIED -> compareBy { it.dateModified }
                VideoSortField.DURATION -> compareBy { it.durationMs }
                VideoSortField.FILE_SIZE -> compareBy { it.fileSizeBytes }
                VideoSortField.RESOLUTION -> compareBy { it.width * it.height }
                VideoSortField.LAST_PLAYED -> compareBy { it.lastPlayedAt }
                VideoSortField.PROGRESS -> compareBy {
                    if (it.durationMs > 0) it.lastPositionMs.toFloat() / it.durationMs else 0f
                }
                VideoSortField.FRAME_RATE -> compareBy { it.frameRate }
            }
            val sorted = filtered.sortedWith(comparator)
            return if (ascending) sorted else sorted.reversed()
        }
    }
}

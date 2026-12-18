package com.psk.videoplayer.data.backup

import android.content.Context
import android.net.Uri
import com.psk.videoplayer.core.database.dao.LibraryDao
import com.psk.videoplayer.core.database.dao.VideoDao
import com.psk.videoplayer.core.database.entity.BookmarkEntity
import com.psk.videoplayer.core.database.entity.CollectionEntity
import com.psk.videoplayer.core.database.entity.PlaylistEntity
import com.psk.videoplayer.core.database.entity.PlaylistVideoEntity
import com.psk.videoplayer.core.database.entity.VideoEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class BackupPlaylist(
    val playlistId: String,
    val name: String,
    val description: String? = null,
    val itemUris: List<String> = emptyList()
)

@Serializable
data class BackupBookmark(
    val contentUri: String,
    val timestampMs: Long,
    val label: String,
    val description: String = ""
)

@Serializable
data class BackupCollection(
    val collectionId: String,
    val name: String,
    val type: String,
    val description: String? = null
)

@Serializable
data class PskLibraryBackup(
    val schemaVersion: Int = 1,
    val exportedAtMs: Long,
    val playlists: List<BackupPlaylist> = emptyList(),
    val collections: List<BackupCollection> = emptyList(),
    val bookmarks: List<BackupBookmark> = emptyList()
)

@Singleton
class LibraryBackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val videoDao: VideoDao,
    private val libraryDao: LibraryDao
) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    suspend fun exportBackupToUri(destUri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val allVideos = videoDao.getAllVideosOnce()
            val videoById = allVideos.associateBy { it.mediaId }
            val playlists = libraryDao.observePlaylists().first()
            val collections = libraryDao.observeCollections().first()

            val backupPlaylists = playlists.map { pl ->
                val plVideos = libraryDao.observeVideosInPlaylist(pl.playlistId).first()
                BackupPlaylist(
                    playlistId = pl.playlistId,
                    name = pl.name,
                    description = pl.description,
                    itemUris = plVideos.map { it.contentUri }
                )
            }

            val allBookmarks = mutableListOf<BackupBookmark>()
            allVideos.forEach { v ->
                val bms = libraryDao.observeBookmarksForVideo(v.mediaId).first()
                bms.forEach { bm ->
                    allBookmarks.add(
                        BackupBookmark(
                            contentUri = videoById[bm.mediaId]?.contentUri ?: v.contentUri,
                            timestampMs = bm.timestampMs,
                            label = bm.label,
                            description = bm.description
                        )
                    )
                }
            }

            val payload = PskLibraryBackup(
                exportedAtMs = System.currentTimeMillis(),
                playlists = backupPlaylists,
                collections = collections.map { BackupCollection(it.collectionId, it.name, it.type, it.description) },
                bookmarks = allBookmarks
            )

            context.contentResolver.openOutputStream(destUri)?.bufferedWriter()?.use { writer ->
                writer.write(json.encodeToString(payload))
            } ?: return@withContext Result.failure(IllegalStateException("Could not open destination URI"))

            Result.success(backupPlaylists.size + allBookmarks.size + collections.size)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun importBackupFromUri(srcUri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val raw = context.contentResolver.openInputStream(srcUri)?.bufferedReader()?.use { it.readText() }
                ?: return@withContext Result.failure(IllegalStateException("Could not read backup file"))

            val backup = json.decodeFromString<PskLibraryBackup>(raw)
            val videosByUri = videoDao.getAllVideosOnce().associateBy { it.contentUri }
            val now = System.currentTimeMillis()
            var restoredCount = 0

            backup.collections.forEach { c ->
                libraryDao.upsertCollection(CollectionEntity(c.collectionId, c.name, c.type, description = c.description, createdAt = now))
                restoredCount++
            }

            backup.playlists.forEach { pl ->
                libraryDao.upsertPlaylist(PlaylistEntity(pl.playlistId, pl.name, pl.description, now, now))
                pl.itemUris.forEachIndexed { idx, uri ->
                    val v = videosByUri[uri]
                    if (v != null) {
                        libraryDao.insertPlaylistVideo(PlaylistVideoEntity(pl.playlistId, v.mediaId, idx, now))
                    }
                }
                restoredCount++
            }

            backup.bookmarks.forEach { bm ->
                val v = videosByUri[bm.contentUri]
                if (v != null) {
                    libraryDao.insertBookmark(
                        BookmarkEntity(
                            mediaId = v.mediaId,
                            timestampMs = bm.timestampMs,
                            label = bm.label,
                            description = bm.description,
                            createdAt = now
                        )
                    )
                    restoredCount++
                }
            }

            Result.success(restoredCount)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun buildM3uPlaylistText(playlistName: String, videos: List<VideoEntity>): String {
        return buildString {
            appendLine("#EXTM3U")
            appendLine("#PLAYLIST:$playlistName")
            videos.forEach { v ->
                val sec = (v.durationMs / 1000L).coerceAtLeast(-1L)
                appendLine("#EXTINF:$sec,${v.title}")
                appendLine(v.contentUri)
            }
        }
    }

    fun parseM3uEntries(m3uText: String): List<Pair<String, String>> {
        val lines = m3uText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val items = mutableListOf<Pair<String, String>>()
        var pendingTitle = ""
        for (line in lines) {
            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                pendingTitle = line.substringAfter(',', "").trim()
            } else if (!line.startsWith("#")) {
                items.add(pendingTitle.ifBlank { line.substringAfterLast('/') } to line)
                pendingTitle = ""
            }
        }
        return items
    }

    suspend fun importM3uPlaylist(uri: Uri, fallbackName: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: return@withContext Result.failure(IllegalStateException("Unable to read playlist file"))
            val entries = parseM3uEntries(raw)
            val videosByUri = videoDao.getAllVideosOnce().associateBy { it.contentUri }
            val plId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            libraryDao.upsertPlaylist(PlaylistEntity(plId, fallbackName, null, now, now))
            var order = 0
            entries.forEach { (_, mediaUri) ->
                val matched = videosByUri[mediaUri]
                if (matched != null) {
                    libraryDao.insertPlaylistVideo(PlaylistVideoEntity(plId, matched.mediaId, order++, now))
                }
            }
            Result.success(plId)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

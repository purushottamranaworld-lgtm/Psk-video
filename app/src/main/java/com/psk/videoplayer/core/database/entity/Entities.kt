package com.psk.videoplayer.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "videos",
    indices = [
        Index(value = ["contentUri"], unique = true),
        Index(value = ["folderId"]),
        Index(value = ["displayName"]),
        Index(value = ["dateAdded"]),
        Index(value = ["lastPlayedAt"]),
        Index(value = ["isFavourite"]),
        Index(value = ["isPrivate"])
    ]
)
data class VideoEntity(
    @PrimaryKey val mediaId: String,
    val contentUri: String,
    val folderId: String,
    val folderName: String,
    val relativePath: String,
    val displayName: String,
    val title: String,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val mimeType: String,
    val container: String,
    val videoCodec: String? = null,
    val audioCodec: String? = null,
    val width: Int = 0,
    val height: Int = 0,
    val frameRate: Float = 0f,
    val bitrateBps: Long = 0L,
    val hdrType: String? = null,
    val dateAdded: Long,
    val dateModified: Long,
    val thumbnailPath: String? = null,
    val lastPlayedAt: Long = 0L,
    val lastPositionMs: Long = 0L,
    val isWatched: Boolean = false,
    val isFavourite: Boolean = false,
    val isPrivate: Boolean = false,
    val isDownload: Boolean = false,
    val collectionId: String? = null,
    val seriesName: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val releaseYear: Int? = null,
    val userDescription: String? = null,
    val customPosterPath: String? = null
)

@Entity(
    tableName = "folders",
    indices = [Index(value = ["treeUri"]), Index(value = ["isExcluded"])]
)
data class FolderEntity(
    @PrimaryKey val folderId: String,
    val name: String,
    val pathOrUri: String,
    val treeUri: String? = null,
    val storageType: String, // INTERNAL, SAF, EXTERNAL, USB
    val videoCount: Int = 0,
    val totalSizeBytes: Long = 0L,
    val thumbnailPath: String? = null,
    val isFavourite: Boolean = false,
    val isExcluded: Boolean = false,
    val lastScannedAt: Long = 0L
)

@Entity(tableName = "collections")
data class CollectionEntity(
    @PrimaryKey val collectionId: String,
    val name: String,
    val type: String, // MOVIE, SERIES, CUSTOM
    val posterPath: String? = null,
    val description: String? = null,
    val createdAt: Long
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val playlistId: String,
    val name: String,
    val description: String? = null,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "playlist_videos",
    primaryKeys = ["playlistId", "mediaId"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["playlistId"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["mediaId"]), Index(value = ["positionOrder"])]
)
data class PlaylistVideoEntity(
    val playlistId: String,
    val mediaId: String,
    val positionOrder: Int,
    val addedAt: Long
)

@Entity(
    tableName = "playback_history",
    indices = [Index(value = ["mediaId"]), Index(value = ["playedAt"])]
)
data class PlaybackHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mediaId: String,
    val title: String,
    val contentUri: String,
    val playedAt: Long,
    val positionMs: Long,
    val durationMs: Long,
    val playCount: Int = 1
)

@Entity(tableName = "playback_progress")
data class PlaybackProgressEntity(
    @PrimaryKey val mediaId: String,
    val positionMs: Long,
    val durationMs: Long,
    val isCompleted: Boolean,
    val updatedAt: Long
)

@Entity(
    tableName = "bookmarks",
    indices = [Index(value = ["mediaId"]), Index(value = ["timestampMs"])]
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mediaId: String,
    val timestampMs: Long,
    val label: String,
    val description: String = "",
    val createdAt: Long
)

@Entity(
    tableName = "subtitles",
    indices = [Index(value = ["mediaId"])]
)
data class SubtitleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mediaId: String,
    val uri: String,
    val displayName: String,
    val language: String?,
    val format: String, // SRT, ASS, SSA, VTT, TTML
    val isEmbedded: Boolean = false,
    val sourceType: String // EMBEDDED, LOCAL_MATCH, SAF_IMPORT, ONLINE_DOWNLOAD
)

@Entity(tableName = "subtitle_preferences")
data class SubtitlePreferenceEntity(
    @PrimaryKey val mediaId: String,
    val selectedUri: String? = null,
    val delayMs: Long = 0L,
    val enabled: Boolean = true
)

@Entity(tableName = "audio_track_preferences")
data class AudioTrackPreferenceEntity(
    @PrimaryKey val mediaId: String,
    val preferredLanguage: String? = null,
    val preferredTrackIndex: Int? = null,
    val delayMs: Long = 0L,
    val volumeGain: Float = 1.0f
)

@Entity(tableName = "video_preferences")
data class VideoPreferenceEntity(
    @PrimaryKey val mediaId: String,
    val playbackSpeed: Float = 1.0f,
    val aspectRatioMode: String = "FIT",
    val zoomScale: Float = 1.0f,
    val decoderMode: String = "AUTO",
    val hdrMode: String = "AUTO",
    val introEndMs: Long? = null,
    val outroStartMs: Long? = null
)

@Entity(tableName = "thumbnails")
data class ThumbnailEntity(
    @PrimaryKey val mediaId: String,
    val cacheFilePath: String,
    val width: Int,
    val height: Int,
    val extractedAt: Long
)

@Entity(
    tableName = "network_streams",
    indices = [Index(value = ["url"], unique = true), Index(value = ["lastOpenedAt"])]
)
data class NetworkStreamEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    val protocol: String, // HTTP, HTTPS, HLS, DASH, RTSP, SMB, FTP, WEBDAV
    val authHeaderHint: String? = null,
    val isSaved: Boolean = false,
    val lastOpenedAt: Long
)

@Entity(tableName = "user_settings")
data class UserSettingsEntity(
    @PrimaryKey val key: String,
    val value: String,
    val updatedAt: Long
)

@Entity(
    tableName = "scan_records",
    indices = [Index(value = ["startedAt"])]
)
data class ScanRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val completedAt: Long?,
    val scannedFiles: Int,
    val videosFound: Int,
    val foldersFound: Int,
    val status: String, // RUNNING, COMPLETED, CANCELLED, FAILED
    val errorSummary: String? = null
)

@Entity(
    tableName = "private_media",
    indices = [Index(value = ["originalMediaId"])]
)
data class PrivateMediaEntity(
    @PrimaryKey val vaultId: String,
    val originalMediaId: String,
    val originalDisplayName: String,
    val originalRelativePath: String,
    val originalUri: String,
    val encryptedFilePath: String,
    val ivBase64: String,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val mimeType: String,
    val addedAt: Long,
    val operationState: String = "COMPLETED", // ENCRYPTING, VERIFYING, AWAITING_SOURCE_DELETE, COMPLETED, FAILED, RESTORE_PENDING
    val contentSha256: String = "",
    val sourceDeleted: Boolean = false
)

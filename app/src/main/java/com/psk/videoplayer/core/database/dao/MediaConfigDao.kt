package com.psk.videoplayer.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.psk.videoplayer.core.database.entity.AudioTrackPreferenceEntity
import com.psk.videoplayer.core.database.entity.NetworkStreamEntity
import com.psk.videoplayer.core.database.entity.PrivateMediaEntity
import com.psk.videoplayer.core.database.entity.ScanRecordEntity
import com.psk.videoplayer.core.database.entity.SubtitleEntity
import com.psk.videoplayer.core.database.entity.SubtitlePreferenceEntity
import com.psk.videoplayer.core.database.entity.ThumbnailEntity
import com.psk.videoplayer.core.database.entity.UserSettingsEntity
import com.psk.videoplayer.core.database.entity.VideoPreferenceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaConfigDao {
    // Subtitles
    @Query("SELECT * FROM subtitles WHERE mediaId = :mediaId ORDER BY id ASC")
    fun observeSubtitles(mediaId: String): Flow<List<SubtitleEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubtitle(subtitle: SubtitleEntity): Long

    @Query("DELETE FROM subtitles WHERE id = :id")
    suspend fun deleteSubtitle(id: Long)

    @Query("SELECT * FROM subtitle_preferences WHERE mediaId = :mediaId LIMIT 1")
    suspend fun getSubtitlePreference(mediaId: String): SubtitlePreferenceEntity?

    @Upsert
    suspend fun upsertSubtitlePreference(pref: SubtitlePreferenceEntity)

    // Audio & Video Preferences
    @Query("SELECT * FROM audio_track_preferences WHERE mediaId = :mediaId LIMIT 1")
    suspend fun getAudioPreference(mediaId: String): AudioTrackPreferenceEntity?

    @Upsert
    suspend fun upsertAudioPreference(pref: AudioTrackPreferenceEntity)

    @Query("SELECT * FROM video_preferences WHERE mediaId = :mediaId LIMIT 1")
    suspend fun getVideoPreference(mediaId: String): VideoPreferenceEntity?

    @Upsert
    suspend fun upsertVideoPreference(pref: VideoPreferenceEntity)

    // Thumbnails
    @Query("SELECT * FROM thumbnails WHERE mediaId = :mediaId LIMIT 1")
    suspend fun getThumbnail(mediaId: String): ThumbnailEntity?

    @Upsert
    suspend fun upsertThumbnail(thumbnail: ThumbnailEntity)

    @Query("DELETE FROM thumbnails")
    suspend fun clearThumbnails()

    // Network Streams
    @Query("SELECT * FROM network_streams ORDER BY lastOpenedAt DESC LIMIT 30")
    fun observeRecentStreams(): Flow<List<NetworkStreamEntity>>

    @Query("SELECT * FROM network_streams WHERE isSaved = 1 ORDER BY lastOpenedAt DESC")
    fun observeSavedStreams(): Flow<List<NetworkStreamEntity>>

    @Upsert
    suspend fun upsertStream(stream: NetworkStreamEntity)

    @Query("DELETE FROM network_streams WHERE id = :id")
    suspend fun deleteStream(id: Long)

    // Scan Records
    @Query("SELECT * FROM scan_records ORDER BY startedAt DESC LIMIT 20")
    fun observeScanRecords(): Flow<List<ScanRecordEntity>>

    @Insert
    suspend fun insertScanRecord(record: ScanRecordEntity): Long

    @Query("UPDATE scan_records SET completedAt = :completedAt, scannedFiles = :scanned, videosFound = :videos, foldersFound = :folders, status = :status, errorSummary = :error WHERE id = :id")
    suspend fun updateScanRecord(
        id: Long,
        completedAt: Long?,
        scanned: Int,
        videos: Int,
        folders: Int,
        status: String,
        error: String?
    )

    // Private Vault
    @Query("SELECT * FROM private_media ORDER BY addedAt DESC")
    fun observePrivateMedia(): Flow<List<PrivateMediaEntity>>

    @Upsert
    suspend fun upsertPrivateMedia(item: PrivateMediaEntity)

    @Query("SELECT * FROM private_media WHERE vaultId = :vaultId LIMIT 1")
    suspend fun getPrivateMedia(vaultId: String): PrivateMediaEntity?

    @Query("DELETE FROM private_media WHERE vaultId = :vaultId")
    suspend fun deletePrivateMedia(vaultId: String)

    // User Settings Backup
    @Upsert
    suspend fun upsertUserSetting(setting: UserSettingsEntity)

    @Query("SELECT * FROM user_settings")
    suspend fun getAllUserSettings(): List<UserSettingsEntity>
}

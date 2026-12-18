package com.psk.videoplayer.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.psk.videoplayer.core.database.dao.LibraryDao
import com.psk.videoplayer.core.database.dao.MediaConfigDao
import com.psk.videoplayer.core.database.dao.VideoDao
import com.psk.videoplayer.core.database.entity.AudioTrackPreferenceEntity
import com.psk.videoplayer.core.database.entity.BookmarkEntity
import com.psk.videoplayer.core.database.entity.CollectionEntity
import com.psk.videoplayer.core.database.entity.FolderEntity
import com.psk.videoplayer.core.database.entity.NetworkStreamEntity
import com.psk.videoplayer.core.database.entity.PlaybackHistoryEntity
import com.psk.videoplayer.core.database.entity.PlaybackProgressEntity
import com.psk.videoplayer.core.database.entity.PlaylistEntity
import com.psk.videoplayer.core.database.entity.PlaylistVideoEntity
import com.psk.videoplayer.core.database.entity.PrivateMediaEntity
import com.psk.videoplayer.core.database.entity.ScanRecordEntity
import com.psk.videoplayer.core.database.entity.SubtitleEntity
import com.psk.videoplayer.core.database.entity.SubtitlePreferenceEntity
import com.psk.videoplayer.core.database.entity.ThumbnailEntity
import com.psk.videoplayer.core.database.entity.UserSettingsEntity
import com.psk.videoplayer.core.database.entity.VideoEntity
import com.psk.videoplayer.core.database.entity.VideoPreferenceEntity

@Database(
    entities = [
        VideoEntity::class,
        FolderEntity::class,
        CollectionEntity::class,
        PlaylistEntity::class,
        PlaylistVideoEntity::class,
        PlaybackHistoryEntity::class,
        PlaybackProgressEntity::class,
        BookmarkEntity::class,
        SubtitleEntity::class,
        SubtitlePreferenceEntity::class,
        AudioTrackPreferenceEntity::class,
        VideoPreferenceEntity::class,
        ThumbnailEntity::class,
        NetworkStreamEntity::class,
        UserSettingsEntity::class,
        ScanRecordEntity::class,
        PrivateMediaEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class PskDatabase : RoomDatabase() {
    abstract fun videoDao(): VideoDao
    abstract fun libraryDao(): LibraryDao
    abstract fun mediaConfigDao(): MediaConfigDao

    companion object {
        const val DATABASE_NAME = "psk_video_player.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Reserved additive migration path preserving user progress and library records.
            }
        }
    }
}

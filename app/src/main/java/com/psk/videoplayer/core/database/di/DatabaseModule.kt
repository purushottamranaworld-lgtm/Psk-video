package com.psk.videoplayer.core.database.di

import android.content.Context
import androidx.room.Room
import com.psk.videoplayer.core.database.PskDatabase
import com.psk.videoplayer.core.database.dao.LibraryDao
import com.psk.videoplayer.core.database.dao.MediaConfigDao
import com.psk.videoplayer.core.database.dao.VideoDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): PskDatabase {
        return Room.databaseBuilder(
            context,
            PskDatabase::class.java,
            PskDatabase.DATABASE_NAME
        )
            .addMigrations(PskDatabase.MIGRATION_1_2)
            .build()
    }

    @Provides
    fun provideVideoDao(db: PskDatabase): VideoDao = db.videoDao()

    @Provides
    fun provideLibraryDao(db: PskDatabase): LibraryDao = db.libraryDao()

    @Provides
    fun provideMediaConfigDao(db: PskDatabase): MediaConfigDao = db.mediaConfigDao()
}

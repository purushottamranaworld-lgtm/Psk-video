package com.psk.videoplayer.playback.di

import com.psk.videoplayer.playback.controller.PskPlaybackController
import com.psk.videoplayer.playback.engine.Media3PlaybackEngine
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class PlaybackModule {
    @Binds
    @Singleton
    abstract fun bindPlaybackController(impl: Media3PlaybackEngine): PskPlaybackController
}

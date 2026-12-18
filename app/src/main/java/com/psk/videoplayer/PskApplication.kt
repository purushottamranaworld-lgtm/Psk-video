package com.psk.videoplayer

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.psk.videoplayer.core.artwork.ThumbnailEngine
import com.psk.videoplayer.data.scanner.LibraryScanWorker
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class PskApplication : Application(), Configuration.Provider, ImageLoaderFactory {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var thumbnailEngine: ThumbnailEngine

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun newImageLoader(): ImageLoader = thumbnailEngine.imageLoader

    override fun onCreate() {
        super.onCreate()
        LibraryScanWorker.schedulePeriodic(this)
    }
}

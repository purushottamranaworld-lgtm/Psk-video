package com.psk.videoplayer.core.artwork

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import coil.ImageLoader
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ThumbnailEngine @Inject constructor(
    @ApplicationContext private val context: Context
) {
    val imageLoader: ImageLoader by lazy {
        ImageLoader.Builder(context)
            .components {
                add(VideoFrameDecoder.Factory())
            }
            .memoryCache {
                MemoryCache.Builder(context)
                    .maxSizePercent(0.15)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(context.cacheDir, "psk_thumbnails"))
                    .maxSizeBytes(96L * 1024L * 1024L)
                    .build()
            }
            .crossfade(true)
            .build()
    }

    private val previewCache = object : LruCache<String, Bitmap>(24) {}

    suspend fun extractSeekPreviewFrame(uriString: String, positionMs: Long): Bitmap? =
        withContext(Dispatchers.IO) {
            val bucketSec = (positionMs / 2000L) * 2L
            val cacheKey = "$uriString#$bucketSec"
            previewCache.get(cacheKey)?.let { return@withContext it }

            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, Uri.parse(uriString))
                val frame = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        positionMs * 1000L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        240,
                        136
                    )
                } else {
                    retriever.getFrameAtTime(
                        positionMs * 1000L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                    )
                }
                if (frame != null) {
                    previewCache.put(cacheKey, frame)
                }
                frame
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }

    fun clearPreviewCache() {
        previewCache.evictAll()
        imageLoader.memoryCache?.clear()
        File(context.cacheDir, "psk_thumbnails").deleteRecursively()
    }

    fun cacheSizeBytes(): Long {
        val dir = File(context.cacheDir, "psk_thumbnails")
        return if (dir.exists()) dir.walkTopDown().filter { it.isFile }.sumOf { it.length() } else 0L
    }
}

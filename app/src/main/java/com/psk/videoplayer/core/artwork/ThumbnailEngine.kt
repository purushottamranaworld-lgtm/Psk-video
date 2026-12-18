package com.psk.videoplayer.core.artwork

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import coil.ImageLoader
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

/**
 * Pure sizing and key helper for seek-preview thumbnail memory bounds.
 */
object ThumbnailCacheSizer {
    const val PREVIEW_CACHE_MAX_KB = 24 * 1024 // 24 MiB bounded byte cache
    const val MAX_PREVIEW_WIDTH = 240
    const val MAX_PREVIEW_HEIGHT = 136
    private const val BUCKET_MS = 2000L

    fun cacheKey(uriString: String, positionMs: Long): String {
        val bucketSec = (positionMs.coerceAtLeast(0L) / BUCKET_MS) * 2L
        return "$uriString#$bucketSec"
    }

    fun sizeInKb(allocationByteCount: Int): Int =
        (allocationByteCount / 1024).coerceAtLeast(1)

    fun computeScaledDimensions(srcWidth: Int, srcHeight: Int, maxW: Int = MAX_PREVIEW_WIDTH, maxH: Int = MAX_PREVIEW_HEIGHT): Pair<Int, Int> {
        if (srcWidth <= 0 || srcHeight <= 0) return maxW to maxH
        if (srcWidth <= maxW && srcHeight <= maxH) return srcWidth to srcHeight
        val scale = min(maxW.toFloat() / srcWidth.toFloat(), maxH.toFloat() / srcHeight.toFloat())
        return (srcWidth * scale).toInt().coerceAtLeast(1) to (srcHeight * scale).toInt().coerceAtLeast(1)
    }
}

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

    // Byte-bounded LRU cache (24 MiB) measuring bitmap allocation in KiB instead of entry count.
    private val previewCache = object : LruCache<String, Bitmap>(ThumbnailCacheSizer.PREVIEW_CACHE_MAX_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            ThumbnailCacheSizer.sizeInKb(value.allocationByteCount)
    }

    // Deduplicates concurrent extractions for the same seek bucket during rapid scrubbing.
    private val inFlight = ConcurrentHashMap<String, Deferred<Bitmap?>>()

    suspend fun extractSeekPreviewFrame(uriString: String, positionMs: Long): Bitmap? = coroutineScope {
        val cacheKey = ThumbnailCacheSizer.cacheKey(uriString, positionMs)
        previewCache.get(cacheKey)?.let { if (!it.isRecycled) return@coroutineScope it }

        val existing = inFlight[cacheKey]
        if (existing != null && existing.isActive) {
            return@coroutineScope existing.await()
        }

        val deferred = async(Dispatchers.IO) {
            try {
                previewCache.get(cacheKey)?.let { if (!it.isRecycled) return@async it }
                decodeScaledPreview(uriString, positionMs)?.also { bmp ->
                    previewCache.put(cacheKey, bmp)
                }
            } finally {
                inFlight.remove(cacheKey)
            }
        }
        val raced = inFlight.putIfAbsent(cacheKey, deferred)
        if (raced != null) {
            deferred.cancel()
            raced.await()
        } else {
            deferred.await()
        }
    }

    private suspend fun decodeScaledPreview(uriString: String, positionMs: Long): Bitmap? =
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, Uri.parse(uriString))
                val timeUs = positionMs.coerceAtLeast(0L) * 1000L
                val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        ThumbnailCacheSizer.MAX_PREVIEW_WIDTH,
                        ThumbnailCacheSizer.MAX_PREVIEW_HEIGHT
                    )
                } else {
                    val raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: return@withContext null
                    val (targetW, targetH) = ThumbnailCacheSizer.computeScaledDimensions(raw.width, raw.height)
                    if (targetW < raw.width || targetH < raw.height) {
                        val scaled = Bitmap.createScaledBitmap(raw, targetW, targetH, true)
                        if (scaled !== raw) raw.recycle()
                        scaled
                    } else {
                        raw
                    }
                }
                frame
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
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

package com.psk.videoplayer.core.trimmer

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import javax.inject.Inject
import javax.inject.Singleton

data class ClipTrimResult(
    val outputUri: Uri,
    val displayName: String,
    val durationMs: Long
)

@Singleton
class VideoClipTrimmer @Inject constructor(
    @ApplicationContext private val context: Context
) {
    suspend fun trimLocalVideo(
        sourceUri: Uri,
        title: String,
        startMs: Long,
        endMs: Long,
        onProgress: (Float) -> Unit = {}
    ): Result<ClipTrimResult> = withContext(Dispatchers.IO) {
        if (endMs <= startMs || endMs - startMs < 500L) {
            return@withContext Result.failure(IllegalArgumentException("Select at least 0.5s clip range."))
        }

        val safeTitle = title.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(36).ifBlank { "clip" }
        val fileName = "${safeTitle}_${startMs / 1000}s_${endMs / 1000}s.mp4"

        var extractor: MediaExtractor? = null
        var muxer: MediaMuxer? = null
        var outFile: File? = null
        var insertedUri: Uri? = null

        try {
            extractor = MediaExtractor()
            if (sourceUri.scheme == "file" && sourceUri.path != null) {
                extractor.setDataSource(sourceUri.path!!)
            } else {
                extractor.setDataSource(context, sourceUri, null)
            }

            val trackCount = extractor.trackCount
            if (trackCount <= 0) {
                return@withContext Result.failure(IllegalStateException("No media tracks found to trim."))
            }

            val tempFile = File(context.cacheDir, fileName)
            outFile = tempFile
            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val trackIndexMap = HashMap<Int, Int>()
            var maxInputSize = 1024 * 1024
            for (i in 0 until trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    extractor.selectTrack(i)
                    val dstTrack = muxer.addTrack(format)
                    trackIndexMap[i] = dstTrack
                    if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        val s = format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
                        if (s > maxInputSize) maxInputSize = s
                    }
                    if (mime.startsWith("video/") && format.containsKey(MediaFormat.KEY_ROTATION)) {
                        muxer.setOrientationHint(format.getInteger(MediaFormat.KEY_ROTATION))
                    }
                }
            }

            if (trackIndexMap.isEmpty()) {
                runCatching { muxer.release() }
                muxer = null
                runCatching { extractor.release() }
                extractor = null
                tempFile.delete()
                return@withContext Result.failure(IllegalStateException("Unsupported container track format for fast trim."))
            }

            val startUs = startMs * 1000L
            val endUs = endMs * 1000L
            val spanUs = (endUs - startUs).coerceAtLeast(1000L)

            val buffer = ByteBuffer.allocate(maxInputSize)
            val bufferInfo = MediaCodec.BufferInfo()

            muxer.start()
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

            while (true) {
                bufferInfo.offset = 0
                bufferInfo.size = extractor.readSampleData(buffer, 0)
                if (bufferInfo.size < 0) {
                    bufferInfo.size = 0
                    break
                }
                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs < 0 || sampleTimeUs > endUs) {
                    break
                }
                if (sampleTimeUs >= startUs) {
                    val srcTrack = extractor.sampleTrackIndex
                    val dstTrack = trackIndexMap[srcTrack]
                    if (dstTrack != null) {
                        val mappedFlags = MediaFlagConverter.fromExtractorSampleFlags(extractor.sampleFlags)
                        if (mappedFlags.isEncrypted) {
                            throw IllegalStateException("Cannot fast-trim encrypted or DRM-protected media streams.")
                        }
                        bufferInfo.presentationTimeUs = (sampleTimeUs - startUs).coerceAtLeast(0L)
                        bufferInfo.flags = mappedFlags.bufferFlags
                        muxer.writeSampleData(dstTrack, buffer, bufferInfo)
                    }
                    onProgress(((sampleTimeUs - startUs).toFloat() / spanUs.toFloat()).coerceIn(0f, 1f))
                }
                extractor.advance()
            }

            muxer.stop()
            muxer.release()
            muxer = null
            extractor.release()
            extractor = null

            val publishedUri = publishClipToStorage(tempFile, fileName)
            insertedUri = publishedUri
            tempFile.delete()

            onProgress(1f)
            Result.success(ClipTrimResult(publishedUri, fileName, endMs - startMs))
        } catch (t: Throwable) {
            runCatching { muxer?.release() }
            runCatching { extractor?.release() }
            runCatching { outFile?.delete() }
            if (insertedUri != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching { context.contentResolver.delete(insertedUri, null, null) }
            }
            Result.failure(t)
        }
    }

    private fun publishClipToStorage(tempFile: File, fileName: String): Uri {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/PSK Clips")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val destUri = resolver.insert(collection, values)
            if (destUri != null) {
                resolver.openOutputStream(destUri)?.use { out ->
                    tempFile.inputStream().use { inp -> inp.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(destUri, values, null, null)
                return destUri
            }
        }
        val clipsDir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "PSK Clips").apply { mkdirs() }
        val finalFile = File(clipsDir, fileName)
        tempFile.copyTo(finalFile, overwrite = true)
        return Uri.fromFile(finalFile)
    }
}

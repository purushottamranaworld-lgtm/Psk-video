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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

enum class TrimMode {
    FAST_STREAM_COPY
}

data class ClipTrimResult(
    val outputUri: Uri,
    val displayName: String,
    val durationMs: Long,
    val requestedStartMs: Long = 0L,
    val actualStartMs: Long = 0L,
    val keyframeAlignedShiftMs: Long = 0L,
    val trimMode: TrimMode = TrimMode.FAST_STREAM_COPY
)

/**
 * Pure keyframe-alignment and buffer sizing helper for Fast Trim (stream copy).
 * Fast stream copy MUST start from the preceding video sync sample (keyframe)
 * and shift all track timestamps relative to that actual decode start so output
 * decodes cleanly with preserved A/V synchronization.
 */
object KeyframeTrimPlanner {
    const val MIN_CLIP_DURATION_MS = 500L
    const val MIN_BUFFER_BYTES = 256 * 1024
    const val MAX_BUFFER_BYTES = 16 * 1024 * 1024

    fun validateRange(startMs: Long, endMs: Long): String? {
        if (startMs < 0L) return "Start timestamp cannot be negative."
        if (endMs <= startMs || endMs - startMs < MIN_CLIP_DURATION_MS) {
            return "Select at least 0.5s clip range."
        }
        return null
    }

    fun boundedBufferSize(requestedMaxInputSize: Int): Int =
        requestedMaxInputSize.coerceIn(MIN_BUFFER_BYTES, MAX_BUFFER_BYTES)

    fun buildUniqueFileName(title: String, startMs: Long, endMs: Long, uniqueToken: String = UUID.randomUUID().toString().take(8)): String {
        val safeTitle = title
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trim('_', '.')
            .take(32)
            .ifBlank { "clip" }
        val safeToken = uniqueToken.replace(Regex("[^a-zA-Z0-9]"), "").take(12).ifBlank { "tmp" }
        return "${safeTitle}_${startMs / 1000}s_${endMs / 1000}s_$safeToken.mp4"
    }

    /**
     * Resolves whether a sample should be written during fast stream copy.
     * Waits until the first video sync sample (if a video track exists) is seen
     * before locking [decodeStartUs], ensuring the output starts on a decodable keyframe.
     */
    fun shiftTimestampUs(sampleTimeUs: Long, actualDecodeStartUs: Long): Long =
        (sampleTimeUs - actualDecodeStartUs).coerceAtLeast(0L)
}

@Singleton
class VideoClipTrimmer @Inject constructor(
    @ApplicationContext private val context: Context
) {
    /**
     * Performs a **Fast Trim (stream copy, keyframe-aligned)** without re-encoding.
     * Because stream copy cannot split inside a GOP without decoding/re-encoding,
     * the actual clip start snaps back to the nearest preceding video sync frame
     * (keyframe) and reports [ClipTrimResult.actualStartMs] honestly.
     */
    suspend fun trimLocalVideo(
        sourceUri: Uri,
        title: String,
        startMs: Long,
        endMs: Long,
        onProgress: (Float) -> Unit = {}
    ): Result<ClipTrimResult> = withContext(Dispatchers.IO) {
        val rangeError = KeyframeTrimPlanner.validateRange(startMs, endMs)
        if (rangeError != null) {
            return@withContext Result.failure(IllegalArgumentException(rangeError))
        }

        val fileName = KeyframeTrimPlanner.buildUniqueFileName(title, startMs, endMs)
        val tempFile = File(context.cacheDir, "trim_${UUID.randomUUID()}.tmp.mp4")

        var extractor: MediaExtractor? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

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

            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val trackIndexMap = HashMap<Int, Int>()
            val videoSourceTracks = HashSet<Int>()
            var maxInputSize = 1024 * 1024
            for (i in 0 until trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    extractor.selectTrack(i)
                    val dstTrack = muxer.addTrack(format)
                    trackIndexMap[i] = dstTrack
                    if (mime.startsWith("video/")) {
                        videoSourceTracks.add(i)
                        if (format.containsKey(MediaFormat.KEY_ROTATION)) {
                            muxer.setOrientationHint(format.getInteger(MediaFormat.KEY_ROTATION))
                        }
                    }
                    if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        val s = format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
                        if (s > maxInputSize) maxInputSize = s
                    }
                }
            }

            if (trackIndexMap.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("Unsupported container track format for fast trim."))
            }

            val requestedStartUs = startMs * 1000L
            val endUs = endMs * 1000L
            val hasVideoTrack = videoSourceTracks.isNotEmpty()

            val buffer = ByteBuffer.allocate(KeyframeTrimPlanner.boundedBufferSize(maxInputSize))
            val bufferInfo = MediaCodec.BufferInfo()

            muxer.start()
            muxerStarted = true
            extractor.seekTo(requestedStartUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

            var actualStartUs: Long? = null
            var lastWrittenPtsByTrack = HashMap<Int, Long>()
            var samplesWritten = 0

            while (true) {
                ensureActive()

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

                val srcTrack = extractor.sampleTrackIndex
                val dstTrack = trackIndexMap[srcTrack]
                if (dstTrack != null) {
                    val mappedFlags = MediaFlagConverter.fromExtractorSampleFlags(extractor.sampleFlags)
                    if (mappedFlags.isEncrypted) {
                        throw IllegalStateException("Cannot fast-trim encrypted or DRM-protected media streams.")
                    }

                    val isVideo = srcTrack in videoSourceTracks
                    val isSync = (mappedFlags.bufferFlags and MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0

                    // Wait for the starting video sync sample before writing any track so the
                    // output always begins with a decodable keyframe while retaining A/V pre-roll.
                    if (actualStartUs == null) {
                        if (!hasVideoTrack || (isVideo && isSync)) {
                            actualStartUs = sampleTimeUs
                        } else {
                            extractor.advance()
                            continue
                        }
                    }

                    val decodeStart = actualStartUs
                    val shiftedPts = KeyframeTrimPlanner.shiftTimestampUs(sampleTimeUs, decodeStart)
                    val prevPts = lastWrittenPtsByTrack[dstTrack]
                    val monotonicPts = if (prevPts != null && shiftedPts <= prevPts) prevPts + 1L else shiftedPts

                    bufferInfo.presentationTimeUs = monotonicPts
                    bufferInfo.flags = mappedFlags.bufferFlags
                    muxer.writeSampleData(dstTrack, buffer, bufferInfo)
                    lastWrittenPtsByTrack[dstTrack] = monotonicPts
                    samplesWritten++

                    val spanUs = (endUs - decodeStart).coerceAtLeast(1000L)
                    onProgress(((sampleTimeUs - decodeStart).toFloat() / spanUs.toFloat()).coerceIn(0f, 1f))
                }
                extractor.advance()
            }

            if (samplesWritten == 0 || actualStartUs == null) {
                throw IllegalStateException("No decodable samples found inside the selected clip range.")
            }

            muxer.stop()
            muxerStarted = false
            muxer.release()
            muxer = null
            extractor.release()
            extractor = null

            ensureActive()
            val publishedUri = publishClipToStorage(tempFile, fileName)
            val actualStartMs = (actualStartUs / 1000L).coerceAtLeast(0L)
            val actualDurationMs = (endMs - actualStartMs).coerceAtLeast(0L)

            onProgress(1f)
            Result.success(
                ClipTrimResult(
                    outputUri = publishedUri,
                    displayName = fileName,
                    durationMs = actualDurationMs,
                    requestedStartMs = startMs,
                    actualStartMs = actualStartMs,
                    keyframeAlignedShiftMs = (startMs - actualStartMs).coerceAtLeast(0L),
                    trimMode = TrimMode.FAST_STREAM_COPY
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
            runCatching { extractor?.release() }
            tempFile.delete()
        }
    }

    /**
     * Transactionally publishes [tempFile] into MediaStore (API 29+) or app-specific Movies storage.
     * Deletes any pending MediaStore row if opening the stream, copying bytes, or clearing IS_PENDING fails.
     */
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
                ?: throw IOException("MediaStore rejected creating output entry for clip.")
            try {
                val outStream = resolver.openOutputStream(destUri, "w")
                    ?: throw IOException("Unable to open MediaStore output stream for clip.")
                outStream.use { out ->
                    tempFile.inputStream().use { inp -> inp.copyTo(out) }
                    out.flush()
                }
                val finalizeValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                val updated = resolver.update(destUri, finalizeValues, null, null)
                if (updated != 1) {
                    throw IOException("Failed to finalize MediaStore clip entry (updated=$updated).")
                }
                return destUri
            } catch (e: Exception) {
                runCatching { resolver.delete(destUri, null, null) }
                throw e
            }
        }

        val moviesRoot = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
            ?: throw IOException("External Movies storage is currently unavailable.")
        val clipsDir = File(moviesRoot, "PSK Clips")
        if (!clipsDir.exists() && !clipsDir.mkdirs()) {
            throw IOException("Could not create PSK Clips output directory.")
        }
        val finalFile = File(clipsDir, fileName)
        try {
            tempFile.copyTo(finalFile, overwrite = false)
            return Uri.fromFile(finalFile)
        } catch (e: Exception) {
            finalFile.delete()
            throw e
        }
    }
}

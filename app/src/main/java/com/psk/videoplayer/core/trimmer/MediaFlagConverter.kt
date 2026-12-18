package com.psk.videoplayer.core.trimmer

import android.media.MediaCodec
import android.media.MediaExtractor

/**
 * Semantic translation result from [MediaExtractor.getSampleFlags] into the
 * [MediaCodec.BufferInfo.flags] domain.
 *
 * Raw integer constants MUST NEVER be copied directly between these two APIs:
 * - [MediaExtractor.SAMPLE_FLAG_ENCRYPTED] (2) collides with [MediaCodec.BUFFER_FLAG_CODEC_CONFIG] (2).
 * - [MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME] (4) collides with [MediaCodec.BUFFER_FLAG_END_OF_STREAM] (4).
 */
data class MappedSampleFlags(
    val bufferFlags: Int,
    val isEncrypted: Boolean,
    val isSyncFrame: Boolean,
    val isPartialFrame: Boolean,
    val hasUnknownFlags: Boolean,
    val unknownFlagBits: Int
)

/**
 * Narrow, pure semantic boundary converting [MediaExtractor] sample flags to
 * [MediaCodec] buffer flags without cross-domain integer collisions.
 */
object MediaFlagConverter {

    private const val KNOWN_EXTRACTOR_FLAGS =
        MediaExtractor.SAMPLE_FLAG_SYNC or
            MediaExtractor.SAMPLE_FLAG_ENCRYPTED or
            MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME

    /**
     * Converts raw [extractorSampleFlags] returned by [MediaExtractor.getSampleFlags]
     * into explicit [MappedSampleFlags] containing only valid [MediaCodec.BufferInfo.flags] bits.
     *
     * - [MediaExtractor.SAMPLE_FLAG_SYNC] maps to [MediaCodec.BUFFER_FLAG_KEY_FRAME].
     * - [MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME] maps to [MediaCodec.BUFFER_FLAG_PARTIAL_FRAME].
     * - [MediaExtractor.SAMPLE_FLAG_ENCRYPTED] is preserved separately in [MappedSampleFlags.isEncrypted]
     *   and is NEVER mapped to [MediaCodec.BUFFER_FLAG_CODEC_CONFIG].
     * - Any unrecognized bits are captured in [MappedSampleFlags.unknownFlagBits] and excluded
     *   from [MappedSampleFlags.bufferFlags].
     */
    fun fromExtractorSampleFlags(extractorSampleFlags: Int): MappedSampleFlags {
        val isSync = (extractorSampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0
        val isEncrypted = (extractorSampleFlags and MediaExtractor.SAMPLE_FLAG_ENCRYPTED) != 0
        val isPartial = (extractorSampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0
        val unknownBits = extractorSampleFlags and KNOWN_EXTRACTOR_FLAGS.inv()

        var codecFlags = 0
        if (isSync) {
            codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_KEY_FRAME
        }
        if (isPartial) {
            codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
        }

        return MappedSampleFlags(
            bufferFlags = codecFlags,
            isEncrypted = isEncrypted,
            isSyncFrame = isSync,
            isPartialFrame = isPartial,
            hasUnknownFlags = unknownBits != 0,
            unknownFlagBits = unknownBits
        )
    }
}

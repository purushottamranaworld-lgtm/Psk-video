package com.psk.videoplayer

import android.media.MediaCodec
import android.media.MediaExtractor
import com.google.common.truth.Truth.assertThat
import com.psk.videoplayer.core.trimmer.MediaFlagConverter
import org.junit.Test

class MediaFlagConverterTest {

    @Test
    fun syncSample_mapsToKeyFrameOnly() {
        val result = MediaFlagConverter.fromExtractorSampleFlags(MediaExtractor.SAMPLE_FLAG_SYNC)

        assertThat(result.bufferFlags).isEqualTo(MediaCodec.BUFFER_FLAG_KEY_FRAME)
        assertThat(result.isSyncFrame).isTrue()
        assertThat(result.isEncrypted).isFalse()
        assertThat(result.isPartialFrame).isFalse()
        assertThat(result.hasUnknownFlags).isFalse()
        assertThat(result.unknownFlagBits).isEqualTo(0)
    }

    @Test
    fun ordinaryNonKeyframeSample_producesZeroFlags() {
        val result = MediaFlagConverter.fromExtractorSampleFlags(0)

        assertThat(result.bufferFlags).isEqualTo(0)
        assertThat(result.isSyncFrame).isFalse()
        assertThat(result.isEncrypted).isFalse()
        assertThat(result.isPartialFrame).isFalse()
        assertThat(result.hasUnknownFlags).isFalse()
    }

    @Test
    fun encryptedSample_isPreservedSeparately_andNeverBecomesCodecConfig() {
        val result = MediaFlagConverter.fromExtractorSampleFlags(MediaExtractor.SAMPLE_FLAG_ENCRYPTED)

        assertThat(result.isEncrypted).isTrue()
        assertThat(result.bufferFlags).isEqualTo(0)
        assertThat(result.bufferFlags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG).isEqualTo(0)
        assertThat(result.hasUnknownFlags).isFalse()
    }

    @Test
    fun partialFrameSample_mapsToCodecPartialFrame_andNeverBecomesEndOfStream() {
        val result = MediaFlagConverter.fromExtractorSampleFlags(MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME)

        assertThat(result.isPartialFrame).isTrue()
        assertThat(result.bufferFlags).isEqualTo(MediaCodec.BUFFER_FLAG_PARTIAL_FRAME)
        assertThat(result.bufferFlags and MediaCodec.BUFFER_FLAG_END_OF_STREAM).isEqualTo(0)
        assertThat(result.hasUnknownFlags).isFalse()
    }

    @Test
    fun combinedExtractorFlags_translateSafelyWithoutCrossDomainCollision() {
        val raw = MediaExtractor.SAMPLE_FLAG_SYNC or
            MediaExtractor.SAMPLE_FLAG_ENCRYPTED or
            MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME

        val result = MediaFlagConverter.fromExtractorSampleFlags(raw)

        assertThat(result.isSyncFrame).isTrue()
        assertThat(result.isEncrypted).isTrue()
        assertThat(result.isPartialFrame).isTrue()
        assertThat(result.bufferFlags).isEqualTo(
            MediaCodec.BUFFER_FLAG_KEY_FRAME or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
        )
        assertThat(result.bufferFlags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG).isEqualTo(0)
        assertThat(result.bufferFlags and MediaCodec.BUFFER_FLAG_END_OF_STREAM).isEqualTo(0)
        assertThat(result.hasUnknownFlags).isFalse()
    }

    @Test
    fun unknownBits_areIsolatedAndNeverLeakIntoCodecBufferFlags() {
        val unknownBit = 1 shl 10
        val raw = MediaExtractor.SAMPLE_FLAG_SYNC or unknownBit

        val result = MediaFlagConverter.fromExtractorSampleFlags(raw)

        assertThat(result.isSyncFrame).isTrue()
        assertThat(result.bufferFlags).isEqualTo(MediaCodec.BUFFER_FLAG_KEY_FRAME)
        assertThat(result.bufferFlags and unknownBit).isEqualTo(0)
        assertThat(result.hasUnknownFlags).isTrue()
        assertThat(result.unknownFlagBits).isEqualTo(unknownBit)
    }

    @Test
    fun codecOnlyFlags_endOfStreamAndCodecConfig_areNeverSynthesizedFromExtractorDomain() {
        val allKnownExtractor = MediaExtractor.SAMPLE_FLAG_SYNC or
            MediaExtractor.SAMPLE_FLAG_ENCRYPTED or
            MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME

        val result = MediaFlagConverter.fromExtractorSampleFlags(allKnownExtractor)

        assertThat(result.bufferFlags and MediaCodec.BUFFER_FLAG_END_OF_STREAM).isEqualTo(0)
        assertThat(result.bufferFlags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG).isEqualTo(0)
        assertThat(result.bufferFlags and MediaCodec.BUFFER_FLAG_DECODE_ONLY).isEqualTo(0)
    }
}

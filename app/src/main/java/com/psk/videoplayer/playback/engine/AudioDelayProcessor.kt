package com.psk.videoplayer.playback.engine

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/**
 * Real-time Media3 AudioProcessor providing sample-accurate positive audio delay
 * by inserting silence frames into the PCM stream when delayMs > 0.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class AudioDelayProcessor : BaseAudioProcessor() {
    @Volatile
    private var targetDelayMs: Long = 0L
    private var pendingSilenceBytes: Int = 0
    private var bytesPerMs: Float = 0f
    private var frameSizeBytes: Int = 4

    fun setDelayMs(delayMs: Long) {
        val clamped = delayMs.coerceIn(-5000L, 5000L)
        if (clamped != targetDelayMs) {
            targetDelayMs = clamped
            recomputeSilenceBytes()
        }
    }

    fun getDelayMs(): Long = targetDelayMs

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        frameSizeBytes = (inputAudioFormat.channelCount * 2).coerceAtLeast(2)
        bytesPerMs = (inputAudioFormat.sampleRate * frameSizeBytes) / 1000f
        recomputeSilenceBytes()
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        if (pendingSilenceBytes > 0) {
            val silenceToEmit = pendingSilenceBytes.coerceAtMost(remaining * 2)
            val alignedSilence = (silenceToEmit / frameSizeBytes) * frameSizeBytes
            if (alignedSilence > 0) {
                val out = replaceOutputBuffer(alignedSilence)
                for (i in 0 until alignedSilence) {
                    out.put(0)
                }
                out.flip()
                pendingSilenceBytes -= alignedSilence
                return
            }
        }

        val out = replaceOutputBuffer(remaining)
        out.put(inputBuffer)
        out.flip()
    }

    override fun onFlush() {
        recomputeSilenceBytes()
    }

    override fun onReset() {
        pendingSilenceBytes = 0
        bytesPerMs = 0f
    }

    private fun recomputeSilenceBytes() {
        if (targetDelayMs > 0 && bytesPerMs > 0f) {
            val raw = (targetDelayMs * bytesPerMs).roundToInt()
            pendingSilenceBytes = (raw / frameSizeBytes) * frameSizeBytes
        } else {
            pendingSilenceBytes = 0
        }
    }
}

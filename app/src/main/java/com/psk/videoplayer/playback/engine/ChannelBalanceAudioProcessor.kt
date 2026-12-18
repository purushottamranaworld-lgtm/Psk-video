package com.psk.videoplayer.playback.engine

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/**
 * Real-time stereo Left/Right channel balance processor for PCM 16-bit audio.
 * balance = -1.0f (left only), 0.0f (center), +1.0f (right only).
 */
@androidx.annotation.OptIn(UnstableApi::class)
class ChannelBalanceAudioProcessor : BaseAudioProcessor() {
    @Volatile
    private var balance: Float = 0.0f
    private var isStereo16Bit = false

    fun setBalance(value: Float) {
        balance = value.coerceIn(-1.0f, 1.0f)
    }

    fun getBalance(): Float = balance

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        isStereo16Bit = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT &&
            inputAudioFormat.channelCount == 2
        return if (isStereo16Bit) inputAudioFormat else AudioProcessor.AudioFormat.NOT_SET
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val bal = balance
        if (!isStereo16Bit || kotlin.math.abs(bal) < 0.01f) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val leftGain = if (bal > 0f) (1.0f - bal).coerceIn(0f, 1f) else 1.0f
        val rightGain = if (bal < 0f) (1.0f + bal).coerceIn(0f, 1f) else 1.0f

        val out = replaceOutputBuffer(remaining)
        while (inputBuffer.remaining() >= 4) {
            val leftSample = inputBuffer.short
            val rightSample = inputBuffer.short
            val scaledLeft = (leftSample * leftGain).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            val scaledRight = (rightSample * rightGain).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            out.putShort(scaledLeft)
            out.putShort(scaledRight)
        }
        while (inputBuffer.hasRemaining()) {
            out.put(inputBuffer.get())
        }
        out.flip()
    }

    override fun onReset() {
        isStereo16Bit = false
    }
}

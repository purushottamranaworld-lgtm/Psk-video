package com.psk.videoplayer

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.google.common.truth.Truth.assertThat
import com.psk.videoplayer.playback.engine.ChannelBalanceAudioProcessor
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

@androidx.annotation.OptIn(UnstableApi::class)
class ChannelBalanceProcessorTest {

    @Test
    fun stereoBalanceLeftOnly_mutesRightChannelAndPreservesLeft() {
        val processor = ChannelBalanceAudioProcessor()
        processor.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT))
        processor.flush()
        processor.setBalance(-1.0f)

        val input = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder()).apply {
            putShort(12_000)
            putShort(12_000)
            flip()
        }

        processor.queueInput(input)
        val output = processor.output

        assertThat(output.remaining()).isEqualTo(4)
        val left = output.short
        val right = output.short
        assertThat(left).isEqualTo(12_000.toShort())
        assertThat(right).isEqualTo(0.toShort())
    }

    @Test
    fun setBalance_clampsOutOfRangeValues() {
        val processor = ChannelBalanceAudioProcessor()
        processor.setBalance(-5.0f)
        assertThat(processor.getBalance()).isEqualTo(-1.0f)

        processor.setBalance(3.5f)
        assertThat(processor.getBalance()).isEqualTo(1.0f)
    }
}

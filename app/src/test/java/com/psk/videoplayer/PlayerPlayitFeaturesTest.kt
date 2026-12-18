package com.psk.videoplayer

import com.google.common.truth.Truth.assertThat
import com.psk.videoplayer.core.datastore.EndOfVideoAction
import com.psk.videoplayer.core.datastore.PskUserPreferences
import com.psk.videoplayer.playback.controller.PskPlaybackState
import com.psk.videoplayer.playback.engine.AudioEqualizerEngine
import com.psk.videoplayer.playback.engine.EqPresetOption
import org.junit.Test

class PlayerPlayitFeaturesTest {

    @Test
    fun eqPresets_provideExpectedFiveBandGains() {
        assertThat(EqPresetOption.FLAT.gainsDb).containsExactly(0f, 0f, 0f, 0f, 0f).inOrder()
        assertThat(EqPresetOption.BASS_BOOST.gainsDb.first()).isEqualTo(6f)
        assertThat(EqPresetOption.VOCAL.gainsDb[2]).isGreaterThan(3f)
        assertThat(EqPresetOption.entries.size).isEqualTo(8)
    }

    @Test
    fun audioEqualizerEngine_handlesZeroSessionSafelyWithoutHardwareCrash() {
        val eq = AudioEqualizerEngine()
        eq.attachToAudioSession(0)
        eq.setBandGainsDb(listOf(18f, -20f, 3f, 0f, 2f))
        eq.setBassBoost(1500)
        eq.setLoudnessGainMb(2000)
        assertThat(eq.getCenterFrequenciesHz()).hasSize(5)
        eq.releaseEffects()
    }

    @Test
    fun playbackStateAndPrefs_supportPlayitDefaultsAndShuffleLoop() {
        val state = PskPlaybackState()
        assertThat(state.isMirrored).isFalse()
        assertThat(state.isNightMode).isFalse()
        assertThat(state.isVrMode).isFalse()
        assertThat(state.eqPreset).isEqualTo(EqPresetOption.FLAT)
        assertThat(state.abRepeatStartMs).isNull()
        assertThat(state.abRepeatEndMs).isNull()

        val prefs = PskUserPreferences(endOfVideoAction = EndOfVideoAction.SHUFFLE)
        assertThat(prefs.endOfVideoAction).isEqualTo(EndOfVideoAction.SHUFFLE)
        assertThat(prefs.onlineSubtitleRemainingCount).isEqualTo(5)
    }
}

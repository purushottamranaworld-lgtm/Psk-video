package com.psk.videoplayer.playback.engine

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

enum class EqPresetOption(val label: String, val gainsDb: List<Float>) {
    FLAT("Flat", listOf(0f, 0f, 0f, 0f, 0f)),
    CINEMA("Cinema", listOf(3f, 1.5f, 0f, 2f, 3.5f)),
    BASS_BOOST("Bass Boost", listOf(6f, 4f, 0f, -1f, 0f)),
    VOCAL("Vocal", listOf(-2f, 0f, 4.5f, 3f, 1f)),
    NIGHT("Night", listOf(-3f, 1f, 3f, 1f, -2f)),
    ROCK("Rock", listOf(4f, 2f, -1f, 2.5f, 4f)),
    POP("Pop", listOf(-1f, 2.5f, 4f, 2f, -1f)),
    CUSTOM("Custom", listOf(0f, 0f, 0f, 0f, 0f))
}

@Singleton
class AudioEqualizerEngine @Inject constructor() {

    private var attachedSessionId: Int = 0
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    private var currentBandGainsDb: List<Float> = listOf(0f, 0f, 0f, 0f, 0f)
    private var currentBassStrength: Int = 0
    private var currentLoudnessMb: Int = 0

    @Synchronized
    fun attachToAudioSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == attachedSessionId) return
        releaseEffects()
        attachedSessionId = audioSessionId

        runCatching {
            equalizer = Equalizer(0, audioSessionId).apply { enabled = true }
            bassBoost = BassBoost(0, audioSessionId).apply { enabled = true }
            loudnessEnhancer = LoudnessEnhancer(audioSessionId).apply { enabled = currentLoudnessMb > 0 }
        }
        applyCurrentParameters()
    }

    @Synchronized
    fun setBandGainsDb(gainsDb: List<Float>) {
        currentBandGainsDb = gainsDb.map { it.coerceIn(-12f, 12f) }
        applyCurrentParameters()
    }

    @Synchronized
    fun setBassBoost(strength: Int) {
        currentBassStrength = strength.coerceIn(0, 1000)
        runCatching {
            bassBoost?.let { bb ->
                if (bb.strengthSupported) {
                    bb.setStrength(currentBassStrength.toShort())
                }
            }
        }
    }

    @Synchronized
    fun setLoudnessGainMb(gainMb: Int) {
        currentLoudnessMb = gainMb.coerceIn(0, 1500)
        runCatching {
            loudnessEnhancer?.let { le ->
                le.setTargetGain(currentLoudnessMb)
                le.enabled = currentLoudnessMb > 0
            }
        }
    }

    @Synchronized
    fun getCenterFrequenciesHz(): List<Int> {
        val eq = equalizer ?: return listOf(60, 230, 910, 3600, 14000)
        return runCatching {
            val count = eq.numberOfBands.toInt().coerceAtLeast(1)
            (0 until count).map { idx -> eq.getCenterFreq(idx.toShort()) / 1000 }
        }.getOrDefault(listOf(60, 230, 910, 3600, 14000))
    }

    private fun applyCurrentParameters() {
        val eq = equalizer ?: return
        runCatching {
            val numBands = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            val minMb = range[0].toInt()
            val maxMb = range[1].toInt()
            for (i in 0 until numBands) {
                val srcIdx = if (currentBandGainsDb.isEmpty()) 0 else {
                    (i.toFloat() / numBands.coerceAtLeast(1) * currentBandGainsDb.size).toInt()
                        .coerceIn(0, currentBandGainsDb.lastIndex)
                }
                val gainDb = currentBandGainsDb.getOrElse(srcIdx) { 0f }
                val targetMb = (gainDb * 100f).roundToInt().coerceIn(minMb, maxMb)
                eq.setBandLevel(i.toShort(), targetMb.toShort())
            }
        }
        setBassBoost(currentBassStrength)
        setLoudnessGainMb(currentLoudnessMb)
    }

    @Synchronized
    fun releaseEffects() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { loudnessEnhancer?.release() }
        equalizer = null
        bassBoost = null
        loudnessEnhancer = null
        attachedSessionId = 0
    }
}

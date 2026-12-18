package com.psk.videoplayer.playback.controller

import androidx.media3.common.Player
import androidx.media3.common.text.Cue
import androidx.media3.common.util.UnstableApi
import com.psk.videoplayer.core.common.PskErrorInfo
import com.psk.videoplayer.core.datastore.AspectRatioMode
import com.psk.videoplayer.core.datastore.DecoderMode
import com.psk.videoplayer.core.datastore.HdrOutputMode
import com.psk.videoplayer.core.hdr.HdrPlaybackAssessment
import com.psk.videoplayer.playback.engine.EqPresetOption
import kotlinx.coroutines.flow.StateFlow

data class PlaybackMediaItem(
    val mediaId: String,
    val uri: String,
    val title: String,
    val subtitle: String = "",
    val resumePositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isNetworkStream: Boolean = false,
    val isPrivate: Boolean = false,
    val authHeader: String? = null,
    val externalSubtitles: List<ExternalSubtitleSource> = emptyList()
)

data class ExternalSubtitleSource(
    val uri: String,
    val label: String,
    val language: String?,
    val mimeType: String
)

data class TrackOption(
    val id: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String?,
    val codec: String?,
    val channelCount: Int = 0,
    val sampleRateHz: Int = 0,
    val isDefault: Boolean = false,
    val isForced: Boolean = false,
    val isSelected: Boolean = false
)

data class VideoQualityOption(
    val id: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val width: Int,
    val height: Int,
    val bitrateBps: Int,
    val frameRate: Float,
    val label: String,
    val isSelected: Boolean
)

data class VideoTechnicalStats(
    val width: Int = 0,
    val height: Int = 0,
    val frameRate: Float = 0f,
    val videoCodec: String? = null,
    val profile: String? = null,
    val audioCodec: String? = null,
    val bitrateBps: Long = 0L,
    val colorPrimaries: String? = null,
    val colorTransfer: String? = null,
    val colorRange: String? = null,
    val bitDepth: Int? = null,
    val decoderName: String? = null,
    val isHardwareDecoder: Boolean? = null,
    val effectiveDecoderMode: DecoderMode = DecoderMode.AUTO,
    val decoderFallbackUsed: Boolean = false,
    val decoderSelectionExplanation: String? = null,
    val surfaceType: String = "SurfaceView",
    val droppedFrames: Int = 0
)

@androidx.annotation.OptIn(UnstableApi::class)
data class PskPlaybackState(
    val queue: List<PlaybackMediaItem> = emptyList(),
    val currentIndex: Int = -1,
    val currentItem: PlaybackMediaItem? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val hasEnded: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val pitchCorrection: Boolean = true,
    val aspectRatioMode: AspectRatioMode = AspectRatioMode.FIT,
    val zoomScale: Float = 1.0f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val decoderMode: DecoderMode = DecoderMode.AUTO,
    val hdrOutputMode: HdrOutputMode = HdrOutputMode.AUTO,
    val audioTracks: List<TrackOption> = emptyList(),
    val subtitleTracks: List<TrackOption> = emptyList(),
    val videoQualityOptions: List<VideoQualityOption> = emptyList(),
    val subtitlesEnabled: Boolean = true,
    val audioEnabled: Boolean = true,
    val audioDelayMs: Long = 0L,
    val subtitleDelayMs: Long = 0L,
    val playerVolume: Float = 1.0f,
    val audioBalance: Float = 0.0f,
    val activeCues: List<Cue> = emptyList(),
    val hdrAssessment: HdrPlaybackAssessment? = null,
    val stats: VideoTechnicalStats = VideoTechnicalStats(),
    val error: PskErrorInfo? = null,
    val isMiniPlayerVisible: Boolean = false,
    val isFloatingPlayerVisible: Boolean = false,
    val isMirrored: Boolean = false,
    val isNightMode: Boolean = false,
    val isVrMode: Boolean = false,
    val isVrStereoSplit: Boolean = false,
    val abRepeatStartMs: Long? = null,
    val abRepeatEndMs: Long? = null,
    val eqPreset: EqPresetOption = EqPresetOption.FLAT,
    val eqBandGainsDb: List<Float> = listOf(0f, 0f, 0f, 0f, 0f),
    val bassBoostStrength: Int = 0,
    val loudnessGainMb: Int = 0
)

@androidx.annotation.OptIn(UnstableApi::class)
interface PskPlaybackController {
    val state: StateFlow<PskPlaybackState>
    val media3Player: Player

    fun playQueue(items: List<PlaybackMediaItem>, startIndex: Int = 0, startPositionMs: Long? = null)
    fun playSingle(item: PlaybackMediaItem, startPositionMs: Long? = null)
    fun togglePlayPause()
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun seekBy(deltaMs: Long)
    fun stepFrame(forward: Boolean): Boolean
    fun playNext(): Boolean
    fun playPrevious(): Boolean
    fun setSpeed(speed: Float, persistForVideo: Boolean = false)
    fun setAspectRatioMode(mode: AspectRatioMode)
    fun setZoomAndPan(scale: Float, panX: Float, panY: Float)
    fun resetZoom()
    fun selectAudioTrack(option: TrackOption?)
    fun selectSubtitleTrack(option: TrackOption?)
    fun selectVideoQuality(option: VideoQualityOption?)
    fun attachExternalSubtitle(source: ExternalSubtitleSource)
    fun setAudioDelayMs(delayMs: Long)
    fun setSubtitleDelayMs(delayMs: Long)
    fun setPlayerVolume(volume: Float)
    fun setAudioBalance(balance: Float)
    fun setDecoderMode(mode: DecoderMode)
    fun setHdrOutputMode(mode: HdrOutputMode)
    fun setSurfaceTypeLabel(surfaceType: String)
    fun setMiniPlayerVisible(visible: Boolean)
    fun setFloatingPlayerVisible(visible: Boolean)
    fun setMirrored(mirrored: Boolean)
    fun setNightMode(nightMode: Boolean)
    fun setVrMode(enabled: Boolean)
    fun setVrStereoSplit(stereo: Boolean)
    fun setAbRepeatMarkers(startMs: Long?, endMs: Long?)
    fun setEqualizer(preset: EqPresetOption, bandsDb: List<Float>, bassBoost: Int, loudnessMb: Int)
    fun retryWithFallbackDecoder()
    fun clearError()
    fun stopAndDismiss()
}

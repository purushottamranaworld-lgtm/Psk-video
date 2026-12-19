package com.psk.videoplayer.playback.engine

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ColorInfo
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.psk.videoplayer.core.common.PskErrorCategory
import com.psk.videoplayer.core.common.PskErrorInfo
import com.psk.videoplayer.core.database.entity.AudioTrackPreferenceEntity
import com.psk.videoplayer.core.database.entity.SubtitlePreferenceEntity
import com.psk.videoplayer.core.database.entity.VideoPreferenceEntity
import com.psk.videoplayer.core.datastore.AspectRatioMode
import com.psk.videoplayer.core.network.OriginAuthMatcher
import com.psk.videoplayer.core.datastore.DecoderMode
import com.psk.videoplayer.core.datastore.HdrOutputMode
import com.psk.videoplayer.core.datastore.PskPreferencesRepository
import com.psk.videoplayer.core.decoder.DecoderManager
import com.psk.videoplayer.core.decoder.DecoderSelector
import com.psk.videoplayer.core.diagnostics.DiagnosticLogger
import com.psk.videoplayer.core.hdr.HdrCapabilityInspector
import com.psk.videoplayer.core.subtitles.SubtitleMatcher
import com.psk.videoplayer.data.repository.LibraryRepository
import com.psk.videoplayer.playback.controller.ExternalSubtitleSource
import com.psk.videoplayer.playback.controller.PlaybackMediaItem
import com.psk.videoplayer.playback.controller.PskPlaybackController
import com.psk.videoplayer.playback.controller.PskPlaybackState
import com.psk.videoplayer.playback.controller.TrackOption
import com.psk.videoplayer.playback.controller.VideoQualityOption
import com.psk.videoplayer.playback.controller.VideoTechnicalStats
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToLong

@androidx.annotation.OptIn(UnstableApi::class)
@Singleton
class Media3PlaybackEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferencesRepository: PskPreferencesRepository,
    private val libraryRepository: LibraryRepository,
    private val hdrInspector: HdrCapabilityInspector,
    private val decoderManager: DecoderManager,
    private val equalizerEngine: AudioEqualizerEngine,
    private val diagnostics: DiagnosticLogger
) : PskPlaybackController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(PskPlaybackState())
    override val state: StateFlow<PskPlaybackState> = _state.asStateFlow()

    private val audioDelayProcessor = AudioDelayProcessor()
    private val channelBalanceProcessor = ChannelBalanceAudioProcessor()
    private val trackSelector = DefaultTrackSelector(context)

    @Volatile
    private var activeDecoderMode: DecoderMode = DecoderMode.AUTO
    private var fallbackAttemptedForCurrentMedia = false
    private var positionTickerJob: Job? = null

    @Volatile
    private var lastVideoColorInfo: androidx.media3.common.ColorInfo? = null

    private val itemAuthHeaders = java.util.concurrent.ConcurrentHashMap<String, String>()

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .addNetworkInterceptor { chain ->
            // Runs per-hop after redirects are resolved, so cross-origin redirects
            // can never receive Authorization headers intended for another origin.
            val req = chain.request()
            val reqUrl = req.url.toString()
            val auth = OriginAuthMatcher.findMatchingHeader(reqUrl, itemAuthHeaders)
            val cleaned = if (auth != null) {
                req.newBuilder().header("Authorization", auth).build()
            } else {
                // Strip any previously attached Authorization header if redirected cross-origin.
                if (req.header("Authorization") != null) {
                    req.newBuilder().removeHeader("Authorization").build()
                } else {
                    req
                }
            }
            chain.proceed(cleaned)
        }
        .build()

    private val dynamicCodecSelector = MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
        val raw = MediaCodecUtil.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
        val selection = DecoderSelector.select(raw, activeDecoderMode) { isHardwareMedia3Codec(it) }
        _state.update { s ->
            s.copy(
                stats = s.stats.copy(
                    effectiveDecoderMode = selection.effectiveMode,
                    decoderFallbackUsed = selection.fallbackUsed,
                    decoderSelectionExplanation = selection.explanation
                )
            )
        }
        selection.selectedCodecs
    }

    private val renderersFactory = object : DefaultRenderersFactory(context) {
        override fun buildAudioSink(
            context: Context,
            enableFloatOutput: Boolean,
            enableAudioTrackPlaybackParams: Boolean
        ): AudioSink {
            return DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessors(arrayOf(audioDelayProcessor, channelBalanceProcessor))
                .build()
        }
    }.apply {
        setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
        setEnableDecoderFallback(true)
        setMediaCodecSelector(dynamicCodecSelector)
    }

    private val mediaSourceFactory: DefaultMediaSourceFactory by lazy {
        val httpFactory = OkHttpDataSource.Factory(okHttpClient)
            .setUserAgent("PSKVideoPlayer/1.0 (Android)")
        val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)
        DefaultMediaSourceFactory(dataSourceFactory)
    }

    private val exoPlayer: ExoPlayer by lazy {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 50_000, 1_500, 3_000)
            .build()

        ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
            .also { player ->
                player.addListener(playerListener)
                player.addAnalyticsListener(analyticsListener)
            }
    }

    override val media3Player: Player
        get() = exoPlayer

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) startPositionTicker() else persistCurrentProgress()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING
            val ended = playbackState == Player.STATE_ENDED
            _state.update {
                it.copy(
                    isBuffering = buffering,
                    hasEnded = ended,
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                )
            }
            if (ended) persistCurrentProgress()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val idx = exoPlayer.currentMediaItemIndex
            val item = _state.value.queue.getOrNull(idx)
            fallbackAttemptedForCurrentMedia = false
            _state.update {
                it.copy(
                    currentIndex = idx,
                    currentItem = item,
                    hasEnded = false,
                    error = null
                )
            }
            if (item != null) {
                scope.launch { applySavedMediaPreferences(item) }
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            parseTracks(tracks)
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            _state.update { s ->
                s.copy(
                    stats = s.stats.copy(
                        width = videoSize.width,
                        height = videoSize.height
                    )
                )
            }
        }

        override fun onCues(cueGroup: CueGroup) {
            _state.update { it.copy(activeCues = cueGroup.cues) }
        }

        override fun onPlayerError(error: PlaybackException) {
            diagnostics.log("ExoPlayerError", "${error.errorCodeName}: ${error.message}")
            if (!fallbackAttemptedForCurrentMedia && activeDecoderMode != DecoderMode.SOFTWARE) {
                val isDecoderIssue = error.errorCode in listOf(
                    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                    PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
                    PlaybackException.ERROR_CODE_DECODING_FAILED,
                    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
                )
                if (isDecoderIssue) {
                    fallbackAttemptedForCurrentMedia = true
                    retryWithFallbackDecoder()
                    return
                }
            }

            val mapped = mapPlaybackError(error)
            _state.update { it.copy(isBuffering = false, error = mapped) }
        }
    }

    private val analyticsListener = object : AnalyticsListener {
        override fun onVideoDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long
        ) {
            val isHw = decoderManager.listVideoDecoders()
                .firstOrNull { it.name == decoderName }?.isHardwareAccelerated
            _state.update { s ->
                s.copy(
                    stats = s.stats.copy(
                        decoderName = decoderName,
                        isHardwareDecoder = isHw
                    )
                )
            }
        }

        override fun onVideoInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?
        ) {
            lastVideoColorInfo = format.colorInfo
            val assessment = hdrInspector.assessPlayback(
                colorInfo = format.colorInfo,
                sampleMimeType = format.sampleMimeType,
                codecs = format.codecs,
                forceSdrToneMap = _state.value.hdrOutputMode == HdrOutputMode.SDR_TONE_MAP
            )
            _state.update { s ->
                s.copy(
                    hdrAssessment = assessment,
                    stats = s.stats.copy(
                        width = if (format.width > 0) format.width else s.stats.width,
                        height = if (format.height > 0) format.height else s.stats.height,
                        frameRate = if (format.frameRate > 0f) format.frameRate else s.stats.frameRate,
                        videoCodec = format.sampleMimeType,
                        profile = format.codecs,
                        bitrateBps = if (format.bitrate > 0) format.bitrate.toLong() else s.stats.bitrateBps,
                        colorPrimaries = colorSpaceLabel(format.colorInfo),
                        colorTransfer = colorTransferLabel(format.colorInfo),
                        colorRange = colorRangeLabel(format.colorInfo),
                        bitDepth = format.colorInfo?.lumaBitdepth?.takeIf { it > 0 }
                    )
                )
            }
        }

        override fun onDroppedVideoFrames(
            eventTime: AnalyticsListener.EventTime,
            droppedFrames: Int,
            elapsedMs: Long
        ) {
            _state.update { s ->
                s.copy(stats = s.stats.copy(droppedFrames = s.stats.droppedFrames + droppedFrames))
            }
        }

        override fun onAudioSessionIdChanged(eventTime: AnalyticsListener.EventTime, audioSessionId: Int) {
            equalizerEngine.attachToAudioSession(audioSessionId)
        }
    }

    override fun playQueue(items: List<PlaybackMediaItem>, startIndex: Int, startPositionMs: Long?) {
        if (items.isEmpty()) return
        val safeIdx = startIndex.coerceIn(0, items.lastIndex)
        fallbackAttemptedForCurrentMedia = false

        scope.launch {
            val prefs = preferencesRepository.preferences.first()
            activeDecoderMode = prefs.decoderMode
            items.forEach { item ->
                if (!item.authHeader.isNullOrBlank()) {
                    itemAuthHeaders[item.uri] = item.authHeader
                } else {
                    itemAuthHeaders.remove(item.uri)
                }
            }
            val mediaItems = items.map { buildMediaItem(it) }
            val startItem = items[safeIdx]
            val initialSeek = startPositionMs ?: if (prefs.resumePlayback) startItem.resumePositionMs else 0L

            _state.update {
                it.copy(
                    queue = items,
                    currentIndex = safeIdx,
                    currentItem = startItem,
                    aspectRatioMode = prefs.aspectRatioMode,
                    decoderMode = prefs.decoderMode,
                    hdrOutputMode = prefs.hdrOutputMode,
                    playbackSpeed = prefs.defaultPlaybackSpeed,
                    pitchCorrection = prefs.pitchCorrection,
                    subtitlesEnabled = prefs.subtitleEnabled,
                    error = null,
                    hasEnded = false
                )
            }

            exoPlayer.setMediaItems(mediaItems, safeIdx, initialSeek.coerceAtLeast(0L))
            exoPlayer.playbackParameters = PlaybackParameters(
                prefs.defaultPlaybackSpeed,
                if (prefs.pitchCorrection) 1.0f else prefs.defaultPlaybackSpeed
            )
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
            applySavedMediaPreferences(startItem)
            startPositionTicker()
        }
    }

    override fun playSingle(item: PlaybackMediaItem, startPositionMs: Long?) {
        playQueue(listOf(item), startIndex = 0, startPositionMs = startPositionMs)
    }

    override fun togglePlayPause() {
        if (exoPlayer.isPlaying) pause() else play()
    }

    override fun play() {
        if (exoPlayer.playbackState == Player.STATE_ENDED) {
            exoPlayer.seekTo(0L)
        }
        exoPlayer.play()
    }

    override fun pause() {
        exoPlayer.pause()
        persistCurrentProgress()
    }

    override fun seekTo(positionMs: Long) {
        val dur = exoPlayer.duration.coerceAtLeast(0L)
        val clamped = if (dur > 0) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
        exoPlayer.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped, hasEnded = false) }
    }

    override fun seekBy(deltaMs: Long) {
        seekTo(exoPlayer.currentPosition + deltaMs)
    }

    override fun stepFrame(forward: Boolean): Boolean {
        val fps = _state.value.stats.frameRate
        if (fps <= 0f) return false
        exoPlayer.pause()
        val frameMs = (1000f / fps).roundToLong().coerceAtLeast(16L)
        seekBy(if (forward) frameMs else -frameMs)
        return true
    }

    override fun playNext(): Boolean {
        return if (exoPlayer.hasNextMediaItem()) {
            exoPlayer.seekToNextMediaItem()
            exoPlayer.play()
            true
        } else {
            false
        }
    }

    override fun playPrevious(): Boolean {
        return if (exoPlayer.currentPosition > 3000L) {
            seekTo(0L)
            true
        } else if (exoPlayer.hasPreviousMediaItem()) {
            exoPlayer.seekToPreviousMediaItem()
            exoPlayer.play()
            true
        } else {
            false
        }
    }

    override fun setSpeed(speed: Float, persistForVideo: Boolean) {
        val clamped = speed.coerceIn(0.25f, 4.0f)
        val pitch = if (_state.value.pitchCorrection) 1.0f else clamped
        exoPlayer.playbackParameters = PlaybackParameters(clamped, pitch)
        _state.update { it.copy(playbackSpeed = clamped) }
        if (persistForVideo) {
            val mediaId = _state.value.currentItem?.mediaId ?: return
            scope.launch {
                val existing = libraryRepository.getVideoPref(mediaId) ?: VideoPreferenceEntity(mediaId)
                libraryRepository.saveVideoPref(existing.copy(playbackSpeed = clamped))
            }
        }
    }

    override fun setAspectRatioMode(mode: AspectRatioMode) {
        _state.update { it.copy(aspectRatioMode = mode) }
    }

    override fun setZoomAndPan(scale: Float, panX: Float, panY: Float) {
        _state.update {
            it.copy(
                zoomScale = scale.coerceIn(0.5f, 4.0f),
                panX = panX,
                panY = panY
            )
        }
    }

    override fun resetZoom() {
        _state.update { it.copy(zoomScale = 1.0f, panX = 0f, panY = 0f) }
    }

    override fun selectAudioTrack(option: TrackOption?) {
        val builder = trackSelector.parameters.buildUpon()
        if (option == null) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
            _state.update { it.copy(audioEnabled = false) }
        } else {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            val groups = exoPlayer.currentTracks.groups
            groups.getOrNull(option.groupIndex)?.let { group ->
                builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            }
            _state.update { it.copy(audioEnabled = true) }
        }
        trackSelector.parameters = builder.build()
    }

    override fun selectSubtitleTrack(option: TrackOption?) {
        val builder = trackSelector.parameters.buildUpon()
        if (option == null) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            _state.update { it.copy(subtitlesEnabled = false, activeCues = emptyList()) }
        } else {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            val groups = exoPlayer.currentTracks.groups
            groups.getOrNull(option.groupIndex)?.let { group ->
                builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            }
            _state.update { it.copy(subtitlesEnabled = true) }
        }
        trackSelector.parameters = builder.build()
    }

    override fun selectVideoQuality(option: VideoQualityOption?) {
        val builder = trackSelector.parameters.buildUpon()
        if (option == null) {
            builder.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        } else {
            val groups = exoPlayer.currentTracks.groups
            groups.getOrNull(option.groupIndex)?.let { group ->
                builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            }
        }
        trackSelector.parameters = builder.build()
    }

    override fun attachExternalSubtitle(source: ExternalSubtitleSource) {
        val current = _state.value.currentItem ?: return
        val pos = exoPlayer.currentPosition
        val wasPlaying = exoPlayer.isPlaying
        val updated = current.copy(externalSubtitles = current.externalSubtitles + source)
        val updatedQueue = _state.value.queue.toMutableList().apply {
            val idx = _state.value.currentIndex
            if (idx in indices) set(idx, updated)
        }
        _state.update { it.copy(queue = updatedQueue, currentItem = updated, subtitlesEnabled = true) }

        exoPlayer.setMediaItems(updatedQueue.map { buildMediaItem(it) }, _state.value.currentIndex.coerceAtLeast(0), pos)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = wasPlaying
    }

    override fun setAudioDelayMs(delayMs: Long) {
        val clamped = delayMs.coerceIn(-5000L, 5000L)
        audioDelayProcessor.setDelayMs(clamped)
        _state.update { it.copy(audioDelayMs = clamped) }
        val mediaId = _state.value.currentItem?.mediaId ?: return
        scope.launch {
            val existing = libraryRepository.getAudioPref(mediaId) ?: AudioTrackPreferenceEntity(mediaId)
            libraryRepository.saveAudioPref(existing.copy(delayMs = clamped))
        }
    }

    override fun setSubtitleDelayMs(delayMs: Long) {
        val clamped = delayMs.coerceIn(-10_000L, 10_000L)
        _state.update { it.copy(subtitleDelayMs = clamped) }
        val mediaId = _state.value.currentItem?.mediaId ?: return
        scope.launch {
            val existing = libraryRepository.getSubtitlePref(mediaId) ?: SubtitlePreferenceEntity(mediaId)
            libraryRepository.saveSubtitlePref(existing.copy(delayMs = clamped))
        }
    }

    override fun setPlayerVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1.0f)
        exoPlayer.volume = clamped
        _state.update { it.copy(playerVolume = clamped) }
    }

    override fun setAudioBalance(balance: Float) {
        val clamped = balance.coerceIn(-1.0f, 1.0f)
        channelBalanceProcessor.setBalance(clamped)
        _state.update { it.copy(audioBalance = clamped) }
    }

    override fun setDecoderMode(mode: DecoderMode) {
        if (activeDecoderMode == mode) return
        activeDecoderMode = mode
        _state.update { it.copy(decoderMode = mode) }
        val pos = exoPlayer.currentPosition
        val wasPlaying = exoPlayer.isPlaying
        exoPlayer.stop()
        exoPlayer.seekTo(pos)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = wasPlaying
    }

    override fun setHdrOutputMode(mode: HdrOutputMode) {
        _state.update { s ->
            val currentStats = s.stats
            val nextAssessment = hdrInspector.assessPlayback(
                colorInfo = lastVideoColorInfo,
                sampleMimeType = currentStats.videoCodec,
                codecs = currentStats.profile,
                forceSdrToneMap = mode == HdrOutputMode.SDR_TONE_MAP
            )
            s.copy(hdrOutputMode = mode, hdrAssessment = nextAssessment)
        }
    }

    override fun setSurfaceTypeLabel(surfaceType: String) {
        _state.update { it.copy(stats = it.stats.copy(surfaceType = surfaceType)) }
    }

    override fun setMiniPlayerVisible(visible: Boolean) {
        _state.update { it.copy(isMiniPlayerVisible = visible) }
    }

    override fun setFloatingPlayerVisible(visible: Boolean) {
        _state.update { it.copy(isFloatingPlayerVisible = visible) }
    }

    override fun setMirrored(mirrored: Boolean) {
        _state.update { it.copy(isMirrored = mirrored) }
    }

    override fun setNightMode(nightMode: Boolean) {
        _state.update { it.copy(isNightMode = nightMode) }
    }

    override fun setVrMode(enabled: Boolean) {
        _state.update { it.copy(isVrMode = enabled) }
    }

    override fun setVrStereoSplit(stereo: Boolean) {
        _state.update { it.copy(isVrStereoSplit = stereo) }
    }

    override fun setAbRepeatMarkers(startMs: Long?, endMs: Long?) {
        _state.update { it.copy(abRepeatStartMs = startMs, abRepeatEndMs = endMs) }
    }

    override fun setEqualizer(preset: EqPresetOption, bandsDb: List<Float>, bassBoost: Int, loudnessMb: Int) {
        equalizerEngine.attachToAudioSession(exoPlayer.audioSessionId)
        equalizerEngine.setBandGainsDb(bandsDb)
        equalizerEngine.setBassBoost(bassBoost)
        equalizerEngine.setLoudnessGainMb(loudnessMb)
        _state.update {
            it.copy(
                eqPreset = preset,
                eqBandGainsDb = bandsDb,
                bassBoostStrength = bassBoost,
                loudnessGainMb = loudnessMb
            )
        }
    }

    override fun retryWithFallbackDecoder() {
        val pos = exoPlayer.currentPosition
        activeDecoderMode = DecoderMode.SOFTWARE
        _state.update { it.copy(decoderMode = DecoderMode.SOFTWARE, error = null) }
        exoPlayer.stop()
        exoPlayer.seekTo(pos)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    override fun clearError() {
        _state.update { it.copy(error = null) }
    }

    override fun stopAndDismiss() {
        persistCurrentProgress()
        positionTickerJob?.cancel()
        equalizerEngine.releaseEffects()
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        _state.value = PskPlaybackState()
    }

    private suspend fun applySavedMediaPreferences(item: PlaybackMediaItem) {
        val audioPref = libraryRepository.getAudioPref(item.mediaId)
        val subPref = libraryRepository.getSubtitlePref(item.mediaId)
        val videoPref = libraryRepository.getVideoPref(item.mediaId)

        if (audioPref != null) {
            audioDelayProcessor.setDelayMs(audioPref.delayMs)
            exoPlayer.volume = audioPref.volumeGain.coerceIn(0f, 1f)
            _state.update { it.copy(audioDelayMs = audioPref.delayMs, playerVolume = audioPref.volumeGain) }
        }
        if (subPref != null) {
            _state.update { it.copy(subtitleDelayMs = subPref.delayMs, subtitlesEnabled = subPref.enabled) }
        }
        if (videoPref != null) {
            exoPlayer.playbackParameters = PlaybackParameters(videoPref.playbackSpeed)
            val aspect = runCatching { AspectRatioMode.valueOf(videoPref.aspectRatioMode) }
                .getOrDefault(AspectRatioMode.FIT)
            _state.update {
                it.copy(
                    playbackSpeed = videoPref.playbackSpeed,
                    aspectRatioMode = aspect,
                    zoomScale = videoPref.zoomScale
                )
            }
        }
    }

    private fun buildMediaItem(item: PlaybackMediaItem): MediaItem {
        val subConfigs = item.externalSubtitles.map { sub ->
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.uri))
                .setMimeType(sub.mimeType)
                .setLanguage(sub.language)
                .setLabel(sub.label)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
        }
        return MediaItem.Builder()
            .setMediaId(item.mediaId)
            .setUri(Uri.parse(item.uri))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(item.title)
                    .setSubtitle(item.subtitle)
                    .build()
            )
            .setSubtitleConfigurations(subConfigs)
            .build()
    }

    private fun parseTracks(tracks: Tracks) {
        val audioList = mutableListOf<TrackOption>()
        val subList = mutableListOf<TrackOption>()
        val videoQualities = mutableListOf<VideoQualityOption>()

        tracks.groups.forEachIndexed { groupIdx, group ->
            val type = group.type
            for (i in 0 until group.length) {
                val format = group.getTrackFormat(i)
                val selected = group.isTrackSelected(i)
                when (type) {
                    C.TRACK_TYPE_AUDIO -> {
                        val lang = format.language ?: "und"
                        val label = format.label ?: "$lang (${format.channelCount}ch ${format.sampleMimeType.orEmpty()})"
                        audioList.add(
                            TrackOption(
                                id = "a_${groupIdx}_$i",
                                groupIndex = groupIdx,
                                trackIndex = i,
                                label = label,
                                language = format.language,
                                codec = format.sampleMimeType,
                                channelCount = format.channelCount.coerceAtLeast(0),
                                sampleRateHz = format.sampleRate.coerceAtLeast(0),
                                isDefault = (format.selectionFlags and C.SELECTION_FLAG_DEFAULT) != 0,
                                isForced = (format.selectionFlags and C.SELECTION_FLAG_FORCED) != 0,
                                isSelected = selected
                            )
                        )
                    }
                    C.TRACK_TYPE_TEXT -> {
                        val lang = format.language ?: "und"
                        val label = format.label ?: lang
                        subList.add(
                            TrackOption(
                                id = "s_${groupIdx}_$i",
                                groupIndex = groupIdx,
                                trackIndex = i,
                                label = label,
                                language = format.language,
                                codec = format.sampleMimeType,
                                isDefault = (format.selectionFlags and C.SELECTION_FLAG_DEFAULT) != 0,
                                isForced = (format.selectionFlags and C.SELECTION_FLAG_FORCED) != 0,
                                isSelected = selected
                            )
                        )
                    }
                    C.TRACK_TYPE_VIDEO -> {
                        if (format.width > 0 && format.height > 0) {
                            val fpsLabel = if (format.frameRate > 0f) " ${format.frameRate.toInt()}fps" else ""
                            videoQualities.add(
                                VideoQualityOption(
                                    id = "v_${groupIdx}_$i",
                                    groupIndex = groupIdx,
                                    trackIndex = i,
                                    width = format.width,
                                    height = format.height,
                                    bitrateBps = format.bitrate.coerceAtLeast(0),
                                    frameRate = format.frameRate,
                                    label = "${format.height}p$fpsLabel",
                                    isSelected = selected
                                )
                            )
                        }
                    }
                }
            }
        }

        _state.update {
            it.copy(
                audioTracks = audioList,
                subtitleTracks = subList,
                videoQualityOptions = videoQualities.distinctBy { q -> "${q.width}x${q.height}@${q.bitrateBps}" }
            )
        }
    }

    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = scope.launch {
            var tickCount = 0
            while (isActive) {
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val dur = exoPlayer.duration.coerceAtLeast(0L)
                val buf = exoPlayer.bufferedPosition.coerceAtLeast(0L)
                val curState = _state.value
                val abA = curState.abRepeatStartMs
                val abB = curState.abRepeatEndMs
                if (abA != null && abB != null && abB > abA && pos >= abB) {
                    exoPlayer.seekTo(abA)
                }
                _state.update {
                    it.copy(positionMs = pos, durationMs = dur, bufferedPositionMs = buf)
                }
                tickCount++
                if (tickCount % 16 == 0) {
                    persistCurrentProgress()
                }
                delay(280L)
            }
        }
    }

    private fun persistCurrentProgress() {
        val current = _state.value.currentItem ?: return
        if (current.isPrivate) return
        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val dur = exoPlayer.duration.coerceAtLeast(current.durationMs)
        scope.launch {
            val prefs = preferencesRepository.preferences.first()
            libraryRepository.savePlaybackProgress(
                mediaId = current.mediaId,
                title = current.title,
                contentUri = current.uri,
                positionMs = pos,
                durationMs = dur,
                completionThresholdPct = prefs.completionThresholdPercent
            )
        }
    }

    private fun mapPlaybackError(error: PlaybackException): PskErrorInfo {
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> PskErrorInfo(
                category = PskErrorCategory.NETWORK_INTERRUPTED,
                title = "Network stream interrupted",
                message = "The remote stream could not be reached or timed out.",
                suggestedAction = "Retry playback",
                technicalDetail = error.message
            )
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED -> PskErrorInfo(
                category = PskErrorCategory.UNSUPPORTED_CODEC,
                title = "Decoder or codec unsupported",
                message = "This device could not decode the stream using the selected decoder.",
                suggestedAction = "Try Software Decoder",
                technicalDetail = error.message
            )
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> PskErrorInfo(
                category = PskErrorCategory.FILE_DELETED,
                title = "Video file unavailable",
                message = "The file was moved, deleted, or storage access expired.",
                suggestedAction = "Rescan folders",
                technicalDetail = error.message
            )
            PlaybackException.ERROR_CODE_IO_NO_PERMISSION -> PskErrorInfo(
                category = PskErrorCategory.PERMISSION_DENIED,
                title = "Permission required",
                message = "PSK does not have permission to read this file.",
                suggestedAction = "Re-grant folder access",
                technicalDetail = error.message
            )
            else -> PskErrorInfo(
                category = PskErrorCategory.CORRUPT_FILE,
                title = "Playback error",
                message = error.localizedMessage ?: "The media file could not be played.",
                suggestedAction = "Try Software Decoder",
                technicalDetail = error.errorCodeName
            )
        }
    }

    private fun isHardwareMedia3Codec(info: MediaCodecInfo): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info.hardwareAccelerated
        } else {
            !info.softwareOnly
        }
    }

    private fun colorSpaceLabel(info: ColorInfo?): String? = when (info?.colorSpace) {
        C.COLOR_SPACE_BT2020 -> "BT.2020"
        C.COLOR_SPACE_BT709 -> "BT.709"
        C.COLOR_SPACE_BT601 -> "BT.601"
        else -> null
    }

    private fun colorTransferLabel(info: ColorInfo?): String? = when (info?.colorTransfer) {
        C.COLOR_TRANSFER_ST2084 -> "PQ (ST 2084)"
        C.COLOR_TRANSFER_HLG -> "HLG"
        C.COLOR_TRANSFER_SDR -> "SDR (BT.709)"
        else -> null
    }

    private fun colorRangeLabel(info: ColorInfo?): String? = when (info?.colorRange) {
        C.COLOR_RANGE_FULL -> "Full"
        C.COLOR_RANGE_LIMITED -> "Limited"
        else -> null
    }
}

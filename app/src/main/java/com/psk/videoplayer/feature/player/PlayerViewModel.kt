package com.psk.videoplayer.feature.player

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import com.psk.videoplayer.core.artwork.ThumbnailEngine
import com.psk.videoplayer.core.common.Formatters
import com.psk.videoplayer.core.common.PskErrorCategory
import com.psk.videoplayer.core.common.PskErrorInfo
import com.psk.videoplayer.core.database.entity.BookmarkEntity
import com.psk.videoplayer.core.database.entity.SubtitleEntity
import com.psk.videoplayer.core.database.entity.VideoEntity
import com.psk.videoplayer.core.database.entity.VideoPreferenceEntity
import com.psk.videoplayer.core.datastore.AspectRatioMode
import com.psk.videoplayer.core.datastore.DecoderMode
import com.psk.videoplayer.core.datastore.EndOfVideoAction
import com.psk.videoplayer.core.datastore.HdrOutputMode
import com.psk.videoplayer.core.datastore.OrientationMode
import com.psk.videoplayer.core.datastore.PskPreferencesRepository
import com.psk.videoplayer.core.datastore.PskUserPreferences
import com.psk.videoplayer.core.decoder.CodecDecoderInfo
import com.psk.videoplayer.core.decoder.DecoderManager
import com.psk.videoplayer.core.subtitles.OnlineSubtitleResult
import com.psk.videoplayer.core.subtitles.OpenSubtitlesClient
import com.psk.videoplayer.core.subtitles.SubtitleExporterAndTranslator
import com.psk.videoplayer.core.subtitles.SubtitleMatcher
import com.psk.videoplayer.core.subtitles.SubtitleSearchOutcome
import com.psk.videoplayer.core.trimmer.VideoClipTrimmer
import com.psk.videoplayer.data.repository.LibraryRepository
import com.psk.videoplayer.feature.casting.CastDeviceItem
import com.psk.videoplayer.feature.casting.CastManager
import com.psk.videoplayer.playback.controller.ExternalSubtitleSource
import com.psk.videoplayer.playback.controller.PlaybackMediaItem
import com.psk.videoplayer.playback.controller.PskPlaybackController
import com.psk.videoplayer.playback.controller.PskPlaybackState
import com.psk.videoplayer.playback.controller.TrackOption
import com.psk.videoplayer.playback.controller.VideoQualityOption
import com.psk.videoplayer.playback.engine.EqPresetOption
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

enum class PlayerSheetType {
    NONE,
    DRAWER_MAIN,
    DRAWER_SUBTITLE,
    SUBTITLES,
    ONLINE_SUBTITLES,
    AUDIO,
    EQUALIZER,
    CUT_CLIP,
    TIMER,
    EDIT_PLAYER,
    TUTORIALS,
    FEEDBACK,
    SPEED,
    DISPLAY,
    HDR_QUALITY,
    DECODER,
    BOOKMARKS,
    CAST,
    INFO,
    MORE
}

data class PlayerUiExtras(
    val activeSheet: PlayerSheetType = PlayerSheetType.NONE,
    val isLocked: Boolean = false,
    val childLockSimplified: Boolean = false,
    val orientationMode: OrientationMode = OrientationMode.SENSOR_LANDSCAPE,
    val currentVideoEntity: VideoEntity? = null,
    val videoPreference: VideoPreferenceEntity? = null,
    val bookmarks: List<BookmarkEntity> = emptyList(),
    val localSubtitles: List<SubtitleEntity> = emptyList(),
    val availableDecoders: List<CodecDecoderInfo> = emptyList(),
    val seekPreviewBitmap: Bitmap? = null,
    val seekPreviewTimeMs: Long? = null,
    val autoNextCountdownSec: Int? = null,
    val sleepTimerRemainingMin: Int? = null,
    val trimProgress: Float? = null,
    val trimStatusMessage: String? = null,
    val onlineSubtitleResults: List<OnlineSubtitleResult> = emptyList(),
    val onlineSubtitleSearching: Boolean = false,
    val onlineSubtitleStatus: String? = null,
    val subtitleTranslationStatus: String? = null,
    val subtitleTranslating: Boolean = false,
    val localUiError: PskErrorInfo? = null
)

@androidx.annotation.OptIn(UnstableApi::class)
@HiltViewModel
class PlayerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    val playbackController: PskPlaybackController,
    private val preferencesRepository: PskPreferencesRepository,
    private val libraryRepository: LibraryRepository,
    private val openSubtitlesClient: OpenSubtitlesClient,
    private val subtitleTranslator: SubtitleExporterAndTranslator,
    private val decoderManager: DecoderManager,
    private val thumbnailEngine: ThumbnailEngine,
    private val videoClipTrimmer: VideoClipTrimmer,
    private val castManager: CastManager
) : ViewModel() {

    val preferences: StateFlow<PskUserPreferences> = preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, PskUserPreferences())

    val playbackState: StateFlow<PskPlaybackState> = playbackController.state
    val castDevices: StateFlow<List<CastDeviceItem>> = castManager.devices

    private val _uiExtras = MutableStateFlow(
        PlayerUiExtras(availableDecoders = decoderManager.listVideoDecoders())
    )
    val uiExtras: StateFlow<PlayerUiExtras> = _uiExtras.asStateFlow()

    private var autoNextJob: Job? = null
    private var seekPreviewJob: Job? = null
    private var bookmarksJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var trimJob: Job? = null

    init {
        castManager.startDiscovery()
        viewModelScope.launch {
            playbackState.collectLatest { state ->
                val item = state.currentItem
                if (item != null) {
                    observeVideoExtras(item.mediaId)
                }
                if (state.hasEnded && autoNextJob == null) {
                    handlePlaybackEnded()
                } else if (!state.hasEnded) {
                    cancelAutoNext()
                }
            }
        }
    }

    override fun onCleared() {
        sleepTimerJob?.cancel()
        trimJob?.cancel()
        castManager.stopDiscovery()
        super.onCleared()
    }

    fun loadVideoById(mediaId: String, startPositionMs: Long? = null) {
        viewModelScope.launch {
            val video = libraryRepository.getVideo(mediaId) ?: return@launch
            val folderVideos = libraryRepository.observeVideosInFolder(video.folderId).first()
            val queueVideos = if (folderVideos.any { it.mediaId == mediaId }) folderVideos else listOf(video)
            val idx = queueVideos.indexOfFirst { it.mediaId == mediaId }.coerceAtLeast(0)
            val items = queueVideos.map { toPlaybackItem(it) }
            playbackController.playQueue(items, idx, startPositionMs)
        }
    }

    fun loadQueueByIds(queueIds: List<String>, startMediaId: String, startPositionMs: Long? = null) {
        viewModelScope.launch {
            val videos = queueIds.mapNotNull { libraryRepository.getVideo(it) }
            if (videos.isEmpty()) return@launch
            val idx = videos.indexOfFirst { it.mediaId == startMediaId }.coerceAtLeast(0)
            val items = videos.map { toPlaybackItem(it) }
            playbackController.playQueue(items, idx, startPositionMs)
        }
    }

    fun loadExternalUri(uri: String, title: String) {
        val item = PlaybackMediaItem(
            mediaId = "ext_${uri.hashCode()}",
            uri = uri,
            title = title,
            isNetworkStream = uri.startsWith("http", true) || uri.startsWith("rtsp", true)
        )
        playbackController.playSingle(item, startPositionMs = 0L)
    }

    private suspend fun toPlaybackItem(video: VideoEntity): PlaybackMediaItem {
        val subs = libraryRepository.observeSubtitles(video.mediaId).first()
        val extSubs = subs.filter { !it.isEmbedded }.map { sub ->
            ExternalSubtitleSource(
                uri = sub.uri,
                label = sub.displayName,
                language = sub.language,
                mimeType = mimeTypeForSubtitleFormat(sub.format)
            )
        }
        return PlaybackMediaItem(
            mediaId = video.mediaId,
            uri = video.contentUri,
            title = video.title,
            subtitle = video.folderName,
            resumePositionMs = video.lastPositionMs,
            durationMs = video.durationMs,
            isPrivate = video.isPrivate,
            externalSubtitles = extSubs
        )
    }

    private fun observeVideoExtras(mediaId: String) {
        bookmarksJob?.cancel()
        bookmarksJob = viewModelScope.launch {
            val pref = libraryRepository.getVideoPref(mediaId)
            _uiExtras.update { it.copy(videoPreference = pref) }
            launch {
                libraryRepository.observeVideo(mediaId).collectLatest { entity ->
                    _uiExtras.update { it.copy(currentVideoEntity = entity) }
                }
            }
            launch {
                libraryRepository.observeBookmarks(mediaId).collectLatest { bms ->
                    _uiExtras.update { it.copy(bookmarks = bms) }
                }
            }
            launch {
                libraryRepository.observeSubtitles(mediaId).collectLatest { subs ->
                    _uiExtras.update { it.copy(localSubtitles = subs) }
                }
            }
        }
    }

    fun openSheet(sheet: PlayerSheetType) = _uiExtras.update { it.copy(activeSheet = sheet) }
    fun closeSheet() = _uiExtras.update { it.copy(activeSheet = PlayerSheetType.NONE) }
    fun toggleLock() = _uiExtras.update { it.copy(isLocked = !it.isLocked, activeSheet = PlayerSheetType.NONE) }
    fun setLocked(locked: Boolean) = _uiExtras.update { it.copy(isLocked = locked, activeSheet = PlayerSheetType.NONE) }
    fun toggleChildLock() = _uiExtras.update { it.copy(childLockSimplified = !it.childLockSimplified) }

    fun setOrientationMode(mode: OrientationMode) {
        _uiExtras.update { it.copy(orientationMode = mode) }
        viewModelScope.launch { preferencesRepository.setOrientationMode(mode) }
    }

    fun setPlayerButtonVisibility(
        frameStep: Boolean? = null,
        lockBtn: Boolean? = null,
        speedBtn: Boolean? = null,
        pipBtn: Boolean? = null
    ) {
        viewModelScope.launch {
            preferencesRepository.setPlayerControlVisibility(frameStep, lockBtn, speedBtn, pipBtn)
        }
    }

    fun togglePlayPause() = playbackController.togglePlayPause()
    fun seekTo(ms: Long) = playbackController.seekTo(ms)
    fun seekBy(deltaMs: Long) = playbackController.seekBy(deltaMs)
    fun playNext(): Boolean = playbackController.playNext()
    fun playPrevious(): Boolean = playbackController.playPrevious()
    fun stepFrame(forward: Boolean): Boolean = playbackController.stepFrame(forward)
    fun setSpeed(speed: Float, persist: Boolean = true) = playbackController.setSpeed(speed, persist)
    fun setAspectRatio(mode: AspectRatioMode) {
        playbackController.setAspectRatioMode(mode)
        viewModelScope.launch { preferencesRepository.setAspectRatioMode(mode) }
    }
    fun setZoomAndPan(scale: Float, panX: Float, panY: Float) = playbackController.setZoomAndPan(scale, panX, panY)
    fun resetZoom() = playbackController.resetZoom()
    fun selectAudioTrack(option: TrackOption?) = playbackController.selectAudioTrack(option)
    fun selectSubtitleTrack(option: TrackOption?) = playbackController.selectSubtitleTrack(option)
    fun selectVideoQuality(option: VideoQualityOption?) = playbackController.selectVideoQuality(option)
    fun setAudioDelayMs(ms: Long) = playbackController.setAudioDelayMs(ms)
    fun setSubtitleDelayMs(ms: Long) = playbackController.setSubtitleDelayMs(ms)
    fun setPlayerVolume(vol: Float) = playbackController.setPlayerVolume(vol)
    fun setAudioBalance(balance: Float) = playbackController.setAudioBalance(balance)
    fun setDecoderMode(mode: DecoderMode) {
        playbackController.setDecoderMode(mode)
        viewModelScope.launch { preferencesRepository.setDecoderMode(mode) }
    }
    fun setHdrOutputMode(mode: HdrOutputMode) {
        playbackController.setHdrOutputMode(mode)
        viewModelScope.launch { preferencesRepository.setHdrOutputMode(mode) }
    }
    fun setEndOfVideoAction(action: EndOfVideoAction) {
        viewModelScope.launch { preferencesRepository.setEndOfVideoAction(action) }
    }
    fun toggleMirrorMode() {
        playbackController.setMirrored(!playbackState.value.isMirrored)
    }
    fun toggleNightMode() {
        playbackController.setNightMode(!playbackState.value.isNightMode)
    }
    fun toggleVrMode() {
        playbackController.setVrMode(!playbackState.value.isVrMode)
    }
    fun toggleVrStereoSplit() {
        playbackController.setVrStereoSplit(!playbackState.value.isVrStereoSplit)
    }
    fun onAbRepeatAction() {
        val state = playbackState.value
        val pos = state.positionMs
        val a = state.abRepeatStartMs
        val b = state.abRepeatEndMs
        when {
            a == null -> playbackController.setAbRepeatMarkers(pos, null)
            b == null -> {
                if (pos <= a) {
                    playbackController.setAbRepeatMarkers(pos, a)
                } else {
                    playbackController.setAbRepeatMarkers(a, pos)
                }
            }
            else -> playbackController.setAbRepeatMarkers(null, null)
        }
    }
    fun clearAbRepeat() = playbackController.setAbRepeatMarkers(null, null)
    fun setEqualizer(preset: EqPresetOption, bandsDb: List<Float>, bassBoost: Int, loudnessMb: Int) {
        playbackController.setEqualizer(preset, bandsDb, bassBoost, loudnessMb)
    }
    fun toggleFavorite() {
        val entity = _uiExtras.value.currentVideoEntity ?: return
        viewModelScope.launch {
            libraryRepository.toggleFavourite(entity)
        }
    }
    fun setSleepTimerMinutes(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _uiExtras.update { it.copy(sleepTimerRemainingMin = null) }
            return
        }
        sleepTimerJob = viewModelScope.launch {
            for (rem in minutes downTo 1) {
                _uiExtras.update { it.copy(sleepTimerRemainingMin = rem) }
                delay(60_000L)
            }
            _uiExtras.update { it.copy(sleepTimerRemainingMin = null) }
            playbackController.pause()
        }
    }
    fun trimCurrentVideoClip(startMs: Long, endMs: Long) {
        val item = playbackState.value.currentItem ?: return
        trimJob?.cancel()
        trimJob = viewModelScope.launch {
            _uiExtras.update { it.copy(trimProgress = 0f, trimStatusMessage = "Trimming clip...") }
            val result = videoClipTrimmer.trimLocalVideo(
                sourceUri = Uri.parse(item.uri),
                title = item.title,
                startMs = startMs,
                endMs = endMs,
                onProgress = { p -> _uiExtras.update { it.copy(trimProgress = p) } }
            )
            result.onSuccess { res ->
                val alignmentNote = if (res.keyframeAlignedShiftMs > 250L) {
                    " (fast trim aligned ${res.keyframeAlignedShiftMs / 1000.0}s earlier to keyframe)"
                } else {
                    " (fast stream copy)"
                }
                _uiExtras.update {
                    it.copy(
                        trimProgress = 1f,
                        trimStatusMessage = "Saved to Movies/PSK Clips/${res.displayName}$alignmentNote"
                    )
                }
            }.onFailure { err ->
                _uiExtras.update {
                    it.copy(
                        trimProgress = null,
                        trimStatusMessage = err.localizedMessage ?: "Unable to trim this stream/container."
                    )
                }
            }
        }
    }
    fun shareCurrentVideo(activityContext: Context) {
        val item = playbackState.value.currentItem ?: return
        val uri = runCatching { Uri.parse(item.uri) }.getOrNull()
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            if (uri != null && uri.scheme == "file" && uri.path != null) {
                val safeUri = FileProvider.getUriForFile(
                    activityContext,
                    "${activityContext.packageName}.fileprovider",
                    File(uri.path!!)
                )
                type = "video/*"
                putExtra(Intent.EXTRA_STREAM, safeUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else if (uri != null && uri.scheme == "content") {
                type = "video/*"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, item.uri)
            }
            putExtra(Intent.EXTRA_SUBJECT, item.title)
        }
        activityContext.startActivity(Intent.createChooser(shareIntent, "Share ${item.title}"))
    }
    fun saveOpenSubtitlesApiKey(key: String) {
        viewModelScope.launch { preferencesRepository.setOpenSubtitlesApiKey(key) }
    }
    fun remainingOnlineSubtitleDownloads(): Int {
        val prefs = preferences.value
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return if (prefs.onlineSubtitleQuotaDate == today) prefs.onlineSubtitleRemainingCount else 5
    }
    fun buildDiagnosticReportText(): String {
        val st = playbackState.value
        val item = st.currentItem
        return buildString {
            appendLine("PSK Video Player — Offline Diagnostic Snapshot")
            appendLine("Title: ${item?.title ?: "Unknown"}")
            appendLine("URI: ${item?.uri ?: "None"}")
            appendLine("Codec: ${st.stats.videoCodec ?: "Unknown"} | ${st.stats.width}x${st.stats.height} @ ${st.stats.frameRate}fps")
            appendLine("Decoder: ${st.stats.decoderName ?: "Pending"} (${st.decoderMode.name})")
            appendLine("Dropped frames: ${st.stats.droppedFrames}")
        }
    }

    fun updateSubtitleFontSize(sizeSp: Float) = viewModelScope.launch { preferencesRepository.setSubtitleFontSize(sizeSp) }
    fun updateSubtitleMargin(dp: Int) = viewModelScope.launch { preferencesRepository.setSubtitleMarginDp(dp) }
    fun updateSubtitleBold(bold: Boolean) = viewModelScope.launch { preferencesRepository.setSubtitleBold(bold) }
    fun updateSubtitleItalic(italic: Boolean) = viewModelScope.launch { preferencesRepository.setSubtitleItalic(italic) }
    fun updateSubtitleBgOpacity(alpha: Float) = viewModelScope.launch { preferencesRepository.setSubtitleBackgroundOpacity(alpha) }
    fun updateSubtitleTextColor(argb: Long) = viewModelScope.launch { preferencesRepository.setSubtitleTextColor(argb) }
    fun updateSubtitleFontFamily(family: String) = viewModelScope.launch { preferencesRepository.setSubtitleFontFamily(family) }

    fun importExternalSubtitle(uri: Uri) {
        val current = playbackState.value.currentItem ?: return
        viewModelScope.launch {
            val doc = DocumentFile.fromSingleUri(context, uri)
            val name = doc?.name ?: uri.lastPathSegment ?: "subtitle.srt"
            val format = SubtitleMatcher.detectFormat(name) ?: "SRT"
            val mime = mimeTypeForSubtitleFormat(format)
            libraryRepository.addExternalSubtitle(
                mediaId = current.mediaId,
                uri = uri.toString(),
                displayName = name,
                language = null,
                format = format,
                sourceType = "SAF_IMPORT"
            )
            playbackController.attachExternalSubtitle(
                ExternalSubtitleSource(uri.toString(), name, null, mime)
            )
        }
    }

    fun removeLocalSubtitle(sub: SubtitleEntity) {
        viewModelScope.launch {
            libraryRepository.removeSubtitle(sub.id)
        }
    }

    fun translateExternalSubtitle(sub: SubtitleEntity, targetLanguageCode: String) {
        val current = playbackState.value.currentItem ?: return
        viewModelScope.launch {
            _uiExtras.update { it.copy(subtitleTranslating = true, subtitleTranslationStatus = "Translating subtitle...") }
            val result = subtitleTranslator.translateSrtSubtitle(
                sourceUri = Uri.parse(sub.uri),
                targetLanguageCode = targetLanguageCode,
                endpointUrl = preferences.value.libreTranslateUrl,
                apiKey = preferences.value.libreTranslateApiKey
            )
            result.onSuccess { outFile ->
                val outUri = Uri.fromFile(outFile).toString()
                val label = "${sub.displayName} [Translated ${targetLanguageCode.uppercase(Locale.US)}]"
                libraryRepository.addExternalSubtitle(
                    mediaId = current.mediaId,
                    uri = outUri,
                    displayName = label,
                    language = targetLanguageCode,
                    format = "SRT",
                    sourceType = "TRANSLATED"
                )
                playbackController.attachExternalSubtitle(
                    ExternalSubtitleSource(outUri, label, targetLanguageCode, androidx.media3.common.MimeTypes.APPLICATION_SUBRIP)
                )
                _uiExtras.update {
                    it.copy(
                        subtitleTranslating = false,
                        subtitleTranslationStatus = "Translated track applied ($targetLanguageCode). Original file preserved."
                    )
                }
            }.onFailure { t ->
                _uiExtras.update {
                    it.copy(
                        subtitleTranslating = false,
                        subtitleTranslationStatus = t.localizedMessage ?: "Translation failed."
                    )
                }
            }
        }
    }

    fun searchOnlineSubtitles(query: String, languageCode: String) {
        viewModelScope.launch {
            val key = preferences.value.openSubtitlesApiKey
            _uiExtras.update { it.copy(onlineSubtitleSearching = true, onlineSubtitleStatus = null) }
            when (val outcome = openSubtitlesClient.search(query, languageCode, key)) {
                is SubtitleSearchOutcome.MissingApiKey -> {
                    _uiExtras.update {
                        it.copy(
                            onlineSubtitleSearching = false,
                            onlineSubtitleStatus = "Configure your free OpenSubtitles API key in Settings > Subtitles to enable online search."
                        )
                    }
                }
                is SubtitleSearchOutcome.Error -> {
                    _uiExtras.update {
                        it.copy(onlineSubtitleSearching = false, onlineSubtitleStatus = outcome.message)
                    }
                }
                is SubtitleSearchOutcome.Success -> {
                    _uiExtras.update {
                        it.copy(
                            onlineSubtitleSearching = false,
                            onlineSubtitleResults = outcome.results,
                            onlineSubtitleStatus = if (outcome.results.isEmpty()) "No matching subtitles found." else null
                        )
                    }
                }
            }
        }
    }

    fun downloadAndApplyOnlineSubtitle(result: OnlineSubtitleResult) {
        val current = playbackState.value.currentItem ?: return
        viewModelScope.launch {
            val key = preferences.value.openSubtitlesApiKey
            _uiExtras.update { it.copy(onlineSubtitleSearching = true) }
            openSubtitlesClient.downloadSubtitle(result, key)
                .onSuccess { file ->
                    val uri = Uri.fromFile(file).toString()
                    val mime = mimeTypeForSubtitleFormat(result.format)
                    val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    preferencesRepository.consumeOnlineSubtitleDownload(today)
                    libraryRepository.addExternalSubtitle(
                        mediaId = current.mediaId,
                        uri = uri,
                        displayName = result.releaseName,
                        language = result.language,
                        format = result.format,
                        sourceType = "ONLINE_DOWNLOAD"
                    )
                    playbackController.attachExternalSubtitle(
                        ExternalSubtitleSource(uri, result.releaseName, result.language, mime)
                    )
                    _uiExtras.update {
                        it.copy(
                            onlineSubtitleSearching = false,
                            onlineSubtitleStatus = "Subtitle downloaded and applied."
                        )
                    }
                }
                .onFailure { t ->
                    _uiExtras.update {
                        it.copy(
                            onlineSubtitleSearching = false,
                            onlineSubtitleStatus = t.localizedMessage ?: "Subtitle download failed."
                        )
                    }
                }
        }
    }

    fun addBookmarkAtCurrentPosition(label: String, description: String = "") {
        val current = playbackState.value.currentItem ?: return
        val pos = playbackState.value.positionMs
        viewModelScope.launch {
            libraryRepository.addBookmark(current.mediaId, pos, label, description)
        }
    }

    fun updateBookmark(id: Long, label: String, description: String, timestampMs: Long) {
        viewModelScope.launch {
            libraryRepository.updateBookmark(id, label, description, timestampMs)
        }
    }

    fun deleteBookmark(id: Long) = viewModelScope.launch { libraryRepository.deleteBookmark(id) }

    fun setIntroEndMarker(ms: Long?) {
        val mediaId = playbackState.value.currentItem?.mediaId ?: return
        val currentOutro = _uiExtras.value.videoPreference?.outroStartMs
        viewModelScope.launch {
            libraryRepository.saveIntroOutroMarkers(mediaId, ms, currentOutro)
            val refreshed = libraryRepository.getVideoPref(mediaId)
            _uiExtras.update { it.copy(videoPreference = refreshed) }
        }
    }

    fun setOutroStartMarker(ms: Long?) {
        val mediaId = playbackState.value.currentItem?.mediaId ?: return
        val currentIntro = _uiExtras.value.videoPreference?.introEndMs
        viewModelScope.launch {
            libraryRepository.saveIntroOutroMarkers(mediaId, currentIntro, ms)
            val refreshed = libraryRepository.getVideoPref(mediaId)
            _uiExtras.update { it.copy(videoPreference = refreshed) }
        }
    }

    fun buildBookmarksExportText(): String {
        val title = playbackState.value.currentItem?.title ?: "Video"
        val bms = _uiExtras.value.bookmarks
        return buildString {
            appendLine("# PSK Bookmarks — $title")
            bms.forEach { bm ->
                val note = if (bm.description.isNotBlank()) " — ${bm.description}" else ""
                appendLine("${Formatters.formatDuration(bm.timestampMs)} | ${bm.label}$note")
            }
        }
    }

    fun requestSeekPreview(positionMs: Long) {
        val uri = playbackState.value.currentItem?.uri ?: return
        seekPreviewJob?.cancel()
        seekPreviewJob = viewModelScope.launch {
            val bmp = thumbnailEngine.extractSeekPreviewFrame(uri, positionMs)
            _uiExtras.update { it.copy(seekPreviewBitmap = bmp, seekPreviewTimeMs = positionMs) }
        }
    }

    fun clearSeekPreview() {
        seekPreviewJob?.cancel()
        _uiExtras.update { it.copy(seekPreviewBitmap = null, seekPreviewTimeMs = null) }
    }

    fun selectCastDevice(deviceId: String) = castManager.selectDevice(deviceId)
    fun disconnectCast() = castManager.disconnect()

    fun minimizeToMiniPlayer() {
        playbackController.setMiniPlayerVisible(true)
    }

    fun enableFloatingPlayer() {
        playbackController.setFloatingPlayerVisible(true)
    }

    fun onPipChanged(inPip: Boolean) {
        if (inPip) {
            _uiExtras.update { it.copy(activeSheet = PlayerSheetType.NONE) }
        }
    }

    fun reportPipUnavailable() {
        _uiExtras.update {
            it.copy(
                localUiError = PskErrorInfo(
                    category = PskErrorCategory.PIP_UNAVAILABLE,
                    title = "Picture-in-Picture unavailable",
                    message = "This device or current Android configuration does not support PiP. Continuing full-screen playback."
                )
            )
        }
    }

    fun dismissLocalError() = _uiExtras.update { it.copy(localUiError = null) }
    fun clearPlaybackError() = playbackController.clearError()
    fun retryFallbackDecoder() = playbackController.retryWithFallbackDecoder()

    fun cancelAutoNext() {
        autoNextJob?.cancel()
        autoNextJob = null
        _uiExtras.update { it.copy(autoNextCountdownSec = null) }
    }

    fun playNextImmediately() {
        cancelAutoNext()
        playbackController.playNext()
    }

    private fun handlePlaybackEnded() {
        val state = playbackState.value
        val action = preferences.value.endOfVideoAction
        when (action) {
            EndOfVideoAction.STOP -> Unit
            EndOfVideoAction.REPEAT_ONE -> {
                playbackController.seekTo(0L)
                playbackController.play()
            }
            EndOfVideoAction.REPEAT_ALL -> {
                if (!playbackController.playNext() && state.queue.isNotEmpty()) {
                    playbackController.playQueue(state.queue, 0, 0L)
                }
            }
            EndOfVideoAction.SHUFFLE -> {
                if (state.queue.size > 1) {
                    val candidates = state.queue.indices.filter { it != state.currentIndex }
                    val nextIdx = candidates.random()
                    playbackController.playQueue(state.queue, nextIdx, 0L)
                }
            }
            EndOfVideoAction.PLAY_NEXT_FOLDER,
            EndOfVideoAction.PLAY_NEXT_PLAYLIST,
            EndOfVideoAction.PLAY_NEXT_EPISODE -> {
                if (state.currentIndex < state.queue.lastIndex) {
                    val delaySec = preferences.value.autoNextCountdownSec
                    if (delaySec <= 0) {
                        playbackController.playNext()
                    } else {
                        autoNextJob = viewModelScope.launch {
                            for (sec in delaySec downTo 1) {
                                _uiExtras.update { it.copy(autoNextCountdownSec = sec) }
                                delay(1000L)
                            }
                            _uiExtras.update { it.copy(autoNextCountdownSec = null) }
                            autoNextJob = null
                            playbackController.playNext()
                        }
                    }
                }
            }
        }
    }

    private fun mimeTypeForSubtitleFormat(format: String): String {
        return when (format.uppercase(Locale.US)) {
            "SRT" -> androidx.media3.common.MimeTypes.APPLICATION_SUBRIP
            "ASS", "SSA" -> androidx.media3.common.MimeTypes.TEXT_SSA
            "VTT" -> androidx.media3.common.MimeTypes.TEXT_VTT
            "TTML", "DFXP" -> androidx.media3.common.MimeTypes.APPLICATION_TTML
            else -> androidx.media3.common.MimeTypes.APPLICATION_SUBRIP
        }
    }
}

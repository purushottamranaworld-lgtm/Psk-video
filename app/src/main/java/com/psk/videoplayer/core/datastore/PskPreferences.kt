package com.psk.videoplayer.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "psk_preferences")

enum class ThemeMode { SYSTEM, LIGHT, DARK, AMOLED }
enum class AspectRatioMode { FIT, FILL, STRETCH, ORIGINAL, RATIO_16_9, RATIO_4_3, RATIO_18_9, RATIO_21_9, CROP, ZOOM, CUSTOM }
enum class DecoderMode { AUTO, HARDWARE, SOFTWARE }
enum class HdrOutputMode { AUTO, HDR_PASSTHROUGH, SDR_TONE_MAP }
enum class OrientationMode { AUTO_ROTATE, PORTRAIT, LANDSCAPE, REVERSE_PORTRAIT, REVERSE_LANDSCAPE, SENSOR_LANDSCAPE, SENSOR_PORTRAIT, LOCKED, FOLLOW_DEVICE }
enum class EndOfVideoAction { STOP, PLAY_NEXT_FOLDER, PLAY_NEXT_PLAYLIST, PLAY_NEXT_EPISODE, REPEAT_ONE, REPEAT_ALL, SHUFFLE }
enum class UnlockMethod { BUTTON, SWIPE, LONG_PRESS }
enum class VideoSortField { NAME, DATE_ADDED, DATE_MODIFIED, DURATION, FILE_SIZE, RESOLUTION, LAST_PLAYED, PROGRESS, FRAME_RATE }
enum class LibraryViewMode { GRID, LIST, COMPACT }

data class PskUserPreferences(
    val onboardingCompleted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.AMOLED,
    val dynamicColor: Boolean = false,
    val accentColorHex: Long = 0xFF00E5FF,
    val reducedMotion: Boolean = false,
    val autoHideControlsSec: Int = 4,
    val doubleTapSeekSec: Int = 10,
    val horizontalSeekStepSec: Int = 10,
    val longPressSpeed: Float = 2.0f,
    val defaultPlaybackSpeed: Float = 1.0f,
    val pitchCorrection: Boolean = true,
    val resumePlayback: Boolean = true,
    val completionThresholdPercent: Int = 92,
    val endOfVideoAction: EndOfVideoAction = EndOfVideoAction.PLAY_NEXT_FOLDER,
    val autoNextCountdownSec: Int = 5,
    val backgroundAudioEnabled: Boolean = false,
    val keepScreenOn: Boolean = true,
    val brightnessGestureEnabled: Boolean = true,
    val brightnessOnLeft: Boolean = true,
    val volumeGestureEnabled: Boolean = true,
    val seekGestureEnabled: Boolean = true,
    val swipeDownMinimize: Boolean = true,
    val twoFingerLockGesture: Boolean = true,
    val gestureSensitivity: Float = 1.0f,
    val unlockMethod: UnlockMethod = UnlockMethod.BUTTON,
    val lockBlocksGestures: Boolean = true,
    val orientationMode: OrientationMode = OrientationMode.SENSOR_LANDSCAPE,
    val autoLandscapeOnPlayer: Boolean = true,
    val aspectRatioMode: AspectRatioMode = AspectRatioMode.FIT,
    val decoderMode: DecoderMode = DecoderMode.AUTO,
    val hdrOutputMode: HdrOutputMode = HdrOutputMode.AUTO,
    val frameRateMatching: Boolean = true,
    val useSurfaceView: Boolean = true,
    val subtitleEnabled: Boolean = true,
    val subtitleDefaultLang: String = "en",
    val subtitleFontSizeSp: Float = 18f,
    val subtitleFontFamily: String = "SANS",
    val subtitleBold: Boolean = false,
    val subtitleItalic: Boolean = false,
    val subtitleTextColor: Long = 0xFFFFFFFF,
    val subtitleOutlineColor: Long = 0xFF000000,
    val subtitleOutlineWidth: Float = 2.5f,
    val subtitleBackgroundColor: Long = 0xFF000000,
    val subtitleBackgroundOpacity: Float = 0.45f,
    val subtitleVerticalMarginDp: Int = 36,
    val subtitleAutoDetectLocal: Boolean = true,
    val openSubtitlesApiKey: String = "",
    val omdbApiKey: String = "",
    val libreTranslateUrl: String = "",
    val libreTranslateApiKey: String = "",
    val onlineMetadataEnabled: Boolean = false,
    val showHiddenFiles: Boolean = false,
    val shortVideoMaxSeconds: Int = 60,
    val viewMode: LibraryViewMode = LibraryViewMode.GRID,
    val sortField: VideoSortField = VideoSortField.DATE_ADDED,
    val sortAscending: Boolean = false,
    val safFolderUris: Set<String> = emptySet(),
    val recentSearches: List<String> = emptyList(),
    val privatePinHash: String = "",
    val privatePinFailedAttempts: Int = 0,
    val privatePinLockoutUntilMs: Long = 0L,
    val biometricVaultEnabled: Boolean = false,
    val homeSectionOrder: List<String> = DEFAULT_HOME_SECTIONS,
    val playerShowFrameStep: Boolean = true,
    val playerShowLockButton: Boolean = true,
    val playerShowSpeedButton: Boolean = true,
    val playerShowPipButton: Boolean = true,
    val onlineSubtitleQuotaDate: String = "",
    val onlineSubtitleRemainingCount: Int = 5
) {
    companion object {
        val DEFAULT_HOME_SECTIONS = listOf(
            "CONTINUE_WATCHING",
            "RECENTLY_PLAYED",
            "RECENTLY_ADDED",
            "FAVOURITES",
            "QUICK_FOLDERS",
            "LARGE_VIDEOS",
            "RECENTLY_COMPLETED",
            "COLLECTIONS",
            "DOWNLOADS",
            "RECENT_STREAMS"
        )
    }
}

@Singleton
class PskPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val ACCENT_COLOR = longPreferencesKey("accent_color")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val AUTO_HIDE_SEC = intPreferencesKey("auto_hide_sec")
        val DOUBLE_TAP_SEEK_SEC = intPreferencesKey("double_tap_seek_sec")
        val HORIZONTAL_SEEK_SEC = intPreferencesKey("horizontal_seek_sec")
        val LONG_PRESS_SPEED = floatPreferencesKey("long_press_speed")
        val DEFAULT_SPEED = floatPreferencesKey("default_speed")
        val PITCH_CORRECTION = booleanPreferencesKey("pitch_correction")
        val RESUME_PLAYBACK = booleanPreferencesKey("resume_playback")
        val COMPLETION_PCT = intPreferencesKey("completion_pct")
        val END_ACTION = stringPreferencesKey("end_action")
        val AUTO_NEXT_SEC = intPreferencesKey("auto_next_sec")
        val BG_AUDIO = booleanPreferencesKey("bg_audio")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val BRIGHTNESS_GESTURE = booleanPreferencesKey("brightness_gesture")
        val BRIGHTNESS_LEFT = booleanPreferencesKey("brightness_left")
        val VOLUME_GESTURE = booleanPreferencesKey("volume_gesture")
        val SEEK_GESTURE = booleanPreferencesKey("seek_gesture")
        val SWIPE_MINIMIZE = booleanPreferencesKey("swipe_minimize")
        val TWO_FINGER_LOCK = booleanPreferencesKey("two_finger_lock")
        val GESTURE_SENSITIVITY = floatPreferencesKey("gesture_sensitivity")
        val UNLOCK_METHOD = stringPreferencesKey("unlock_method")
        val LOCK_BLOCKS_GESTURES = booleanPreferencesKey("lock_blocks_gestures")
        val ORIENTATION_MODE = stringPreferencesKey("orientation_mode")
        val AUTO_LANDSCAPE = booleanPreferencesKey("auto_landscape")
        val ASPECT_RATIO = stringPreferencesKey("aspect_ratio")
        val DECODER_MODE = stringPreferencesKey("decoder_mode")
        val HDR_MODE = stringPreferencesKey("hdr_mode")
        val FRAME_RATE_MATCH = booleanPreferencesKey("frame_rate_match")
        val USE_SURFACE_VIEW = booleanPreferencesKey("use_surface_view")
        val SUB_ENABLED = booleanPreferencesKey("sub_enabled")
        val SUB_LANG = stringPreferencesKey("sub_lang")
        val SUB_FONT_SIZE = floatPreferencesKey("sub_font_size")
        val SUB_FONT_FAMILY = stringPreferencesKey("sub_font_family")
        val SUB_BOLD = booleanPreferencesKey("sub_bold")
        val SUB_ITALIC = booleanPreferencesKey("sub_italic")
        val SUB_TEXT_COLOR = longPreferencesKey("sub_text_color")
        val SUB_OUTLINE_COLOR = longPreferencesKey("sub_outline_color")
        val SUB_OUTLINE_WIDTH = floatPreferencesKey("sub_outline_width")
        val SUB_BG_COLOR = longPreferencesKey("sub_bg_color")
        val SUB_BG_OPACITY = floatPreferencesKey("sub_bg_opacity")
        val SUB_MARGIN = intPreferencesKey("sub_margin")
        val SUB_AUTO_LOCAL = booleanPreferencesKey("sub_auto_local")
        val OPENSUBTITLES_KEY = stringPreferencesKey("opensubtitles_key")
        val OMDB_KEY = stringPreferencesKey("omdb_key")
        val TRANSLATE_URL = stringPreferencesKey("translate_url")
        val TRANSLATE_KEY = stringPreferencesKey("translate_key")
        val ONLINE_METADATA = booleanPreferencesKey("online_metadata")
        val SHOW_HIDDEN = booleanPreferencesKey("show_hidden")
        val SHORT_MAX_SEC = intPreferencesKey("short_max_sec")
        val VIEW_MODE = stringPreferencesKey("view_mode")
        val SORT_FIELD = stringPreferencesKey("sort_field")
        val SORT_ASC = booleanPreferencesKey("sort_asc")
        val SAF_FOLDERS = stringSetPreferencesKey("saf_folders")
        val RECENT_SEARCHES = stringPreferencesKey("recent_searches")
        val PRIVATE_PIN_HASH = stringPreferencesKey("private_pin_hash")
        val PRIVATE_PIN_FAILED_ATTEMPTS = intPreferencesKey("private_pin_failed_attempts")
        val PRIVATE_PIN_LOCKOUT_UNTIL_MS = longPreferencesKey("private_pin_lockout_until_ms")
        val BIOMETRIC_VAULT = booleanPreferencesKey("biometric_vault")
        val HOME_SECTION_ORDER = stringPreferencesKey("home_section_order")
        val SHOW_FRAME_STEP = booleanPreferencesKey("show_frame_step")
        val SHOW_LOCK_BTN = booleanPreferencesKey("show_lock_btn")
        val SHOW_SPEED_BTN = booleanPreferencesKey("show_speed_btn")
        val SHOW_PIP_BTN = booleanPreferencesKey("show_pip_btn")
        val SUB_QUOTA_DATE = stringPreferencesKey("sub_quota_date")
        val SUB_QUOTA_REMAINING = intPreferencesKey("sub_quota_remaining")
    }

    val preferences: Flow<PskUserPreferences> = context.dataStore.data.map { p ->
        PskUserPreferences(
            onboardingCompleted = p[Keys.ONBOARDING_COMPLETED] ?: false,
            themeMode = enumOrDefault(p[Keys.THEME_MODE], ThemeMode.AMOLED),
            dynamicColor = p[Keys.DYNAMIC_COLOR] ?: false,
            accentColorHex = p[Keys.ACCENT_COLOR] ?: 0xFF00E5FF,
            reducedMotion = p[Keys.REDUCED_MOTION] ?: false,
            autoHideControlsSec = p[Keys.AUTO_HIDE_SEC] ?: 4,
            doubleTapSeekSec = p[Keys.DOUBLE_TAP_SEEK_SEC] ?: 10,
            horizontalSeekStepSec = p[Keys.HORIZONTAL_SEEK_SEC] ?: 10,
            longPressSpeed = p[Keys.LONG_PRESS_SPEED] ?: 2.0f,
            defaultPlaybackSpeed = p[Keys.DEFAULT_SPEED] ?: 1.0f,
            pitchCorrection = p[Keys.PITCH_CORRECTION] ?: true,
            resumePlayback = p[Keys.RESUME_PLAYBACK] ?: true,
            completionThresholdPercent = p[Keys.COMPLETION_PCT] ?: 92,
            endOfVideoAction = enumOrDefault(p[Keys.END_ACTION], EndOfVideoAction.PLAY_NEXT_FOLDER),
            autoNextCountdownSec = p[Keys.AUTO_NEXT_SEC] ?: 5,
            backgroundAudioEnabled = p[Keys.BG_AUDIO] ?: false,
            keepScreenOn = p[Keys.KEEP_SCREEN_ON] ?: true,
            brightnessGestureEnabled = p[Keys.BRIGHTNESS_GESTURE] ?: true,
            brightnessOnLeft = p[Keys.BRIGHTNESS_LEFT] ?: true,
            volumeGestureEnabled = p[Keys.VOLUME_GESTURE] ?: true,
            seekGestureEnabled = p[Keys.SEEK_GESTURE] ?: true,
            swipeDownMinimize = p[Keys.SWIPE_MINIMIZE] ?: true,
            twoFingerLockGesture = p[Keys.TWO_FINGER_LOCK] ?: true,
            gestureSensitivity = p[Keys.GESTURE_SENSITIVITY] ?: 1.0f,
            unlockMethod = enumOrDefault(p[Keys.UNLOCK_METHOD], UnlockMethod.BUTTON),
            lockBlocksGestures = p[Keys.LOCK_BLOCKS_GESTURES] ?: true,
            orientationMode = enumOrDefault(p[Keys.ORIENTATION_MODE], OrientationMode.SENSOR_LANDSCAPE),
            autoLandscapeOnPlayer = p[Keys.AUTO_LANDSCAPE] ?: true,
            aspectRatioMode = enumOrDefault(p[Keys.ASPECT_RATIO], AspectRatioMode.FIT),
            decoderMode = enumOrDefault(p[Keys.DECODER_MODE], DecoderMode.AUTO),
            hdrOutputMode = enumOrDefault(p[Keys.HDR_MODE], HdrOutputMode.AUTO),
            frameRateMatching = p[Keys.FRAME_RATE_MATCH] ?: true,
            useSurfaceView = p[Keys.USE_SURFACE_VIEW] ?: true,
            subtitleEnabled = p[Keys.SUB_ENABLED] ?: true,
            subtitleDefaultLang = p[Keys.SUB_LANG] ?: "en",
            subtitleFontSizeSp = p[Keys.SUB_FONT_SIZE] ?: 18f,
            subtitleFontFamily = p[Keys.SUB_FONT_FAMILY] ?: "SANS",
            subtitleBold = p[Keys.SUB_BOLD] ?: false,
            subtitleItalic = p[Keys.SUB_ITALIC] ?: false,
            subtitleTextColor = p[Keys.SUB_TEXT_COLOR] ?: 0xFFFFFFFF,
            subtitleOutlineColor = p[Keys.SUB_OUTLINE_COLOR] ?: 0xFF000000,
            subtitleOutlineWidth = p[Keys.SUB_OUTLINE_WIDTH] ?: 2.5f,
            subtitleBackgroundColor = p[Keys.SUB_BG_COLOR] ?: 0xFF000000,
            subtitleBackgroundOpacity = p[Keys.SUB_BG_OPACITY] ?: 0.45f,
            subtitleVerticalMarginDp = p[Keys.SUB_MARGIN] ?: 36,
            subtitleAutoDetectLocal = p[Keys.SUB_AUTO_LOCAL] ?: true,
            openSubtitlesApiKey = p[Keys.OPENSUBTITLES_KEY] ?: "",
            omdbApiKey = p[Keys.OMDB_KEY] ?: "",
            libreTranslateUrl = p[Keys.TRANSLATE_URL] ?: "",
            libreTranslateApiKey = p[Keys.TRANSLATE_KEY] ?: "",
            onlineMetadataEnabled = p[Keys.ONLINE_METADATA] ?: false,
            showHiddenFiles = p[Keys.SHOW_HIDDEN] ?: false,
            shortVideoMaxSeconds = p[Keys.SHORT_MAX_SEC] ?: 60,
            viewMode = enumOrDefault(p[Keys.VIEW_MODE], LibraryViewMode.GRID),
            sortField = enumOrDefault(p[Keys.SORT_FIELD], VideoSortField.DATE_ADDED),
            sortAscending = p[Keys.SORT_ASC] ?: false,
            safFolderUris = p[Keys.SAF_FOLDERS] ?: emptySet(),
            recentSearches = (p[Keys.RECENT_SEARCHES] ?: "").split("|").filter { it.isNotBlank() },
            privatePinHash = p[Keys.PRIVATE_PIN_HASH] ?: "",
            privatePinFailedAttempts = p[Keys.PRIVATE_PIN_FAILED_ATTEMPTS] ?: 0,
            privatePinLockoutUntilMs = p[Keys.PRIVATE_PIN_LOCKOUT_UNTIL_MS] ?: 0L,
            biometricVaultEnabled = p[Keys.BIOMETRIC_VAULT] ?: false,
            homeSectionOrder = (p[Keys.HOME_SECTION_ORDER] ?: "")
                .split("|").filter { it.isNotBlank() }
                .ifEmpty { PskUserPreferences.DEFAULT_HOME_SECTIONS },
            playerShowFrameStep = p[Keys.SHOW_FRAME_STEP] ?: true,
            playerShowLockButton = p[Keys.SHOW_LOCK_BTN] ?: true,
            playerShowSpeedButton = p[Keys.SHOW_SPEED_BTN] ?: true,
            playerShowPipButton = p[Keys.SHOW_PIP_BTN] ?: true,
            onlineSubtitleQuotaDate = p[Keys.SUB_QUOTA_DATE] ?: "",
            onlineSubtitleRemainingCount = p[Keys.SUB_QUOTA_REMAINING] ?: 5
        )
    }

    suspend fun setOnboardingCompleted(completed: Boolean) = update { it[Keys.ONBOARDING_COMPLETED] = completed }
    suspend fun setThemeMode(mode: ThemeMode) = update { it[Keys.THEME_MODE] = mode.name }
    suspend fun setDynamicColor(enabled: Boolean) = update { it[Keys.DYNAMIC_COLOR] = enabled }
    suspend fun setAccentColor(argb: Long) = update { it[Keys.ACCENT_COLOR] = argb }
    suspend fun setReducedMotion(enabled: Boolean) = update { it[Keys.REDUCED_MOTION] = enabled }
    suspend fun setAutoHideControlsSec(sec: Int) = update { it[Keys.AUTO_HIDE_SEC] = sec.coerceIn(2, 15) }
    suspend fun setDoubleTapSeekSec(sec: Int) = update { it[Keys.DOUBLE_TAP_SEEK_SEC] = sec.coerceIn(5, 60) }
    suspend fun setHorizontalSeekStepSec(sec: Int) = update { it[Keys.HORIZONTAL_SEEK_SEC] = sec.coerceIn(5, 60) }
    suspend fun setLongPressSpeed(speed: Float) = update { it[Keys.LONG_PRESS_SPEED] = speed.coerceIn(1.25f, 4.0f) }
    suspend fun setDefaultPlaybackSpeed(speed: Float) = update { it[Keys.DEFAULT_SPEED] = speed.coerceIn(0.25f, 4.0f) }
    suspend fun setPitchCorrection(enabled: Boolean) = update { it[Keys.PITCH_CORRECTION] = enabled }
    suspend fun setResumePlayback(enabled: Boolean) = update { it[Keys.RESUME_PLAYBACK] = enabled }
    suspend fun setEndOfVideoAction(action: EndOfVideoAction) = update { it[Keys.END_ACTION] = action.name }
    suspend fun setAutoNextCountdownSec(sec: Int) = update { it[Keys.AUTO_NEXT_SEC] = sec.coerceIn(0, 15) }
    suspend fun setBackgroundAudioEnabled(enabled: Boolean) = update { it[Keys.BG_AUDIO] = enabled }
    suspend fun setKeepScreenOn(enabled: Boolean) = update { it[Keys.KEEP_SCREEN_ON] = enabled }
    suspend fun setBrightnessGestureEnabled(enabled: Boolean) = update { it[Keys.BRIGHTNESS_GESTURE] = enabled }
    suspend fun setBrightnessOnLeft(onLeft: Boolean) = update { it[Keys.BRIGHTNESS_LEFT] = onLeft }
    suspend fun setVolumeGestureEnabled(enabled: Boolean) = update { it[Keys.VOLUME_GESTURE] = enabled }
    suspend fun setSeekGestureEnabled(enabled: Boolean) = update { it[Keys.SEEK_GESTURE] = enabled }
    suspend fun setSwipeDownMinimize(enabled: Boolean) = update { it[Keys.SWIPE_MINIMIZE] = enabled }
    suspend fun setTwoFingerLockGesture(enabled: Boolean) = update { it[Keys.TWO_FINGER_LOCK] = enabled }
    suspend fun setGestureSensitivity(value: Float) = update { it[Keys.GESTURE_SENSITIVITY] = value.coerceIn(0.4f, 2.0f) }
    suspend fun setUnlockMethod(method: UnlockMethod) = update { it[Keys.UNLOCK_METHOD] = method.name }
    suspend fun setLockBlocksGestures(blocks: Boolean) = update { it[Keys.LOCK_BLOCKS_GESTURES] = blocks }
    suspend fun setOrientationMode(mode: OrientationMode) = update { it[Keys.ORIENTATION_MODE] = mode.name }
    suspend fun setAutoLandscapeOnPlayer(enabled: Boolean) = update { it[Keys.AUTO_LANDSCAPE] = enabled }
    suspend fun setAspectRatioMode(mode: AspectRatioMode) = update { it[Keys.ASPECT_RATIO] = mode.name }
    suspend fun setDecoderMode(mode: DecoderMode) = update { it[Keys.DECODER_MODE] = mode.name }
    suspend fun setHdrOutputMode(mode: HdrOutputMode) = update { it[Keys.HDR_MODE] = mode.name }
    suspend fun setFrameRateMatching(enabled: Boolean) = update { it[Keys.FRAME_RATE_MATCH] = enabled }
    suspend fun setUseSurfaceView(enabled: Boolean) = update { it[Keys.USE_SURFACE_VIEW] = enabled }
    suspend fun setSubtitleEnabled(enabled: Boolean) = update { it[Keys.SUB_ENABLED] = enabled }
    suspend fun setSubtitleFontSize(sizeSp: Float) = update { it[Keys.SUB_FONT_SIZE] = sizeSp.coerceIn(10f, 38f) }
    suspend fun setSubtitleTextColor(argb: Long) = update { it[Keys.SUB_TEXT_COLOR] = argb }
    suspend fun setSubtitleBackgroundOpacity(alpha: Float) = update { it[Keys.SUB_BG_OPACITY] = alpha.coerceIn(0f, 1f) }
    suspend fun setSubtitleMarginDp(dp: Int) = update { it[Keys.SUB_MARGIN] = dp.coerceIn(8, 120) }
    suspend fun setSubtitleBold(bold: Boolean) = update { it[Keys.SUB_BOLD] = bold }
    suspend fun setSubtitleItalic(italic: Boolean) = update { it[Keys.SUB_ITALIC] = italic }
    suspend fun setSubtitleFontFamily(family: String) = update { it[Keys.SUB_FONT_FAMILY] = family }
    suspend fun setSubtitleAutoDetectLocal(enabled: Boolean) = update { it[Keys.SUB_AUTO_LOCAL] = enabled }
    suspend fun setOpenSubtitlesApiKey(key: String) = update { it[Keys.OPENSUBTITLES_KEY] = key.trim() }
    suspend fun setOmdbApiKey(key: String) = update { it[Keys.OMDB_KEY] = key.trim() }
    suspend fun setLibreTranslateConfig(url: String, key: String) = update {
        it[Keys.TRANSLATE_URL] = url.trim()
        it[Keys.TRANSLATE_KEY] = key.trim()
    }
    suspend fun setOnlineMetadataEnabled(enabled: Boolean) = update { it[Keys.ONLINE_METADATA] = enabled }
    suspend fun setShowHiddenFiles(show: Boolean) = update { it[Keys.SHOW_HIDDEN] = show }
    suspend fun setShortVideoMaxSeconds(sec: Int) = update { it[Keys.SHORT_MAX_SEC] = sec.coerceIn(15, 600) }
    suspend fun setCompletionThresholdPercent(pct: Int) = update { it[Keys.COMPLETION_PCT] = pct.coerceIn(70, 99) }
    suspend fun setHomeSectionOrder(order: List<String>) = update {
        it[Keys.HOME_SECTION_ORDER] = order.joinToString("|")
    }
    suspend fun setPlayerControlVisibility(
        frameStep: Boolean? = null,
        lockBtn: Boolean? = null,
        speedBtn: Boolean? = null,
        pipBtn: Boolean? = null
    ) = update {
        if (frameStep != null) it[Keys.SHOW_FRAME_STEP] = frameStep
        if (lockBtn != null) it[Keys.SHOW_LOCK_BTN] = lockBtn
        if (speedBtn != null) it[Keys.SHOW_SPEED_BTN] = speedBtn
        if (pipBtn != null) it[Keys.SHOW_PIP_BTN] = pipBtn
    }
    suspend fun setViewMode(mode: LibraryViewMode) = update { it[Keys.VIEW_MODE] = mode.name }
    suspend fun setSort(field: VideoSortField, ascending: Boolean) = update {
        it[Keys.SORT_FIELD] = field.name
        it[Keys.SORT_ASC] = ascending
    }
    suspend fun addSafFolderUri(uri: String) = update {
        val next = (it[Keys.SAF_FOLDERS] ?: emptySet()) + uri
        it[Keys.SAF_FOLDERS] = next
    }
    suspend fun removeSafFolderUri(uri: String) = update {
        val next = (it[Keys.SAF_FOLDERS] ?: emptySet()) - uri
        it[Keys.SAF_FOLDERS] = next
    }
    suspend fun addSearchQuery(query: String) = update {
        val clean = query.trim().replace("|", " ")
        if (clean.isNotEmpty()) {
            val existing = (it[Keys.RECENT_SEARCHES] ?: "").split("|").filter { s -> s.isNotBlank() && s != clean }
            it[Keys.RECENT_SEARCHES] = (listOf(clean) + existing).take(10).joinToString("|")
        }
    }
    suspend fun clearSearchHistory() = update { it[Keys.RECENT_SEARCHES] = "" }
    suspend fun setPrivatePinHash(hash: String) = update {
        it[Keys.PRIVATE_PIN_HASH] = hash
        it[Keys.PRIVATE_PIN_FAILED_ATTEMPTS] = 0
        it[Keys.PRIVATE_PIN_LOCKOUT_UNTIL_MS] = 0L
    }
    suspend fun setPrivatePinLockoutState(attempts: Int, lockoutUntilMs: Long) = update {
        it[Keys.PRIVATE_PIN_FAILED_ATTEMPTS] = attempts.coerceAtLeast(0)
        it[Keys.PRIVATE_PIN_LOCKOUT_UNTIL_MS] = lockoutUntilMs.coerceAtLeast(0L)
    }
    suspend fun resetPrivatePinLockout() = update {
        it[Keys.PRIVATE_PIN_FAILED_ATTEMPTS] = 0
        it[Keys.PRIVATE_PIN_LOCKOUT_UNTIL_MS] = 0L
    }
    suspend fun setBiometricVaultEnabled(enabled: Boolean) = update { it[Keys.BIOMETRIC_VAULT] = enabled }
    suspend fun resetGestures() = update {
        it[Keys.BRIGHTNESS_GESTURE] = true
        it[Keys.BRIGHTNESS_LEFT] = true
        it[Keys.VOLUME_GESTURE] = true
        it[Keys.SEEK_GESTURE] = true
        it[Keys.SWIPE_MINIMIZE] = true
        it[Keys.TWO_FINGER_LOCK] = true
        it[Keys.GESTURE_SENSITIVITY] = 1.0f
        it[Keys.DOUBLE_TAP_SEEK_SEC] = 10
        it[Keys.HORIZONTAL_SEEK_SEC] = 10
        it[Keys.LONG_PRESS_SPEED] = 2.0f
    }

    suspend fun consumeOnlineSubtitleDownload(todayStamp: String) = update {
        val prevDate = it[Keys.SUB_QUOTA_DATE] ?: ""
        val current = if (prevDate == todayStamp) (it[Keys.SUB_QUOTA_REMAINING] ?: 5) else 5
        it[Keys.SUB_QUOTA_DATE] = todayStamp
        it[Keys.SUB_QUOTA_REMAINING] = (current - 1).coerceAtLeast(0)
    }

    private suspend fun update(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStore.edit(block)
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
        if (raw == null) return default
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
    }
}

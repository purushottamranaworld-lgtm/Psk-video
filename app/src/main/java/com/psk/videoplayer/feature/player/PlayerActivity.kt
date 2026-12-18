package com.psk.videoplayer.feature.player

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.psk.videoplayer.R
import com.psk.videoplayer.core.common.OrientationController
import com.psk.videoplayer.core.datastore.OrientationMode
import com.psk.videoplayer.core.designsystem.PskTheme
import com.psk.videoplayer.playback.service.PskMediaSessionService
import dagger.hilt.android.AndroidEntryPoint

@androidx.annotation.OptIn(UnstableApi::class)
@AndroidEntryPoint
class PlayerActivity : AppCompatActivity() {

    private val viewModel: PlayerViewModel by viewModels()
    private var sessionFuture: ListenableFuture<MediaController>? = null
    private lateinit var audioManager: AudioManager
    private var isInPipMode = false
    private var videoSourceRect: Rect? = null

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_PIP_PLAY_PAUSE -> viewModel.togglePlayPause()
                ACTION_PIP_NEXT -> viewModel.playNext()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        applyImmersiveSystemBars()

        val filter = IntentFilter().apply {
            addAction(ACTION_PIP_PLAY_PAUSE)
            addAction(ACTION_PIP_NEXT)
        }
        ContextCompat.registerReceiver(this, pipActionReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        handleLaunchIntent(intent)
        connectMediaSessionService()

        setContent {
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()

            val uiExtras by viewModel.uiExtras.collectAsStateWithLifecycle()

            LaunchedEffect(
                playbackState.isPlaying,
                playbackState.stats.width,
                playbackState.stats.height,
                prefs.backgroundAudioEnabled,
                uiExtras.isLocked
            ) {
                updatePipParams()
            }

            if (prefs.keepScreenOn && playbackState.isPlaying) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }

            PskTheme(
                themeMode = prefs.themeMode,
                dynamicColor = prefs.dynamicColor,
                accentColorHex = prefs.accentColorHex
            ) {
                PlayerScreen(
                    viewModel = viewModel,
                    isInPipMode = isInPipMode,
                    currentVolumeFraction = currentSystemVolumeFraction(),
                    onAdjustSystemVolume = ::adjustSystemVolumeFraction,
                    currentWindowBrightness = currentWindowBrightness(),
                    onSetWindowBrightness = ::setWindowBrightness,
                    onApplyOrientation = { mode -> OrientationController.applyOrientation(this, mode) },
                    onEnterPip = ::tryEnterPipMode,
                    onMinimizeToApp = {
                        viewModel.minimizeToMiniPlayer()
                        finish()
                    },
                    onBackExit = { finish() },
                    onVideoBoundsChanged = { rect ->
                        if (videoSourceRect != rect) {
                            videoSourceRect = rect
                            updatePipParams()
                        }
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S &&
            viewModel.playbackState.value.isPlaying &&
            !viewModel.preferences.value.backgroundAudioEnabled &&
            !viewModel.uiExtras.value.isLocked
        ) {
            tryEnterPipMode()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
        viewModel.onPipChanged(isInPictureInPictureMode)
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipActionReceiver) }
        sessionFuture?.let { MediaController.releaseFuture(it) }
        super.onDestroy()
    }

    private fun handleLaunchIntent(intent: Intent?) {
        if (intent == null) return
        val mediaId = intent.getStringExtra(EXTRA_MEDIA_ID)
        val queueIds = intent.getStringArrayListExtra(EXTRA_QUEUE_IDS)
        val externalUri: Uri? = intent.data
        val startPos = intent.getLongExtra(EXTRA_START_POSITION_MS, -1L).takeIf { it >= 0L }

        when {
            !queueIds.isNullOrEmpty() && mediaId != null -> {
                viewModel.loadQueueByIds(queueIds, mediaId, startPos)
            }
            mediaId != null -> {
                viewModel.loadVideoById(mediaId, startPos)
            }
            externalUri != null -> {
                viewModel.loadExternalUri(
                    uri = externalUri.toString(),
                    title = intent.getStringExtra(Intent.EXTRA_TITLE)
                        ?: externalUri.lastPathSegment
                        ?: "Video"
                )
            }
        }
    }

    private fun connectMediaSessionService() {
        val token = SessionToken(this, ComponentName(this, PskMediaSessionService::class.java))
        sessionFuture = MediaController.Builder(this, token).buildAsync()
    }

    private fun applyImmersiveSystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun currentSystemVolumeFraction(): Float {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        return (cur.toFloat() / max.toFloat()).coerceIn(0f, 1f)
    }

    private fun adjustSystemVolumeFraction(targetFraction: Float): Float {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val clamped = targetFraction.coerceIn(0f, 1f)
        val targetIndex = (clamped * max).toInt().coerceIn(0, max)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetIndex, 0)
        return targetIndex.toFloat() / max.toFloat()
    }

    private fun currentWindowBrightness(): Float {
        val raw = window.attributes.screenBrightness
        return if (raw < 0f) 0.5f else raw.coerceIn(0.01f, 1f)
    }

    private fun setWindowBrightness(fraction: Float): Float {
        val clamped = fraction.coerceIn(0.01f, 1f)
        val attrs = window.attributes
        attrs.screenBrightness = clamped
        window.attributes = attrs
        return clamped
    }

    private fun buildPipParams(): PictureInPictureParams {
        val stats = viewModel.playbackState.value.stats
        val aspect = if (stats.width > 0 && stats.height > 0) {
            Rational(stats.width, stats.height).let { r ->
                val ratio = r.toFloat()
                when {
                    ratio > 2.39f -> Rational(239, 100)
                    ratio < 0.42f -> Rational(100, 239)
                    else -> r
                }
            }
        } else {
            Rational(16, 9)
        }

        val isPlaying = viewModel.playbackState.value.isPlaying
        val playPauseAction = RemoteAction(
            Icon.createWithResource(
                this,
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            ),
            if (isPlaying) getString(R.string.cd_pause) else getString(R.string.cd_play),
            if (isPlaying) getString(R.string.cd_pause) else getString(R.string.cd_play),
            PendingIntent.getBroadcast(
                this,
                1,
                Intent(ACTION_PIP_PLAY_PAUSE).setPackage(packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(aspect)
            .setActions(listOf(playPauseAction))

        videoSourceRect?.takeIf { !it.isEmpty }?.let { rect ->
            builder.setSourceRectHint(rect)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val shouldAutoEnter = isPlaying &&
                !viewModel.preferences.value.backgroundAudioEnabled &&
                !viewModel.uiExtras.value.isLocked
            builder.setAutoEnterEnabled(shouldAutoEnter)
        }
        return builder.build()
    }

    private fun updatePipParams() {
        if (!packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            return
        }
        runCatching { setPictureInPictureParams(buildPipParams()) }
    }

    private fun tryEnterPipMode(): Boolean {
        if (!packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            viewModel.reportPipUnavailable()
            return false
        }
        return enterPictureInPictureMode(buildPipParams())
    }

    companion object {
        const val EXTRA_MEDIA_ID = "extra_media_id"
        const val EXTRA_QUEUE_IDS = "extra_queue_ids"
        const val EXTRA_START_POSITION_MS = "extra_start_position_ms"
        private const val ACTION_PIP_PLAY_PAUSE = "com.psk.videoplayer.PIP_PLAY_PAUSE"
        private const val ACTION_PIP_NEXT = "com.psk.videoplayer.PIP_NEXT"

        fun createIntent(
            context: Context,
            mediaId: String,
            queueIds: List<String>? = null,
            startPositionMs: Long? = null
        ): Intent {
            return Intent(context, PlayerActivity::class.java).apply {
                putExtra(EXTRA_MEDIA_ID, mediaId)
                if (!queueIds.isNullOrEmpty()) {
                    putStringArrayListExtra(EXTRA_QUEUE_IDS, ArrayList(queueIds))
                }
                if (startPositionMs != null) {
                    putExtra(EXTRA_START_POSITION_MS, startPositionMs)
                }
            }
        }
    }
}

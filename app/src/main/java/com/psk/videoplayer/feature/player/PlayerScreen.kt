package com.psk.videoplayer.feature.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import com.psk.videoplayer.R
import com.psk.videoplayer.core.common.Formatters
import com.psk.videoplayer.core.common.OrientationController
import com.psk.videoplayer.core.designsystem.PskErrorDialog
import kotlinx.coroutines.delay

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    viewModel: PlayerViewModel,
    isInPipMode: Boolean,
    currentVolumeFraction: Float,
    onAdjustSystemVolume: (Float) -> Float,
    currentWindowBrightness: Float,
    onSetWindowBrightness: (Float) -> Float,
    onApplyOrientation: (com.psk.videoplayer.core.datastore.OrientationMode) -> Unit,
    onEnterPip: () -> Boolean,
    onMinimizeToApp: () -> Unit,
    onBackExit: () -> Unit,
    onVideoBoundsChanged: ((android.graphics.Rect) -> Unit)? = null
) {
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val uiExtras by viewModel.uiExtras.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val castDevices by viewModel.castDevices.collectAsStateWithLifecycle()

    var controlsVisible by remember { mutableStateOf(true) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableFloatStateOf(0f) }
    var showRemainingTime by remember { mutableStateOf(false) }
    var gestureHud by remember { mutableStateOf(GestureHudFeedback()) }
    var lastVolume by remember { mutableFloatStateOf(currentVolumeFraction) }
    var lastBrightness by remember { mutableFloatStateOf(currentWindowBrightness) }

    LaunchedEffect(prefs.autoLandscapeOnPlayer, prefs.orientationMode) {
        if (prefs.autoLandscapeOnPlayer) {
            onApplyOrientation(prefs.orientationMode)
        }
    }

    LaunchedEffect(controlsVisible, isScrubbing, uiExtras.activeSheet, playbackState.isPlaying) {
        if (controlsVisible && !isScrubbing && uiExtras.activeSheet == PlayerSheetType.NONE && playbackState.isPlaying) {
            delay(prefs.autoHideControlsSec * 1000L)
            controlsVisible = false
        }
    }

    LaunchedEffect(gestureHud.doubleTapText) {
        if (gestureHud.doubleTapText != null) {
            delay(850L)
            gestureHud = GestureHudFeedback()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        PlayerVideoSurface(
            player = viewModel.playbackController.media3Player,
            aspectRatioMode = playbackState.aspectRatioMode,
            zoomScale = playbackState.zoomScale,
            panX = playbackState.panX,
            panY = playbackState.panY,
            isMirrored = playbackState.isMirrored,
            isNightMode = playbackState.isNightMode,
            isVrMode = playbackState.isVrMode,
            isVrStereoSplit = playbackState.isVrStereoSplit,
            useSurfaceView = prefs.useSurfaceView,
            videoFrameRate = playbackState.stats.frameRate,
            subtitlesEnabled = playbackState.subtitlesEnabled,
            cues = playbackState.activeCues,
            prefs = prefs,
            onVideoBoundsChanged = onVideoBoundsChanged
        )

        if (!isInPipMode) {
            if (uiExtras.isLocked) {
                PlayerLockOverlay(
                    unlockMethod = prefs.unlockMethod,
                    childLockSimplified = uiExtras.childLockSimplified,
                    isPlaying = playbackState.isPlaying,
                    onTogglePlayPause = { viewModel.togglePlayPause() },
                    onUnlock = { viewModel.setLocked(false) }
                )
            } else if (!playbackState.isVrMode) {
                PlayerGestureLayer(
                    prefs = prefs,
                    isLocked = uiExtras.isLocked,
                    currentPositionMs = playbackState.positionMs,
                    durationMs = playbackState.durationMs,
                    currentSpeed = playbackState.playbackSpeed,
                    zoomScale = playbackState.zoomScale,
                    panX = playbackState.panX,
                    panY = playbackState.panY,
                    getVolumeFraction = { lastVolume },
                    onSetVolumeFraction = { target ->
                        lastVolume = onAdjustSystemVolume(target)
                        lastVolume
                    },
                    getBrightnessFraction = { lastBrightness },
                    onSetBrightnessFraction = { target ->
                        lastBrightness = onSetWindowBrightness(target)
                        lastBrightness
                    },
                    onSingleTap = { controlsVisible = !controlsVisible },
                    onTogglePlayPause = { viewModel.togglePlayPause() },
                    onSeekTo = { viewModel.seekTo(it) },
                    onSeekBy = { viewModel.seekBy(it) },
                    onTemporarySpeed = { viewModel.setSpeed(it, persist = false) },
                    onTwoFingerLock = { viewModel.setLocked(true) },
                    onSwipeMinimize = onMinimizeToApp,
                    onZoomChange = { s, px, py -> viewModel.setZoomAndPan(s, px, py) },
                    onGestureHudUpdate = { gestureHud = it }
                )
            }

            // Buffering indicator
            if (playbackState.isBuffering) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // Gesture HUD Feedback
            GestureFeedbackHud(
                hud = gestureHud,
                modifier = Modifier.align(Alignment.Center)
            )

            // Main Control Overlay
            AnimatedVisibility(
                visible = controlsVisible && !uiExtras.isLocked,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Top Toolbar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.8f), Color.Transparent)
                                )
                            )
                            .statusBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBackExit) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = Color.White
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = playbackState.currentItem?.title ?: "PSK Video Player",
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val hdr = playbackState.hdrAssessment
                            if (hdr != null && hdr.isNativeHdrOutputActive) {
                                Text(
                                    text = "${hdr.contentFormat.name} Active",
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                        if (castDevices.isNotEmpty()) {
                            IconButton(onClick = { viewModel.openSheet(PlayerSheetType.CAST) }) {
                                Icon(Icons.Rounded.Cast, contentDescription = stringResource(R.string.cd_cast), tint = Color.White)
                            }
                        }
                        if (prefs.playerShowPipButton) {
                            IconButton(onClick = { onEnterPip() }) {
                                Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = stringResource(R.string.cd_pip), tint = Color.White)
                            }
                        }
                        IconButton(onClick = { viewModel.openSheet(PlayerSheetType.DRAWER_SUBTITLE) }) {
                            Icon(Icons.Rounded.Subtitles, contentDescription = stringResource(R.string.cd_subtitles), tint = Color.White)
                        }
                        IconButton(onClick = { viewModel.openSheet(PlayerSheetType.AUDIO) }) {
                            Icon(Icons.Rounded.Audiotrack, contentDescription = stringResource(R.string.cd_audio_tracks), tint = Color.White)
                        }
                        IconButton(onClick = { viewModel.openSheet(PlayerSheetType.DRAWER_MAIN) }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.cd_more), tint = Color.White)
                        }
                    }

                    // Active VR 360 & A-B Repeat status pills
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .statusBarsPadding()
                            .padding(top = 64.dp, start = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (playbackState.isVrMode) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("360° VR", color = Color(0xFF22C55E), style = MaterialTheme.typography.labelMedium)
                                    Text(
                                        text = if (playbackState.isVrStereoSplit) "Stereo Split ON" else "Mono View",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.clickable { viewModel.toggleVrStereoSplit() }
                                    )
                                    Text(
                                        text = "Exit VR",
                                        color = Color(0xFFF87171),
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.clickable { viewModel.toggleVrMode() }
                                    )
                                }
                            }
                        }
                        playbackState.abRepeatStartMs?.let { aMs ->
                            val bMs = playbackState.abRepeatEndMs
                            val label = if (bMs != null) {
                                "A-B Loop: ${Formatters.formatDuration(aMs)} - ${Formatters.formatDuration(bMs)}"
                            } else {
                                "Point A: ${Formatters.formatDuration(aMs)} (Tap B in drawer)"
                            }
                            Surface(
                                color = Color(0xCC161719),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.clickable { viewModel.clearAbRepeat() }
                            ) {
                                Text(
                                    text = "$label  ×",
                                    color = Color(0xFF22C55E),
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    // Center Transport Controls
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { viewModel.playPrevious() },
                            modifier = Modifier
                                .size(52.dp)
                                .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                        ) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = stringResource(R.string.cd_previous), tint = Color.White, modifier = Modifier.size(32.dp))
                        }
                        IconButton(
                            onClick = { viewModel.togglePlayPause() },
                            modifier = Modifier
                                .size(68.dp)
                                .background(Color(0xFF22C55E).copy(alpha = 0.92f), CircleShape)
                        ) {
                            Icon(
                                imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(if (playbackState.isPlaying) R.string.cd_pause else R.string.cd_play),
                                tint = Color.Black,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                        IconButton(
                            onClick = { viewModel.playNext() },
                            modifier = Modifier
                                .size(52.dp)
                                .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                        ) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = stringResource(R.string.cd_next), tint = Color.White, modifier = Modifier.size(32.dp))
                        }
                    }

                    // Bottom Timeline & Utility Bar
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                                )
                            )
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        // Seek preview thumbnail when scrubbing
                        uiExtras.seekPreviewBitmap?.let { bmp ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color.Black,
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .padding(bottom = 8.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(4.dp)) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Seek preview",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(width = 144.dp, height = 82.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                    Text(
                                        text = Formatters.formatDuration(uiExtras.seekPreviewTimeMs ?: 0L),
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }

                        val dur = playbackState.durationMs.coerceAtLeast(1L)
                        val displayPos = if (isScrubbing) scrubPositionMs.toLong() else playbackState.positionMs

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = Formatters.formatDuration(displayPos),
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Slider(
                                    value = displayPos.toFloat().coerceIn(0f, dur.toFloat()),
                                    onValueChange = { next ->
                                        isScrubbing = true
                                        scrubPositionMs = next
                                        viewModel.requestSeekPreview(next.toLong())
                                    },
                                    onValueChangeFinished = {
                                        viewModel.seekTo(scrubPositionMs.toLong())
                                        isScrubbing = false
                                        viewModel.clearSeekPreview()
                                    },
                                    valueRange = 0f..dur.toFloat(),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                val markerColor = MaterialTheme.colorScheme.primary
                                val introEnd = uiExtras.videoPreference?.introEndMs
                                val outroStart = uiExtras.videoPreference?.outroStartMs
                                if (dur > 0L && (uiExtras.bookmarks.isNotEmpty() || introEnd != null || outroStart != null)) {
                                    Canvas(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(14.dp)
                                            .padding(horizontal = 10.dp)
                                    ) {
                                        uiExtras.bookmarks.forEach { bm ->
                                            val frac = (bm.timestampMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                                            val x = size.width * frac
                                            drawCircle(
                                                color = markerColor,
                                                radius = 5f,
                                                center = Offset(x, size.height / 2f)
                                            )
                                        }
                                        introEnd?.let { ms ->
                                            val x = size.width * (ms.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                                            drawLine(
                                                color = Color(0xFFFFB300),
                                                start = Offset(x, 0f),
                                                end = Offset(x, size.height),
                                                strokeWidth = 4f
                                            )
                                        }
                                        outroStart?.let { ms ->
                                            val x = size.width * (ms.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                                            drawLine(
                                                color = Color(0xFFFF4D6D),
                                                start = Offset(x, 0f),
                                                end = Offset(x, size.height),
                                                strokeWidth = 4f
                                            )
                                        }
                                    }
                                }
                            }
                            val rightText = if (showRemainingTime && playbackState.durationMs > displayPos) {
                                "-${Formatters.formatDuration(playbackState.durationMs - displayPos)}"
                            } else {
                                Formatters.formatDuration(playbackState.durationMs)
                            }
                            Text(
                                text = rightText,
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.clickable { showRemainingTime = !showRemainingTime }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (prefs.playerShowLockButton) {
                                    IconButton(onClick = { viewModel.toggleLock() }) {
                                        Icon(Icons.Rounded.Lock, contentDescription = stringResource(R.string.cd_lock_screen), tint = Color.White)
                                    }
                                }
                                if (prefs.playerShowSpeedButton) {
                                    TextButton(onClick = { viewModel.openSheet(PlayerSheetType.SPEED) }) {
                                        Icon(Icons.Rounded.Speed, contentDescription = stringResource(R.string.cd_speed), tint = Color.White)
                                        Spacer(Modifier.width(4.dp))
                                        Text("${playbackState.playbackSpeed}x", color = Color.White)
                                    }
                                }
                                if (prefs.playerShowFrameStep && playbackState.stats.frameRate > 0f && !playbackState.isPlaying) {
                                    TextButton(onClick = { viewModel.stepFrame(false) }) { Text("-1F", color = Color.White) }
                                    TextButton(onClick = { viewModel.stepFrame(true) }) { Text("+1F", color = Color.White) }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { viewModel.openSheet(PlayerSheetType.DISPLAY) }) {
                                    Icon(Icons.Rounded.AspectRatio, contentDescription = stringResource(R.string.cd_aspect_ratio), tint = Color.White)
                                }
                                IconButton(onClick = {
                                    val next = OrientationController.nextRotatedMode(uiExtras.orientationMode, clockwise = true)
                                    viewModel.setOrientationMode(next)
                                    onApplyOrientation(next)
                                }) {
                                    Icon(Icons.Rounded.ScreenRotation, contentDescription = stringResource(R.string.cd_orientation), tint = Color.White)
                                }
                                TextButton(onClick = { viewModel.openSheet(PlayerSheetType.HDR_QUALITY) }) {
                                    val badge = playbackState.hdrAssessment?.takeIf { it.isNativeHdrOutputActive }?.contentFormat?.name ?: "HQ"
                                    Text(badge, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }

            // Skip Intro / Outro overlay actions when user markers are set
            val introEndMs = uiExtras.videoPreference?.introEndMs
            val outroStartMs = uiExtras.videoPreference?.outroStartMs
            if (introEndMs != null && playbackState.positionMs in 1_000L until introEndMs) {
                Button(
                    onClick = { viewModel.seekTo(introEndMs) },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 20.dp, bottom = 104.dp)
                ) {
                    Text("Skip Intro")
                }
            } else if (outroStartMs != null &&
                playbackState.positionMs >= outroStartMs &&
                playbackState.currentIndex < playbackState.queue.lastIndex &&
                uiExtras.autoNextCountdownSec == null
            ) {
                Button(
                    onClick = { viewModel.playNextImmediately() },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 20.dp, bottom = 104.dp)
                ) {
                    Text("Next Video")
                }
            }

            // Auto-next countdown card
            uiExtras.autoNextCountdownSec?.let { sec ->
                val nextItem = playbackState.queue.getOrNull(playbackState.currentIndex + 1)
                if (nextItem != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(24.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Up Next in ${sec}s", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(4.dp))
                            Text(nextItem.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { viewModel.cancelAutoNext() }) { Text("Cancel") }
                                Button(onClick = { viewModel.playNextImmediately() }) { Text("Play Now") }
                            }
                        }
                    }
                }
            }

            // Floating toggle chip when VR mode hides standard gesture layer controls
            if (playbackState.isVrMode && !controlsVisible && uiExtras.activeSheet == PlayerSheetType.NONE) {
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(16.dp)
                        .clickable { controlsVisible = true }
                ) {
                    Text(
                        text = "VR Controls",
                        color = Color(0xFF22C55E),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            PlayerPlayitDrawerHost(
                sheetType = uiExtras.activeSheet,
                playbackState = playbackState,
                uiExtras = uiExtras,
                prefs = prefs,
                currentWindowBrightness = lastBrightness,
                onSetWindowBrightness = { target ->
                    lastBrightness = onSetWindowBrightness(target)
                    lastBrightness
                },
                viewModel = viewModel,
                onDismiss = { viewModel.closeSheet() }
            )

            PlayerStudioModalHost(
                sheetType = uiExtras.activeSheet,
                playbackState = playbackState,
                uiExtras = uiExtras,
                prefs = prefs,
                castDevices = castDevices,
                viewModel = viewModel,
                onApplyOrientation = onApplyOrientation,
                onEnterPip = { onEnterPip() },
                onDismiss = { viewModel.closeSheet() }
            )

            playbackState.error?.let { err ->
                PskErrorDialog(
                    error = err,
                    onPrimaryAction = { viewModel.retryFallbackDecoder() },
                    onDismiss = { viewModel.clearPlaybackError() }
                )
            }

            uiExtras.localUiError?.let { err ->
                PskErrorDialog(error = err, onDismiss = { viewModel.dismissLocalError() })
            }
        }
    }
}

@Composable
private fun GestureFeedbackHud(
    hud: GestureHudFeedback,
    modifier: Modifier = Modifier
) {
    if (hud.type == ActiveGestureType.NONE && hud.doubleTapText == null) return

    Surface(
        color = Color.Black.copy(alpha = 0.72f),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when {
                hud.doubleTapText != null -> {
                    Text(hud.doubleTapText, color = Color.White, style = MaterialTheme.typography.titleMedium)
                }
                hud.type == ActiveGestureType.BRIGHTNESS -> {
                    Icon(Icons.Rounded.BrightnessHigh, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("${(hud.levelFraction * 100).toInt()}%", color = Color.White, style = MaterialTheme.typography.titleMedium)
                }
                hud.type == ActiveGestureType.VOLUME -> {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("${(hud.levelFraction * 100).toInt()}%", color = Color.White, style = MaterialTheme.typography.titleMedium)
                }
                hud.type == ActiveGestureType.SEEK -> {
                    val sign = if (hud.seekDeltaMs >= 0) "+" else "-"
                    val deltaSec = kotlin.math.abs(hud.seekDeltaMs / 1000L)
                    Text(
                        "${Formatters.formatDuration(hud.targetPositionMs)} ($sign${deltaSec}s)",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                else -> Unit
            }
        }
    }
}

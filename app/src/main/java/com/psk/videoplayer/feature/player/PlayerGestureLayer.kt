package com.psk.videoplayer.feature.player

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import com.psk.videoplayer.core.datastore.PskUserPreferences
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class ActiveGestureType {
    NONE,
    BRIGHTNESS,
    VOLUME,
    SEEK,
    SPEED_BOOST
}

data class GestureHudFeedback(
    val type: ActiveGestureType = ActiveGestureType.NONE,
    val levelFraction: Float = 0f,
    val seekDeltaMs: Long = 0L,
    val targetPositionMs: Long = 0L,
    val doubleTapText: String? = null
)

fun computeLongPressHoldSpeed(
    baseSpeed: Float,
    deltaX: Float,
    widthPx: Float,
    sensitivity: Float = 1.0f
): Float {
    val safeWidth = widthPx.coerceAtLeast(180f)
    val clampedBase = baseSpeed.coerceIn(0.25f, 4.0f)
    val deltaSpeed = (deltaX / (safeWidth * 0.40f)) * 2.0f * sensitivity.coerceIn(0.4f, 2.5f)
    val raw = (clampedBase + deltaSpeed).coerceIn(0.25f, 4.0f)
    return ((raw * 4f).roundToInt() / 4f).coerceIn(0.25f, 4.0f)
}

@Composable
fun PlayerGestureLayer(
    prefs: PskUserPreferences,
    isLocked: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    currentSpeed: Float,
    zoomScale: Float,
    panX: Float,
    panY: Float,
    getVolumeFraction: () -> Float,
    onSetVolumeFraction: (Float) -> Float,
    getBrightnessFraction: () -> Float,
    onSetBrightnessFraction: (Float) -> Float,
    onSingleTap: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onTemporarySpeed: (Float) -> Unit,
    onTwoFingerLock: () -> Unit,
    onSwipeMinimize: () -> Unit,
    onZoomChange: (Float, Float, Float) -> Unit,
    onGestureHudUpdate: (GestureHudFeedback) -> Unit,
    modifier: Modifier = Modifier
) {
    var widthPx by remember { mutableFloatStateOf(1f) }
    var heightPx by remember { mutableFloatStateOf(1f) }
    var preBoostSpeed by remember { mutableFloatStateOf(currentSpeed) }
    var isBoosting by remember { mutableStateOf(false) }

    var dragType by remember { mutableStateOf(ActiveGestureType.NONE) }
    var startBrightness by remember { mutableFloatStateOf(0.5f) }
    var startVolume by remember { mutableFloatStateOf(0.5f) }
    var startSeekPos by remember { mutableLongStateOf(0L) }
    var accumulatedDx by remember { mutableFloatStateOf(0f) }
    var accumulatedDy by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged {
                widthPx = it.width.toFloat().coerceAtLeast(1f)
                heightPx = it.height.toFloat().coerceAtLeast(1f)
            }
            .pointerInput(isLocked, prefs.twoFingerLockGesture) {
                awaitEachGesture {
                    val down1 = awaitFirstDown(requireUnconsumed = false)
                    var pointerCount = 1
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.size >= 2) {
                            pointerCount = event.changes.size
                        }
                        if (event.changes.all { !it.pressed }) {
                            if (pointerCount == 2 && prefs.twoFingerLockGesture && !isLocked) {
                                onTwoFingerLock()
                            }
                            break
                        }
                    }
                    down1.id
                }
            }
            .pointerInput(isLocked, zoomScale, panX, panY) {
                if (isLocked) return@pointerInput
                detectTransformGestures { _, pan, zoom, _ ->
                    if (zoom != 1f || zoomScale > 1.02f) {
                        val nextScale = (zoomScale * zoom).coerceIn(1f, 4f)
                        val nextPanX = if (nextScale <= 1.01f) 0f else panX + pan.x
                        val nextPanY = if (nextScale <= 1.01f) 0f else panY + pan.y
                        onZoomChange(nextScale, nextPanX, nextPanY)
                    }
                }
            }
            .pointerInput(isLocked, prefs, currentPositionMs, durationMs, currentSpeed) {
                detectTapGestures(
                    onTap = {
                        onSingleTap()
                    },
                    onDoubleTap = { offset ->
                        if (!isLocked) {
                            val relX = offset.x / widthPx
                            val stepMs = prefs.doubleTapSeekSec * 1000L
                            when {
                                relX < 0.35f -> {
                                    onSeekBy(-stepMs)
                                    onGestureHudUpdate(
                                        GestureHudFeedback(
                                            type = ActiveGestureType.SEEK,
                                            doubleTapText = "-${prefs.doubleTapSeekSec}s"
                                        )
                                    )
                                }
                                relX > 0.65f -> {
                                    onSeekBy(stepMs)
                                    onGestureHudUpdate(
                                        GestureHudFeedback(
                                            type = ActiveGestureType.SEEK,
                                            doubleTapText = "+${prefs.doubleTapSeekSec}s"
                                        )
                                    )
                                }
                                else -> onTogglePlayPause()
                            }
                        }
                    },
                    onLongPress = {
                        if (!isLocked) {
                            preBoostSpeed = currentSpeed
                            isBoosting = true
                            onTemporarySpeed(prefs.longPressSpeed)
                            onGestureHudUpdate(
                                GestureHudFeedback(
                                    type = ActiveGestureType.SPEED_BOOST,
                                    doubleTapText = "${String.format(Locale.US, "%.2fx", prefs.longPressSpeed)} Speed · Slide ←/→"
                                )
                            )
                        }
                    },
                    onPress = {
                        tryAwaitRelease()
                        if (isBoosting) {
                            isBoosting = false
                            onTemporarySpeed(preBoostSpeed)
                            onGestureHudUpdate(GestureHudFeedback())
                        }
                    }
                )
            }
            .pointerInput(isLocked, prefs, currentPositionMs, durationMs) {
                if (isLocked && prefs.lockBlocksGestures) return@pointerInput
                detectDragGestures(
                    onDragStart = { startOffset ->
                        dragType = if (isBoosting) ActiveGestureType.SPEED_BOOST else ActiveGestureType.NONE
                        accumulatedDx = 0f
                        accumulatedDy = 0f
                        startBrightness = getBrightnessFraction()
                        startVolume = getVolumeFraction()
                        startSeekPos = currentPositionMs
                        if (!isBoosting) {
                            val onLeft = startOffset.x < widthPx * 0.5f
                            // Decide on first significant delta in onDrag
                            if (startOffset.y < heightPx * 0.12f && prefs.swipeDownMinimize) {
                                // Top swipe region eligible for minimize
                            } else if (onLeft && !prefs.brightnessGestureEnabled && !prefs.volumeGestureEnabled) {
                                dragType = ActiveGestureType.SEEK
                            }
                        }
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        accumulatedDx += dragAmount.x
                        accumulatedDy += dragAmount.y

                        if (isBoosting && dragType != ActiveGestureType.SPEED_BOOST) {
                            dragType = ActiveGestureType.SPEED_BOOST
                            accumulatedDx = dragAmount.x
                        } else if (dragType == ActiveGestureType.NONE) {
                            if (abs(accumulatedDx) > 18f && abs(accumulatedDx) > abs(accumulatedDy) * 1.2f) {
                                if (prefs.seekGestureEnabled) {
                                    dragType = ActiveGestureType.SEEK
                                }
                            } else if (abs(accumulatedDy) > 18f) {
                                val startX = change.position.x - accumulatedDx
                                val isLeftSide = startX < widthPx * 0.5f
                                val isBrightnessSide = (isLeftSide && prefs.brightnessOnLeft) || (!isLeftSide && !prefs.brightnessOnLeft)
                                dragType = when {
                                    prefs.swipeDownMinimize && (change.position.y - accumulatedDy) < heightPx * 0.14f && accumulatedDy > 48f -> {
                                        onSwipeMinimize()
                                        ActiveGestureType.NONE
                                    }
                                    isBrightnessSide && prefs.brightnessGestureEnabled -> ActiveGestureType.BRIGHTNESS
                                    !isBrightnessSide && prefs.volumeGestureEnabled -> ActiveGestureType.VOLUME
                                    else -> ActiveGestureType.NONE
                                }
                            }
                        }

                        val sensitivity = prefs.gestureSensitivity
                        when (dragType) {
                            ActiveGestureType.SPEED_BOOST -> {
                                val nextSpeed = computeLongPressHoldSpeed(
                                    baseSpeed = prefs.longPressSpeed,
                                    deltaX = accumulatedDx,
                                    widthPx = widthPx,
                                    sensitivity = sensitivity
                                )
                                onTemporarySpeed(nextSpeed)
                                onGestureHudUpdate(
                                    GestureHudFeedback(
                                        type = ActiveGestureType.SPEED_BOOST,
                                        doubleTapText = "${String.format(Locale.US, "%.2fx", nextSpeed)} Speed · Slide ←/→"
                                    )
                                )
                            }
                            ActiveGestureType.BRIGHTNESS -> {
                                val deltaFrac = (-accumulatedDy / (heightPx * 0.65f)) * sensitivity
                                val applied = onSetBrightnessFraction(startBrightness + deltaFrac)
                                onGestureHudUpdate(
                                    GestureHudFeedback(
                                        type = ActiveGestureType.BRIGHTNESS,
                                        levelFraction = applied
                                    )
                                )
                            }
                            ActiveGestureType.VOLUME -> {
                                val deltaFrac = (-accumulatedDy / (heightPx * 0.65f)) * sensitivity
                                val applied = onSetVolumeFraction(startVolume + deltaFrac)
                                onGestureHudUpdate(
                                    GestureHudFeedback(
                                        type = ActiveGestureType.VOLUME,
                                        levelFraction = applied
                                    )
                                )
                            }
                            ActiveGestureType.SEEK -> {
                                val totalSeekRangeMs = (prefs.horizontalSeekStepSec * 6_000L).toFloat()
                                val deltaMs = ((accumulatedDx / widthPx) * totalSeekRangeMs * sensitivity).toLong()
                                val target = if (durationMs > 0) {
                                    (startSeekPos + deltaMs).coerceIn(0L, durationMs)
                                } else {
                                    (startSeekPos + deltaMs).coerceAtLeast(0L)
                                }
                                onGestureHudUpdate(
                                    GestureHudFeedback(
                                        type = ActiveGestureType.SEEK,
                                        seekDeltaMs = deltaMs,
                                        targetPositionMs = target
                                    )
                                )
                            }
                            else -> Unit
                        }
                    },
                    onDragEnd = {
                        if (dragType == ActiveGestureType.SPEED_BOOST || isBoosting) {
                            isBoosting = false
                            onTemporarySpeed(preBoostSpeed)
                        } else if (dragType == ActiveGestureType.SEEK) {
                            val totalSeekRangeMs = (prefs.horizontalSeekStepSec * 6_000L).toFloat()
                            val deltaMs = ((accumulatedDx / widthPx) * totalSeekRangeMs * prefs.gestureSensitivity).toLong()
                            val target = if (durationMs > 0) {
                                (startSeekPos + deltaMs).coerceIn(0L, durationMs)
                            } else {
                                (startSeekPos + deltaMs).coerceAtLeast(0L)
                            }
                            onSeekTo(target)
                        }
                        dragType = ActiveGestureType.NONE
                        onGestureHudUpdate(GestureHudFeedback())
                    },
                    onDragCancel = {
                        if (dragType == ActiveGestureType.SPEED_BOOST || isBoosting) {
                            isBoosting = false
                            onTemporarySpeed(preBoostSpeed)
                        }
                        dragType = ActiveGestureType.NONE
                        onGestureHudUpdate(GestureHudFeedback())
                    }
                )
            }
    )
}

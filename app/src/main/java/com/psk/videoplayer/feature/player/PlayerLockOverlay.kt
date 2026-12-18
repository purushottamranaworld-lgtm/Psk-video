package com.psk.videoplayer.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.psk.videoplayer.R
import com.psk.videoplayer.core.datastore.UnlockMethod
import kotlinx.coroutines.delay

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlayerLockOverlay(
    unlockMethod: UnlockMethod,
    childLockSimplified: Boolean,
    isPlaying: Boolean,
    onTogglePlayPause: () -> Unit,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showHint by remember { mutableStateOf(true) }
    var dragAccum by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(showHint) {
        if (showHint) {
            delay(3000L)
            showHint = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val ev = awaitPointerEvent(pass = PointerEventPass.Initial)
                    if (ev.changes.any { it.pressed }) {
                        showHint = true
                    }
                }
            }
    ) {
        if (showHint) {
            val unlockModifier = when (unlockMethod) {
                UnlockMethod.BUTTON -> Modifier
                UnlockMethod.SWIPE -> Modifier.pointerInput(unlockMethod) {
                    detectHorizontalDragGestures(
                        onDragEnd = { dragAccum = 0f },
                        onHorizontalDrag = { _, dx ->
                            dragAccum += dx
                            if (kotlin.math.abs(dragAccum) > 120f) {
                                onUnlock()
                            }
                        }
                    )
                }
                UnlockMethod.LONG_PRESS -> Modifier.combinedClickable(
                    onClick = { showHint = true },
                    onLongClick = onUnlock
                )
            }

            Surface(
                color = Color.Black.copy(alpha = 0.72f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(20.dp)
                    .then(unlockModifier)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = stringResource(R.string.cd_lock_screen),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    val hintLabel = when (unlockMethod) {
                        UnlockMethod.BUTTON -> "Screen Locked • Tap icon to unlock"
                        UnlockMethod.SWIPE -> "Screen Locked • Swipe to unlock"
                        UnlockMethod.LONG_PRESS -> "Screen Locked • Long press to unlock"
                    }
                    Text(hintLabel, color = Color.White, style = MaterialTheme.typography.labelMedium)
                    if (unlockMethod == UnlockMethod.BUTTON) {
                        Spacer(Modifier.width(8.dp))
                        IconButton(onClick = onUnlock) {
                            Icon(
                                imageVector = Icons.Rounded.LockOpen,
                                contentDescription = stringResource(R.string.cd_unlock_screen),
                                tint = Color.White
                            )
                        }
                    }
                }
            }

            if (childLockSimplified) {
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 32.dp)
                ) {
                    IconButton(onClick = onTogglePlayPause) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(if (isPlaying) R.string.cd_pause else R.string.cd_play),
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}

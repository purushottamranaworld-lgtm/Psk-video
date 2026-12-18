package com.psk.videoplayer.feature.player

import android.graphics.Rect
import android.view.LayoutInflater
import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.text.Cue
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.psk.videoplayer.R
import com.psk.videoplayer.core.datastore.AspectRatioMode
import com.psk.videoplayer.core.datastore.PskUserPreferences
import com.psk.videoplayer.core.hdr.FrameRateController

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun PlayerVideoSurface(
    player: Player,
    aspectRatioMode: AspectRatioMode,
    zoomScale: Float,
    panX: Float,
    panY: Float,
    isMirrored: Boolean,
    isNightMode: Boolean,
    isVrMode: Boolean,
    isVrStereoSplit: Boolean,
    useSurfaceView: Boolean,
    videoFrameRate: Float,
    subtitlesEnabled: Boolean,
    cues: List<Cue>,
    prefs: PskUserPreferences,
    modifier: Modifier = Modifier,
    onVideoBoundsChanged: ((Rect) -> Unit)? = null
) {
    val resizeMode = when (aspectRatioMode) {
        AspectRatioMode.FIT, AspectRatioMode.ORIGINAL -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        AspectRatioMode.FILL, AspectRatioMode.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        AspectRatioMode.CROP, AspectRatioMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        AspectRatioMode.RATIO_16_9,
        AspectRatioMode.RATIO_4_3,
        AspectRatioMode.RATIO_18_9,
        AspectRatioMode.RATIO_21_9,
        AspectRatioMode.CUSTOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    }

    val forcedRatio: Float? = when (aspectRatioMode) {
        AspectRatioMode.RATIO_16_9 -> 16f / 9f
        AspectRatioMode.RATIO_4_3 -> 4f / 3f
        AspectRatioMode.RATIO_18_9 -> 18f / 9f
        AspectRatioMode.RATIO_21_9 -> 21f / 9f
        else -> null
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clipToBounds(),
        contentAlignment = Alignment.Center
    ) {
        val ratioMod = if (forcedRatio != null) {
            Modifier
                .fillMaxWidth()
                .aspectRatio(forcedRatio, matchHeightConstraintsFirst = maxWidth / maxHeight > forcedRatio)
        } else {
            Modifier.fillMaxSize()
        }

        if (isVrMode) {
            Vr360VideoSurface(
                player = player,
                stereoSplit = isVrStereoSplit,
                isMirrored = isMirrored,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            AndroidView(
                factory = { ctx ->
                    val layoutRes = if (useSurfaceView) {
                        R.layout.psk_player_surface_view
                    } else {
                        R.layout.psk_player_texture_view
                    }
                    (LayoutInflater.from(ctx).inflate(layoutRes, null) as PlayerView).apply {
                        this.player = player
                        this.useController = false
                        this.subtitleView?.visibility = android.view.View.GONE
                        this.resizeMode = resizeMode
                    }
                },
                update = { pv ->
                    if (pv.player !== player) pv.player = player
                    if (pv.resizeMode != resizeMode) pv.resizeMode = resizeMode
                    if (useSurfaceView) {
                        val sv = pv.videoSurfaceView as? SurfaceView
                        FrameRateController.applyFrameRate(
                            surface = sv?.holder?.surface,
                            frameRate = videoFrameRate,
                            enabled = prefs.frameRateMatching
                        )
                    }
                },
                modifier = ratioMod
                    .onGloballyPositioned { coords ->
                        val b = coords.boundsInWindow()
                        val w = (b.right - b.left).toInt()
                        val h = (b.bottom - b.top).toInt()
                        if (w > 0 && h > 0) {
                            onVideoBoundsChanged?.invoke(
                                Rect(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt())
                            )
                        }
                    }
                    .graphicsLayer {
                        scaleX = if (isMirrored) -zoomScale else zoomScale
                        scaleY = zoomScale
                        translationX = panX
                        translationY = panY
                        alpha = if (isNightMode) 0.85f else 1f
                    }
            )
        }

        if (isNightMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x28FF9800))
            )
        }

        if (subtitlesEnabled && cues.isNotEmpty()) {
            SubtitleCueOverlay(
                cues = cues,
                prefs = prefs,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 24.dp, vertical = prefs.subtitleVerticalMarginDp.dp)
            )
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun SubtitleCueOverlay(
    cues: List<Cue>,
    prefs: PskUserPreferences,
    modifier: Modifier = Modifier
) {
    val fontFamily = when (prefs.subtitleFontFamily) {
        "SERIF" -> FontFamily.Serif
        "MONO" -> FontFamily.Monospace
        else -> FontFamily.SansSerif
    }
    val textColor = Color(prefs.subtitleTextColor)
    val bgColor = Color(prefs.subtitleBackgroundColor).copy(alpha = prefs.subtitleBackgroundOpacity)
    val shadowColor = Color(prefs.subtitleOutlineColor)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        cues.forEach { cue ->
            val rawText = cue.text?.toString().orEmpty().trim()
            if (rawText.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .padding(vertical = 2.dp)
                        .background(bgColor, RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = rawText,
                        textAlign = TextAlign.Center,
                        style = TextStyle(
                            color = textColor,
                            fontSize = prefs.subtitleFontSizeSp.sp,
                            fontFamily = fontFamily,
                            fontWeight = if (prefs.subtitleBold) FontWeight.Bold else FontWeight.Medium,
                            fontStyle = if (prefs.subtitleItalic) FontStyle.Italic else FontStyle.Normal,
                            shadow = Shadow(
                                color = shadowColor,
                                offset = Offset(1.5f, 1.5f),
                                blurRadius = prefs.subtitleOutlineWidth * 2f
                            )
                        )
                    )
                }
            }
        }
    }
}

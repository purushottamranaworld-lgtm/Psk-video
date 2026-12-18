package com.psk.videoplayer.feature.player

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Feedback
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.util.UnstableApi
import com.psk.videoplayer.core.common.Formatters
import com.psk.videoplayer.core.datastore.DecoderMode
import com.psk.videoplayer.core.datastore.EndOfVideoAction
import com.psk.videoplayer.core.datastore.PskUserPreferences
import com.psk.videoplayer.playback.controller.PskPlaybackState
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private val PlayitEmerald = Color(0xFF22C55E)
private val PlayitDrawerBg = Color(0xE8161719)
private val PlayitDivider = Color(0x26FFFFFF)
private val PlayitSectionTitle = Color(0xB8FFFFFF)
private val PlayitCapsuleBg = Color(0xFF34363A)

private val PlayitSubtitleLanguages = listOf(
    "en" to "English",
    "hi" to "Hindi",
    "es" to "Spanish",
    "fr" to "French",
    "de" to "German",
    "ja" to "Japanese",
    "ko" to "Korean",
    "zh" to "Chinese",
    "ar" to "Arabic",
    "pt" to "Portuguese",
    "ru" to "Russian",
    "it" to "Italian",
    "id" to "Indonesian",
    "tr" to "Turkish",
    "bn" to "Bengali",
    "ta" to "Tamil",
    "te" to "Telugu",
    "mr" to "Marathi"
)

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun PlayerPlayitDrawerHost(
    sheetType: PlayerSheetType,
    playbackState: PskPlaybackState,
    uiExtras: PlayerUiExtras,
    prefs: PskUserPreferences,
    currentWindowBrightness: Float,
    onSetWindowBrightness: (Float) -> Float,
    viewModel: PlayerViewModel,
    onDismiss: () -> Unit
) {
    val isMainDrawer = sheetType == PlayerSheetType.DRAWER_MAIN
    val isSubDrawer = sheetType == PlayerSheetType.DRAWER_SUBTITLE
    if (!isMainDrawer && !isSubDrawer) return

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .fillMaxWidth(0.50f)
                .widthIn(min = 290.dp, max = 440.dp)
                .background(PlayitDrawerBg)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            if (isMainDrawer) {
                PlayitMainDrawerContent(
                    playbackState = playbackState,
                    uiExtras = uiExtras,
                    prefs = prefs,
                    currentWindowBrightness = currentWindowBrightness,
                    onSetWindowBrightness = onSetWindowBrightness,
                    viewModel = viewModel,
                    onDismiss = onDismiss
                )
            } else {
                PlayitSubtitleDrawerContent(
                    playbackState = playbackState,
                    uiExtras = uiExtras,
                    prefs = prefs,
                    viewModel = viewModel,
                    onClose = onDismiss
                )
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun PlayitMainDrawerContent(
    playbackState: PskPlaybackState,
    uiExtras: PlayerUiExtras,
    prefs: PskUserPreferences,
    currentWindowBrightness: Float,
    onSetWindowBrightness: (Float) -> Float,
    viewModel: PlayerViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var sliderBrightness by remember(currentWindowBrightness) {
        mutableFloatStateOf(currentWindowBrightness.coerceIn(0.01f, 1f))
    }
    val scrollState = rememberScrollState()
    val isFavorite = uiExtras.currentVideoEntity?.isFavourite == true
    val isAbActive = playbackState.abRepeatStartMs != null
    val isTimerActive = uiExtras.sleepTimerRemainingMin != null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Row 1: Audio track, Equalizer, Cast
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            PlayitCircleTile(
                label = "Audio track",
                active = false,
                onClick = { viewModel.openSheet(PlayerSheetType.AUDIO) },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(21.dp))
            }
            PlayitCircleTile(
                label = "Equalizer",
                active = playbackState.eqPreset.name != "FLAT" || playbackState.bassBoostStrength > 0,
                onClick = { viewModel.openSheet(PlayerSheetType.EQUALIZER) },
                modifier = Modifier.weight(1f)
            ) { tint ->
                Icon(Icons.Rounded.Tune, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
            }
            PlayitCircleTile(
                label = "Cast",
                active = false,
                onClick = { viewModel.openSheet(PlayerSheetType.CAST) },
                modifier = Modifier.weight(1f)
            ) { tint ->
                Icon(Icons.Rounded.Cast, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            }
        }

        // Row 2: Share, Cut, Favorite
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            PlayitCircleTile(
                label = "Share",
                active = false,
                onClick = { viewModel.shareCurrentVideo(context) },
                modifier = Modifier.weight(1f)
            ) { tint ->
                Icon(Icons.Rounded.Share, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            }
            PlayitCircleTile(
                label = "Cut",
                active = false,
                onClick = { viewModel.openSheet(PlayerSheetType.CUT_CLIP) },
                modifier = Modifier.weight(1f)
            ) { tint ->
                Icon(Icons.Rounded.Videocam, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
            }
            PlayitCircleTile(
                label = "Favorite",
                active = isFavorite,
                onClick = { viewModel.toggleFavorite() },
                modifier = Modifier.weight(1f)
            ) { tint ->
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(21.dp)
                )
            }
        }

        // Row 3: Bookmark, VR, Empty spacer
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            PlayitCircleTile(
                label = "Bookmark",
                active = uiExtras.bookmarks.isNotEmpty(),
                onClick = { viewModel.openSheet(PlayerSheetType.BOOKMARKS) },
                modifier = Modifier.weight(1f)
            ) { tint ->
                Icon(
                    imageVector = if (uiExtras.bookmarks.isNotEmpty()) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(20.dp)
                )
            }
            PlayitCircleTile(
                label = "VR",
                active = playbackState.isVrMode,
                onClick = {
                    viewModel.toggleVrMode()
                    onDismiss()
                },
                modifier = Modifier.weight(1f)
            ) { tint ->
                Vr360Glyph(tint = tint, modifier = Modifier.size(24.dp))
            }
            Spacer(modifier = Modifier.weight(1f))
        }

        HorizontalDivider(color = PlayitDivider)

        // Play settings
        Text("Play settings", color = PlayitSectionTitle, fontSize = 14.sp)

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val abLabel = when {
                playbackState.abRepeatStartMs != null && playbackState.abRepeatEndMs != null -> "A-B Loop"
                playbackState.abRepeatStartMs != null -> "Set B"
                else -> "AB Repeat"
            }
            PlayitCircleTile(
                label = abLabel,
                active = isAbActive,
                onClick = { viewModel.onAbRepeatAction() },
                modifier = Modifier.weight(1f)
            ) { tint ->
                AbRepeatGlyph(tint = tint, modifier = Modifier.size(24.dp))
            }
            PlayitCircleTile(
                label = "Night mode",
                active = playbackState.isNightMode,
                onClick = { viewModel.toggleNightMode() },
                modifier = Modifier.weight(1f)
            ) { tint ->
                NightModeGlyph(tint = tint, modifier = Modifier.size(22.dp))
            }
            PlayitCircleTile(
                label = "Mirror mode",
                active = playbackState.isMirrored,
                onClick = { viewModel.toggleMirrorMode() },
                modifier = Modifier.weight(1f)
            ) { tint ->
                MirrorModeGlyph(tint = tint, modifier = Modifier.size(22.dp))
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            PlayitCircleTile(
                label = uiExtras.sleepTimerRemainingMin?.let { "${it}m" } ?: "Timer",
                active = isTimerActive,
                onClick = { viewModel.openSheet(PlayerSheetType.TIMER) },
                modifier = Modifier.weight(1f)
            ) { tint ->
                Icon(Icons.Rounded.Timer, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
            }
            Spacer(modifier = Modifier.weight(1f))
            Spacer(modifier = Modifier.weight(1f))
        }

        // Loop 4-segment emerald capsule
        Text("Loop", color = PlayitSectionTitle, fontSize = 14.sp)
        val loopModes = listOf(
            EndOfVideoAction.SHUFFLE,
            EndOfVideoAction.REPEAT_ONE,
            EndOfVideoAction.REPEAT_ALL,
            EndOfVideoAction.STOP
        )
        val normalizedAction = when (prefs.endOfVideoAction) {
            EndOfVideoAction.SHUFFLE -> EndOfVideoAction.SHUFFLE
            EndOfVideoAction.REPEAT_ONE -> EndOfVideoAction.REPEAT_ONE
            EndOfVideoAction.STOP -> EndOfVideoAction.STOP
            else -> EndOfVideoAction.REPEAT_ALL
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(50))
                .background(PlayitCapsuleBg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            loopModes.forEach { mode ->
                val selected = normalizedAction == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) PlayitEmerald else Color.Transparent)
                        .clickable { viewModel.setEndOfVideoAction(mode) },
                    contentAlignment = Alignment.Center
                ) {
                    LoopModeGlyph(mode = mode, tint = Color.White, modifier = Modifier.size(22.dp))
                }
            }
        }

        // Brightness slider
        Text("Brightness", color = PlayitSectionTitle, fontSize = 14.sp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SunGlyph(tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(16.dp), rayCount = 8)
            Slider(
                value = sliderBrightness,
                onValueChange = { next ->
                    sliderBrightness = onSetWindowBrightness(next.coerceIn(0.01f, 1f))
                },
                valueRange = 0.01f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = PlayitEmerald,
                    inactiveTrackColor = Color.White.copy(alpha = 0.65f)
                ),
                modifier = Modifier.weight(1f)
            )
            SunGlyph(tint = Color.White, modifier = Modifier.size(22.dp), rayCount = 8)
        }

        // Decoder inline toggle
        Text("Decoder", color = PlayitSectionTitle, fontSize = 14.sp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val hwActive = playbackState.decoderMode == DecoderMode.HARDWARE ||
                (playbackState.decoderMode == DecoderMode.AUTO && playbackState.stats.isHardwareDecoder != false)
            val swActive = playbackState.decoderMode == DecoderMode.SOFTWARE ||
                (playbackState.decoderMode == DecoderMode.AUTO && playbackState.stats.isHardwareDecoder == false)

            Text(
                text = "HW Decoder",
                color = if (hwActive) PlayitEmerald else Color.White.copy(alpha = 0.88f),
                fontSize = 15.sp,
                fontWeight = if (hwActive) FontWeight.Medium else FontWeight.Normal,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { viewModel.setDecoderMode(DecoderMode.HARDWARE) }
                    .padding(vertical = 4.dp)
            )
            Text(
                text = "SW Decoder",
                color = if (swActive) PlayitEmerald else Color.White.copy(alpha = 0.88f),
                fontSize = 15.sp,
                fontWeight = if (swActive) FontWeight.Medium else FontWeight.Normal,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { viewModel.setDecoderMode(DecoderMode.SOFTWARE) }
                    .padding(vertical = 4.dp)
            )
        }

        HorizontalDivider(color = PlayitDivider)

        // More section
        Text("More", color = PlayitSectionTitle, fontSize = 14.sp)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            PlayitCircleTile(
                label = "Edit player",
                active = false,
                onClick = { viewModel.openSheet(PlayerSheetType.EDIT_PLAYER) },
                modifier = Modifier.weight(1f)
            ) { tint ->
                Icon(Icons.Rounded.Edit, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            }
            PlayitCircleTile(
                label = "Tutorials",
                active = false,
                onClick = { viewModel.openSheet(PlayerSheetType.TUTORIALS) },
                modifier = Modifier.weight(1f)
            ) { tint ->
                OpenBookGlyph(tint = tint, modifier = Modifier.size(21.dp))
            }
            PlayitCircleTile(
                label = "File info",
                active = false,
                onClick = { viewModel.openSheet(PlayerSheetType.INFO) },
                modifier = Modifier.weight(1f)
            ) { tint ->
                Icon(Icons.Rounded.Info, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            PlayitCircleTile(
                label = "Feedback",
                active = false,
                onClick = { viewModel.openSheet(PlayerSheetType.FEEDBACK) },
                modifier = Modifier.weight(1f)
            ) { tint ->
                Icon(Icons.Rounded.Feedback, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.weight(1f))
            Spacer(modifier = Modifier.weight(1f))
        }

        Spacer(Modifier.height(12.dp))
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun PlayitSubtitleDrawerContent(
    playbackState: PskPlaybackState,
    uiExtras: PlayerUiExtras,
    prefs: PskUserPreferences,
    viewModel: PlayerViewModel,
    onClose: () -> Unit
) {
    val safPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) viewModel.importExternalSubtitle(uri)
    }
    var showTranslationInfo by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 14.dp)
    ) {
        // Header: < Subtitle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClose)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                contentDescription = "Back",
                tint = Color.White,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Subtitle",
                color = Color.White,
                fontSize = 19.sp,
                fontWeight = FontWeight.Medium
            )
        }

        // None row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { viewModel.selectSubtitleTrack(null) }
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "None",
                color = if (!playbackState.subtitlesEnabled) Color.White else Color.White.copy(alpha = 0.72f),
                fontSize = 16.sp
            )
            if (!playbackState.subtitlesEnabled) {
                Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = PlayitEmerald, modifier = Modifier.size(20.dp))
            }
        }

        // Available embedded or imported subtitle tracks
        playbackState.subtitleTracks.forEach { track ->
            HorizontalDivider(color = PlayitDivider)
            val active = track.isSelected && playbackState.subtitlesEnabled
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.selectSubtitleTrack(track) }
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.label,
                        color = if (active) PlayitEmerald else Color.White,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    track.language?.let { lang ->
                        Text(lang.uppercase(Locale.US), color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
                    }
                }
                if (active) {
                    Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = PlayitEmerald, modifier = Modifier.size(20.dp))
                }
            }
        }

        HorizontalDivider(color = PlayitDivider)

        // Select files
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { safPicker.launch(arrayOf("*/*")) }
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Select files", color = Color.White, fontSize = 16.sp)
        }

        HorizontalDivider(color = PlayitDivider)

        // AI subtitle translation (?)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    val srt = uiExtras.localSubtitles.firstOrNull { it.format.equals("SRT", ignoreCase = true) }
                    if (srt != null) {
                        viewModel.translateExternalSubtitle(srt, prefs.subtitleDefaultLang)
                    } else {
                        showTranslationInfo = true
                    }
                }
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "AI subtitle translation",
                color = Color.White.copy(alpha = 0.45f),
                fontSize = 16.sp
            )
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.28f))
                    .clickable { showTranslationInfo = true },
                contentAlignment = Alignment.Center
            ) {
                Text("?", color = Color(0xFF161719), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (uiExtras.subtitleTranslating) {
            LinearProgressIndicator(
                color = PlayitEmerald,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
            )
        }
        uiExtras.subtitleTranslationStatus?.let { status ->
            Text(
                text = status,
                color = PlayitEmerald,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
        }

        HorizontalDivider(color = PlayitDivider)

        // Online subtitles
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { viewModel.openSheet(PlayerSheetType.ONLINE_SUBTITLES) }
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Online subtitles", color = Color.White, fontSize = 16.sp)
        }

        // Quick sync & style link when subtitles are enabled
        if (playbackState.subtitlesEnabled) {
            HorizontalDivider(color = PlayitDivider)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Sync: ${Formatters.formatSignedDelay(playbackState.subtitleDelayMs)} • Size: ${prefs.subtitleFontSizeSp.toInt()}sp",
                    color = PlayitSectionTitle,
                    fontSize = 12.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(-100L to "-0.1s", 0L to "Reset", 100L to "+0.1s").forEach { (delta, lbl) ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.White.copy(alpha = 0.1f))
                                .clickable {
                                    viewModel.setSubtitleDelayMs(if (delta == 0L) 0L else playbackState.subtitleDelayMs + delta)
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(lbl, color = Color.White, fontSize = 12.sp)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(PlayitEmerald.copy(alpha = 0.2f))
                            .clickable { viewModel.openSheet(PlayerSheetType.SUBTITLES) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("Style...", color = PlayitEmerald, fontSize = 12.sp)
                    }
                }
            }
        }
    }

    if (showTranslationInfo) {
        AlertDialog(
            onDismissRequest = { showTranslationInfo = false },
            title = { Text("Free Offline / LibreTranslate Subtitle Translation") },
            text = {
                Text(
                    "Import an .srt file via \"Select files\" or download one via \"Online subtitles\", then tap \"AI subtitle translation\" to translate lines to your preferred language using your configured free self-hosted LibreTranslate endpoint. Original files remain untouched."
                )
            },
            confirmButton = {
                TextButton(onClick = { showTranslationInfo = false }) { Text("Got it") }
            }
        )
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun OnlineSubtitlesPlayitDialog(
    playbackState: PskPlaybackState,
    uiExtras: PlayerUiExtras,
    prefs: PskUserPreferences,
    viewModel: PlayerViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var query by remember(playbackState.currentItem?.title) {
        mutableStateOf(playbackState.currentItem?.title.orEmpty())
    }
    var selectedLang by remember(prefs.subtitleDefaultLang) {
        mutableStateOf(prefs.subtitleDefaultLang.ifBlank { "en" })
    }
    var langMenuExpanded by remember { mutableStateOf(false) }
    var showApiKeyPrompt by remember(prefs.openSubtitlesApiKey) {
        mutableStateOf(prefs.openSubtitlesApiKey.isBlank())
    }
    var apiKeyDraft by remember(prefs.openSubtitlesApiKey) {
        mutableStateOf(prefs.openSubtitlesApiKey)
    }

    val remaining = viewModel.remainingOnlineSubtitleDownloads()
    val langLabel = PlayitSubtitleLanguages.firstOrNull { it.first == selectedLang }?.second ?: "English"

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color(0xEE1E2022),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .widthIn(max = 460.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Online subtitles",
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                }

                // Search subtitle from: opensubtitles.com
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Search subtitle from:", color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp)
                    Text(
                        text = "opensubtitles.com",
                        color = PlayitEmerald,
                        fontSize = 15.sp,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier.clickable {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.opensubtitles.com")))
                            }
                        }
                    )
                }

                // Remaining downloads ⚠️ + count
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Remaining downloads", color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp)
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = "Daily free quota notice",
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = remaining.toString(),
                        color = PlayitEmerald,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                // Language: English >
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Language:", color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp)
                    Box {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { langMenuExpanded = true }
                        ) {
                            Text(langLabel, color = PlayitEmerald, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = PlayitEmerald,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = langMenuExpanded,
                            onDismissRequest = { langMenuExpanded = false }
                        ) {
                            PlayitSubtitleLanguages.forEach { (code, name) ->
                                DropdownMenuItem(
                                    text = { Text(name) },
                                    onClick = {
                                        selectedLang = code
                                        langMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Search query underline input with × clear circle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp),
                            cursorBrush = SolidColor(PlayitEmerald),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.5.dp)
                                .background(PlayitEmerald)
                        )
                    }
                    if (query.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.45f))
                                .clickable { query = "" },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = Color(0xFF1E2022), modifier = Modifier.size(14.dp))
                        }
                    }
                }

                if (showApiKeyPrompt) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Free OpenSubtitles API Key", color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
                            BasicTextField(
                                value = apiKeyDraft,
                                onValueChange = { apiKeyDraft = it },
                                singleLine = true,
                                textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                                cursorBrush = SolidColor(PlayitEmerald),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        TextButton(onClick = {
                            viewModel.saveOpenSubtitlesApiKey(apiKeyDraft)
                            showApiKeyPrompt = false
                        }) {
                            Text("Save", color = PlayitEmerald, fontSize = 13.sp)
                        }
                    }
                }

                if (uiExtras.onlineSubtitleSearching) {
                    LinearProgressIndicator(color = PlayitEmerald, modifier = Modifier.fillMaxWidth())
                }

                uiExtras.onlineSubtitleStatus?.let { msg ->
                    Text(msg, color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
                }

                if (uiExtras.onlineSubtitleResults.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 170.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(uiExtras.onlineSubtitleResults, key = { it.fileId }) { res ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.White.copy(alpha = 0.06f))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(res.releaseName, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${res.format} • ${res.downloadCount} downloads", color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp)
                                }
                                Button(
                                    onClick = { viewModel.downloadAndApplyOnlineSubtitle(res) },
                                    enabled = remaining > 0,
                                    colors = ButtonDefaults.buttonColors(containerColor = PlayitEmerald, contentColor = Color.Black)
                                ) {
                                    Text("Apply", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                // Cancel / Search right aligned
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = Color.White, fontSize = 16.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    TextButton(
                        onClick = {
                            if (apiKeyDraft.isNotBlank() && apiKeyDraft != prefs.openSubtitlesApiKey) {
                                viewModel.saveOpenSubtitlesApiKey(apiKeyDraft)
                            }
                            viewModel.searchOnlineSubtitles(query, selectedLang)
                        },
                        enabled = !uiExtras.onlineSubtitleSearching && query.isNotBlank()
                    ) {
                        Text("Search", color = PlayitEmerald, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayitCircleTile(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable (Color) -> Unit
) {
    val tint = if (active) PlayitEmerald else Color.White.copy(alpha = 0.92f)
    val borderColor = if (active) PlayitEmerald else Color.White.copy(alpha = 0.45f)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .border(1.2.dp, borderColor, CircleShape)
                .background(if (active) PlayitEmerald.copy(alpha = 0.14f) else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            icon(tint)
        }
        Text(
            text = label,
            color = if (active) PlayitEmerald else Color.White.copy(alpha = 0.88f),
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun Vr360Glyph(tint: Color, modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = tint,
                startAngle = 15f,
                sweepAngle = 315f,
                useCenter = false,
                style = stroke
            )
        }
        Text("360", color = tint, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun AbRepeatGlyph(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val s = 1.8.dp.toPx()
        // Top arrow ->
        drawLine(tint, Offset(w * 0.2f, h * 0.34f), Offset(w * 0.8f, h * 0.34f), strokeWidth = s, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.68f, h * 0.22f), Offset(w * 0.8f, h * 0.34f), strokeWidth = s, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.68f, h * 0.46f), Offset(w * 0.8f, h * 0.34f), strokeWidth = s, cap = StrokeCap.Round)
        // Bottom arrow <-
        drawLine(tint, Offset(w * 0.2f, h * 0.68f), Offset(w * 0.8f, h * 0.68f), strokeWidth = s, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.32f, h * 0.56f), Offset(w * 0.2f, h * 0.68f), strokeWidth = s, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.32f, h * 0.80f), Offset(w * 0.2f, h * 0.68f), strokeWidth = s, cap = StrokeCap.Round)
    }
}

@Composable
private fun NightModeGlyph(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.60f, h * 0.14f)
            cubicTo(w * 0.24f, h * 0.18f, w * 0.16f, h * 0.72f, w * 0.58f, h * 0.86f)
            cubicTo(w * 0.36f, h * 0.72f, w * 0.38f, h * 0.30f, w * 0.60f, h * 0.14f)
            close()
        }
        drawPath(path, color = tint, style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round))
        drawCircle(tint, radius = 1.4.dp.toPx(), center = Offset(w * 0.74f, h * 0.30f))
        drawCircle(tint, radius = 1.1.dp.toPx(), center = Offset(w * 0.82f, h * 0.52f))
    }
}

@Composable
private fun MirrorModeGlyph(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val s = 1.6.dp.toPx()
        // Center mirror axis
        drawLine(tint, Offset(w * 0.5f, h * 0.14f), Offset(w * 0.5f, h * 0.86f), strokeWidth = s, cap = StrokeCap.Round)
        // Left trapezoid
        val left = Path().apply {
            moveTo(w * 0.16f, h * 0.26f)
            lineTo(w * 0.38f, h * 0.34f)
            lineTo(w * 0.38f, h * 0.66f)
            lineTo(w * 0.16f, h * 0.74f)
            close()
        }
        drawPath(left, color = tint, style = Stroke(width = s, join = StrokeJoin.Round))
        // Right mirrored trapezoid
        val right = Path().apply {
            moveTo(w * 0.84f, h * 0.26f)
            lineTo(w * 0.62f, h * 0.34f)
            lineTo(w * 0.62f, h * 0.66f)
            lineTo(w * 0.84f, h * 0.74f)
            close()
        }
        drawPath(right, color = tint, style = Stroke(width = s, join = StrokeJoin.Round))
    }
}

@Composable
private fun SunGlyph(tint: Color, modifier: Modifier = Modifier, rayCount: Int = 8) {
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension * 0.24f
        val rayInner = size.minDimension * 0.34f
        val rayOuter = size.minDimension * 0.47f
        val s = 1.4.dp.toPx()
        drawCircle(tint, radius = r, center = Offset(cx, cy), style = Stroke(width = s))
        for (i in 0 until rayCount) {
            val angle = (2.0 * Math.PI * i) / rayCount
            val cosA = cos(angle).toFloat()
            val sinA = sin(angle).toFloat()
            drawLine(
                tint,
                Offset(cx + cosA * rayInner, cy + sinA * rayInner),
                Offset(cx + cosA * rayOuter, cy + sinA * rayOuter),
                strokeWidth = s,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun OpenBookGlyph(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val s = 1.6.dp.toPx()
        val path = Path().apply {
            moveTo(w * 0.5f, h * 0.28f)
            lineTo(w * 0.14f, h * 0.20f)
            lineTo(w * 0.14f, h * 0.76f)
            lineTo(w * 0.5f, h * 0.84f)
            lineTo(w * 0.86f, h * 0.76f)
            lineTo(w * 0.86f, h * 0.20f)
            close()
        }
        drawPath(path, color = tint, style = Stroke(width = s, join = StrokeJoin.Round))
        drawLine(tint, Offset(w * 0.5f, h * 0.28f), Offset(w * 0.5f, h * 0.84f), strokeWidth = s)
    }
}

@Composable
private fun LoopModeGlyph(mode: EndOfVideoAction, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val s = 1.8.dp.toPx()
        when (mode) {
            EndOfVideoAction.SHUFFLE -> {
                drawLine(tint, Offset(w * 0.16f, h * 0.30f), Offset(w * 0.82f, h * 0.70f), strokeWidth = s, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.16f, h * 0.70f), Offset(w * 0.82f, h * 0.30f), strokeWidth = s, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.70f, h * 0.24f), Offset(w * 0.84f, h * 0.30f), strokeWidth = s, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.70f, h * 0.76f), Offset(w * 0.84f, h * 0.70f), strokeWidth = s, cap = StrokeCap.Round)
            }
            EndOfVideoAction.REPEAT_ONE -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.16f, h * 0.26f),
                    size = Size(w * 0.68f, h * 0.48f),
                    cornerRadius = CornerRadius(4.dp.toPx()),
                    style = Stroke(width = s)
                )
                drawLine(tint, Offset(w * 0.5f, h * 0.38f), Offset(w * 0.5f, h * 0.62f), strokeWidth = s, cap = StrokeCap.Round)
            }
            EndOfVideoAction.REPEAT_ALL -> {
                drawLine(tint, Offset(w * 0.18f, h * 0.30f), Offset(w * 0.54f, h * 0.30f), strokeWidth = s, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.18f, h * 0.50f), Offset(w * 0.54f, h * 0.50f), strokeWidth = s, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.18f, h * 0.70f), Offset(w * 0.54f, h * 0.70f), strokeWidth = s, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.74f, h * 0.26f), Offset(w * 0.74f, h * 0.74f), strokeWidth = s, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.64f, h * 0.62f), Offset(w * 0.74f, h * 0.74f), strokeWidth = s, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.84f, h * 0.62f), Offset(w * 0.74f, h * 0.74f), strokeWidth = s, cap = StrokeCap.Round)
            }
            else -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.18f, h * 0.28f),
                    size = Size(w * 0.64f, h * 0.44f),
                    cornerRadius = CornerRadius(4.dp.toPx()),
                    style = Stroke(width = s)
                )
                drawLine(tint, Offset(w * 0.18f, h * 0.78f), Offset(w * 0.82f, h * 0.22f), strokeWidth = s, cap = StrokeCap.Round)
            }
        }
    }
}

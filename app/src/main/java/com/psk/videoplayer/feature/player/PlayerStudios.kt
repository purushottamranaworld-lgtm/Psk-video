package com.psk.videoplayer.feature.player

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import com.psk.videoplayer.core.common.Formatters
import com.psk.videoplayer.core.database.entity.BookmarkEntity
import com.psk.videoplayer.core.datastore.AspectRatioMode
import com.psk.videoplayer.core.datastore.DecoderMode
import com.psk.videoplayer.core.datastore.HdrOutputMode
import com.psk.videoplayer.core.datastore.OrientationMode
import com.psk.videoplayer.core.datastore.PskUserPreferences
import com.psk.videoplayer.feature.casting.CastDeviceItem
import com.psk.videoplayer.playback.controller.PskPlaybackState
import com.psk.videoplayer.playback.engine.EqPresetOption
import java.util.Locale
import kotlin.math.roundToInt

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PlayerStudioModalHost(
    sheetType: PlayerSheetType,
    playbackState: PskPlaybackState,
    uiExtras: PlayerUiExtras,
    prefs: PskUserPreferences,
    castDevices: List<CastDeviceItem>,
    viewModel: PlayerViewModel,
    onApplyOrientation: (OrientationMode) -> Unit,
    onEnterPip: () -> Unit,
    onDismiss: () -> Unit
) {
    if (sheetType == PlayerSheetType.NONE ||
        sheetType == PlayerSheetType.DRAWER_MAIN ||
        sheetType == PlayerSheetType.DRAWER_SUBTITLE
    ) {
        return
    }

    if (sheetType == PlayerSheetType.ONLINE_SUBTITLES) {
        OnlineSubtitlesPlayitDialog(
            playbackState = playbackState,
            uiExtras = uiExtras,
            prefs = prefs,
            viewModel = viewModel,
            onDismiss = onDismiss
        )
        return
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        when (sheetType) {
            PlayerSheetType.SUBTITLES -> SubtitleStudioSheet(playbackState, uiExtras, prefs, viewModel)
            PlayerSheetType.AUDIO -> AudioStudioSheet(playbackState, viewModel)
            PlayerSheetType.EQUALIZER -> EqualizerStudioSheet(playbackState, viewModel)
            PlayerSheetType.CUT_CLIP -> CutClipStudioSheet(playbackState, uiExtras, viewModel)
            PlayerSheetType.TIMER -> SleepTimerStudioSheet(uiExtras, viewModel)
            PlayerSheetType.EDIT_PLAYER -> EditPlayerControlsSheet(uiExtras, prefs, viewModel)
            PlayerSheetType.TUTORIALS -> TutorialsStudioSheet()
            PlayerSheetType.FEEDBACK -> FeedbackStudioSheet(viewModel)
            PlayerSheetType.SPEED -> SpeedStudioSheet(playbackState, viewModel)
            PlayerSheetType.DISPLAY -> DisplayStudioSheet(playbackState, uiExtras, viewModel, onApplyOrientation)
            PlayerSheetType.HDR_QUALITY -> HdrQualityStudioSheet(playbackState, viewModel)
            PlayerSheetType.DECODER -> DecoderStudioSheet(playbackState, uiExtras, viewModel)
            PlayerSheetType.BOOKMARKS -> BookmarksStudioSheet(playbackState, uiExtras, viewModel)
            PlayerSheetType.CAST -> CastStudioSheet(castDevices, viewModel)
            PlayerSheetType.INFO -> VideoInfoStudioSheet(playbackState, uiExtras)
            PlayerSheetType.MORE -> MoreControlsSheet(
                uiExtras = uiExtras,
                prefs = prefs,
                viewModel = viewModel,
                onEnterPip = {
                    onDismiss()
                    onEnterPip()
                },
                onOpenSheet = { viewModel.openSheet(it) },
                onDismiss = onDismiss
            )
            PlayerSheetType.NONE,
            PlayerSheetType.DRAWER_MAIN,
            PlayerSheetType.DRAWER_SUBTITLE,
            PlayerSheetType.ONLINE_SUBTITLES -> Unit
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubtitleStudioSheet(
    state: PskPlaybackState,
    extras: PlayerUiExtras,
    prefs: PskUserPreferences,
    viewModel: PlayerViewModel
) {
    val safPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) viewModel.importExternalSubtitle(uri)
    }
    var searchQuery by remember(state.currentItem?.title) {
        mutableStateOf(state.currentItem?.title.orEmpty())
    }
    var selectedLang by remember { mutableStateOf(prefs.subtitleDefaultLang) }
    val langs = listOf("en", "hi", "es", "fr", "de", "ja", "ko", "zh", "ar", "pt", "ru", "bn", "ta", "te", "mr")

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Subtitle Studio", style = MaterialTheme.typography.titleLarge)
                OutlinedButton(onClick = { safPicker.launch(arrayOf("*/*")) }) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Import File")
                }
            }
        }

        item {
            ListItem(
                headlineContent = { Text("Disable Subtitles") },
                trailingContent = {
                    if (!state.subtitlesEnabled) Icon(Icons.Rounded.Check, contentDescription = "Selected")
                },
                modifier = Modifier.clickable { viewModel.selectSubtitleTrack(null) }
            )
        }

        items(state.subtitleTracks, key = { it.id }) { track ->
            ListItem(
                headlineContent = { Text(track.label) },
                supportingContent = { Text(listOfNotNull(track.language, track.codec).joinToString(" • ")) },
                trailingContent = {
                    if (track.isSelected && state.subtitlesEnabled) {
                        Icon(Icons.Rounded.Check, contentDescription = "Selected")
                    }
                },
                modifier = Modifier.clickable { viewModel.selectSubtitleTrack(track) }
            )
        }

        if (extras.localSubtitles.isNotEmpty()) {
            item {
                HorizontalDivider()
                Text("Imported & Saved Subtitle Files", style = MaterialTheme.typography.titleMedium)
                if (extras.subtitleTranslating) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
                }
                extras.subtitleTranslationStatus?.let { msg ->
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            items(extras.localSubtitles, key = { it.id }) { sub ->
                ListItem(
                    headlineContent = { Text(sub.displayName) },
                    supportingContent = { Text("${sub.format} • ${sub.sourceType}") },
                    trailingContent = {
                        Row {
                            if (sub.format.equals("SRT", ignoreCase = true)) {
                                IconButton(
                                    onClick = { viewModel.translateExternalSubtitle(sub, selectedLang) },
                                    enabled = !extras.subtitleTranslating
                                ) {
                                    Icon(Icons.Rounded.Translate, contentDescription = "Translate to ${selectedLang.uppercase(Locale.US)}")
                                }
                            }
                            IconButton(onClick = { viewModel.removeLocalSubtitle(sub) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Remove subtitle file")
                            }
                        }
                    }
                )
            }
        }

        item {
            HorizontalDivider()
            Text(
                "Synchronization (${Formatters.formatSignedDelay(state.subtitleDelayMs)})",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(-500L, -250L, -100L, 100L, 250L, 500L).forEach { delta ->
                    OutlinedButton(onClick = { viewModel.setSubtitleDelayMs(state.subtitleDelayMs + delta) }) {
                        Text(if (delta > 0) "+$delta" else "$delta")
                    }
                }
                TextButton(onClick = { viewModel.setSubtitleDelayMs(0L) }) {
                    Text("Reset")
                }
            }
        }

        item {
            HorizontalDivider()
            Text("Appearance", style = MaterialTheme.typography.titleMedium)
            Text("Font Size: ${prefs.subtitleFontSizeSp.toInt()} sp")
            Slider(
                value = prefs.subtitleFontSizeSp,
                onValueChange = { viewModel.updateSubtitleFontSize(it) },
                valueRange = 12f..34f
            )
            Text("Background Opacity: ${(prefs.subtitleBackgroundOpacity * 100).toInt()}%")
            Slider(
                value = prefs.subtitleBackgroundOpacity,
                onValueChange = { viewModel.updateSubtitleBgOpacity(it) },
                valueRange = 0f..1f
            )
            Text("Bottom Margin: ${prefs.subtitleVerticalMarginDp} dp")
            Slider(
                value = prefs.subtitleVerticalMarginDp.toFloat(),
                onValueChange = { viewModel.updateSubtitleMargin(it.toInt()) },
                valueRange = 8f..100f
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = prefs.subtitleBold,
                    onClick = { viewModel.updateSubtitleBold(!prefs.subtitleBold) },
                    label = { Text("Bold") }
                )
                FilterChip(
                    selected = prefs.subtitleItalic,
                    onClick = { viewModel.updateSubtitleItalic(!prefs.subtitleItalic) },
                    label = { Text("Italic") }
                )
                listOf("SANS", "SERIF", "MONO").forEach { fam ->
                    FilterChip(
                        selected = prefs.subtitleFontFamily == fam,
                        onClick = { viewModel.updateSubtitleFontFamily(fam) },
                        label = { Text(fam) }
                    )
                }
                listOf(
                    "White" to 0xFFFFFFFFL,
                    "Yellow" to 0xFFFFEB3BL,
                    "Cyan" to 0xFF00E5FFL
                ).forEach { (label, color) ->
                    FilterChip(
                        selected = prefs.subtitleTextColor == color,
                        onClick = { viewModel.updateSubtitleTextColor(color) },
                        label = { Text(label) }
                    )
                }
            }
        }

        item {
            HorizontalDivider()
            Text("Search Online Subtitles (OpenSubtitles)", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Title or release name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                langs.forEach { code ->
                    FilterChip(
                        selected = selectedLang == code,
                        onClick = { selectedLang = code },
                        label = { Text(code.uppercase(Locale.US)) }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = { viewModel.searchOnlineSubtitles(searchQuery, selectedLang) },
                enabled = !extras.onlineSubtitleSearching
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Search Subtitles")
            }
            if (extras.onlineSubtitleSearching) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            extras.onlineSubtitleStatus?.let { status ->
                Spacer(Modifier.height(6.dp))
                Text(status, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        items(extras.onlineSubtitleResults, key = { it.fileId }) { res ->
            ListItem(
                headlineContent = { Text(res.releaseName) },
                supportingContent = { Text("${res.language.uppercase(Locale.US)} • ${res.format} • ${res.downloadCount} downloads") },
                trailingContent = {
                    Button(onClick = { viewModel.downloadAndApplyOnlineSubtitle(res) }) {
                        Text("Apply")
                    }
                }
            )
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AudioStudioSheet(
    state: PskPlaybackState,
    viewModel: PlayerViewModel
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Audio Track Studio", style = MaterialTheme.typography.titleLarge)
        }
        item {
            ListItem(
                headlineContent = { Text("Disable Audio") },
                trailingContent = {
                    if (!state.audioEnabled) Icon(Icons.Rounded.Check, contentDescription = "Selected")
                },
                modifier = Modifier.clickable { viewModel.selectAudioTrack(null) }
            )
        }
        items(state.audioTracks, key = { it.id }) { track ->
            val details = listOfNotNull(
                track.language?.uppercase(Locale.US),
                track.codec,
                if (track.channelCount > 0) "${track.channelCount} ch" else null,
                if (track.sampleRateHz > 0) "${track.sampleRateHz} Hz" else null,
                if (track.isDefault) "Default" else null,
                if (track.isForced) "Forced" else null
            ).joinToString(" • ")
            ListItem(
                headlineContent = { Text(track.label) },
                supportingContent = { Text(details) },
                trailingContent = {
                    if (track.isSelected && state.audioEnabled) {
                        Icon(Icons.Rounded.Check, contentDescription = "Selected")
                    }
                },
                modifier = Modifier.clickable { viewModel.selectAudioTrack(track) }
            )
        }
        item {
            HorizontalDivider()
            Text(
                "Audio Sync Delay (${Formatters.formatSignedDelay(state.audioDelayMs)})",
                style = MaterialTheme.typography.titleMedium
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(-250L, -100L, 100L, 250L, 500L).forEach { d ->
                    OutlinedButton(onClick = { viewModel.setAudioDelayMs(state.audioDelayMs + d) }) {
                        Text(if (d > 0) "+$d" else "$d")
                    }
                }
                TextButton(onClick = { viewModel.setAudioDelayMs(0L) }) {
                    Text("Reset")
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Player Track Gain: ${(state.playerVolume * 100).toInt()}%")
            Slider(
                value = state.playerVolume,
                onValueChange = { viewModel.setPlayerVolume(it) },
                valueRange = 0f..1f
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val balLabel = when {
                    state.audioBalance < -0.05f -> "Left ${(-state.audioBalance * 100).toInt()}%"
                    state.audioBalance > 0.05f -> "Right ${(state.audioBalance * 100).toInt()}%"
                    else -> "Center"
                }
                Text("Stereo L/R Balance: $balLabel")
                TextButton(onClick = { viewModel.setAudioBalance(0f) }) { Text("Center") }
            }
            Slider(
                value = state.audioBalance,
                onValueChange = { viewModel.setAudioBalance(it) },
                valueRange = -1f..1f
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpeedStudioSheet(
    state: PskPlaybackState,
    viewModel: PlayerViewModel
) {
    val presets = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f, 4.0f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Playback Speed: ${String.format(Locale.US, "%.2fx", state.playbackSpeed)}", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { viewModel.setSpeed(1.0f) }) { Text("Reset 1.0x") }
        }
        Slider(
            value = state.playbackSpeed,
            onValueChange = { viewModel.setSpeed(it) },
            valueRange = 0.25f..4.0f
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            presets.forEach { spd ->
                FilterChip(
                    selected = kotlin.math.abs(state.playbackSpeed - spd) < 0.02f,
                    onClick = { viewModel.setSpeed(spd) },
                    label = { Text("${spd}x") }
                )
            }
        }
        Spacer(Modifier.height(18.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DisplayStudioSheet(
    state: PskPlaybackState,
    extras: PlayerUiExtras,
    viewModel: PlayerViewModel,
    onApplyOrientation: (OrientationMode) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Display & Aspect Ratio", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = {
                viewModel.setAspectRatio(AspectRatioMode.FIT)
                viewModel.resetZoom()
            }) { Text("Reset") }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AspectRatioMode.entries.forEach { mode ->
                FilterChip(
                    selected = state.aspectRatioMode == mode,
                    onClick = { viewModel.setAspectRatio(mode) },
                    label = { Text(mode.name.replace("RATIO_", "").replace("_", ":")) }
                )
            }
        }
        Text("Zoom: ${String.format(Locale.US, "%.2fx", state.zoomScale)}")
        Slider(
            value = state.zoomScale,
            onValueChange = { viewModel.setZoomAndPan(it, state.panX, state.panY) },
            valueRange = 1.0f..4.0f
        )
        HorizontalDivider()
        Text("Screen Orientation", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OrientationMode.entries.forEach { mode ->
                FilterChip(
                    selected = extras.orientationMode == mode,
                    onClick = {
                        viewModel.setOrientationMode(mode)
                        onApplyOrientation(mode)
                    },
                    label = { Text(mode.name.replace("_", " ")) }
                )
            }
        }
        Spacer(Modifier.height(18.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HdrQualityStudioSheet(
    state: PskPlaybackState,
    viewModel: PlayerViewModel
) {
    val hdr = state.hdrAssessment
    val stats = state.stats
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("HDR & Video Quality", style = MaterialTheme.typography.titleLarge)
        if (hdr != null) {
            Text("Detected Format: ${hdr.contentFormat.name}", style = MaterialTheme.typography.titleMedium)
            Text("Tone-Mapping Status: ${hdr.toneMappingStatus.name}", style = MaterialTheme.typography.labelLarge)
            Text(hdr.explanation, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "Display HDR: HDR10=${hdr.displayCapabilities.supportsHdr10}, HDR10+=${hdr.displayCapabilities.supportsHdr10Plus}, HLG=${hdr.displayCapabilities.supportsHlg}, DV=${hdr.displayCapabilities.supportsDolbyVision}",
                style = MaterialTheme.typography.labelMedium
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HdrOutputMode.entries.forEach { mode ->
                FilterChip(
                    selected = state.hdrOutputMode == mode,
                    onClick = { viewModel.setHdrOutputMode(mode) },
                    label = { Text(mode.name.replace("_", " ")) }
                )
            }
        }
        if (state.videoQualityOptions.isNotEmpty()) {
            HorizontalDivider()
            Text("Stream Quality Variants", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.videoQualityOptions.none { it.isSelected },
                    onClick = { viewModel.selectVideoQuality(null) },
                    label = { Text("Auto") }
                )
                state.videoQualityOptions.forEach { opt ->
                    FilterChip(
                        selected = opt.isSelected,
                        onClick = { viewModel.selectVideoQuality(opt) },
                        label = { Text(opt.label) }
                    )
                }
            }
        }
        HorizontalDivider()
        Text("Technical Stream Telemetry", style = MaterialTheme.typography.titleMedium)
        Text(
            "Resolution: ${stats.width}x${stats.height} | FPS: ${if (stats.frameRate > 0f) stats.frameRate else "Unknown"} | Bitrate: ${Formatters.bitrateLabel(stats.bitrateBps) ?: "Unknown"}",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            "Codec: ${stats.videoCodec ?: "Unknown"} | Color: ${stats.colorPrimaries ?: "Unknown"} / ${stats.colorTransfer ?: "Unknown"} | Bit depth: ${stats.bitDepth?.let { "${it}-bit" } ?: "Unknown"}",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(18.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DecoderStudioSheet(
    state: PskPlaybackState,
    extras: PlayerUiExtras,
    viewModel: PlayerViewModel
) {
    val stats = state.stats
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Decoder Studio", style = MaterialTheme.typography.titleLarge)
            Text(
                "Active Decoder: ${stats.decoderName ?: "Initializing"} (${when (stats.isHardwareDecoder) { true -> "Hardware"; false -> "Software"; null -> "Pending" }})",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                "Requested: ${state.decoderMode.name} • Effective: ${stats.effectiveDecoderMode.name}${if (stats.decoderFallbackUsed) " (Fallback)" else ""}",
                style = MaterialTheme.typography.labelLarge
            )
            stats.decoderSelectionExplanation?.let { explanation ->
                Text(
                    explanation,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Text(
                "Surface: ${stats.surfaceType} • Dropped Frames: ${stats.droppedFrames}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DecoderMode.entries.forEach { mode ->
                    FilterChip(
                        selected = state.decoderMode == mode,
                        onClick = { viewModel.setDecoderMode(mode) },
                        label = { Text(mode.name) }
                    )
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            Text("Device MediaCodec Video Decoders (${extras.availableDecoders.size})", style = MaterialTheme.typography.titleMedium)
        }
        items(extras.availableDecoders, key = { it.name }) { dec ->
            ListItem(
                headlineContent = { Text(dec.name) },
                supportingContent = {
                    val kind = if (dec.isHardwareAccelerated) "Hardware" else "Software"
                    Text("$kind • ${dec.mimeTypes.joinToString(", ")}")
                }
            )
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BookmarksStudioSheet(
    state: PskPlaybackState,
    extras: PlayerUiExtras,
    viewModel: PlayerViewModel
) {
    val clipboard = LocalClipboardManager.current
    var label by remember { mutableStateOf("") }
    var editingBookmark by remember { mutableStateOf<BookmarkEntity?>(null) }
    var copiedNotice by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Bookmarks & Chapter Markers", style = MaterialTheme.typography.titleLarge)
                if (extras.bookmarks.isNotEmpty()) {
                    OutlinedButton(onClick = {
                        clipboard.setText(AnnotatedString(viewModel.buildBookmarksExportText()))
                        copiedNotice = true
                    }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(if (copiedNotice) "Copied" else "Export")
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Label at ${Formatters.formatDuration(state.positionMs)}") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    viewModel.addBookmarkAtCurrentPosition(label.ifBlank { "Bookmark" })
                    label = ""
                }) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add bookmark")
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Intro / Outro Skip Markers", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val introEnd = extras.videoPreference?.introEndMs
                val outroStart = extras.videoPreference?.outroStartMs
                OutlinedButton(onClick = { viewModel.setIntroEndMarker(state.positionMs) }) {
                    Text(if (introEnd != null) "Intro End: ${Formatters.formatDuration(introEnd)}" else "Mark Intro End Here")
                }
                if (introEnd != null) {
                    TextButton(onClick = { viewModel.setIntroEndMarker(null) }) { Text("Clear Intro") }
                }
                OutlinedButton(onClick = { viewModel.setOutroStartMarker(state.positionMs) }) {
                    Text(if (outroStart != null) "Outro Start: ${Formatters.formatDuration(outroStart)}" else "Mark Outro Start Here")
                }
                if (outroStart != null) {
                    TextButton(onClick = { viewModel.setOutroStartMarker(null) }) { Text("Clear Outro") }
                }
            }
            HorizontalDivider(modifier = Modifier.padding(top = 6.dp))
        }
        items(extras.bookmarks, key = { it.id }) { bm ->
            ListItem(
                headlineContent = { Text(bm.label) },
                supportingContent = {
                    val note = if (bm.description.isNotBlank()) " • ${bm.description}" else ""
                    Text("${Formatters.formatDuration(bm.timestampMs)}$note")
                },
                trailingContent = {
                    Row {
                        IconButton(onClick = { editingBookmark = bm }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit bookmark")
                        }
                        IconButton(onClick = { viewModel.deleteBookmark(bm.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete bookmark")
                        }
                    }
                },
                modifier = Modifier.clickable { viewModel.seekTo(bm.timestampMs) }
            )
        }
        item { Spacer(Modifier.height(20.dp)) }
    }

    editingBookmark?.let { bm ->
        var editLabel by remember(bm.id) { mutableStateOf(bm.label) }
        var editDesc by remember(bm.id) { mutableStateOf(bm.description) }
        var editSec by remember(bm.id) { mutableStateOf((bm.timestampMs / 1000L).toString()) }
        AlertDialog(
            onDismissRequest = { editingBookmark = null },
            title = { Text("Edit Bookmark") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = editLabel, onValueChange = { editLabel = it }, label = { Text("Label") }, singleLine = true)
                    OutlinedTextField(value = editDesc, onValueChange = { editDesc = it }, label = { Text("Notes (optional)") })
                    OutlinedTextField(
                        value = editSec,
                        onValueChange = { editSec = it.filter(Char::isDigit) },
                        label = { Text("Timestamp (seconds)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val ts = (editSec.toLongOrNull() ?: (bm.timestampMs / 1000L)) * 1000L
                    viewModel.updateBookmark(bm.id, editLabel, editDesc, ts)
                    editingBookmark = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingBookmark = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun CastStudioSheet(
    devices: List<CastDeviceItem>,
    viewModel: PlayerViewModel
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Cast & External Display", style = MaterialTheme.typography.titleLarge)
        Text(
            "Receiver codec support depends on the target display or protocol. MediaRouter discovers compatible routes on your network.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (devices.isEmpty()) {
            Text("No compatible external displays or wireless MediaRouter receivers detected right now.")
        } else {
            devices.forEach { dev ->
                ListItem(
                    leadingContent = { Icon(Icons.Rounded.Cast, contentDescription = null) },
                    headlineContent = { Text(dev.name) },
                    supportingContent = { Text(dev.description) },
                    trailingContent = {
                        if (dev.isConnected) {
                            OutlinedButton(onClick = { viewModel.disconnectCast() }) { Text("Disconnect") }
                        } else {
                            Button(onClick = { viewModel.selectCastDevice(dev.id) }) { Text("Connect") }
                        }
                    }
                )
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun VideoInfoStudioSheet(
    state: PskPlaybackState,
    extras: PlayerUiExtras
) {
    val item = state.currentItem
    val entity = extras.currentVideoEntity
    val stats = state.stats
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("Media Information", style = MaterialTheme.typography.titleLarge)
        Text("Title: ${item?.title ?: "Unknown"}")
        Text("Location: ${entity?.relativePath?.ifBlank { item?.subtitle } ?: item?.uri ?: "Unknown"}")
        Text("Size: ${entity?.let { Formatters.formatFileSize(it.fileSizeBytes) } ?: "Stream"}")
        Text("Duration: ${Formatters.formatDuration(state.durationMs)}")
        Text("Container: ${entity?.container ?: "Stream"}")
        Text("Resolution: ${stats.width}x${stats.height}")
        Text("Frame Rate: ${if (stats.frameRate > 0f) "${stats.frameRate} fps" else "Unknown"}")
        Text("Video Codec: ${stats.videoCodec ?: "Unknown"}")
        Text("Decoder: ${stats.decoderName ?: "Unknown"}")
        Text("Audio Tracks: ${state.audioTracks.size} | Subtitle Tracks: ${state.subtitleTracks.size}")
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun MoreControlsSheet(
    uiExtras: PlayerUiExtras,
    prefs: PskUserPreferences,
    viewModel: PlayerViewModel,
    onEnterPip: () -> Unit,
    onOpenSheet: (PlayerSheetType) -> Unit,
    onDismiss: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        item {
            Text("More Player Controls", style = MaterialTheme.typography.titleLarge)
            ListItem(
                headlineContent = { Text("Picture-in-Picture (Android PiP)") },
                modifier = Modifier.clickable(onClick = onEnterPip)
            )
            ListItem(
                headlineContent = { Text("In-App Floating Window") },
                modifier = Modifier.clickable {
                    viewModel.enableFloatingPlayer()
                    onDismiss()
                }
            )
            ListItem(
                headlineContent = { Text("HDR & Video Quality Studio") },
                modifier = Modifier.clickable { onOpenSheet(PlayerSheetType.HDR_QUALITY) }
            )
            ListItem(
                headlineContent = { Text("Decoder Studio") },
                modifier = Modifier.clickable { onOpenSheet(PlayerSheetType.DECODER) }
            )
            ListItem(
                headlineContent = { Text("Bookmarks & Intro/Outro Markers") },
                modifier = Modifier.clickable { onOpenSheet(PlayerSheetType.BOOKMARKS) }
            )
            ListItem(
                headlineContent = { Text("Cast & External Display") },
                modifier = Modifier.clickable { onOpenSheet(PlayerSheetType.CAST) }
            )
            ListItem(
                headlineContent = { Text("Media Information") },
                modifier = Modifier.clickable { onOpenSheet(PlayerSheetType.INFO) }
            )
            ListItem(
                headlineContent = { Text("Child-Friendly Simplified Lock") },
                trailingContent = {
                    Switch(
                        checked = uiExtras.childLockSimplified,
                        onCheckedChange = { viewModel.toggleChildLock() }
                    )
                }
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
            Text("Toolbar Button Visibility", style = MaterialTheme.typography.titleMedium)
            ListItem(
                headlineContent = { Text("Show Lock Button") },
                trailingContent = {
                    Switch(
                        checked = prefs.playerShowLockButton,
                        onCheckedChange = { viewModel.setPlayerButtonVisibility(lockBtn = it) }
                    )
                }
            )
            ListItem(
                headlineContent = { Text("Show Speed Button") },
                trailingContent = {
                    Switch(
                        checked = prefs.playerShowSpeedButton,
                        onCheckedChange = { viewModel.setPlayerButtonVisibility(speedBtn = it) }
                    )
                }
            )
            ListItem(
                headlineContent = { Text("Show PiP Button") },
                trailingContent = {
                    Switch(
                        checked = prefs.playerShowPipButton,
                        onCheckedChange = { viewModel.setPlayerButtonVisibility(pipBtn = it) }
                    )
                }
            )
            ListItem(
                headlineContent = { Text("Show Frame-Step (-1F / +1F)") },
                trailingContent = {
                    Switch(
                        checked = prefs.playerShowFrameStep,
                        onCheckedChange = { viewModel.setPlayerButtonVisibility(frameStep = it) }
                    )
                }
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EqualizerStudioSheet(
    state: PskPlaybackState,
    viewModel: PlayerViewModel
) {
    val freqLabels = listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz")
    val currentGains = if (state.eqBandGainsDb.size >= 5) state.eqBandGainsDb else listOf(0f, 0f, 0f, 0f, 0f)

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Audio Equalizer & Bass Boost", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = {
                    viewModel.setEqualizer(EqPresetOption.FLAT, EqPresetOption.FLAT.gainsDb, 0, 0)
                }) { Text("Reset") }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EqPresetOption.entries.forEach { preset ->
                    FilterChip(
                        selected = state.eqPreset == preset,
                        onClick = {
                            viewModel.setEqualizer(
                                preset = preset,
                                bandsDb = preset.gainsDb,
                                bassBoost = state.bassBoostStrength,
                                loudnessMb = state.loudnessGainMb
                            )
                        },
                        label = { Text(preset.label) }
                    )
                }
            }
        }
        item {
            HorizontalDivider()
            freqLabels.forEachIndexed { idx, freq ->
                val db = currentGains.getOrElse(idx) { 0f }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(freq, modifier = Modifier.width(56.dp), style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = db,
                        onValueChange = { nextDb ->
                            val updated = currentGains.toMutableList()
                            while (updated.size <= idx) updated.add(0f)
                            updated[idx] = nextDb
                            viewModel.setEqualizer(
                                preset = EqPresetOption.CUSTOM,
                                bandsDb = updated,
                                bassBoost = state.bassBoostStrength,
                                loudnessMb = state.loudnessGainMb
                            )
                        },
                        valueRange = -12f..12f,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = String.format(Locale.US, "%+.1fdB", db),
                        modifier = Modifier.width(62.dp),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
        item {
            HorizontalDivider()
            Text("Bass Boost: ${(state.bassBoostStrength / 10)}%")
            Slider(
                value = state.bassBoostStrength.toFloat(),
                onValueChange = { v ->
                    viewModel.setEqualizer(state.eqPreset, currentGains, v.roundToInt(), state.loudnessGainMb)
                },
                valueRange = 0f..1000f
            )
            Text("Loudness Enhancer: +${String.format(Locale.US, "%.1f", state.loudnessGainMb / 100f)} dB")
            Slider(
                value = state.loudnessGainMb.toFloat(),
                onValueChange = { v ->
                    viewModel.setEqualizer(state.eqPreset, currentGains, state.bassBoostStrength, v.roundToInt())
                },
                valueRange = 0f..1500f
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun CutClipStudioSheet(
    state: PskPlaybackState,
    extras: PlayerUiExtras,
    viewModel: PlayerViewModel
) {
    val durMs = state.durationMs.coerceAtLeast(1000L)
    var startFrac by remember(state.currentItem?.mediaId) {
        mutableFloatStateOf((state.positionMs.toFloat() / durMs.toFloat()).coerceIn(0f, 0.9f))
    }
    var endFrac by remember(state.currentItem?.mediaId) {
        mutableFloatStateOf(((state.positionMs + 15_000L).toFloat() / durMs.toFloat()).coerceIn(0.05f, 1f))
    }
    val startMs = (startFrac * durMs).toLong().coerceIn(0L, durMs - 500L)
    val endMs = (endFrac * durMs).toLong().coerceIn(startMs + 500L, durMs)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Cut & Export Video Clip", style = MaterialTheme.typography.titleLarge)
        Text(
            "Keyframes are remuxed losslessly into Movies/PSK Clips/*.mp4 without re-encoding or quality loss.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text("Start: ${Formatters.formatDuration(startMs)}")
        Slider(
            value = startFrac,
            onValueChange = {
                startFrac = it.coerceAtMost(endFrac - 0.01f).coerceAtLeast(0f)
            }
        )
        Text("End: ${Formatters.formatDuration(endMs)} (Clip: ${Formatters.formatDuration(endMs - startMs)})")
        Slider(
            value = endFrac,
            onValueChange = {
                endFrac = it.coerceAtLeast(startFrac + 0.01f).coerceAtMost(1f)
            }
        )
        extras.trimProgress?.let { p ->
            LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
        }
        extras.trimStatusMessage?.let { msg ->
            Text(msg, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { viewModel.seekTo(startMs) }) { Text("Preview Start") }
            Button(
                onClick = { viewModel.trimCurrentVideoClip(startMs, endMs) },
                enabled = extras.trimProgress == null || extras.trimProgress >= 1f
            ) {
                Text("Export MP4 Clip")
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SleepTimerStudioSheet(
    extras: PlayerUiExtras,
    viewModel: PlayerViewModel
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Sleep Timer", style = MaterialTheme.typography.titleLarge)
        Text(
            extras.sleepTimerRemainingMin?.let { "Playback will pause in $it minute(s)." }
                ?: "Automatically pause playback after the selected duration.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = extras.sleepTimerRemainingMin == null,
                onClick = { viewModel.setSleepTimerMinutes(null) },
                label = { Text("Off") }
            )
            listOf(10, 15, 30, 45, 60, 90).forEach { mins ->
                FilterChip(
                    selected = extras.sleepTimerRemainingMin == mins,
                    onClick = { viewModel.setSleepTimerMinutes(mins) },
                    label = { Text("${mins}m") }
                )
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun EditPlayerControlsSheet(
    uiExtras: PlayerUiExtras,
    prefs: PskUserPreferences,
    viewModel: PlayerViewModel
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text("Edit Player Controls", style = MaterialTheme.typography.titleLarge)
        ListItem(
            headlineContent = { Text("Child-Friendly Simplified Lock") },
            trailingContent = {
                Switch(checked = uiExtras.childLockSimplified, onCheckedChange = { viewModel.toggleChildLock() })
            }
        )
        ListItem(
            headlineContent = { Text("Show Lock Button") },
            trailingContent = {
                Switch(checked = prefs.playerShowLockButton, onCheckedChange = { viewModel.setPlayerButtonVisibility(lockBtn = it) })
            }
        )
        ListItem(
            headlineContent = { Text("Show Speed Button") },
            trailingContent = {
                Switch(checked = prefs.playerShowSpeedButton, onCheckedChange = { viewModel.setPlayerButtonVisibility(speedBtn = it) })
            }
        )
        ListItem(
            headlineContent = { Text("Show PiP Button") },
            trailingContent = {
                Switch(checked = prefs.playerShowPipButton, onCheckedChange = { viewModel.setPlayerButtonVisibility(pipBtn = it) })
            }
        )
        ListItem(
            headlineContent = { Text("Show Frame-Step (-1F / +1F)") },
            trailingContent = {
                Switch(checked = prefs.playerShowFrameStep, onCheckedChange = { viewModel.setPlayerButtonVisibility(frameStep = it) })
            }
        )
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun TutorialsStudioSheet() {
    val tips = listOf(
        "Brightness Gesture" to "Swipe vertically on the left edge of the screen to adjust window brightness.",
        "Volume Gesture" to "Swipe vertically on the right edge of the screen to adjust media volume.",
        "Fine Seek Gesture" to "Swipe horizontally anywhere across the video frame to scrub forward or backward with live previews.",
        "Double-Tap Jump & Hold 2x" to "Double-tap left/right to skip ±10s, or long-press the player to temporarily play at 2.0x speed.",
        "Pinch Zoom & Mirror" to "Pinch with two fingers to zoom up to 4x, or enable Mirror Mode in the right drawer to flip horizontally.",
        "360° VR Sphere & Cardboard" to "Tap VR in the drawer to switch into interactive OpenGL ES 360° sphere projection with gyro + touch look and stereo split.",
        "A-B Loop & Keyframe Cutter" to "Tap AB Repeat to set Start (A) and End (B) loop points, or use Cut to export a lossless MP4 clip."
    )
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text("Player Gestures & Features Guide", style = MaterialTheme.typography.titleLarge)
        }
        items(tips) { (title, desc) ->
            ListItem(
                headlineContent = { Text(title) },
                supportingContent = { Text(desc) }
            )
            HorizontalDivider()
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun FeedbackStudioSheet(viewModel: PlayerViewModel) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val report = remember { viewModel.buildDiagnosticReportText() }
    var copied by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Offline Diagnostics & Feedback", style = MaterialTheme.typography.titleLarge)
        Text(
            "PSK Video Player collects zero telemetry. You can copy or share this local playback snapshot whenever reporting an issue.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = report,
            onValueChange = {},
            readOnly = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = {
                clipboard.setText(AnnotatedString(report))
                copied = true
            }) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (copied) "Copied" else "Copy")
            }
            Button(onClick = {
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "PSK Video Player Diagnostic Snapshot")
                    putExtra(Intent.EXTRA_TEXT, report)
                }
                context.startActivity(Intent.createChooser(share, "Share Diagnostic Snapshot"))
            }) {
                Icon(Icons.Rounded.Share, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Export Snapshot")
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

package com.psk.videoplayer.feature.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.psk.videoplayer.BuildConfig
import com.psk.videoplayer.MainViewModel
import com.psk.videoplayer.core.common.Formatters
import com.psk.videoplayer.core.datastore.DecoderMode
import com.psk.videoplayer.core.datastore.EndOfVideoAction
import com.psk.videoplayer.core.datastore.HdrOutputMode
import com.psk.videoplayer.core.datastore.OrientationMode
import com.psk.videoplayer.core.datastore.ThemeMode
import com.psk.videoplayer.core.datastore.UnlockMethod
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    onOpenPrivateFolder: () -> Unit
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val allVideos by viewModel.allVideos.collectAsStateWithLifecycle()
    val allFolders by viewModel.allFoldersIncludingExcluded.collectAsStateWithLifecycle()
    val excludedFolders = remember(allFolders) { allFolders.filter { it.isExcluded } }
    val scope = rememberCoroutineScope()

    var apiKeyInput by remember(prefs.openSubtitlesApiKey) { mutableStateOf(prefs.openSubtitlesApiKey) }
    var omdbKeyInput by remember(prefs.omdbApiKey) { mutableStateOf(prefs.omdbApiKey) }
    var translateUrlInput by remember(prefs.libreTranslateUrl) { mutableStateOf(prefs.libreTranslateUrl) }
    var translateKeyInput by remember(prefs.libreTranslateApiKey) { mutableStateOf(prefs.libreTranslateApiKey) }

    var showClearAllDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }

    val backupExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) viewModel.exportBackupToUri(uri)
    }

    val backupImporter = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.importBackupFromUri(uri)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Settings") })

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Appearance
            item {
                SectionTitle("Appearance")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = prefs.themeMode == mode,
                            onClick = { viewModel.setThemeMode(mode) },
                            label = { Text(mode.name) }
                        )
                    }
                }
                SwitchRow("Dynamic Colour (Android 12+)", prefs.dynamicColor) {
                    scope.launch { viewModel.preferencesRepository.setDynamicColor(it) }
                }
                SwitchRow("Reduced Motion", prefs.reducedMotion) {
                    scope.launch { viewModel.preferencesRepository.setReducedMotion(it) }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "Cyan" to 0xFF00E5FFL,
                        "Amber" to 0xFFFFB300L,
                        "Emerald" to 0xFF00E676L,
                        "Crimson" to 0xFFFF4D6DL
                    ).forEach { (label, hex) ->
                        FilterChip(
                            selected = prefs.accentColorHex == hex,
                            onClick = { scope.launch { viewModel.preferencesRepository.setAccentColor(hex) } },
                            label = { Text(label) }
                        )
                    }
                }
                HorizontalDivider()
            }

            // 2. Player & Playback
            item {
                SectionTitle("Player & Playback")
                Text("Control Auto-Hide Timeout: ${prefs.autoHideControlsSec}s")
                Slider(
                    value = prefs.autoHideControlsSec.toFloat(),
                    onValueChange = { scope.launch { viewModel.preferencesRepository.setAutoHideControlsSec(it.toInt()) } },
                    valueRange = 2f..12f
                )
                Text("Default Playback Speed: ${String.format(Locale.US, "%.2fx", prefs.defaultPlaybackSpeed)}")
                Slider(
                    value = prefs.defaultPlaybackSpeed,
                    onValueChange = { scope.launch { viewModel.preferencesRepository.setDefaultPlaybackSpeed(it) } },
                    valueRange = 0.25f..4.0f
                )
                Text("Completion Threshold: ${prefs.completionThresholdPercent}%")
                Slider(
                    value = prefs.completionThresholdPercent.toFloat(),
                    onValueChange = { scope.launch { viewModel.preferencesRepository.setCompletionThresholdPercent(it.toInt()) } },
                    valueRange = 75f..99f
                )
                Text("Auto-Next Countdown: ${prefs.autoNextCountdownSec}s")
                Slider(
                    value = prefs.autoNextCountdownSec.toFloat(),
                    onValueChange = { scope.launch { viewModel.preferencesRepository.setAutoNextCountdownSec(it.toInt()) } },
                    valueRange = 0f..15f
                )
                SwitchRow("Resume Playback", prefs.resumePlayback) {
                    scope.launch { viewModel.preferencesRepository.setResumePlayback(it) }
                }
                SwitchRow("Background Audio Playback", prefs.backgroundAudioEnabled) {
                    scope.launch { viewModel.preferencesRepository.setBackgroundAudioEnabled(it) }
                }
                SwitchRow("Keep Screen On During Playback", prefs.keepScreenOn) {
                    scope.launch { viewModel.preferencesRepository.setKeepScreenOn(it) }
                }
                SwitchRow("Preserve Audio Pitch on Speed Change", prefs.pitchCorrection) {
                    scope.launch { viewModel.preferencesRepository.setPitchCorrection(it) }
                }
                Text("End-of-Video Action", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EndOfVideoAction.entries.forEach { act ->
                        FilterChip(
                            selected = prefs.endOfVideoAction == act,
                            onClick = { scope.launch { viewModel.preferencesRepository.setEndOfVideoAction(act) } },
                            label = { Text(act.name.replace("_", " ")) }
                        )
                    }
                }
                HorizontalDivider()
            }

            // 3. Gestures & Lock
            item {
                SectionTitle("Gestures & Screen Lock")
                SwitchRow("Brightness Gesture", prefs.brightnessGestureEnabled) {
                    scope.launch { viewModel.preferencesRepository.setBrightnessGestureEnabled(it) }
                }
                SwitchRow("Brightness on Left Side", prefs.brightnessOnLeft) {
                    scope.launch { viewModel.preferencesRepository.setBrightnessOnLeft(it) }
                }
                SwitchRow("Volume Gesture", prefs.volumeGestureEnabled) {
                    scope.launch { viewModel.preferencesRepository.setVolumeGestureEnabled(it) }
                }
                SwitchRow("Horizontal Seek Gesture", prefs.seekGestureEnabled) {
                    scope.launch { viewModel.preferencesRepository.setSeekGestureEnabled(it) }
                }
                SwitchRow("Swipe Down to Minimize Player", prefs.swipeDownMinimize) {
                    scope.launch { viewModel.preferencesRepository.setSwipeDownMinimize(it) }
                }
                SwitchRow("Two-Finger Tap Lock", prefs.twoFingerLockGesture) {
                    scope.launch { viewModel.preferencesRepository.setTwoFingerLockGesture(it) }
                }
                SwitchRow("Lock Screen Blocks Gestures", prefs.lockBlocksGestures) {
                    scope.launch { viewModel.preferencesRepository.setLockBlocksGestures(it) }
                }
                Text("Double-Tap Seek Interval: ${prefs.doubleTapSeekSec}s")
                Slider(
                    value = prefs.doubleTapSeekSec.toFloat(),
                    onValueChange = { scope.launch { viewModel.preferencesRepository.setDoubleTapSeekSec(it.toInt()) } },
                    valueRange = 5f..60f
                )
                Text("Horizontal Seek Step", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 10, 15, 30).forEach { sec ->
                        FilterChip(
                            selected = prefs.horizontalSeekStepSec == sec,
                            onClick = { scope.launch { viewModel.preferencesRepository.setHorizontalSeekStepSec(sec) } },
                            label = { Text("${sec}s") }
                        )
                    }
                }
                Text("Long-Press Fast-Forward Speed", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1.5f, 2.0f, 2.5f, 3.0f).forEach { spd ->
                        FilterChip(
                            selected = kotlin.math.abs(prefs.longPressSpeed - spd) < 0.05f,
                            onClick = { scope.launch { viewModel.preferencesRepository.setLongPressSpeed(spd) } },
                            label = { Text("${spd}x") }
                        )
                    }
                }
                Text("Gesture Sensitivity: ${String.format(Locale.US, "%.1fx", prefs.gestureSensitivity)}")
                Slider(
                    value = prefs.gestureSensitivity,
                    onValueChange = { scope.launch { viewModel.preferencesRepository.setGestureSensitivity(it) } },
                    valueRange = 0.5f..2.0f
                )
                Text("Unlock Method", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    UnlockMethod.entries.forEach { um ->
                        FilterChip(
                            selected = prefs.unlockMethod == um,
                            onClick = { scope.launch { viewModel.preferencesRepository.setUnlockMethod(um) } },
                            label = { Text(um.name) }
                        )
                    }
                }
                TextButton(onClick = { scope.launch { viewModel.preferencesRepository.resetGestures() } }) {
                    Text("Reset Gesture Defaults")
                }
                HorizontalDivider()
            }

            // 4. Video, HDR, Decoder & Orientation
            item {
                SectionTitle("Video, HDR, Decoder & Orientation")
                SwitchRow("Use SurfaceView (Recommended for HDR)", prefs.useSurfaceView) {
                    scope.launch { viewModel.preferencesRepository.setUseSurfaceView(it) }
                }
                SwitchRow("Match Display Frame Rate (Android 11+)", prefs.frameRateMatching) {
                    scope.launch { viewModel.preferencesRepository.setFrameRateMatching(it) }
                }
                SwitchRow("Auto-Switch to Landscape in Player", prefs.autoLandscapeOnPlayer) {
                    scope.launch { viewModel.preferencesRepository.setAutoLandscapeOnPlayer(it) }
                }
                Text("Decoder Preference", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecoderMode.entries.forEach { dm ->
                        FilterChip(
                            selected = prefs.decoderMode == dm,
                            onClick = { scope.launch { viewModel.preferencesRepository.setDecoderMode(dm) } },
                            label = { Text(dm.name) }
                        )
                    }
                }
                Text("HDR Output Mode", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HdrOutputMode.entries.forEach { hm ->
                        FilterChip(
                            selected = prefs.hdrOutputMode == hm,
                            onClick = { scope.launch { viewModel.preferencesRepository.setHdrOutputMode(hm) } },
                            label = { Text(hm.name.replace("_", " ")) }
                        )
                    }
                }
                Text("Default Player Orientation", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OrientationMode.entries.forEach { om ->
                        FilterChip(
                            selected = prefs.orientationMode == om,
                            onClick = { scope.launch { viewModel.preferencesRepository.setOrientationMode(om) } },
                            label = { Text(om.name.replace("_", " ")) }
                        )
                    }
                }
                HorizontalDivider()
            }

            // 5. Subtitles & Online Providers
            item {
                SectionTitle("Subtitles & Online Providers")
                SwitchRow("Auto-Detect Matching Local Subtitles", prefs.subtitleAutoDetectLocal) {
                    scope.launch { viewModel.preferencesRepository.setSubtitleAutoDetectLocal(it) }
                }
                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    label = { Text("Optional OpenSubtitles API Key") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = {
                    scope.launch { viewModel.preferencesRepository.setOpenSubtitlesApiKey(apiKeyInput) }
                }) {
                    Text("Save OpenSubtitles Key")
                }

                Spacer(Modifier.height(10.dp))
                SwitchRow("Enable Optional Metadata Lookup (OMDb)", prefs.onlineMetadataEnabled) {
                    scope.launch { viewModel.preferencesRepository.setOnlineMetadataEnabled(it) }
                }
                OutlinedTextField(
                    value = omdbKeyInput,
                    onValueChange = { omdbKeyInput = it },
                    label = { Text("Optional Free OMDb API Key") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = {
                    scope.launch { viewModel.preferencesRepository.setOmdbApiKey(omdbKeyInput) }
                }) {
                    Text("Save OMDb Key")
                }

                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = translateUrlInput,
                    onValueChange = { translateUrlInput = it },
                    label = { Text("LibreTranslate Endpoint URL (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = translateKeyInput,
                    onValueChange = { translateKeyInput = it },
                    label = { Text("LibreTranslate API Key (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = {
                    scope.launch { viewModel.preferencesRepository.setLibreTranslateConfig(translateUrlInput, translateKeyInput) }
                }) {
                    Text("Save Translation Config")
                }
                HorizontalDivider()
            }

            // 6. Library, Storage, Backup & Privacy
            item {
                SectionTitle("Library, Storage, Backup & Privacy")
                SwitchRow("Show Hidden Media Files", prefs.showHiddenFiles) {
                    scope.launch { viewModel.preferencesRepository.setShowHiddenFiles(it) }
                }
                Text("Short Video Max Duration: ${prefs.shortVideoMaxSeconds}s")
                Slider(
                    value = prefs.shortVideoMaxSeconds.toFloat(),
                    onValueChange = { scope.launch { viewModel.preferencesRepository.setShortVideoMaxSeconds(it.toInt()) } },
                    valueRange = 15f..180f
                )
                ListItem(
                    headlineContent = { Text("PSK Private Folder (AES-256-GCM)") },
                    supportingContent = { Text("Protect selected videos inside Keystore-encrypted vault") },
                    modifier = Modifier.clickable(onClick = onOpenPrivateFolder)
                )
                if (excludedFolders.isNotEmpty()) {
                    Text("Excluded Folders (${excludedFolders.size})", style = MaterialTheme.typography.titleMedium)
                    excludedFolders.forEach { folder ->
                        ListItem(
                            headlineContent = { Text(folder.name) },
                            supportingContent = { Text(folder.pathOrUri) },
                            trailingContent = {
                                TextButton(onClick = { viewModel.setFolderExcluded(folder.folderId, false) }) {
                                    Text("Restore")
                                }
                            }
                        )
                    }
                }
                ListItem(
                    headlineContent = { Text("Indexed Videos: ${allVideos.size}") },
                    supportingContent = {
                        Text("Thumbnail Cache: ${Formatters.formatFileSize(viewModel.thumbnailEngine.cacheSizeBytes())}")
                    },
                    trailingContent = {
                        TextButton(onClick = { viewModel.clearThumbnailCache() }) { Text("Clear Cache") }
                    }
                )
                ListItem(
                    headlineContent = { Text("Clear Playback History") },
                    trailingContent = {
                        TextButton(onClick = { viewModel.clearHistory() }) { Text("Clear") }
                    }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                    OutlinedButton(onClick = { backupExporter.launch("psk-library-backup.json") }) {
                        Text("Export Backup JSON")
                    }
                    OutlinedButton(onClick = { backupImporter.launch(arrayOf("application/json", "*/*")) }) {
                        Text("Import Backup JSON")
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { showClearAllDialog = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Clear All Local Library Data")
                }
                HorizontalDivider()
            }

            // 7. About
            item {
                SectionTitle("About PSK Video Player")
                Text("Version: ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})")
                Text(
                    "100% Free • Offline-First • No Ads • No Tracking SDKs. Open-source components: AndroidX Media3, Jetpack Compose, Room, Hilt, Coil, OkHttp (Apache-2.0).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showLicensesDialog = true }) {
                        Text("Open-Source Licenses")
                    }
                    OutlinedButton(onClick = { showPrivacyDialog = true }) {
                        Text("Privacy Notice")
                    }
                    OutlinedButton(onClick = { viewModel.exportDiagnostics() }) {
                        Text("Export Local Diagnostics Log")
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = { Text("Clear Local PSK Database?") },
            text = {
                Text("This clears PSK playlists, collections, watch progress, history, bookmarks, and saved stream entries. Physical video files on your device storage are NOT deleted.")
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.clearAllLocalData()
                    showClearAllDialog = false
                }) { Text("Clear Local Data") }
            },
            dismissButton = { TextButton(onClick = { showClearAllDialog = false }) { Text("Cancel") } }
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            title = { Text("Open-Source Licenses") },
            text = {
                Text(
                    "PSK Video Player uses open-source libraries including:\n\n" +
                        "• AndroidX Media3 / ExoPlayer (Apache-2.0)\n" +
                        "• Jetpack Compose & Material 3 (Apache-2.0)\n" +
                        "• AndroidX Room, DataStore, WorkManager, Biometric (Apache-2.0)\n" +
                        "• Dagger Hilt (Apache-2.0)\n" +
                        "• Coil Image & Video Loading (Apache-2.0)\n" +
                        "• OkHttp & Kotlinx Serialization (Apache-2.0)\n\n" +
                        "No proprietary SDKs, ad networks, or paid libraries are bundled."
                )
            },
            confirmButton = { TextButton(onClick = { showLicensesDialog = false }) { Text("Close") } }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy & Security Notice") },
            text = {
                Text(
                    "• Offline-first: PSK operates completely locally without accounts, analytics, or crash telemetry uploads.\n" +
                        "• Keystore encryption: Private Vault files and Network Share passwords are encrypted with Android Keystore AES-256-GCM.\n" +
                        "• Explicit network opt-in: Online subtitle search (OpenSubtitles), metadata lookup (OMDb), and subtitle translation (LibreTranslate) run only when explicitly triggered by you with your own free endpoint/API key."
                )
            },
            confirmButton = { TextButton(onClick = { showPrivacyDialog = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(vertical = 4.dp)
    )
}

@Composable
private fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    ListItem(
        headlineContent = { Text(title) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onCheckedChange) }
    )
}

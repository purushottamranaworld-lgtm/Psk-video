package com.psk.videoplayer.feature.video_details

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.psk.videoplayer.MainViewModel
import com.psk.videoplayer.core.common.Formatters
import com.psk.videoplayer.core.designsystem.VideoThumbnailBox

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoDetailsScreen(
    mediaId: String,
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val allVideos by viewModel.allVideos.collectAsStateWithLifecycle()
    val collections by viewModel.collections.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val video = allVideos.firstOrNull { it.mediaId == mediaId }

    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showOrganizeDialog by remember { mutableStateOf(false) }
    var showEditMetaDialog by remember { mutableStateOf(false) }
    var showPlaylistDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(video?.title ?: "Video Details") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
            },
            actions = {
                if (video != null) {
                    IconButton(onClick = { viewModel.toggleFavourite(video) }) {
                        Icon(
                            imageVector = if (video.isFavourite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Toggle favourite"
                        )
                    }
                }
            }
        )

        if (video == null) {
            Text(
                "Video no longer exists in the library.",
                modifier = Modifier.padding(24.dp),
                style = MaterialTheme.typography.bodyLarge
            )
        } else {
            LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                VideoThumbnailBox(
                    video = video,
                    imageLoader = viewModel.thumbnailEngine.imageLoader,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                )
            }

            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { viewModel.openPlayer(video, listOf(video)) }) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Text(if (video.lastPositionMs > 0L) "Resume" else "Play")
                    }
                    OutlinedButton(onClick = { showPlaylistDialog = true }) {
                        Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null)
                        Text("Playlist")
                    }
                    OutlinedButton(onClick = { showOrganizeDialog = true }) {
                        Icon(Icons.Rounded.FolderSpecial, contentDescription = null)
                        Text("Series / Collection")
                    }
                    OutlinedButton(onClick = { showEditMetaDialog = true }) {
                        Icon(Icons.Rounded.Edit, contentDescription = null)
                        Text("Edit Info")
                    }
                    if (prefs.onlineMetadataEnabled) {
                        OutlinedButton(onClick = { viewModel.lookupOnlineMetadata(video.title, video.mediaId) }) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                            Text("Fetch Info")
                        }
                    }
                    OutlinedButton(onClick = { viewModel.shareVideo(video) }) {
                        Icon(Icons.Rounded.Share, contentDescription = null)
                        Text("Share")
                    }
                    OutlinedButton(onClick = { showRenameDialog = true }) {
                        Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null)
                        Text("Rename")
                    }
                    OutlinedButton(onClick = { viewModel.moveToPrivateVault(video); onBack() }) {
                        Icon(Icons.Rounded.Lock, contentDescription = null)
                        Text("Private Vault")
                    }
                    OutlinedButton(onClick = { showDeleteDialog = true }) {
                        Icon(Icons.Rounded.Delete, contentDescription = null)
                        Text("Delete / Remove")
                    }
                }
            }

            if (!video.userDescription.isNullOrBlank() || video.releaseYear != null || !video.seriesName.isNullOrBlank()) {
                item {
                    HorizontalDivider()
                    Text("Custom Notes & Organization", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    video.releaseYear?.let { MetaRow("Release Year", it.toString()) }
                    video.seriesName?.let {
                        val se = listOfNotNull(
                            video.seasonNumber?.let { s -> "S$s" },
                            video.episodeNumber?.let { e -> "E$e" }
                        ).joinToString("")
                        MetaRow("Series", if (se.isNotEmpty()) "$it ($se)" else it)
                    }
                    video.userDescription?.let {
                        Spacer(Modifier.height(4.dp))
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            item {
                HorizontalDivider()
                Text("File & Technical Metadata", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                MetaRow("Display Name", video.displayName)
                MetaRow("Folder", video.relativePath.ifBlank { video.folderName })
                MetaRow("File Size", Formatters.formatFileSize(video.fileSizeBytes))
                MetaRow("Duration", Formatters.formatDuration(video.durationMs))
                MetaRow("Container / MIME", "${video.container} (${video.mimeType})")
                MetaRow("Resolution", if (video.width > 0) "${video.width}x${video.height}" else "Unknown")
                MetaRow("Frame Rate", if (video.frameRate > 0f) "${video.frameRate} fps" else "Unknown")
                MetaRow("Bitrate", Formatters.bitrateLabel(video.bitrateBps) ?: "Unknown")
                MetaRow("Codec", video.videoCodec ?: "Inspect during playback")
                MetaRow("Watched Status", if (video.isWatched) "Completed" else if (video.lastPositionMs > 0) "In progress (${Formatters.formatDuration(video.lastPositionMs)})" else "Unwatched")
            }
        }
        }
    }

    if (showOrganizeDialog && video != null) {
        var selectedCollectionId by remember { mutableStateOf(video.collectionId) }
        var seriesName by remember { mutableStateOf(video.seriesName.orEmpty()) }
        var seasonText by remember { mutableStateOf(video.seasonNumber?.toString().orEmpty()) }
        var episodeText by remember { mutableStateOf(video.episodeNumber?.toString().orEmpty()) }

        AlertDialog(
            onDismissRequest = { showOrganizeDialog = false },
            title = { Text("Assign to Collection or Series") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = selectedCollectionId == null,
                            onClick = { selectedCollectionId = null },
                            label = { Text("None") }
                        )
                        collections.forEach { col ->
                            FilterChip(
                                selected = selectedCollectionId == col.collectionId,
                                onClick = {
                                    selectedCollectionId = col.collectionId
                                    if (col.type == "SERIES" && seriesName.isBlank()) seriesName = col.name
                                },
                                label = { Text(col.name) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = seriesName,
                        onValueChange = { seriesName = it },
                        label = { Text("Series Name (optional)") },
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = seasonText,
                            onValueChange = { seasonText = it.filter(Char::isDigit) },
                            label = { Text("Season #") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = episodeText,
                            onValueChange = { episodeText = it.filter(Char::isDigit) },
                            label = { Text("Episode #") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.assignVideoOrganization(
                        mediaId = video.mediaId,
                        collectionId = selectedCollectionId,
                        seriesName = seriesName.trim().ifBlank { null },
                        season = seasonText.toIntOrNull(),
                        episode = episodeText.toIntOrNull()
                    )
                    showOrganizeDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showOrganizeDialog = false }) { Text("Cancel") } }
        )
    }

    if (showEditMetaDialog && video != null) {
        var title by remember { mutableStateOf(video.title) }
        var yearText by remember { mutableStateOf(video.releaseYear?.toString().orEmpty()) }
        var desc by remember { mutableStateOf(video.userDescription.orEmpty()) }

        AlertDialog(
            onDismissRequest = { showEditMetaDialog = false },
            title = { Text("Edit Local Display Info") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Display Title") }, singleLine = true)
                    OutlinedTextField(value = yearText, onValueChange = { yearText = it.filter(Char::isDigit) }, label = { Text("Release Year") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Notes / Description") }, minLines = 2)
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.updateUserMetadata(
                        mediaId = video.mediaId,
                        title = title.trim().ifBlank { video.title },
                        year = yearText.toIntOrNull(),
                        description = desc.trim().ifBlank { null },
                        posterUrl = video.customPosterPath
                    )
                    showEditMetaDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showEditMetaDialog = false }) { Text("Cancel") } }
        )
    }

    if (showPlaylistDialog && video != null) {
        AlertDialog(
            onDismissRequest = { showPlaylistDialog = false },
            title = { Text("Add to Playlist") },
            text = {
                Column {
                    if (playlists.isEmpty()) {
                        Text("No playlists exist yet. Create one in Videos > Playlists.")
                    } else {
                        playlists.forEach { pl ->
                            ListItem(
                                headlineContent = { Text(pl.name) },
                                modifier = Modifier.clickable {
                                    viewModel.addVideoToPlaylist(pl.playlistId, video.mediaId)
                                    showPlaylistDialog = false
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPlaylistDialog = false }) { Text("Close") } }
        )
    }

    if (showRenameDialog && video != null) {
        var newName by remember { mutableStateOf(video.displayName) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename File") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    label = { Text("Filename") }
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (newName.isNotBlank()) viewModel.renameVideo(video, newName.trim())
                    showRenameDialog = false
                }) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteDialog && video != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Remove or Delete File?") },
            text = { Text("Remove from PSK library keeps the file on disk. Delete File permanently removes it from storage.") },
            confirmButton = {
                Button(onClick = {
                    viewModel.deletePhysicalFile(video)
                    showDeleteDialog = false
                    onBack()
                }) { Text("Delete File") }
            },
            dismissButton = {
                Row {
                    OutlinedButton(onClick = {
                        viewModel.removeFromLibraryOnly(listOf(video.mediaId))
                        showDeleteDialog = false
                        onBack()
                    }) { Text("Remove Only") }
                    TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") }
                }
            }
        )
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

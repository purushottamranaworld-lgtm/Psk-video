package com.psk.videoplayer.feature.playlists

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.psk.videoplayer.MainViewModel
import com.psk.videoplayer.core.common.Formatters
import com.psk.videoplayer.core.designsystem.PskEmptyState
import com.psk.videoplayer.core.designsystem.VideoThumbnailBox

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaylistDetailScreen(
    playlistId: String,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenVideoDetails: (String) -> Unit
) {
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val allVideos by viewModel.allVideos.collectAsStateWithLifecycle()
    val playlistVideosFlow = remember(playlistId) { viewModel.observePlaylistVideos(playlistId) }
    val playlistVideos by playlistVideosFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    val playlist = playlists.firstOrNull { it.playlistId == playlistId }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDuplicateDialog by remember { mutableStateOf(false) }
    var showAddVideosDialog by remember { mutableStateOf(false) }

    val m3uExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/x-mpegurl")
    ) { uri: Uri? ->
        if (uri != null && playlist != null) {
            viewModel.exportPlaylistM3uToUri(playlist.name, playlist.playlistId, uri)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = playlist?.name ?: "Playlist",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val totalDuration = playlistVideos.sumOf { it.durationMs }
                    Text(
                        text = "${playlistVideos.size} videos • ${Formatters.formatDuration(totalDuration)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
            },
            actions = {
                IconButton(onClick = { showAddVideosDialog = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add videos")
                }
                IconButton(onClick = { showRenameDialog = true }) {
                    Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = "Rename playlist")
                }
                IconButton(onClick = { showDuplicateDialog = true }) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate playlist")
                }
                IconButton(onClick = {
                    val safeName = (playlist?.name ?: "playlist").replace(Regex("[^a-zA-Z0-9_-]"), "_")
                    m3uExporter.launch("$safeName.m3u")
                }) {
                    Icon(Icons.Rounded.FileUpload, contentDescription = "Export M3U")
                }
            }
        )

        if (playlistVideos.isNotEmpty()) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = { viewModel.openPlayer(playlistVideos.first(), playlistVideos) }) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Play All")
                }
                OutlinedButton(onClick = {
                    val shuffled = playlistVideos.shuffled()
                    viewModel.openPlayer(shuffled.first(), shuffled)
                }) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Shuffle")
                }
            }
        }

        if (playlistVideos.isEmpty()) {
            PskEmptyState(
                title = "Playlist is empty",
                subtitle = "Tap + to add local videos from your library or reorder queued items.",
                actionLabel = "Add Videos",
                onAction = { showAddVideosDialog = true },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(playlistVideos, key = { _, v -> v.mediaId }) { index, video ->
                    ListItem(
                        leadingContent = {
                            VideoThumbnailBox(
                                video = video,
                                imageLoader = viewModel.thumbnailEngine.imageLoader,
                                modifier = Modifier.width(96.dp)
                            )
                        },
                        headlineContent = {
                            Text(video.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        supportingContent = {
                            Text("${Formatters.formatDuration(video.durationMs)} • ${video.folderName}")
                        },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        if (index > 0) {
                                            val ids = playlistVideos.map { it.mediaId }.toMutableList()
                                            val moved = ids.removeAt(index)
                                            ids.add(index - 1, moved)
                                            viewModel.reorderPlaylistVideos(playlistId, ids)
                                        }
                                    },
                                    enabled = index > 0
                                ) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up")
                                }
                                IconButton(
                                    onClick = {
                                        if (index < playlistVideos.lastIndex) {
                                            val ids = playlistVideos.map { it.mediaId }.toMutableList()
                                            val moved = ids.removeAt(index)
                                            ids.add(index + 1, moved)
                                            viewModel.reorderPlaylistVideos(playlistId, ids)
                                        }
                                    },
                                    enabled = index < playlistVideos.lastIndex
                                ) {
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down")
                                }
                                IconButton(onClick = {
                                    viewModel.removeVideoFromPlaylist(playlistId, video.mediaId)
                                }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove from playlist")
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.openPlayer(video, playlistVideos) }
                    )
                }
            }
        }
    }

    if (showRenameDialog && playlist != null) {
        var name by remember { mutableStateOf(playlist.name) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Playlist") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Playlist name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) viewModel.renamePlaylist(playlistId, name)
                    showRenameDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") } }
        )
    }

    if (showDuplicateDialog && playlist != null) {
        var name by remember { mutableStateOf("${playlist.name} Copy") }
        AlertDialog(
            onDismissRequest = { showDuplicateDialog = false },
            title = { Text("Duplicate Playlist") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("New playlist name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) viewModel.duplicatePlaylist(playlistId, name)
                    showDuplicateDialog = false
                }) { Text("Duplicate") }
            },
            dismissButton = { TextButton(onClick = { showDuplicateDialog = false }) { Text("Cancel") } }
        )
    }

    if (showAddVideosDialog) {
        val existingIds = remember(playlistVideos) { playlistVideos.map { it.mediaId }.toSet() }
        val candidates = remember(allVideos, existingIds) { allVideos.filterNot { it.mediaId in existingIds } }
        var pickedIds by remember { mutableStateOf(setOf<String>()) }

        AlertDialog(
            onDismissRequest = { showAddVideosDialog = false },
            title = { Text("Add Videos to Playlist") },
            text = {
                if (candidates.isEmpty()) {
                    Text("All indexed videos are already in this playlist.")
                } else {
                    LazyColumn(modifier = Modifier.fillMaxWidth()) {
                        itemsIndexed(candidates.take(50)) { _, v ->
                            val checked = v.mediaId in pickedIds
                            ListItem(
                                headlineContent = { Text(v.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                supportingContent = { Text(Formatters.formatDuration(v.durationMs)) },
                                trailingContent = {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = {
                                            pickedIds = if (checked) pickedIds - v.mediaId else pickedIds + v.mediaId
                                        }
                                    )
                                },
                                modifier = Modifier.clickable {
                                    pickedIds = if (checked) pickedIds - v.mediaId else pickedIds + v.mediaId
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pickedIds.forEach { viewModel.addVideoToPlaylist(playlistId, it) }
                        showAddVideosDialog = false
                    },
                    enabled = pickedIds.isNotEmpty()
                ) { Text("Add (${pickedIds.size})") }
            },
            dismissButton = { TextButton(onClick = { showAddVideosDialog = false }) { Text("Close") } }
        )
    }
}

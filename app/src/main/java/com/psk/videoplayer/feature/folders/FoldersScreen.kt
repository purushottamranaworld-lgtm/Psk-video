package com.psk.videoplayer.feature.folders

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import com.psk.videoplayer.core.database.entity.FolderEntity
import com.psk.videoplayer.core.datastore.VideoSortField
import com.psk.videoplayer.core.designsystem.PskEmptyState
import com.psk.videoplayer.core.designsystem.PskFolderCard
import com.psk.videoplayer.core.designsystem.PskVideoCard
import com.psk.videoplayer.data.repository.LibraryRepository
import com.psk.videoplayer.data.repository.VideoFilterOptions

@Composable
fun FoldersScreen(
    viewModel: MainViewModel,
    initialFolderId: String? = null,
    onOpenVideoDetails: (String) -> Unit
) {
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val allFolders by viewModel.allFoldersIncludingExcluded.collectAsStateWithLifecycle()
    val allVideos by viewModel.allVideos.collectAsStateWithLifecycle()
    val excludedFolders = remember(allFolders) { allFolders.filter { it.isExcluded } }

    var activeFolderId by remember(initialFolderId) { mutableStateOf(initialFolderId) }
    var menuFolder by remember { mutableStateOf<FolderEntity?>(null) }
    var showExcludedDialog by remember { mutableStateOf(false) }
    var searchVisible by remember { mutableStateOf(false) }
    var folderQuery by remember { mutableStateOf("") }
    var folderSortField by remember { mutableStateOf(VideoSortField.NAME) }
    var folderSortAsc by remember { mutableStateOf(true) }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val safLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) viewModel.addSafFolder(uri)
    }

    val activeFolder = folders.firstOrNull { it.folderId == activeFolderId }
    val folderVideos = remember(activeFolderId, allVideos, folderQuery, folderSortField, folderSortAsc) {
        if (activeFolderId == null) {
            emptyList()
        } else {
            val base = allVideos.filter { it.folderId == activeFolderId }
            val filtered = if (folderQuery.isBlank()) base else {
                val q = folderQuery.trim()
                base.filter { it.title.contains(q, true) || it.displayName.contains(q, true) }
            }
            LibraryRepository.sortAndFilter(filtered, folderSortField, folderSortAsc, VideoFilterOptions())
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                if (activeFolder != null) {
                    Column {
                        Text(activeFolder.name)
                        Text(
                            "${activeFolder.videoCount} videos • ${Formatters.formatFileSize(activeFolder.totalSizeBytes)} • ${activeFolder.storageType}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Text("Folders")
                }
            },
            navigationIcon = {
                if (activeFolder != null) {
                    IconButton(onClick = {
                        activeFolderId = null
                        searchVisible = false
                        folderQuery = ""
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to folders")
                    }
                }
            },
            actions = {
                if (activeFolder != null) {
                    IconButton(onClick = {
                        searchVisible = !searchVisible
                        if (!searchVisible) folderQuery = ""
                    }) {
                        Icon(
                            if (searchVisible) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = "Search within folder"
                        )
                    }
                    IconButton(onClick = { sortMenuExpanded = true }) {
                        Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort folder videos")
                    }
                    DropdownMenu(expanded = sortMenuExpanded, onDismissRequest = { sortMenuExpanded = false }) {
                        listOf(
                            VideoSortField.NAME,
                            VideoSortField.DATE_ADDED,
                            VideoSortField.DURATION,
                            VideoSortField.FILE_SIZE
                        ).forEach { field ->
                            DropdownMenuItem(
                                text = { Text(field.name.replace('_', ' ')) },
                                onClick = {
                                    folderSortAsc = if (folderSortField == field) !folderSortAsc else true
                                    folderSortField = field
                                    sortMenuExpanded = false
                                }
                            )
                        }
                    }
                    if (folderVideos.isNotEmpty()) {
                        IconButton(onClick = { viewModel.openPlayer(folderVideos.first(), folderVideos) }) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Play all in folder")
                        }
                    }
                } else {
                    if (excludedFolders.isNotEmpty()) {
                        IconButton(onClick = { showExcludedDialog = true }) {
                            Icon(Icons.Rounded.VisibilityOff, contentDescription = "Excluded folders")
                        }
                    }
                    IconButton(onClick = { safLauncher.launch(null) }) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = "Select folder via SAF")
                    }
                }
            }
        )

        if (activeFolder != null) {
            if (searchVisible) {
                OutlinedTextField(
                    value = folderQuery,
                    onValueChange = { folderQuery = it },
                    label = { Text("Search inside ${activeFolder.name}") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
            if (folderVideos.isEmpty()) {
                PskEmptyState(
                    title = "No matching videos in folder",
                    subtitle = "If this was a SAF or USB folder, verify the storage device is mounted or clear the folder search query.",
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(folderVideos, key = { it.mediaId }) { video ->
                        PskVideoCard(
                            video = video,
                            imageLoader = viewModel.thumbnailEngine.imageLoader,
                            compact = true,
                            onClick = { viewModel.openPlayer(video, folderVideos) },
                            onLongClick = { onOpenVideoDetails(video.mediaId) },
                            onMoreClick = { onOpenVideoDetails(video.mediaId) }
                        )
                    }
                }
            }
        } else if (folders.isEmpty()) {
            PskEmptyState(
                title = "No folders indexed yet",
                subtitle = "Grant media access or choose directories from internal storage, SD card, or USB OTG.",
                actionLabel = "Select Folder (SAF)",
                onAction = { safLauncher.launch(null) },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = { safLauncher.launch(null) }) {
                            Icon(Icons.Rounded.CreateNewFolder, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Add Folder (SAF)")
                        }
                        if (excludedFolders.isNotEmpty()) {
                            OutlinedButton(onClick = { showExcludedDialog = true }) {
                                Text("Excluded (${excludedFolders.size})")
                            }
                        }
                    }
                }
                items(folders, key = { it.folderId }) { folder ->
                    Column {
                        PskFolderCard(
                            folder = folder,
                            onClick = { activeFolderId = folder.folderId },
                            onMoreClick = { menuFolder = folder }
                        )
                        DropdownMenu(
                            expanded = menuFolder?.folderId == folder.folderId,
                            onDismissRequest = { menuFolder = null }
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (folder.isFavourite) "Unfavourite Folder" else "Favourite Folder") },
                                onClick = {
                                    viewModel.setFolderFavourite(folder.folderId, !folder.isFavourite)
                                    menuFolder = null
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Exclude Folder") },
                                onClick = {
                                    viewModel.setFolderExcluded(folder.folderId, true)
                                    menuFolder = null
                                }
                            )
                            if (folder.treeUri != null) {
                                DropdownMenuItem(
                                    text = { Text("Revoke SAF Access") },
                                    onClick = {
                                        viewModel.removeSafFolder(folder.treeUri)
                                        menuFolder = null
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showExcludedDialog) {
        AlertDialog(
            onDismissRequest = { showExcludedDialog = false },
            title = { Text("Excluded Folders") },
            text = {
                Column {
                    if (excludedFolders.isEmpty()) {
                        Text("No folders are currently excluded.")
                    } else {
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
                }
            },
            confirmButton = {
                TextButton(onClick = { showExcludedDialog = false }) { Text("Close") }
            }
        )
    }
}

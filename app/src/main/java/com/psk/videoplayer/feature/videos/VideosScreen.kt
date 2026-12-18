package com.psk.videoplayer.feature.videos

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.psk.videoplayer.MainViewModel
import com.psk.videoplayer.R
import com.psk.videoplayer.core.common.Formatters
import com.psk.videoplayer.core.database.entity.CollectionEntity
import com.psk.videoplayer.core.database.entity.VideoEntity
import com.psk.videoplayer.core.datastore.LibraryViewMode
import com.psk.videoplayer.core.datastore.VideoSortField
import com.psk.videoplayer.core.designsystem.PskEmptyState
import com.psk.videoplayer.core.designsystem.PskVideoCard
import com.psk.videoplayer.data.repository.LibraryRepository

private enum class VideosCategory(val label: String) {
    ALL("All Videos"),
    MOVIES("Collections"),
    SERIES("Series"),
    SHORTS("Short Videos"),
    RECENT_ADDED("Recently Added"),
    RECENT_PLAYED("Recently Played"),
    DOWNLOADS("Downloads"),
    FAVOURITES("Favourites"),
    PLAYLISTS("Playlists"),
    HISTORY("History")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideosScreen(
    viewModel: MainViewModel,
    isTablet: Boolean,
    onOpenSearch: () -> Unit,
    onOpenVideoDetails: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val filteredVideos by viewModel.filteredSortedVideos.collectAsStateWithLifecycle()
    val shortVideos by viewModel.shortVideos.collectAsStateWithLifecycle()
    val recentlyAdded by viewModel.recentlyAdded.collectAsStateWithLifecycle()
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val favourites by viewModel.favourites.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val collections by viewModel.collections.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val filter by viewModel.filterOptions.collectAsStateWithLifecycle()
    val scanProgress by viewModel.scanProgress.collectAsStateWithLifecycle()

    var selectedCategory by remember { mutableStateOf(VideosCategory.ALL) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showNewPlaylistDialog by remember { mutableStateOf(false) }
    var showAddToPlaylistDialog by remember { mutableStateOf(false) }
    var showNewCollectionDialog by remember { mutableStateOf(false) }
    var activeCollection by remember { mutableStateOf<CollectionEntity?>(null) }

    val m3uImporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val fallback = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "Imported Playlist"
            viewModel.importPlaylistM3uFromUri(uri, fallback)
        }
    }

    val displayedVideos: List<VideoEntity> = remember(
        selectedCategory,
        filteredVideos,
        shortVideos,
        recentlyAdded,
        recentlyPlayed,
        downloads,
        favourites,
        prefs.sortField,
        prefs.sortAscending,
        filter
    ) {
        when (selectedCategory) {
            VideosCategory.ALL -> filteredVideos
            VideosCategory.SHORTS -> LibraryRepository.sortAndFilter(shortVideos, prefs.sortField, prefs.sortAscending, filter)
            VideosCategory.RECENT_ADDED -> recentlyAdded
            VideosCategory.RECENT_PLAYED -> recentlyPlayed
            VideosCategory.DOWNLOADS -> downloads
            VideosCategory.FAVOURITES -> favourites
            else -> filteredVideos
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (selectedIds.isNotEmpty()) {
            TopAppBar(
                title = { Text("${selectedIds.size} selected") },
                navigationIcon = {
                    IconButton(onClick = { selectedIds = emptySet() }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear selection")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        selectedIds.mapNotNull { id -> displayedVideos.firstOrNull { it.mediaId == id } }
                            .forEach { viewModel.toggleFavourite(it) }
                        selectedIds = emptySet()
                    }) {
                        Icon(Icons.Rounded.Favorite, contentDescription = "Toggle favourites")
                    }
                    IconButton(onClick = {
                        selectedIds.forEach { viewModel.setWatched(it, true) }
                        selectedIds = emptySet()
                    }) {
                        Icon(Icons.Rounded.DoneAll, contentDescription = "Mark watched")
                    }
                    IconButton(onClick = { showAddToPlaylistDialog = true }) {
                        Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = "Add to playlist")
                    }
                    IconButton(onClick = {
                        val first = displayedVideos.firstOrNull { it.mediaId in selectedIds }
                        if (first != null) viewModel.shareVideo(first)
                    }) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share")
                    }
                    IconButton(onClick = {
                        selectedIds.mapNotNull { id -> displayedVideos.firstOrNull { it.mediaId == id } }
                            .forEach { viewModel.moveToPrivateVault(it) }
                        selectedIds = emptySet()
                    }) {
                        Icon(Icons.Rounded.Lock, contentDescription = "Move to private folder")
                    }
                    IconButton(onClick = { showDeleteDialog = true }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete or remove")
                    }
                }
            )
        } else {
            TopAppBar(
                title = { Text("Videos") },
                actions = {
                    IconButton(onClick = onOpenSearch) {
                        Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.cd_search))
                    }
                    IconButton(onClick = { viewModel.runScan(false) }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.cd_refresh))
                    }
                    IconButton(onClick = {
                        val nextMode = when (prefs.viewMode) {
                            LibraryViewMode.GRID -> LibraryViewMode.LIST
                            LibraryViewMode.LIST -> LibraryViewMode.COMPACT
                            LibraryViewMode.COMPACT -> LibraryViewMode.GRID
                        }
                        viewModel.setViewMode(nextMode)
                    }) {
                        Icon(
                            imageVector = if (prefs.viewMode == LibraryViewMode.GRID) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                            contentDescription = "Switch view mode"
                        )
                    }
                    IconButton(onClick = { sortMenuExpanded = true }) {
                        Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort videos")
                    }
                    DropdownMenu(expanded = sortMenuExpanded, onDismissRequest = { sortMenuExpanded = false }) {
                        VideoSortField.entries.forEach { field ->
                            DropdownMenuItem(
                                text = {
                                    val arrow = if (prefs.sortField == field) {
                                        if (prefs.sortAscending) " (Asc)" else " (Desc)"
                                    } else ""
                                    Text("${field.name.replace('_', ' ')}$arrow")
                                },
                                onClick = {
                                    val asc = if (prefs.sortField == field) !prefs.sortAscending else true
                                    viewModel.setSort(field, asc)
                                    sortMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            )
        }

        if (scanProgress.isScanning) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(VideosCategory.entries) { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat.label) }
                )
            }
        }

        if (selectedCategory !in listOf(VideosCategory.PLAYLISTS, VideosCategory.HISTORY, VideosCategory.MOVIES, VideosCategory.SERIES)) {
            FlowRow(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = filter.minHeight == 1080,
                    onClick = {
                        viewModel.updateFilter(filter.copy(minHeight = if (filter.minHeight == 1080) null else 1080))
                    },
                    label = { Text("1080p+") }
                )
                FilterChip(
                    selected = filter.minHeight == 2160,
                    onClick = {
                        viewModel.updateFilter(filter.copy(minHeight = if (filter.minHeight == 2160) null else 2160))
                    },
                    label = { Text("4K") }
                )
                FilterChip(
                    selected = filter.watchedOnly == false,
                    onClick = {
                        viewModel.updateFilter(filter.copy(watchedOnly = if (filter.watchedOnly == false) null else false))
                    },
                    label = { Text("Unwatched") }
                )
            }
        }

        when (selectedCategory) {
            VideosCategory.PLAYLISTS -> {
                Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { showNewPlaylistDialog = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Create Playlist")
                        }
                        OutlinedButton(onClick = { m3uImporter.launch(arrayOf("*/*")) }) {
                            Icon(Icons.Rounded.FileDownload, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Import M3U")
                        }
                    }
                    if (playlists.isEmpty()) {
                        PskEmptyState(
                            title = "No playlists yet",
                            subtitle = "Create a playlist or import an .m3u/.m3u8 file from device storage.",
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(playlists, key = { it.playlistId }) { pl ->
                                ListItem(
                                    headlineContent = { Text(pl.name) },
                                    supportingContent = { Text(pl.description ?: "Tap to view, reorder, play, or export M3U") },
                                    trailingContent = {
                                        IconButton(onClick = { viewModel.deletePlaylist(pl.playlistId) }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Delete playlist")
                                        }
                                    },
                                    modifier = Modifier.clickable { onOpenPlaylist(pl.playlistId) }
                                )
                            }
                        }
                    }
                }
            }
            VideosCategory.HISTORY -> {
                Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                    if (history.isNotEmpty()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { viewModel.clearHistory() }) { Text("Clear All History") }
                        }
                    }
                    LazyColumn {
                        items(history, key = { it.id }) { h ->
                            ListItem(
                                headlineContent = { Text(h.title) },
                                supportingContent = {
                                    Text("${Formatters.formatDuration(h.positionMs)} / ${Formatters.formatDuration(h.durationMs)}")
                                },
                                trailingContent = {
                                    IconButton(onClick = { viewModel.deleteHistoryItem(h.id) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Remove history entry")
                                    }
                                }
                            )
                        }
                    }
                }
            }
            VideosCategory.MOVIES, VideosCategory.SERIES -> {
                val filteredCollections = collections.filter {
                    if (selectedCategory == VideosCategory.SERIES) it.type == "SERIES" else it.type != "SERIES"
                }
                Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { showNewCollectionDialog = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (selectedCategory == VideosCategory.SERIES) "Create Series" else "Create Collection")
                    }
                    if (filteredCollections.isEmpty()) {
                        PskEmptyState(
                            title = "No ${selectedCategory.label} organized yet",
                            subtitle = "PSK never guesses movies from filenames. Create collections here and assign videos or seasons from Video Details.",
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(filteredCollections, key = { it.collectionId }) { col ->
                                ListItem(
                                    headlineContent = { Text(col.name) },
                                    supportingContent = { Text("${col.type} • Tap to view episodes & play") },
                                    trailingContent = {
                                        IconButton(onClick = { viewModel.deleteCollection(col.collectionId) }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Delete collection")
                                        }
                                    },
                                    modifier = Modifier.clickable { activeCollection = col }
                                )
                            }
                        }
                    }
                }
            }
            else -> {
                if (displayedVideos.isEmpty()) {
                    PskEmptyState(
                        title = "No matching videos",
                        subtitle = "Try clearing filters or scanning folders.",
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (prefs.viewMode == LibraryViewMode.GRID) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(if (isTablet) 3 else 2),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(displayedVideos, key = { it.mediaId }) { video ->
                            val isSel = video.mediaId in selectedIds
                            PskVideoCard(
                                video = video,
                                imageLoader = viewModel.thumbnailEngine.imageLoader,
                                selected = isSel,
                                onClick = {
                                    if (selectedIds.isNotEmpty()) {
                                        selectedIds = if (isSel) selectedIds - video.mediaId else selectedIds + video.mediaId
                                    } else {
                                        viewModel.openPlayer(video, displayedVideos)
                                    }
                                },
                                onLongClick = {
                                    selectedIds = if (isSel) selectedIds - video.mediaId else selectedIds + video.mediaId
                                },
                                onMoreClick = { onOpenVideoDetails(video.mediaId) }
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(displayedVideos, key = { it.mediaId }) { video ->
                            val isSel = video.mediaId in selectedIds
                            PskVideoCard(
                                video = video,
                                imageLoader = viewModel.thumbnailEngine.imageLoader,
                                selected = isSel,
                                compact = true,
                                onClick = {
                                    if (selectedIds.isNotEmpty()) {
                                        selectedIds = if (isSel) selectedIds - video.mediaId else selectedIds + video.mediaId
                                    } else {
                                        viewModel.openPlayer(video, displayedVideos)
                                    }
                                },
                                onLongClick = {
                                    selectedIds = if (isSel) selectedIds - video.mediaId else selectedIds + video.mediaId
                                },
                                onMoreClick = { onOpenVideoDetails(video.mediaId) }
                            )
                        }
                    }
                }
            }
        }
    }

    activeCollection?.let { col ->
        val colVideosFlow = remember(col.collectionId) { viewModel.observeCollectionVideos(col.collectionId) }
        val colVideos by colVideosFlow.collectAsStateWithLifecycle(initialValue = emptyList())
        ModalBottomSheet(onDismissRequest = { activeCollection = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(col.name, style = MaterialTheme.typography.titleLarge)
                        Text("${col.type} • ${colVideos.size} item(s)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    if (colVideos.isNotEmpty()) {
                        Button(onClick = {
                            val queue = colVideos
                            activeCollection = null
                            viewModel.openPlayer(queue.first(), queue)
                        }) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Play All")
                        }
                    }
                }
                HorizontalDivider()
                if (colVideos.isEmpty()) {
                    Text(
                        "No videos assigned yet. Open any video's Details and tap \"Organize\" to assign it here with optional Season & Episode numbers.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val groupedBySeason = colVideos.groupBy { it.seasonNumber ?: 0 }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        groupedBySeason.toSortedMap().forEach { (season, eps) ->
                            if (season > 0) {
                                item(key = "season_$season") {
                                    Text(
                                        "Season $season",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 6.dp)
                                    )
                                }
                            }
                            items(eps, key = { it.mediaId }) { ep ->
                                val epBadge = ep.episodeNumber?.let { "E$it • " } ?: ""
                                ListItem(
                                    headlineContent = { Text("$epBadge${ep.title}") },
                                    supportingContent = { Text(Formatters.formatDuration(ep.durationMs)) },
                                    trailingContent = {
                                        TextButton(onClick = {
                                            activeCollection = null
                                            onOpenVideoDetails(ep.mediaId)
                                        }) { Text("Details") }
                                    },
                                    modifier = Modifier.clickable {
                                        activeCollection = null
                                        viewModel.openPlayer(ep, colVideos)
                                    }
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Remove or Delete ${selectedIds.size} Video(s)?") },
            text = { Text("Removing from library keeps files on storage. Deleting permanently erases the actual video files.") },
            confirmButton = {
                Button(onClick = {
                    val targets = displayedVideos.filter { it.mediaId in selectedIds }
                    targets.forEach { viewModel.deletePhysicalFile(it) }
                    selectedIds = emptySet()
                    showDeleteDialog = false
                }) { Text("Delete Files") }
            },
            dismissButton = {
                Row {
                    OutlinedButton(onClick = {
                        viewModel.removeFromLibraryOnly(selectedIds.toList())
                        selectedIds = emptySet()
                        showDeleteDialog = false
                    }) { Text("Remove from Library") }
                    TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") }
                }
            }
        )
    }

    if (showNewPlaylistDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewPlaylistDialog = false },
            title = { Text("New Playlist") },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Playlist name") })
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) viewModel.createPlaylist(name)
                    showNewPlaylistDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewPlaylistDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showNewCollectionDialog) {
        var name by remember { mutableStateOf("") }
        var type by remember { mutableStateOf(if (selectedCategory == VideosCategory.SERIES) "SERIES" else "MOVIE") }
        AlertDialog(
            onDismissRequest = { showNewCollectionDialog = false },
            title = { Text("New Collection or Series") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Name") },
                        singleLine = true
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("MOVIE", "SERIES", "CUSTOM").forEach { t ->
                            FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) viewModel.createCollection(name, type)
                    showNewCollectionDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewCollectionDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showAddToPlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showAddToPlaylistDialog = false },
            title = { Text("Add to Playlist") },
            text = {
                Column {
                    if (playlists.isEmpty()) {
                        Text("Create a playlist first in the Playlists tab.")
                    } else {
                        playlists.forEach { pl ->
                            TextButton(onClick = {
                                selectedIds.forEach { viewModel.addVideoToPlaylist(pl.playlistId, it) }
                                selectedIds = emptySet()
                                showAddToPlaylistDialog = false
                            }) {
                                Text(pl.name)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddToPlaylistDialog = false }) { Text("Close") }
            }
        )
    }
}

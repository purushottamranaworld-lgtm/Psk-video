package com.psk.videoplayer.feature.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.psk.videoplayer.MainViewModel
import com.psk.videoplayer.R
import com.psk.videoplayer.core.common.Formatters
import com.psk.videoplayer.core.database.entity.VideoEntity
import com.psk.videoplayer.core.datastore.PskUserPreferences
import com.psk.videoplayer.core.designsystem.PskEmptyState
import com.psk.videoplayer.core.designsystem.PskFolderCard
import com.psk.videoplayer.core.designsystem.PskVideoCard

@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenVideoDetails: (String) -> Unit,
    onOpenFolder: (String) -> Unit,
    onOpenOnlineTab: () -> Unit
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val allVideos by viewModel.allVideos.collectAsStateWithLifecycle()
    val continueWatching by viewModel.continueWatching.collectAsStateWithLifecycle()
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsStateWithLifecycle()
    val recentlyAdded by viewModel.recentlyAdded.collectAsStateWithLifecycle()
    val favourites by viewModel.favourites.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val largeVideos by viewModel.largeVideos.collectAsStateWithLifecycle()
    val recentlyCompleted by viewModel.recentlyCompleted.collectAsStateWithLifecycle()
    val collections by viewModel.collections.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val recentStreams by viewModel.recentStreams.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val scanProgress by viewModel.scanProgress.collectAsStateWithLifecycle()
    val castDevices by viewModel.castDevices.collectAsStateWithLifecycle()

    var resumePromptVideo by remember { mutableStateOf<VideoEntity?>(null) }
    var quickActionVideo by remember { mutableStateOf<Pair<VideoEntity, List<VideoEntity>>?>(null) }
    var showPlaylistPickForVideo by remember { mutableStateOf<VideoEntity?>(null) }
    var showCustomizeSections by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.ic_psk_logo),
                        contentDescription = stringResource(R.string.app_name),
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("PSK Video Player", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            actions = {
                if (castDevices.isNotEmpty()) {
                    IconButton(onClick = onOpenOnlineTab) {
                        Icon(Icons.Rounded.Cast, contentDescription = stringResource(R.string.cd_cast))
                    }
                }
                IconButton(onClick = { showCustomizeSections = true }) {
                    Icon(Icons.Rounded.Tune, contentDescription = "Customize home sections")
                }
                IconButton(onClick = { viewModel.runScan(false) }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.cd_refresh))
                }
                IconButton(onClick = onOpenSearch) {
                    Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.cd_search))
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.cd_settings))
                }
            }
        )

        if (scanProgress.isScanning) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        PullToRefreshBox(
            isRefreshing = scanProgress.isScanning,
            onRefresh = { viewModel.runScan(false) },
            modifier = Modifier.weight(1f)
        ) {
            if (allVideos.isEmpty() && recentStreams.isEmpty()) {
                PskEmptyState(
                    title = "Your library is empty",
                    subtitle = "Scan device media or select folders via Storage Access Framework in Folders.",
                    actionLabel = "Scan Videos",
                    onAction = { viewModel.runScan(false) },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    prefs.homeSectionOrder.forEach { sectionKey ->
                        when (sectionKey) {
                            "CONTINUE_WATCHING" -> if (continueWatching.isNotEmpty()) {
                                item(key = sectionKey) {
                                    HomeVideoCarousel(
                                        title = stringResource(R.string.section_continue_watching),
                                        videos = continueWatching,
                                        viewModel = viewModel,
                                        onTap = { video ->
                                            if (video.lastPositionMs > 15_000L) {
                                                resumePromptVideo = video
                                            } else {
                                                viewModel.openPlayer(video, continueWatching)
                                            }
                                        },
                                        onMore = { quickActionVideo = it to continueWatching }
                                    )
                                }
                            }
                            "RECENTLY_PLAYED" -> if (recentlyPlayed.isNotEmpty()) {
                                item(key = sectionKey) {
                                    HomeVideoCarousel(
                                        title = stringResource(R.string.section_recently_played),
                                        videos = recentlyPlayed,
                                        viewModel = viewModel,
                                        onTap = { viewModel.openPlayer(it, recentlyPlayed) },
                                        onMore = { quickActionVideo = it to recentlyPlayed }
                                    )
                                }
                            }
                            "RECENTLY_ADDED" -> if (recentlyAdded.isNotEmpty()) {
                                item(key = sectionKey) {
                                    HomeVideoCarousel(
                                        title = stringResource(R.string.section_recently_added),
                                        videos = recentlyAdded,
                                        viewModel = viewModel,
                                        onTap = { viewModel.openPlayer(it, recentlyAdded) },
                                        onMore = { quickActionVideo = it to recentlyAdded }
                                    )
                                }
                            }
                            "FAVOURITES" -> if (favourites.isNotEmpty()) {
                                item(key = sectionKey) {
                                    HomeVideoCarousel(
                                        title = stringResource(R.string.section_favourites),
                                        videos = favourites,
                                        viewModel = viewModel,
                                        onTap = { viewModel.openPlayer(it, favourites) },
                                        onMore = { quickActionVideo = it to favourites }
                                    )
                                }
                            }
                            "QUICK_FOLDERS" -> if (folders.isNotEmpty()) {
                                item(key = sectionKey) {
                                    SectionHeader(stringResource(R.string.section_quick_folders))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(folders.take(10), key = { it.folderId }) { folder ->
                                            PskFolderCard(
                                                folder = folder,
                                                onClick = { onOpenFolder(folder.folderId) },
                                                onMoreClick = { onOpenFolder(folder.folderId) },
                                                modifier = Modifier.width(260.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            "LARGE_VIDEOS" -> if (largeVideos.isNotEmpty()) {
                                item(key = sectionKey) {
                                    HomeVideoCarousel(
                                        title = stringResource(R.string.section_large_videos),
                                        videos = largeVideos,
                                        viewModel = viewModel,
                                        onTap = { viewModel.openPlayer(it, largeVideos) },
                                        onMore = { quickActionVideo = it to largeVideos }
                                    )
                                }
                            }
                            "RECENTLY_COMPLETED" -> if (recentlyCompleted.isNotEmpty()) {
                                item(key = sectionKey) {
                                    HomeVideoCarousel(
                                        title = stringResource(R.string.section_recently_completed),
                                        videos = recentlyCompleted,
                                        viewModel = viewModel,
                                        onTap = { viewModel.openPlayer(it, recentlyCompleted) },
                                        onMore = { quickActionVideo = it to recentlyCompleted }
                                    )
                                }
                            }
                            "COLLECTIONS" -> if (collections.isNotEmpty()) {
                                item(key = sectionKey) {
                                    SectionHeader(stringResource(R.string.section_collections))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(collections, key = { it.collectionId }) { col ->
                                            Card(
                                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                                modifier = Modifier.width(180.dp)
                                            ) {
                                                Column(modifier = Modifier.padding(14.dp)) {
                                                    Text(col.name, style = MaterialTheme.typography.titleMedium)
                                                    Text(col.type, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            "DOWNLOADS" -> if (downloads.isNotEmpty()) {
                                item(key = sectionKey) {
                                    HomeVideoCarousel(
                                        title = stringResource(R.string.section_downloads),
                                        videos = downloads,
                                        viewModel = viewModel,
                                        onTap = { viewModel.openPlayer(it, downloads) },
                                        onMore = { quickActionVideo = it to downloads }
                                    )
                                }
                            }
                            "RECENT_STREAMS" -> if (recentStreams.isNotEmpty()) {
                                item(key = sectionKey) {
                                    SectionHeader(stringResource(R.string.section_recent_streams))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(recentStreams, key = { it.id }) { stream ->
                                            Card(
                                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                                modifier = Modifier
                                                    .width(240.dp)
                                                    .clickable { viewModel.playNetworkStream(stream.url, stream.title, stream.isSaved) }
                                            ) {
                                                Column(modifier = Modifier.padding(14.dp)) {
                                                    Text(stream.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                                    Text(stream.protocol, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    resumePromptVideo?.let { video ->
        AlertDialog(
            onDismissRequest = { resumePromptVideo = null },
            title = { Text("Resume Playback?") },
            text = {
                Text("Continue \"${video.title}\" from ${Formatters.formatDuration(video.lastPositionMs)}?")
            },
            confirmButton = {
                Button(onClick = {
                    val v = video
                    resumePromptVideo = null
                    viewModel.openPlayer(v, continueWatching, startPositionMs = v.lastPositionMs)
                }) {
                    Text("Resume")
                }
            },
            dismissButton = {
                Row {
                    OutlinedButton(onClick = {
                        val v = video
                        resumePromptVideo = null
                        viewModel.openPlayer(v, continueWatching, startPositionMs = 0L)
                    }) {
                        Text("Start Over")
                    }
                    TextButton(onClick = { resumePromptVideo = null }) {
                        Text("Cancel")
                    }
                }
            }
        )
    }

    quickActionVideo?.let { (video, queue) ->
        ModalBottomSheet(onDismissRequest = { quickActionVideo = null }) {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                HorizontalDivider()
                ListItem(
                    leadingContent = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                    headlineContent = { Text(if (video.lastPositionMs > 0L) "Resume (${Formatters.formatDuration(video.lastPositionMs)})" else "Play") },
                    modifier = Modifier.clickable {
                        quickActionVideo = null
                        viewModel.openPlayer(video, queue)
                    }
                )
                if (video.lastPositionMs > 0L) {
                    ListItem(
                        leadingContent = { Icon(Icons.Rounded.Replay, contentDescription = null) },
                        headlineContent = { Text("Play from Beginning") },
                        modifier = Modifier.clickable {
                            quickActionVideo = null
                            viewModel.openPlayer(video, queue, startPositionMs = 0L)
                        }
                    )
                }
                ListItem(
                    leadingContent = {
                        Icon(
                            if (video.isFavourite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = null
                        )
                    },
                    headlineContent = { Text(if (video.isFavourite) "Remove from Favourites" else "Add to Favourites") },
                    modifier = Modifier.clickable {
                        viewModel.toggleFavourite(video)
                        quickActionVideo = null
                    }
                )
                ListItem(
                    leadingContent = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null) },
                    headlineContent = { Text("Add to Playlist") },
                    modifier = Modifier.clickable {
                        quickActionVideo = null
                        showPlaylistPickForVideo = video
                    }
                )
                ListItem(
                    leadingContent = { Icon(Icons.Rounded.Share, contentDescription = null) },
                    headlineContent = { Text("Share Video") },
                    modifier = Modifier.clickable {
                        viewModel.shareVideo(video)
                        quickActionVideo = null
                    }
                )
                ListItem(
                    leadingContent = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                    headlineContent = { Text("Move to Private Vault") },
                    modifier = Modifier.clickable {
                        viewModel.moveToPrivateVault(video)
                        quickActionVideo = null
                    }
                )
                ListItem(
                    leadingContent = { Icon(Icons.Rounded.Info, contentDescription = null) },
                    headlineContent = { Text("Full Video Details & Metadata") },
                    modifier = Modifier.clickable {
                        quickActionVideo = null
                        onOpenVideoDetails(video.mediaId)
                    }
                )
            }
        }
    }

    showPlaylistPickForVideo?.let { targetVideo ->
        AlertDialog(
            onDismissRequest = { showPlaylistPickForVideo = null },
            title = { Text("Add to Playlist") },
            text = {
                Column {
                    if (playlists.isEmpty()) {
                        Text("Create a playlist first in Videos > Playlists.")
                    } else {
                        playlists.forEach { pl ->
                            ListItem(
                                headlineContent = { Text(pl.name) },
                                modifier = Modifier.clickable {
                                    viewModel.addVideoToPlaylist(pl.playlistId, targetVideo.mediaId)
                                    showPlaylistPickForVideo = null
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPlaylistPickForVideo = null }) { Text("Close") } }
        )
    }

    if (showCustomizeSections) {
        ModalBottomSheet(onDismissRequest = { showCustomizeSections = false }) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Reorder Home Sections", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = {
                        viewModel.setHomeSectionOrder(PskUserPreferences.DEFAULT_HOME_SECTIONS)
                    }) { Text("Reset") }
                }
                Spacer(Modifier.height(6.dp))
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    itemsIndexed(prefs.homeSectionOrder) { idx, key ->
                        ListItem(
                            headlineContent = { Text(key.replace('_', ' ')) },
                            trailingContent = {
                                Row {
                                    IconButton(
                                        onClick = {
                                            if (idx > 0) {
                                                val next = prefs.homeSectionOrder.toMutableList()
                                                val moved = next.removeAt(idx)
                                                next.add(idx - 1, moved)
                                                viewModel.setHomeSectionOrder(next)
                                            }
                                        },
                                        enabled = idx > 0
                                    ) { Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up") }
                                    IconButton(
                                        onClick = {
                                            if (idx < prefs.homeSectionOrder.lastIndex) {
                                                val next = prefs.homeSectionOrder.toMutableList()
                                                val moved = next.removeAt(idx)
                                                next.add(idx + 1, moved)
                                                viewModel.setHomeSectionOrder(next)
                                            }
                                        },
                                        enabled = idx < prefs.homeSectionOrder.lastIndex
                                    ) { Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down") }
                                }
                            }
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
    )
}

@Composable
private fun HomeVideoCarousel(
    title: String,
    videos: List<VideoEntity>,
    viewModel: MainViewModel,
    onTap: (VideoEntity) -> Unit,
    onMore: (VideoEntity) -> Unit
) {
    Column {
        SectionHeader(title)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(videos, key = { it.mediaId }) { video ->
                PskVideoCard(
                    video = video,
                    imageLoader = viewModel.thumbnailEngine.imageLoader,
                    onClick = { onTap(video) },
                    onLongClick = { onMore(video) },
                    onMoreClick = { onMore(video) },
                    modifier = Modifier.width(232.dp)
                )
            }
        }
    }
}

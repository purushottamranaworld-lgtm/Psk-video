package com.psk.videoplayer.core.navigation

import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import com.psk.videoplayer.MainViewModel
import com.psk.videoplayer.R
import com.psk.videoplayer.feature.floating_player.InAppFloatingPlayer
import com.psk.videoplayer.feature.folders.FoldersScreen
import com.psk.videoplayer.feature.home.HomeScreen
import com.psk.videoplayer.feature.online.OnlineScreen
import com.psk.videoplayer.feature.player.MiniPlayerBar
import com.psk.videoplayer.feature.player.PlayerActivity
import com.psk.videoplayer.feature.playlists.PlaylistDetailScreen
import com.psk.videoplayer.feature.private_folder.PrivateFolderScreen
import com.psk.videoplayer.feature.search.SearchScreen
import com.psk.videoplayer.feature.settings.SettingsScreen
import com.psk.videoplayer.feature.video_details.VideoDetailsScreen
import com.psk.videoplayer.feature.videos.VideosScreen

enum class PrimaryTab(val labelRes: Int, val icon: ImageVector) {
    HOME(R.string.nav_home, Icons.Rounded.Home),
    VIDEOS(R.string.nav_videos, Icons.Rounded.VideoLibrary),
    FOLDERS(R.string.nav_folders, Icons.Rounded.Folder),
    ONLINE(R.string.nav_online, Icons.Rounded.Public),
    SETTINGS(R.string.nav_settings, Icons.Rounded.Settings)
}

sealed interface AppOverlayScreen {
    data object None : AppOverlayScreen
    data object Search : AppOverlayScreen
    data object PrivateVault : AppOverlayScreen
    data class VideoDetails(val mediaId: String) : AppOverlayScreen
    data class PlaylistDetail(val playlistId: String) : AppOverlayScreen
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun PskAppShell(
    viewModel: MainViewModel,
    widthSizeClass: WindowWidthSizeClass,
    snackbarHostState: SnackbarHostState
) {
    val context = LocalContext.current
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    var currentTab by remember { mutableStateOf(PrimaryTab.HOME) }
    var selectedFolderId by remember { mutableStateOf<String?>(null) }
    var overlayScreen by remember { mutableStateOf<AppOverlayScreen>(AppOverlayScreen.None) }
    val isTablet = widthSizeClass != WindowWidthSizeClass.Compact

    LaunchedEffect(Unit) {
        viewModel.runScan(false)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!isTablet && overlayScreen == AppOverlayScreen.None) {
                    Column {
                        if (playbackState.currentItem != null && playbackState.isMiniPlayerVisible) {
                            MiniPlayerBar(
                                state = playbackState,
                                imageLoader = viewModel.thumbnailEngine.imageLoader,
                                onOpenFullPlayer = {
                                    context.startActivity(Intent(context, PlayerActivity::class.java))
                                },
                                onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                                onOpenFloating = { viewModel.playbackController.setFloatingPlayerVisible(true) },
                                onClose = { viewModel.playbackController.stopAndDismiss() }
                            )
                        }
                        NavigationBar {
                            PrimaryTab.entries.forEach { tab ->
                                NavigationBarItem(
                                    selected = currentTab == tab,
                                    onClick = {
                                        currentTab = tab
                                        if (tab != PrimaryTab.FOLDERS) selectedFolderId = null
                                    },
                                    icon = { Icon(tab.icon, contentDescription = stringResource(tab.labelRes)) },
                                    label = { Text(stringResource(tab.labelRes)) }
                                )
                            }
                        }
                    }
                }
            }
        ) { padding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                if (isTablet && overlayScreen == AppOverlayScreen.None) {
                    NavigationRail {
                        PrimaryTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = currentTab == tab,
                                onClick = {
                                    currentTab = tab
                                    if (tab != PrimaryTab.FOLDERS) selectedFolderId = null
                                },
                                icon = { Icon(tab.icon, contentDescription = stringResource(tab.labelRes)) },
                                label = { Text(stringResource(tab.labelRes)) }
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Box(modifier = Modifier.weight(1f)) {
                        when (val ov = overlayScreen) {
                            AppOverlayScreen.Search -> SearchScreen(
                                viewModel = viewModel,
                                onBack = { overlayScreen = AppOverlayScreen.None },
                                onOpenVideoDetails = { overlayScreen = AppOverlayScreen.VideoDetails(it) }
                            )
                            AppOverlayScreen.PrivateVault -> PrivateFolderScreen(
                                viewModel = viewModel,
                                onBack = { overlayScreen = AppOverlayScreen.None }
                            )
                            is AppOverlayScreen.VideoDetails -> VideoDetailsScreen(
                                mediaId = ov.mediaId,
                                viewModel = viewModel,
                                onBack = { overlayScreen = AppOverlayScreen.None }
                            )
                            is AppOverlayScreen.PlaylistDetail -> PlaylistDetailScreen(
                                playlistId = ov.playlistId,
                                viewModel = viewModel,
                                onBack = { overlayScreen = AppOverlayScreen.None },
                                onOpenVideoDetails = { overlayScreen = AppOverlayScreen.VideoDetails(it) }
                            )
                            AppOverlayScreen.None -> when (currentTab) {
                                PrimaryTab.HOME -> HomeScreen(
                                    viewModel = viewModel,
                                    onOpenSearch = { overlayScreen = AppOverlayScreen.Search },
                                    onOpenSettings = { currentTab = PrimaryTab.SETTINGS },
                                    onOpenVideoDetails = { overlayScreen = AppOverlayScreen.VideoDetails(it) },
                                    onOpenFolder = { folderId ->
                                        selectedFolderId = folderId
                                        currentTab = PrimaryTab.FOLDERS
                                    },
                                    onOpenOnlineTab = { currentTab = PrimaryTab.ONLINE }
                                )
                                PrimaryTab.VIDEOS -> VideosScreen(
                                    viewModel = viewModel,
                                    isTablet = isTablet,
                                    onOpenVideoDetails = { overlayScreen = AppOverlayScreen.VideoDetails(it) },
                                    onOpenPlaylist = { overlayScreen = AppOverlayScreen.PlaylistDetail(it) }
                                )
                                PrimaryTab.FOLDERS -> FoldersScreen(
                                    viewModel = viewModel,
                                    initialFolderId = selectedFolderId,
                                    onOpenVideoDetails = { overlayScreen = AppOverlayScreen.VideoDetails(it) }
                                )
                                PrimaryTab.ONLINE -> OnlineScreen(viewModel = viewModel)
                                PrimaryTab.SETTINGS -> SettingsScreen(
                                    viewModel = viewModel,
                                    onOpenPrivateFolder = { overlayScreen = AppOverlayScreen.PrivateVault }
                                )
                            }
                        }
                    }

                    if (isTablet && playbackState.currentItem != null && playbackState.isMiniPlayerVisible) {
                        MiniPlayerBar(
                            state = playbackState,
                            imageLoader = viewModel.thumbnailEngine.imageLoader,
                            onOpenFullPlayer = {
                                context.startActivity(Intent(context, PlayerActivity::class.java))
                            },
                            onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                            onOpenFloating = { viewModel.playbackController.setFloatingPlayerVisible(true) },
                            onClose = { viewModel.playbackController.stopAndDismiss() }
                        )
                    }
                }
            }
        }

        if (playbackState.currentItem != null && playbackState.isFloatingPlayerVisible) {
            InAppFloatingPlayer(
                player = viewModel.playbackController.media3Player,
                isPlaying = playbackState.isPlaying,
                onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                onRestoreFullScreen = {
                    viewModel.playbackController.setFloatingPlayerVisible(false)
                    context.startActivity(Intent(context, PlayerActivity::class.java))
                },
                onClose = { viewModel.playbackController.setFloatingPlayerVisible(false) }
            )
        }
    }
}

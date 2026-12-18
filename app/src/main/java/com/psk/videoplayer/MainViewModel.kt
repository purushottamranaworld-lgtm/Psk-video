package com.psk.videoplayer

import android.content.Context
import android.content.IntentSender
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.psk.videoplayer.core.artwork.ThumbnailEngine
import com.psk.videoplayer.core.database.entity.CollectionEntity
import com.psk.videoplayer.core.database.entity.FolderEntity
import com.psk.videoplayer.core.database.entity.NetworkStreamEntity
import com.psk.videoplayer.core.database.entity.PlaybackHistoryEntity
import com.psk.videoplayer.core.database.entity.PlaylistEntity
import com.psk.videoplayer.core.database.entity.PrivateMediaEntity
import com.psk.videoplayer.core.database.entity.VideoEntity
import com.psk.videoplayer.core.datastore.PskPreferencesRepository
import com.psk.videoplayer.core.datastore.PskUserPreferences
import com.psk.videoplayer.core.datastore.ThemeMode
import com.psk.videoplayer.core.datastore.VideoSortField
import com.psk.videoplayer.core.datastore.LibraryViewMode
import com.psk.videoplayer.core.diagnostics.DiagnosticLogger
import com.psk.videoplayer.core.permissions.MediaAccessLevel
import com.psk.videoplayer.core.permissions.PermissionManager
import com.psk.videoplayer.core.security.CredentialVault
import com.psk.videoplayer.core.security.NetworkShareConfig
import com.psk.videoplayer.core.security.PinThrottlePolicy
import com.psk.videoplayer.core.security.PinVerificationResult
import com.psk.videoplayer.core.security.PrivateVaultManager
import com.psk.videoplayer.core.security.VaultPinHasher
import com.psk.videoplayer.core.storage.FileOperationResult
import com.psk.videoplayer.core.storage.SafStorageManager
import com.psk.videoplayer.core.subtitles.OnlineSubtitleResult
import com.psk.videoplayer.core.subtitles.OpenSubtitlesClient
import com.psk.videoplayer.core.subtitles.SubtitleSearchOutcome
import com.psk.videoplayer.data.backup.LibraryBackupManager
import com.psk.videoplayer.data.network.OnlineMetadataClient
import com.psk.videoplayer.data.network.OnlineMetadataMatch
import com.psk.videoplayer.data.network.WebDavClient
import com.psk.videoplayer.data.network.WebDavEntry
import com.psk.videoplayer.data.repository.LibraryRepository
import com.psk.videoplayer.data.repository.VideoFilterOptions
import com.psk.videoplayer.data.scanner.MediaScanner
import com.psk.videoplayer.data.scanner.ScanProgressState
import com.psk.videoplayer.feature.casting.CastDeviceItem
import com.psk.videoplayer.feature.casting.CastManager
import com.psk.videoplayer.feature.player.PlayerActivity
import com.psk.videoplayer.playback.controller.PlaybackMediaItem
import com.psk.videoplayer.playback.controller.PskPlaybackController
import com.psk.videoplayer.playback.controller.PskPlaybackState
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import java.util.UUID
import javax.inject.Inject

sealed interface MainUiEvent {
    data class LaunchIntentSender(val intentSender: IntentSender) : MainUiEvent
    data class ShowMessage(val message: String) : MainUiEvent
}

@OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@HiltViewModel
class MainViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    val preferencesRepository: PskPreferencesRepository,
    private val libraryRepository: LibraryRepository,
    private val mediaScanner: MediaScanner,
    val permissionManager: PermissionManager,
    val safStorageManager: SafStorageManager,
    val thumbnailEngine: ThumbnailEngine,
    private val privateVaultManager: PrivateVaultManager,
    private val credentialVault: CredentialVault,
    private val webDavClient: WebDavClient,
    private val onlineMetadataClient: OnlineMetadataClient,
    private val backupManager: LibraryBackupManager,
    private val openSubtitlesClient: OpenSubtitlesClient,
    val castManager: CastManager,
    val playbackController: PskPlaybackController,
    private val diagnostics: DiagnosticLogger
) : ViewModel() {

    private val _events = MutableSharedFlow<MainUiEvent>()
    val events = _events.asSharedFlow()

    val preferences: StateFlow<PskUserPreferences> = preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, PskUserPreferences())

    val playbackState: StateFlow<PskPlaybackState> = playbackController.state
    val scanProgress: StateFlow<ScanProgressState> = mediaScanner.progress
    val castDevices: StateFlow<List<CastDeviceItem>> = castManager.devices

    val allVideos: StateFlow<List<VideoEntity>> = libraryRepository.observeAllVideos()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val continueWatching: StateFlow<List<VideoEntity>> = libraryRepository.observeContinueWatching()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentlyPlayed: StateFlow<List<VideoEntity>> = libraryRepository.observeRecentlyPlayed()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentlyAdded: StateFlow<List<VideoEntity>> = libraryRepository.observeRecentlyAdded()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favourites: StateFlow<List<VideoEntity>> = libraryRepository.observeFavourites()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val largeVideos: StateFlow<List<VideoEntity>> = libraryRepository.observeLargeVideos()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentlyCompleted: StateFlow<List<VideoEntity>> = libraryRepository.observeRecentlyCompleted()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloads: StateFlow<List<VideoEntity>> = libraryRepository.observeDownloads()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val shortVideos: StateFlow<List<VideoEntity>> = preferences
        .flatMapLatest { prefs -> libraryRepository.observeShortVideos(prefs.shortVideoMaxSeconds) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val folders: StateFlow<List<FolderEntity>> = libraryRepository.observeVisibleFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allFoldersIncludingExcluded: StateFlow<List<FolderEntity>> = libraryRepository.observeAllFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val collections: StateFlow<List<CollectionEntity>> = libraryRepository.observeCollections()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<PlaylistEntity>> = libraryRepository.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val history: StateFlow<List<PlaybackHistoryEntity>> = libraryRepository.observeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentStreams: StateFlow<List<NetworkStreamEntity>> = libraryRepository.observeRecentStreams()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val privateMedia: StateFlow<List<PrivateMediaEntity>> = libraryRepository.observePrivateMedia()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun restoreFromPrivateVault(item: PrivateMediaEntity, destinationUri: Uri? = null) {
        viewModelScope.launch {
            privateVaultManager.restoreFromVault(item, destinationUri)
                .onSuccess {
                    val msg = if (destinationUri != null) {
                        "Decrypted and restored to selected location"
                    } else {
                        "Verified and restored to library"
                    }
                    _events.emit(MainUiEvent.ShowMessage(msg))
                }
                .onFailure {
                    _events.emit(MainUiEvent.ShowMessage(it.localizedMessage ?: "Restore failed — encrypted vault copy kept safely"))
                }
        }
    }

    fun requestDeleteVaultSource(item: PrivateMediaEntity) {
        viewModelScope.launch {
            val video = allVideos.value.firstOrNull { it.mediaId == item.originalMediaId }
            if (video == null) {
                val uri = Uri.parse(item.originalUri)
                when (val res = safStorageManager.deleteUri(uri)) {
                    is FileOperationResult.RequiresUserConsent -> {
                        _events.emit(MainUiEvent.LaunchIntentSender(res.intentSender))
                        _events.emit(MainUiEvent.ShowMessage("Confirm deletion prompt to finish moving out of public gallery."))
                    }
                    is FileOperationResult.Error -> {
                        privateVaultManager.markSourceKept(item.vaultId)
                        _events.emit(MainUiEvent.ShowMessage("Original kept: ${res.message}"))
                    }
                    FileOperationResult.Success -> {
                        privateVaultManager.completeSourceDeletion(item.vaultId)
                        _events.emit(MainUiEvent.ShowMessage("Original deleted. Video is now stored only in Private Vault."))
                    }
                }
                return@launch
            }
            when (val res = libraryRepository.deletePhysicalFile(video)) {
                is FileOperationResult.RequiresUserConsent -> {
                    _events.emit(MainUiEvent.LaunchIntentSender(res.intentSender))
                    _events.emit(MainUiEvent.ShowMessage("Confirm deletion prompt to finish moving out of public gallery."))
                }
                is FileOperationResult.Error -> {
                    privateVaultManager.markSourceKept(item.vaultId)
                    _events.emit(MainUiEvent.ShowMessage("Original kept: ${res.message}"))
                }
                FileOperationResult.Success -> {
                    privateVaultManager.completeSourceDeletion(item.vaultId)
                    _events.emit(MainUiEvent.ShowMessage("Moved to Private Vault (original removed)."))
                }
            }
        }
    }

    fun markVaultSourceDeleted(vaultId: String) {
        viewModelScope.launch {
            privateVaultManager.completeSourceDeletion(vaultId)
            _events.emit(MainUiEvent.ShowMessage("Private Vault move completed (original deleted)."))
        }
    }

    fun playPrivateVaultItem(item: PrivateMediaEntity) {
        viewModelScope.launch {
            privateVaultManager.decryptToTempPlaybackFile(item)
                .onSuccess { tempFile ->
                    playbackController.playSingle(
                        PlaybackMediaItem(
                            mediaId = item.vaultId,
                            uri = Uri.fromFile(tempFile).toString(),
                            title = item.originalDisplayName.substringBeforeLast('.'),
                            subtitle = "Private Vault",
                            durationMs = item.durationMs,
                            isPrivate = true
                        ),
                        startPositionMs = 0L
                    )
                    val intent = android.content.Intent(context, PlayerActivity::class.java)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                }
                .onFailure { _events.emit(MainUiEvent.ShowMessage(it.localizedMessage ?: "Decrypt failed")) }
        }
    }

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val searchResults: StateFlow<List<VideoEntity>> = _searchQuery
        .debounce(200L)
        .flatMapLatest { q -> libraryRepository.searchVideos(q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _filterOptions = MutableStateFlow(VideoFilterOptions())
    val filterOptions: StateFlow<VideoFilterOptions> = _filterOptions.asStateFlow()

    val filteredSortedVideos: StateFlow<List<VideoEntity>> = combine(
        allVideos,
        preferences,
        _filterOptions
    ) { videos, prefs, filter ->
        LibraryRepository.sortAndFilter(videos, prefs.sortField, prefs.sortAscending, filter)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        castManager.startDiscovery()
    }

    override fun onCleared() {
        castManager.stopDiscovery()
        super.onCleared()
    }

    fun runScan(forceFull: Boolean = false) {
        viewModelScope.launch { mediaScanner.scanAll(forceFull) }
    }

    fun cancelScan() = mediaScanner.cancelScan()

    fun addSafFolder(treeUri: Uri) {
        safStorageManager.persistTreePermission(treeUri)
        viewModelScope.launch {
            preferencesRepository.addSafFolderUri(treeUri.toString())
            mediaScanner.scanAll(false)
        }
    }

    fun removeSafFolder(treeUri: String) {
        safStorageManager.releaseTreePermission(Uri.parse(treeUri))
        viewModelScope.launch {
            preferencesRepository.removeSafFolderUri(treeUri)
            mediaScanner.scanAll(false)
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch { preferencesRepository.setOnboardingCompleted(true) }
    }

    fun openPlayer(video: VideoEntity, queue: List<VideoEntity> = listOf(video), startPositionMs: Long? = null) {
        val intent = PlayerActivity.createIntent(
            context = context,
            mediaId = video.mediaId,
            queueIds = queue.map { it.mediaId },
            startPositionMs = startPositionMs
        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private val _networkShares = MutableStateFlow(credentialVault.loadShares())
    val networkShares: StateFlow<List<NetworkShareConfig>> = _networkShares.asStateFlow()

    private val _webDavEntries = MutableStateFlow<List<WebDavEntry>>(emptyList())
    val webDavEntries: StateFlow<List<WebDavEntry>> = _webDavEntries.asStateFlow()

    private val _webDavLoading = MutableStateFlow(false)
    val webDavLoading: StateFlow<Boolean> = _webDavLoading.asStateFlow()

    private val _webDavCurrentShare = MutableStateFlow<NetworkShareConfig?>(null)
    val webDavCurrentShare: StateFlow<NetworkShareConfig?> = _webDavCurrentShare.asStateFlow()

    private val _webDavCurrentUrl = MutableStateFlow<String?>(null)
    val webDavCurrentUrl: StateFlow<String?> = _webDavCurrentUrl.asStateFlow()

    private val _onlineSubtitles = MutableStateFlow<List<OnlineSubtitleResult>>(emptyList())
    val onlineSubtitles: StateFlow<List<OnlineSubtitleResult>> = _onlineSubtitles.asStateFlow()

    private val _onlineSubtitleStatus = MutableStateFlow<String?>(null)
    val onlineSubtitleStatus: StateFlow<String?> = _onlineSubtitleStatus.asStateFlow()

    private val _onlineSubtitleSearching = MutableStateFlow(false)
    val onlineSubtitleSearching: StateFlow<Boolean> = _onlineSubtitleSearching.asStateFlow()

    private val _onlineMetadataMatch = MutableStateFlow<OnlineMetadataMatch?>(null)
    val onlineMetadataMatch: StateFlow<OnlineMetadataMatch?> = _onlineMetadataMatch.asStateFlow()

    private val _onlineMetadataLoading = MutableStateFlow(false)
    val onlineMetadataLoading: StateFlow<Boolean> = _onlineMetadataLoading.asStateFlow()

    fun observePlaylistVideos(playlistId: String): Flow<List<VideoEntity>> =
        libraryRepository.observePlaylistVideos(playlistId)

    fun observeCollectionVideos(collectionId: String): Flow<List<VideoEntity>> =
        libraryRepository.observeVideosInCollection(collectionId)

    fun playNetworkStream(
        url: String,
        title: String,
        save: Boolean,
        username: String = "",
        password: String = ""
    ) {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return
        val scheme = runCatching { Uri.parse(trimmed).scheme?.lowercase(java.util.Locale.ROOT) }.getOrNull()
        val allowedSchemes = setOf("http", "https", "rtsp", "rtsps", "content", "file")
        if (scheme == null || scheme !in allowedSchemes) {
            viewModelScope.launch {
                _events.emit(MainUiEvent.ShowMessage("Unsupported stream URL scheme. Use http, https, rtsp, content, or file."))
            }
            return
        }
        val protocol = when {
            scheme == "rtsp" || scheme == "rtsps" -> "RTSP"
            trimmed.contains(".m3u8", true) -> "HLS"
            trimmed.contains(".mpd", true) -> "DASH"
            scheme == "https" -> "HTTPS"
            else -> "HTTP"
        }
        val authHeader = if (username.isNotBlank()) Credentials.basic(username, password) else null
        viewModelScope.launch {
            libraryRepository.recordNetworkStream(trimmed, title, protocol, save)
        }
        playbackController.playSingle(
            PlaybackMediaItem(
                mediaId = "stream_${trimmed.hashCode()}",
                uri = trimmed,
                title = title.ifBlank { trimmed },
                subtitle = protocol,
                isNetworkStream = true,
                authHeader = authHeader
            ),
            startPositionMs = 0L
        )
        val intent = android.content.Intent(context, PlayerActivity::class.java)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun toggleFavourite(video: VideoEntity) = viewModelScope.launch { libraryRepository.toggleFavourite(video) }
    fun setWatched(mediaId: String, watched: Boolean) = viewModelScope.launch { libraryRepository.setWatched(mediaId, watched) }

    fun renameVideo(video: VideoEntity, newName: String) {
        viewModelScope.launch {
            when (val res = libraryRepository.renameVideoFile(video, newName)) {
                is FileOperationResult.RequiresUserConsent -> _events.emit(MainUiEvent.LaunchIntentSender(res.intentSender))
                is FileOperationResult.Error -> _events.emit(MainUiEvent.ShowMessage(res.message))
                FileOperationResult.Success -> _events.emit(MainUiEvent.ShowMessage("Renamed successfully"))
            }
        }
    }

    fun deletePhysicalFile(video: VideoEntity) {
        viewModelScope.launch {
            when (val res = libraryRepository.deletePhysicalFile(video)) {
                is FileOperationResult.RequiresUserConsent -> _events.emit(MainUiEvent.LaunchIntentSender(res.intentSender))
                is FileOperationResult.Error -> _events.emit(MainUiEvent.ShowMessage(res.message))
                FileOperationResult.Success -> _events.emit(MainUiEvent.ShowMessage("File deleted"))
            }
        }
    }

    fun removeFromLibraryOnly(mediaIds: List<String>) {
        viewModelScope.launch {
            libraryRepository.removeFromLibraryOnly(mediaIds)
            _events.emit(MainUiEvent.ShowMessage("Removed from PSK library (original file kept)"))
        }
    }

    fun shareVideo(video: VideoEntity) {
        val intent = safStorageManager.buildShareIntent(
            uri = Uri.parse(video.contentUri),
            mimeType = video.mimeType,
            title = video.title
        )
        context.startActivity(intent)
    }

    fun moveToPrivateVault(video: VideoEntity) {
        viewModelScope.launch {
            privateVaultManager.encryptToVault(video)
                .onSuccess {
                    _events.emit(
                        MainUiEvent.ShowMessage(
                            "Encrypted copy verified in Private Vault. Open Private Vault to delete the original or keep both."
                        )
                    )
                }
                .onFailure { _events.emit(MainUiEvent.ShowMessage(it.localizedMessage ?: "Encryption failed")) }
        }
    }

    fun setSort(field: VideoSortField, ascending: Boolean) = viewModelScope.launch {
        preferencesRepository.setSort(field, ascending)
    }

    fun setViewMode(mode: LibraryViewMode) = viewModelScope.launch {
        preferencesRepository.setViewMode(mode)
    }

    fun updateFilter(options: VideoFilterOptions) {
        _filterOptions.value = options
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun submitSearchQuery(query: String) {
        _searchQuery.value = query
        viewModelScope.launch { preferencesRepository.addSearchQuery(query) }
    }

    fun clearSearchHistory() = viewModelScope.launch { preferencesRepository.clearSearchHistory() }

    fun setFolderFavourite(folderId: String, isFav: Boolean) = viewModelScope.launch {
        libraryRepository.setFolderFavourite(folderId, isFav)
    }

    fun setFolderExcluded(folderId: String, excluded: Boolean) = viewModelScope.launch {
        libraryRepository.setFolderExcluded(folderId, excluded)
    }

    fun createPlaylist(name: String) = viewModelScope.launch { libraryRepository.createPlaylist(name) }
    fun deletePlaylist(id: String) = viewModelScope.launch { libraryRepository.deletePlaylist(id) }
    fun renamePlaylist(playlistId: String, newName: String) = viewModelScope.launch {
        if (newName.isNotBlank()) libraryRepository.renamePlaylist(playlistId, newName)
    }
    fun duplicatePlaylist(sourceId: String, newName: String) = viewModelScope.launch {
        libraryRepository.duplicatePlaylist(sourceId, newName)
        _events.emit(MainUiEvent.ShowMessage("Playlist duplicated"))
    }
    fun reorderPlaylistVideos(playlistId: String, orderedMediaIds: List<String>) = viewModelScope.launch {
        libraryRepository.reorderPlaylistVideos(playlistId, orderedMediaIds)
    }
    fun addVideoToPlaylist(playlistId: String, mediaId: String) = viewModelScope.launch {
        libraryRepository.addVideoToPlaylist(playlistId, mediaId)
    }
    fun removeVideoFromPlaylist(playlistId: String, mediaId: String) = viewModelScope.launch {
        libraryRepository.removeVideoFromPlaylist(playlistId, mediaId)
    }
    fun exportPlaylistM3uToUri(playlistName: String, playlistId: String, destUri: Uri) {
        viewModelScope.launch {
            val videos = libraryRepository.observePlaylistVideos(playlistId).first()
            val text = backupManager.buildM3uPlaylistText(playlistName, videos)
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(destUri)?.bufferedWriter()?.use { it.write(text) }
                        ?: error("Could not write file")
                }
            }
            result.onSuccess { _events.emit(MainUiEvent.ShowMessage("Exported M3U playlist (${videos.size} items)")) }
                .onFailure { _events.emit(MainUiEvent.ShowMessage(it.localizedMessage ?: "Export failed")) }
        }
    }
    fun importPlaylistM3uFromUri(srcUri: Uri, fallbackName: String) {
        viewModelScope.launch {
            backupManager.importM3uPlaylist(srcUri, fallbackName)
                .onSuccess { _events.emit(MainUiEvent.ShowMessage("Imported M3U playlist")) }
                .onFailure { _events.emit(MainUiEvent.ShowMessage(it.localizedMessage ?: "Import failed")) }
        }
    }

    fun createCollection(name: String, type: String) = viewModelScope.launch {
        if (name.isNotBlank()) libraryRepository.createCollection(name, type)
    }
    fun deleteCollection(collectionId: String) = viewModelScope.launch {
        libraryRepository.deleteCollection(collectionId)
    }
    fun assignVideoOrganization(
        mediaId: String,
        collectionId: String?,
        seriesName: String?,
        season: Int?,
        episode: Int?
    ) = viewModelScope.launch {
        libraryRepository.assignVideoOrganization(mediaId, collectionId, seriesName, season, episode)
        _events.emit(MainUiEvent.ShowMessage("Updated organization"))
    }
    fun updateUserMetadata(
        mediaId: String,
        title: String,
        year: Int?,
        description: String?,
        posterUrl: String?
    ) = viewModelScope.launch {
        libraryRepository.updateUserMetadata(mediaId, title, year, description, posterUrl)
        _events.emit(MainUiEvent.ShowMessage("Updated video details"))
    }

    fun saveNetworkShare(
        id: String? = null,
        name: String,
        protocol: String,
        baseUrl: String,
        username: String,
        rawPassword: String
    ) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                credentialVault.saveShare(
                    id = id ?: UUID.randomUUID().toString(),
                    name = name,
                    protocol = protocol,
                    baseUrl = baseUrl,
                    username = username,
                    rawPassword = rawPassword
                )
            }
            _networkShares.value = credentialVault.loadShares()
            _events.emit(MainUiEvent.ShowMessage("Saved share \"$name\" (Keystore encrypted)"))
        }
    }

    fun deleteNetworkShare(id: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { credentialVault.deleteShare(id) }
            _networkShares.value = credentialVault.loadShares()
            if (_webDavCurrentShare.value?.id == id) {
                _webDavCurrentShare.value = null
                _webDavEntries.value = emptyList()
                _webDavCurrentUrl.value = null
            }
        }
    }

    fun browseWebDav(share: NetworkShareConfig, targetUrl: String? = null) {
        if (!share.protocol.equals("WEBDAV", ignoreCase = true)) {
            viewModelScope.launch {
                _events.emit(MainUiEvent.ShowMessage("${share.protocol} shares store encrypted connection profiles; direct stream playback works via HTTP/HTTPS/HLS/DASH/RTSP/WebDAV URLs."))
            }
            return
        }
        val url = targetUrl ?: share.baseUrl
        _webDavCurrentShare.value = share
        _webDavCurrentUrl.value = url
        _webDavLoading.value = true
        viewModelScope.launch {
            val passwordResult = withContext(Dispatchers.IO) { credentialVault.decryptPasswordResult(share) }
            val password = passwordResult.getOrElse { err ->
                _webDavLoading.value = false
                _events.emit(MainUiEvent.ShowMessage(err.localizedMessage ?: "Could not decrypt share credentials. Please edit and re-save this share."))
                return@launch
            }
            webDavClient.listDirectory(url, share.username, password)
                .onSuccess { entries ->
                    _webDavEntries.value = entries
                    _webDavLoading.value = false
                }
                .onFailure { t ->
                    _webDavLoading.value = false
                    _events.emit(MainUiEvent.ShowMessage(t.localizedMessage ?: "WebDAV connection failed"))
                }
        }
    }

    fun closeWebDavBrowser() {
        _webDavCurrentShare.value = null
        _webDavCurrentUrl.value = null
        _webDavEntries.value = emptyList()
    }

    fun playWebDavEntry(share: NetworkShareConfig, entry: WebDavEntry) {
        viewModelScope.launch {
            val passwordResult = withContext(Dispatchers.IO) { credentialVault.decryptPasswordResult(share) }
            val password = passwordResult.getOrElse { err ->
                _events.emit(MainUiEvent.ShowMessage(err.localizedMessage ?: "Could not decrypt share credentials. Please edit and re-save this share."))
                return@launch
            }
            playNetworkStream(
                url = entry.url,
                title = entry.name.substringBeforeLast('.'),
                save = true,
                username = share.username,
                password = password
            )
        }
    }

    fun lookupOnlineMetadata(title: String, targetMediaId: String? = null) {
        if (!preferences.value.onlineMetadataEnabled) {
            viewModelScope.launch {
                _events.emit(MainUiEvent.ShowMessage("Enable Online Metadata Lookup in Settings > Subtitles & Online Providers first."))
            }
            return
        }
        _onlineMetadataLoading.value = true
        viewModelScope.launch {
            onlineMetadataClient.lookupByTitle(title, preferences.value.omdbApiKey)
                .onSuccess { match ->
                    _onlineMetadataMatch.value = match
                    _onlineMetadataLoading.value = false
                    if (targetMediaId != null) {
                        libraryRepository.updateUserMetadata(
                            mediaId = targetMediaId,
                            title = match.title,
                            year = match.year,
                            description = match.plot,
                            posterUrl = match.posterUrl
                        )
                        _events.emit(MainUiEvent.ShowMessage("Applied online metadata for \"${match.title}\""))
                    }
                }
                .onFailure { t ->
                    _onlineMetadataLoading.value = false
                    _events.emit(MainUiEvent.ShowMessage(t.localizedMessage ?: "Metadata lookup failed"))
                }
        }
    }

    fun clearOnlineMetadataMatch() {
        _onlineMetadataMatch.value = null
    }

    fun searchOnlineSubtitles(query: String, languageCode: String) {
        _onlineSubtitleSearching.value = true
        _onlineSubtitleStatus.value = null
        viewModelScope.launch {
            when (val outcome = openSubtitlesClient.search(query, languageCode, preferences.value.openSubtitlesApiKey)) {
                is SubtitleSearchOutcome.MissingApiKey -> {
                    _onlineSubtitleSearching.value = false
                    _onlineSubtitleStatus.value = "Add your free OpenSubtitles API key in Settings > Subtitles & Online Providers."
                }
                is SubtitleSearchOutcome.Error -> {
                    _onlineSubtitleSearching.value = false
                    _onlineSubtitleStatus.value = outcome.message
                }
                is SubtitleSearchOutcome.Success -> {
                    _onlineSubtitleSearching.value = false
                    _onlineSubtitles.value = outcome.results
                    _onlineSubtitleStatus.value = if (outcome.results.isEmpty()) "No matching subtitles found." else "Found ${outcome.results.size} subtitle(s)."
                }
            }
        }
    }

    fun downloadOnlineSubtitle(result: OnlineSubtitleResult) {
        viewModelScope.launch {
            openSubtitlesClient.downloadSubtitle(result, preferences.value.openSubtitlesApiKey)
                .onSuccess { file ->
                    _events.emit(MainUiEvent.ShowMessage("Downloaded ${file.name} to app storage"))
                }
                .onFailure { t ->
                    _events.emit(MainUiEvent.ShowMessage(t.localizedMessage ?: "Download failed"))
                }
        }
    }

    fun exportBackupToUri(destUri: Uri) {
        viewModelScope.launch {
            backupManager.exportBackupToUri(destUri)
                .onSuccess { count -> _events.emit(MainUiEvent.ShowMessage("Backed up $count item(s)")) }
                .onFailure { t -> _events.emit(MainUiEvent.ShowMessage(t.localizedMessage ?: "Backup export failed")) }
        }
    }

    fun importBackupFromUri(srcUri: Uri) {
        viewModelScope.launch {
            backupManager.importBackupFromUri(srcUri)
                .onSuccess { count -> _events.emit(MainUiEvent.ShowMessage("Restored $count item(s)")) }
                .onFailure { t -> _events.emit(MainUiEvent.ShowMessage(t.localizedMessage ?: "Backup import failed")) }
        }
    }

    fun clearAllLocalData() {
        viewModelScope.launch {
            libraryRepository.clearAllLocalData()
            thumbnailEngine.clearPreviewCache()
            _events.emit(MainUiEvent.ShowMessage("All local library records cleared (device video files kept)"))
        }
    }

    fun setHomeSectionOrder(order: List<String>) = viewModelScope.launch {
        preferencesRepository.setHomeSectionOrder(order)
    }

    fun clearHistory() = viewModelScope.launch { libraryRepository.clearHistory() }
    fun deleteHistoryItem(id: Long) = viewModelScope.launch { libraryRepository.deleteHistoryItem(id) }
    fun deleteNetworkStream(id: Long) = viewModelScope.launch { libraryRepository.deleteNetworkStream(id) }

    fun clearThumbnailCache() {
        thumbnailEngine.clearPreviewCache()
        viewModelScope.launch { _events.emit(MainUiEvent.ShowMessage("Thumbnail cache cleared")) }
    }

    fun exportDiagnostics() {
        val file = diagnostics.exportReport()
        viewModelScope.launch { _events.emit(MainUiEvent.ShowMessage("Diagnostics exported: ${file.name}")) }
    }

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { preferencesRepository.setThemeMode(mode) }

    fun validatePrivatePin(pin: String): String? = VaultPinHasher.validatePin(pin)

    fun setPrivatePin(pin: String) = viewModelScope.launch {
        val hashed = withContext(Dispatchers.Default) { privateVaultManager.hashPin(pin) }
        preferencesRepository.setPrivatePinHash(hashed)
    }

    suspend fun verifyPrivatePinWithThrottling(pin: String): PinVerificationResult {
        val prefs = preferences.value
        val now = System.currentTimeMillis()
        val remaining = PinThrottlePolicy.remainingLockoutMs(prefs.privatePinLockoutUntilMs, now)
        if (remaining > 0L) {
            return PinVerificationResult(
                isValid = false,
                isLockedOut = true,
                remainingLockoutMs = remaining
            )
        }
        val result = withContext(Dispatchers.Default) {
            privateVaultManager.verifyPinWithMigration(pin, prefs.privatePinHash)
        }
        if (result.isValid) {
            if (result.migratedHash != null) {
                preferencesRepository.setPrivatePinHash(result.migratedHash)
            } else if (prefs.privatePinFailedAttempts > 0 || prefs.privatePinLockoutUntilMs > 0L) {
                preferencesRepository.resetPrivatePinLockout()
            }
            return result
        }
        val update = PinThrottlePolicy.recordFailure(prefs.privatePinFailedAttempts, now)
        preferencesRepository.setPrivatePinLockoutState(update.failedAttempts, update.lockoutUntilMs)
        return result.copy(
            isLockedOut = update.lockoutDurationMs > 0L,
            remainingLockoutMs = update.lockoutDurationMs
        )
    }

    fun verifyPrivatePin(pin: String): Boolean =
        privateVaultManager.verifyPin(pin, preferences.value.privatePinHash)

    fun mediaAccessLevel(): MediaAccessLevel = permissionManager.mediaAccessLevel()
}

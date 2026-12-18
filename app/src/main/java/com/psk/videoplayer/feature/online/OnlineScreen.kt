package com.psk.videoplayer.feature.online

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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.psk.videoplayer.MainViewModel
import com.psk.videoplayer.core.common.Formatters
import com.psk.videoplayer.core.network.OriginAuthMatcher
import java.util.Locale

private enum class OnlineTab(val label: String) {
    STREAMS("Streams"),
    SHARES("Network Shares"),
    SUBTITLES("Online Subtitles"),
    CAST_METADATA("Metadata & Cast")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnlineScreen(
    viewModel: MainViewModel
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val recentStreams by viewModel.recentStreams.collectAsStateWithLifecycle()
    val castDevices by viewModel.castDevices.collectAsStateWithLifecycle()
    val networkShares by viewModel.networkShares.collectAsStateWithLifecycle()
    val webDavEntries by viewModel.webDavEntries.collectAsStateWithLifecycle()
    val webDavLoading by viewModel.webDavLoading.collectAsStateWithLifecycle()
    val webDavShare by viewModel.webDavCurrentShare.collectAsStateWithLifecycle()
    val webDavCurrentUrl by viewModel.webDavCurrentUrl.collectAsStateWithLifecycle()
    val onlineSubtitles by viewModel.onlineSubtitles.collectAsStateWithLifecycle()
    val onlineSubtitleStatus by viewModel.onlineSubtitleStatus.collectAsStateWithLifecycle()
    val onlineSubtitleSearching by viewModel.onlineSubtitleSearching.collectAsStateWithLifecycle()
    val onlineMetadataMatch by viewModel.onlineMetadataMatch.collectAsStateWithLifecycle()
    val onlineMetadataLoading by viewModel.onlineMetadataLoading.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf(OnlineTab.STREAMS) }

    var streamUrl by remember { mutableStateOf("") }
    var streamTitle by remember { mutableStateOf("") }
    var streamUser by remember { mutableStateOf("") }
    var streamPass by remember { mutableStateOf("") }
    var showStreamAuth by remember { mutableStateOf(false) }
    var saveStream by remember { mutableStateOf(true) }

    var showAddShareDialog by remember { mutableStateOf(false) }
    var pendingCleartextAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingCleartextUrl by remember { mutableStateOf<String?>(null) }

    var subQuery by remember { mutableStateOf("") }
    var subLang by remember { mutableStateOf(prefs.subtitleDefaultLang) }
    var metaQuery by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Online & Network") },
            actions = {
                IconButton(onClick = { viewModel.castManager.refreshRoutes() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh Cast devices")
                }
            }
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(OnlineTab.entries, key = { it.name }) { tab ->
                FilterChip(
                    selected = activeTab == tab,
                    onClick = { activeTab = tab },
                    label = { Text(tab.label) }
                )
            }
        }

        when (activeTab) {
            OnlineTab.STREAMS -> {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Open Network Stream (HTTP, HTTPS, HLS, DASH, RTSP)", style = MaterialTheme.typography.titleMedium)
                                OutlinedTextField(
                                    value = streamUrl,
                                    onValueChange = { streamUrl = it },
                                    label = { Text("Stream URL (e.g. https://.../playlist.m3u8)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = streamTitle,
                                    onValueChange = { streamTitle = it },
                                    label = { Text("Optional Stream Name") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                TextButton(onClick = { showStreamAuth = !showStreamAuth }) {
                                    Text(if (showStreamAuth) "Hide Authentication" else "Add Basic Auth (Optional)")
                                }
                                if (showStreamAuth) {
                                    OutlinedTextField(
                                        value = streamUser,
                                        onValueChange = { streamUser = it },
                                        label = { Text("Username") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = streamPass,
                                        onValueChange = { streamPass = it },
                                        label = { Text("Password") },
                                        visualTransformation = PasswordVisualTransformation(),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = saveStream, onCheckedChange = { saveStream = it })
                                    Text("Save to recent & bookmarked streams")
                                }
                                Button(
                                    onClick = {
                                        val candidate = streamUrl.trim()
                                        val launch = {
                                            viewModel.playNetworkStream(candidate, streamTitle, saveStream, streamUser, streamPass)
                                        }
                                        if (OriginAuthMatcher.isCleartextHttpUrl(candidate)) {
                                            pendingCleartextUrl = candidate
                                            pendingCleartextAction = launch
                                        } else {
                                            launch()
                                        }
                                    },
                                    enabled = streamUrl.trim().isNotEmpty(),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Play Network Stream")
                                }
                            }
                        }
                    }

                    if (recentStreams.isNotEmpty()) {
                        item {
                            HorizontalDivider()
                            Spacer(Modifier.height(6.dp))
                            Text("Recent & Saved Streams", style = MaterialTheme.typography.titleMedium)
                        }
                        items(recentStreams, key = { it.id }) { stream ->
                            ListItem(
                                headlineContent = { Text(stream.title) },
                                supportingContent = { Text("${stream.protocol} • ${stream.url}") },
                                trailingContent = {
                                    IconButton(onClick = { viewModel.deleteNetworkStream(stream.id) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete stream")
                                    }
                                },
                                modifier = Modifier.clickable {
                                    val launch = {
                                        viewModel.playNetworkStream(stream.url, stream.title, stream.isSaved)
                                    }
                                    if (OriginAuthMatcher.isCleartextHttpUrl(stream.url)) {
                                        pendingCleartextUrl = stream.url
                                        pendingCleartextAction = launch
                                    } else {
                                        launch()
                                    }
                                }
                            )
                        }
                    }
                    if (pendingCleartextAction != null && pendingCleartextUrl != null) {
                        item {
                            AlertDialog(
                                onDismissRequest = {
                                    pendingCleartextAction = null
                                    pendingCleartextUrl = null
                                },
                                title = { Text("Unencrypted Stream Warning") },
                                text = {
                                    Text(
                                        "This link uses unencrypted HTTP/RTSP instead of HTTPS. Network traffic and any credentials entered for this source could be observed on shared Wi-Fi. Continue anyway?\n\n${pendingCleartextUrl}"
                                    )
                                },
                                confirmButton = {
                                    Button(onClick = {
                                        val run = pendingCleartextAction
                                        pendingCleartextAction = null
                                        pendingCleartextUrl = null
                                        run?.invoke()
                                    }) {
                                        Text("Open Stream")
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = {
                                        pendingCleartextAction = null
                                        pendingCleartextUrl = null
                                    }) {
                                        Text("Cancel")
                                    }
                                }
                            )
                        }
                    }
                }
            }

            OnlineTab.SHARES -> {
                if (webDavShare != null) {
                    val activeShare = webDavShare!!
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { viewModel.closeWebDavBrowser() }) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to shares")
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(activeShare.name, style = MaterialTheme.typography.titleMedium)
                                Text(webDavCurrentUrl ?: activeShare.baseUrl, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { viewModel.browseWebDav(activeShare, webDavCurrentUrl) }) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Reload directory")
                            }
                        }
                        if (webDavLoading) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(webDavEntries, key = { it.url }) { entry ->
                                ListItem(
                                    leadingContent = {
                                        Icon(
                                            if (entry.isDirectory) Icons.Rounded.Folder else Icons.Rounded.Movie,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    headlineContent = { Text(entry.name) },
                                    supportingContent = {
                                        Text(if (entry.isDirectory) "Directory" else Formatters.formatFileSize(entry.sizeBytes))
                                    },
                                    modifier = Modifier.clickable {
                                        if (entry.isDirectory) {
                                            viewModel.browseWebDav(activeShare, entry.url)
                                        } else {
                                            viewModel.playWebDavEntry(activeShare, entry)
                                        }
                                    }
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Encrypted Network Shares", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Credentials are encrypted with Android Keystore AES-256-GCM. WebDAV shares support live directory browsing and authenticated Media3 playback.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(onClick = { showAddShareDialog = true }) {
                                        Icon(Icons.Rounded.Add, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Add Network Share")
                                    }
                                }
                            }
                        }
                        items(networkShares, key = { it.id }) { share ->
                            ListItem(
                                leadingContent = { Icon(Icons.Rounded.Storage, contentDescription = null) },
                                headlineContent = { Text(share.name) },
                                supportingContent = { Text("${share.protocol} • ${share.baseUrl}") },
                                trailingContent = {
                                    IconButton(onClick = { viewModel.deleteNetworkShare(share.id) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete share")
                                    }
                                },
                                modifier = Modifier.clickable { viewModel.browseWebDav(share) }
                            )
                        }
                    }
                }
            }

            OnlineTab.SUBTITLES -> {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("OpenSubtitles Lookup", style = MaterialTheme.typography.titleMedium)
                                OutlinedTextField(
                                    value = subQuery,
                                    onValueChange = { subQuery = it },
                                    label = { Text("Movie / Episode / Release Title") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("en", "hi", "es", "fr", "de", "ja", "ko", "ar").forEach { code ->
                                        FilterChip(
                                            selected = subLang == code,
                                            onClick = { subLang = code },
                                            label = { Text(code.uppercase(Locale.US)) }
                                        )
                                    }
                                }
                                Button(
                                    onClick = { viewModel.searchOnlineSubtitles(subQuery, subLang) },
                                    enabled = !onlineSubtitleSearching && subQuery.isNotBlank(),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.Search, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Search Subtitles")
                                }
                                if (onlineSubtitleSearching) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                onlineSubtitleStatus?.let {
                                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    items(onlineSubtitles, key = { it.fileId }) { res ->
                        ListItem(
                            headlineContent = { Text(res.releaseName) },
                            supportingContent = { Text("${res.language.uppercase(Locale.US)} • ${res.format} • ${res.downloadCount} downloads") },
                            trailingContent = {
                                OutlinedButton(onClick = { viewModel.downloadOnlineSubtitle(res) }) {
                                    Text("Save")
                                }
                            }
                        )
                    }
                }
            }

            OnlineTab.CAST_METADATA -> {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Cast & External Display Devices", style = MaterialTheme.typography.titleMedium)
                                if (castDevices.isEmpty()) {
                                    Text(
                                        "No MediaRouter or external presentation displays currently detected.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    castDevices.forEach { dev ->
                                        ListItem(
                                            leadingContent = { Icon(Icons.Rounded.Cast, contentDescription = null) },
                                            headlineContent = { Text(dev.name) },
                                            supportingContent = { Text(dev.description) },
                                            trailingContent = {
                                                if (dev.isConnected) {
                                                    OutlinedButton(onClick = { viewModel.castManager.disconnect() }) { Text("Disconnect") }
                                                } else {
                                                    Button(onClick = { viewModel.castManager.selectDevice(dev.id) }) { Text("Connect") }
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Optional Metadata Lookup (OMDb)", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Strictly opt-in using your own free OMDb API key configured in Settings. PSK never uploads your local files.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedTextField(
                                    value = metaQuery,
                                    onValueChange = { metaQuery = it },
                                    label = { Text("Movie or Series Title") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = { viewModel.lookupOnlineMetadata(metaQuery) },
                                    enabled = !onlineMetadataLoading && metaQuery.isNotBlank()
                                ) {
                                    Text("Lookup Metadata")
                                }
                                if (onlineMetadataLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                onlineMetadataMatch?.let { match ->
                                    HorizontalDivider()
                                    Text("${match.title} (${match.year ?: "—"})", style = MaterialTheme.typography.titleMedium)
                                    match.genre?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
                                    match.plot?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddShareDialog) {
        var name by remember { mutableStateOf("") }
        var protocol by remember { mutableStateOf("WEBDAV") }
        var url by remember { mutableStateOf("https://") }
        var user by remember { mutableStateOf("") }
        var pass by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddShareDialog = false },
            title = { Text("Add Network Share") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("WEBDAV", "SMB", "FTP").forEach { p ->
                            FilterChip(selected = protocol == p, onClick = { protocol = p }, label = { Text(p) })
                        }
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Display Name") }, singleLine = true)
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Server / Share URL") }, singleLine = true)
                    OutlinedTextField(value = user, onValueChange = { user = it }, label = { Text("Username") }, singleLine = true)
                    OutlinedTextField(
                        value = pass,
                        onValueChange = { pass = it },
                        label = { Text("Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveNetworkShare(
                            name = name.ifBlank { protocol },
                            protocol = protocol,
                            baseUrl = url,
                            username = user,
                            rawPassword = pass
                        )
                        showAddShareDialog = false
                    },
                    enabled = url.trim().isNotEmpty()
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddShareDialog = false }) { Text("Cancel") } }
        )
    }
}

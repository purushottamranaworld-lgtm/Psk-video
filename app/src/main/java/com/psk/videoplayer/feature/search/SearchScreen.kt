package com.psk.videoplayer.feature.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.psk.videoplayer.MainViewModel
import com.psk.videoplayer.core.designsystem.PskEmptyState
import com.psk.videoplayer.core.designsystem.PskVideoCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenVideoDetails: (String) -> Unit
) {
    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    val results by viewModel.searchResults.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                OutlinedTextField(
                    value = query,
                    onValueChange = { viewModel.updateSearchQuery(it) },
                    placeholder = { Text("Search videos, folders, series...") },
                    singleLine = true,
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear query")
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
            }
        )

        if (query.isBlank() && prefs.recentSearches.isNotEmpty()) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Recent Searches", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { viewModel.clearSearchHistory() }) { Text("Clear") }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    prefs.recentSearches.forEach { term ->
                        AssistChip(
                            onClick = { viewModel.updateSearchQuery(term) },
                            label = { Text(term) },
                            leadingIcon = { Icon(Icons.Rounded.History, contentDescription = null) }
                        )
                    }
                }
            }
        }

        if (results.isEmpty() && query.isNotBlank()) {
            PskEmptyState(
                title = "No results for \"$query\"",
                subtitle = "Searched indexed filenames, titles, folders, and series names.",
                modifier = Modifier.fillMaxSize()
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(results, key = { it.mediaId }) { video ->
                    PskVideoCard(
                        video = video,
                        imageLoader = viewModel.thumbnailEngine.imageLoader,
                        compact = true,
                        onClick = {
                            if (query.isNotBlank()) viewModel.submitSearchQuery(query)
                            viewModel.openPlayer(video, results)
                        },
                        onLongClick = { onOpenVideoDetails(video.mediaId) },
                        onMoreClick = { onOpenVideoDetails(video.mediaId) }
                    )
                }
            }
        }
    }
}

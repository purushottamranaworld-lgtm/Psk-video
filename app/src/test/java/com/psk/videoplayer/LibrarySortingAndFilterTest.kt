package com.psk.videoplayer

import com.google.common.truth.Truth.assertThat
import com.psk.videoplayer.core.database.entity.VideoEntity
import com.psk.videoplayer.core.datastore.VideoSortField
import com.psk.videoplayer.data.repository.LibraryRepository
import com.psk.videoplayer.data.repository.VideoFilterOptions
import org.junit.Test

class LibrarySortingAndFilterTest {

    private fun sampleVideo(
        id: String,
        name: String,
        durationMs: Long,
        sizeBytes: Long,
        height: Int,
        watched: Boolean = false,
        fav: Boolean = false
    ) = VideoEntity(
        mediaId = id,
        contentUri = "content://media/$id",
        folderId = "f1",
        folderName = "Movies",
        relativePath = "Movies/",
        displayName = name,
        title = name.substringBeforeLast('.'),
        durationMs = durationMs,
        fileSizeBytes = sizeBytes,
        mimeType = "video/mp4",
        container = "MP4",
        width = (height * 16) / 9,
        height = height,
        dateAdded = 1000L,
        dateModified = 1000L,
        isWatched = watched,
        isFavourite = fav
    )

    @Test
    fun sortByDurationDescending_ordersLongestFirst() {
        val list = listOf(
            sampleVideo("1", "Short.mp4", 10_000L, 100L, 720),
            sampleVideo("2", "Long.mp4", 120_000L, 500L, 1080)
        )
        val sorted = LibraryRepository.sortAndFilter(
            videos = list,
            sortField = VideoSortField.DURATION,
            ascending = false,
            filter = VideoFilterOptions()
        )
        assertThat(sorted.map { it.mediaId }).containsExactly("2", "1").inOrder()
    }

    @Test
    fun filterByMinHeightAndFavourites_filtersAccurately() {
        val list = listOf(
            sampleVideo("1", "HD.mp4", 10_000L, 100L, 720, fav = true),
            sampleVideo("2", "4K.mp4", 10_000L, 100L, 2160, fav = true),
            sampleVideo("3", "4K_no_fav.mp4", 10_000L, 100L, 2160, fav = false)
        )
        val filtered = LibraryRepository.sortAndFilter(
            videos = list,
            sortField = VideoSortField.NAME,
            ascending = true,
            filter = VideoFilterOptions(minHeight = 1080, favouritesOnly = true)
        )
        assertThat(filtered.map { it.mediaId }).containsExactly("2")
    }
}

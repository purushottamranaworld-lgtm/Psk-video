package com.psk.videoplayer

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.ColorInfo
import androidx.media3.common.util.UnstableApi
import com.google.common.truth.Truth.assertThat
import com.psk.videoplayer.core.hdr.ContentHdrFormat
import com.psk.videoplayer.core.hdr.HdrCapabilityInspector
import com.psk.videoplayer.data.backup.BackupBookmark
import com.psk.videoplayer.data.backup.BackupCollection
import com.psk.videoplayer.data.backup.BackupPlaylist
import com.psk.videoplayer.data.backup.PskLibraryBackup
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@androidx.annotation.OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
class BackupSerializationAndHdrTest {

    @Test
    fun backupJsonRoundTrip_preservesPlaylistsCollectionsAndBookmarks() {
        val original = PskLibraryBackup(
            schemaVersion = 1,
            exportedAtMs = 1_700_000_000_000L,
            playlists = listOf(
                BackupPlaylist(
                    playlistId = "pl-1",
                    name = "Weekend Watchlist",
                    description = "4K demos",
                    itemUris = listOf("content://media/external/video/media/101")
                )
            ),
            collections = listOf(
                BackupCollection("col-1", "Planet Earth", "SERIES", "Documentary")
            ),
            bookmarks = listOf(
                BackupBookmark("content://media/external/video/media/101", 45_000L, "Opening Scene", "Great HDR")
            )
        )

        val json = Json { prettyPrint = true; ignoreUnknownKeys = true }
        val encoded = json.encodeToString(original)
        val decoded = json.decodeFromString<PskLibraryBackup>(encoded)

        assertThat(decoded).isEqualTo(original)
    }

    @Test
    fun hdrInspector_identifiesDolbyVisionHdr10AndHlg() {
        val ctx: Context = RuntimeEnvironment.getApplication()
        val inspector = HdrCapabilityInspector(ctx)

        assertThat(inspector.detectContentFormat(null, "video/dolby-vision", "dvhe.08.06"))
            .isEqualTo(ContentHdrFormat.DOLBY_VISION)

        val pqColor = ColorInfo.Builder()
            .setColorSpace(C.COLOR_SPACE_BT2020)
            .setColorTransfer(C.COLOR_TRANSFER_ST2084)
            .setColorRange(C.COLOR_RANGE_LIMITED)
            .build()
        assertThat(inspector.detectContentFormat(pqColor, "video/hevc", "hvc1"))
            .isEqualTo(ContentHdrFormat.HDR10)

        val hlgColor = ColorInfo.Builder()
            .setColorSpace(C.COLOR_SPACE_BT2020)
            .setColorTransfer(C.COLOR_TRANSFER_HLG)
            .setColorRange(C.COLOR_RANGE_LIMITED)
            .build()
        assertThat(inspector.detectContentFormat(hlgColor, "video/hevc", "hvc1"))
            .isEqualTo(ContentHdrFormat.HLG)

        assertThat(inspector.detectContentFormat(null, "video/avc", "avc1"))
            .isEqualTo(ContentHdrFormat.SDR)
    }
}

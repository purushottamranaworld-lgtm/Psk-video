package com.psk.videoplayer

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.ColorInfo
import androidx.media3.common.util.UnstableApi
import com.google.common.truth.Truth.assertThat
import com.psk.videoplayer.core.hdr.ContentHdrFormat
import com.psk.videoplayer.core.hdr.DisplayHdrCapabilities
import com.psk.videoplayer.core.hdr.HdrAssessmentPlanner
import com.psk.videoplayer.core.hdr.HdrCapabilityInspector
import com.psk.videoplayer.core.hdr.ToneMappingStatus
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
        assertThat(inspector.detectContentFormat(pqColor, "video/hevc", "hvc1", hasHdr10PlusDynamicMetadata = true))
            .isEqualTo(ContentHdrFormat.HDR10_PLUS)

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

    @Test
    fun hdrPlanner_neverClaimsToneMappingActiveWithoutDecoderConfirmation() {
        val sdrOnlyDisplay = DisplayHdrCapabilities(false, false, false, false, 0f, 0f)
        val hdr10Display = DisplayHdrCapabilities(true, false, false, false, 1000f, 0.01f)

        val sdr = HdrAssessmentPlanner.assess(ContentHdrFormat.SDR, sdrOnlyDisplay, forceSdrToneMap = false)
        assertThat(sdr.toneMappingStatus).isEqualTo(ToneMappingStatus.NOT_REQUIRED)
        assertThat(sdr.toneMappingApplied).isFalse()

        val mismatchUnconfirmed = HdrAssessmentPlanner.assess(ContentHdrFormat.HDR10, sdrOnlyDisplay, forceSdrToneMap = false)
        assertThat(mismatchUnconfirmed.isNativeHdrOutputActive).isFalse()
        assertThat(mismatchUnconfirmed.toneMappingRequested).isTrue()
        assertThat(mismatchUnconfirmed.toneMappingStatus).isEqualTo(ToneMappingStatus.REQUESTED_NOT_CONFIRMED)
        assertThat(mismatchUnconfirmed.toneMappingApplied).isFalse()

        val confirmed = HdrAssessmentPlanner.assess(
            ContentHdrFormat.HDR10,
            sdrOnlyDisplay,
            forceSdrToneMap = true,
            toneMappingConfirmedByDecoder = true
        )
        assertThat(confirmed.toneMappingStatus).isEqualTo(ToneMappingStatus.ACTIVE)
        assertThat(confirmed.toneMappingApplied).isTrue()

        val unsupported = HdrAssessmentPlanner.assess(
            ContentHdrFormat.HDR10,
            sdrOnlyDisplay,
            forceSdrToneMap = true,
            toneMappingConfirmedByDecoder = false
        )
        assertThat(unsupported.toneMappingStatus).isEqualTo(ToneMappingStatus.UNSUPPORTED)
        assertThat(unsupported.toneMappingApplied).isFalse()

        val nativeEligible = HdrAssessmentPlanner.assess(ContentHdrFormat.HDR10, hdr10Display, forceSdrToneMap = false)
        assertThat(nativeEligible.isNativeHdrOutputActive).isTrue()
        assertThat(nativeEligible.toneMappingStatus).isEqualTo(ToneMappingStatus.NOT_REQUIRED)

        val dvBlocked = HdrAssessmentPlanner.assess(
            ContentHdrFormat.DOLBY_VISION,
            DisplayHdrCapabilities(true, true, true, true, 1200f, 0.01f),
            forceSdrToneMap = false,
            dolbyVisionOutputSupported = false
        )
        assertThat(dvBlocked.isNativeHdrOutputActive).isFalse()
        assertThat(dvBlocked.toneMappingStatus).isEqualTo(ToneMappingStatus.REQUESTED_NOT_CONFIRMED)
    }
}

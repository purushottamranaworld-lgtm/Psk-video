package com.psk.videoplayer

import com.google.common.truth.Truth.assertThat
import com.psk.videoplayer.core.artwork.ThumbnailCacheSizer
import com.psk.videoplayer.core.datastore.DecoderMode
import com.psk.videoplayer.core.decoder.DecoderSelector
import com.psk.videoplayer.core.network.OriginAuthMatcher
import com.psk.videoplayer.core.subtitles.SubtitleFileSanitizer
import org.junit.Test

class DecoderThumbnailAndNetworkTest {

    private data class FakeCodec(val name: String, val hw: Boolean)

    @Test
    fun decoderSelector_reportsFallbackHonestlyForEmptyCategoriesAndMixedLists() {
        val swOnly = listOf(FakeCodec("c2.android.avc.decoder", hw = false))
        val hwReqFallback = DecoderSelector.select(swOnly, DecoderMode.HARDWARE) { it.hw }
        assertThat(hwReqFallback.requestedMode).isEqualTo(DecoderMode.HARDWARE)
        assertThat(hwReqFallback.effectiveMode).isEqualTo(DecoderMode.SOFTWARE)
        assertThat(hwReqFallback.fallbackUsed).isTrue()
        assertThat(hwReqFallback.explanation).contains("software")

        val hwOnly = listOf(FakeCodec("c2.qti.avc.decoder", hw = true))
        val swReqFallback = DecoderSelector.select(hwOnly, DecoderMode.SOFTWARE) { it.hw }
        assertThat(swReqFallback.requestedMode).isEqualTo(DecoderMode.SOFTWARE)
        assertThat(swReqFallback.effectiveMode).isEqualTo(DecoderMode.HARDWARE)
        assertThat(swReqFallback.fallbackUsed).isTrue()
        assertThat(swReqFallback.explanation).contains("hardware")

        val mixed = hwOnly + swOnly
        val hwDirect = DecoderSelector.select(mixed, DecoderMode.HARDWARE) { it.hw }
        assertThat(hwDirect.effectiveMode).isEqualTo(DecoderMode.HARDWARE)
        assertThat(hwDirect.fallbackUsed).isFalse()
        assertThat(hwDirect.selectedCodecs).containsExactlyElementsIn(hwOnly)

        val empty = DecoderSelector.select(emptyList<FakeCodec>(), DecoderMode.HARDWARE) { it.hw }
        assertThat(empty.selectedCodecs).isEmpty()
        assertThat(empty.fallbackUsed).isTrue()
    }

    @Test
    fun thumbnailCacheSizer_boundsMemoryAndComputesBucketKeysAndScaling() {
        assertThat(ThumbnailCacheSizer.PREVIEW_CACHE_MAX_KB).isEqualTo(24 * 1024)
        assertThat(ThumbnailCacheSizer.sizeInKb(0)).isEqualTo(1)
        assertThat(ThumbnailCacheSizer.sizeInKb(240 * 136 * 4)).isEqualTo(127)

        val keyA = ThumbnailCacheSizer.cacheKey("content://v/1", 4_100L)
        val keyB = ThumbnailCacheSizer.cacheKey("content://v/1", 5_900L)
        val keyC = ThumbnailCacheSizer.cacheKey("content://v/1", 6_100L)
        assertThat(keyA).isEqualTo(keyB)
        assertThat(keyA).isNotEqualTo(keyC)

        val (w, h) = ThumbnailCacheSizer.computeScaledDimensions(3840, 2160)
        assertThat(w).isAtMost(ThumbnailCacheSizer.MAX_PREVIEW_WIDTH)
        assertThat(h).isAtMost(ThumbnailCacheSizer.MAX_PREVIEW_HEIGHT)
    }

    @Test
    fun originAuthMatcher_blocksPrefixCollisionAndCrossOriginRedirectCredentialLeak() {
        val headers = mapOf("https://example.com/media/stream.m3u8" to "Basic secret")

        // Same origin (explicit default port normalized) matches
        assertThat(OriginAuthMatcher.findMatchingHeader("https://example.com:443/media/seg1.ts", headers))
            .isEqualTo("Basic secret")

        // Prefix collision MUST NOT match
        assertThat(OriginAuthMatcher.findMatchingHeader("https://example.com.attacker.tld/seg1.ts", headers))
            .isNull()

        // Scheme downgrade MUST NOT match
        assertThat(OriginAuthMatcher.findMatchingHeader("http://example.com/media/seg1.ts", headers))
            .isNull()

        // Different port MUST NOT match
        assertThat(OriginAuthMatcher.findMatchingHeader("https://example.com:8443/media/seg1.ts", headers))
            .isNull()

        // Invalid schemes rejected, cleartext flagged
        assertThat(OriginAuthMatcher.isValidPlaybackUrl("javascript:alert(1)")).isFalse()
        assertThat(OriginAuthMatcher.isValidPlaybackUrl("data:text/html,hi")).isFalse()
        assertThat(OriginAuthMatcher.isValidPlaybackUrl("https://cdn.example.org/v.mp4")).isTrue()
        assertThat(OriginAuthMatcher.isCleartextHttpUrl("http://lan.local/video.mp4")).isTrue()
        assertThat(OriginAuthMatcher.isCleartextHttpUrl("https://lan.local/video.mp4")).isFalse()
    }

    @Test
    fun subtitleFileSanitizer_preventsPathTraversalAndRejectsNonHttps() {
        val safe = SubtitleFileSanitizer.safeFileName(42L, "../../en", "exe")
        assertThat(safe).isEqualTo("os_42_en.srt")
        assertThat(safe).doesNotContain("..")
        assertThat(safe).doesNotContain("/")

        assertThat(SubtitleFileSanitizer.isSafeHttpsUrl("http://example.com/sub.srt")).isFalse()
        assertThat(SubtitleFileSanitizer.isSafeHttpsUrl("file:///etc/passwd")).isFalse()
        assertThat(SubtitleFileSanitizer.isSafeHttpsUrl("https://dl.opensubtitles.com/file.srt")).isTrue()
    }
}

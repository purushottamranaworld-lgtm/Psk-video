package com.psk.videoplayer

import com.google.common.truth.Truth.assertThat
import com.psk.videoplayer.core.common.Formatters
import com.psk.videoplayer.core.subtitles.SubtitleMatcher
import org.junit.Test

class FormattersAndSubtitlesTest {

    @Test
    fun formatDuration_formatsMinutesAndHours() {
        assertThat(Formatters.formatDuration(0L)).isEqualTo("0:00")
        assertThat(Formatters.formatDuration(65_000L)).isEqualTo("1:05")
        assertThat(Formatters.formatDuration(3_661_000L)).isEqualTo("1:01:01")
    }

    @Test
    fun resolutionLabel_detectsStandardBuckets() {
        assertThat(Formatters.resolutionLabel(3840, 2160)).isEqualTo("4K")
        assertThat(Formatters.resolutionLabel(1920, 1080)).isEqualTo("1080p")
        assertThat(Formatters.resolutionLabel(1280, 720)).isEqualTo("720p")
        assertThat(Formatters.resolutionLabel(0, 0)).isNull()
    }

    @Test
    fun subtitleMatcher_matchesExactAndLanguageSidecarsOnly() {
        val exact = SubtitleMatcher.matchCandidate("Movie.mp4", "Movie.srt")
        assertThat(exact).isNotNull()
        assertThat(exact?.format).isEqualTo("SRT")
        assertThat(exact?.language).isNull()

        val hindi = SubtitleMatcher.matchCandidate("Movie.mp4", "Movie.hi.ass")
        assertThat(hindi).isNotNull()
        assertThat(hindi?.language).isEqualTo("hi")
        assertThat(hindi?.format).isEqualTo("ASS")

        val unrelated = SubtitleMatcher.matchCandidate("Movie.mp4", "Movie 2.srt")
        assertThat(unrelated).isNull()
    }

    @Test
    fun subtitleMatcher_appliesDelaySafely() {
        assertThat(SubtitleMatcher.applyDelayOffset(1000L, 500L)).isEqualTo(1500L)
        assertThat(SubtitleMatcher.applyDelayOffset(200L, -500L)).isEqualTo(0L)
    }
}

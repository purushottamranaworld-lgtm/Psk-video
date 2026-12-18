package com.psk.videoplayer.core.subtitles

import java.util.Locale

data class MatchedSubtitleCandidate(
    val displayName: String,
    val language: String?,
    val format: String
)

object SubtitleMatcher {
    private val supportedExtensions = setOf("srt", "ass", "ssa", "vtt", "ttml", "dfxp")

    fun detectFormat(fileName: String): String? {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        return if (ext in supportedExtensions) ext.uppercase(Locale.US) else null
    }

    /**
     * Matches external subtitles strictly by normalized video stem:
     * - "Movie.mp4" matches "Movie.srt", "Movie.en.srt", "Movie.hi.ass", "Movie.eng.vtt"
     * - Does NOT match "Movie 2.srt" or "My Movie.srt"
     */
    fun matchCandidate(videoDisplayName: String, candidateFileName: String): MatchedSubtitleCandidate? {
        val format = detectFormat(candidateFileName) ?: return null
        val videoStem = videoDisplayName.substringBeforeLast('.').trim()
        val candidateStem = candidateFileName.substringBeforeLast('.').trim()

        if (videoStem.isEmpty() || candidateStem.isEmpty()) return null

        val lowerVideo = videoStem.lowercase(Locale.US)
        val lowerCandidate = candidateStem.lowercase(Locale.US)

        if (lowerCandidate == lowerVideo) {
            return MatchedSubtitleCandidate(candidateFileName, language = null, format = format)
        }

        if (lowerCandidate.startsWith("$lowerVideo.")) {
            val suffix = candidateStem.substring(videoStem.length + 1).trim()
            if (suffix.isNotEmpty() && !suffix.contains(' ')) {
                val lang = normalizeLanguageCode(suffix)
                return MatchedSubtitleCandidate(candidateFileName, language = lang, format = format)
            }
        }

        return null
    }

    fun normalizeLanguageCode(raw: String): String {
        return when (raw.lowercase(Locale.US)) {
            "en", "eng", "english" -> "en"
            "hi", "hin", "hindi" -> "hi"
            "es", "spa", "spanish" -> "es"
            "fr", "fre", "fra", "french" -> "fr"
            "de", "ger", "deu", "german" -> "de"
            "ja", "jpn", "japanese" -> "ja"
            "ko", "kor", "korean" -> "ko"
            "zh", "chi", "zho", "chinese" -> "zh"
            "ar", "ara", "arabic" -> "ar"
            "pt", "por", "portuguese" -> "pt"
            "ru", "rus", "russian" -> "ru"
            "bn", "ben", "bengali" -> "bn"
            "ta", "tam", "tamil" -> "ta"
            "te", "tel", "telugu" -> "te"
            "mr", "mar", "marathi" -> "mr"
            else -> raw.lowercase(Locale.US)
        }
    }

    fun applyDelayOffset(timestampMs: Long, delayMs: Long): Long {
        return (timestampMs + delayMs).coerceAtLeast(0L)
    }
}

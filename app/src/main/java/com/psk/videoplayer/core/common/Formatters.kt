package com.psk.videoplayer.core.common

import java.util.Locale
import java.util.concurrent.TimeUnit

object Formatters {
    fun formatDuration(ms: Long): String {
        if (ms <= 0L) return "0:00"
        val totalSeconds = TimeUnit.MILLISECONDS.toSeconds(ms)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    fun formatSignedDelay(ms: Long): String {
        return when {
            ms > 0 -> "+${ms} ms"
            ms < 0 -> "$ms ms"
            else -> "0 ms"
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
            else -> "$bytes B"
        }
    }

    fun resolutionLabel(width: Int, height: Int): String? {
        if (width <= 0 || height <= 0) return null
        val minDim = minOf(width, height)
        val maxDim = maxOf(width, height)
        return when {
            maxDim >= 3840 || minDim >= 2160 -> "4K"
            maxDim >= 2560 || minDim >= 1440 -> "1440p"
            maxDim >= 1920 || minDim >= 1080 -> "1080p"
            maxDim >= 1280 || minDim >= 720 -> "720p"
            minDim >= 480 -> "480p"
            else -> "${width}x${height}"
        }
    }

    fun bitrateLabel(bps: Long): String? {
        if (bps <= 0L) return null
        val mbps = bps / 1_000_000.0
        return if (mbps >= 1.0) {
            String.format(Locale.US, "%.1f Mbps", mbps)
        } else {
            String.format(Locale.US, "%.0f kbps", bps / 1_000.0)
        }
    }
}

enum class PskErrorCategory {
    UNSUPPORTED_CODEC,
    CORRUPT_FILE,
    DECODER_FAILURE,
    HDR_UNSUPPORTED,
    SUBTITLE_MISSING,
    SUBTITLE_MISMATCH,
    AV_DESYNC,
    FILE_DELETED,
    PERMISSION_DENIED,
    NETWORK_INTERRUPTED,
    CAST_DISCONNECTED,
    PIP_UNAVAILABLE,
    THUMBNAIL_FAILURE,
    DATABASE_MIGRATION,
    STORAGE_UNAVAILABLE,
    SERVICE_TERMINATED
}

data class PskErrorInfo(
    val category: PskErrorCategory,
    val title: String,
    val message: String,
    val suggestedAction: String? = null,
    val technicalDetail: String? = null
)

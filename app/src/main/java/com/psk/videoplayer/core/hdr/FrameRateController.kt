package com.psk.videoplayer.core.hdr

import android.os.Build
import android.view.Surface

object FrameRateController {
    /**
     * Applies Android 11+ (API 30+) native display frame-rate matching to a Surface
     * when supported by the OS and video stream reports a positive frame rate.
     */
    fun applyFrameRate(surface: Surface?, frameRate: Float, enabled: Boolean): Boolean {
        if (surface == null || !surface.isValid) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false

        return runCatching {
            val targetRate = if (enabled && frameRate > 0f) frameRate else 0f
            val compatibility = if (enabled && frameRate > 0f) {
                Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE
            } else {
                Surface.FRAME_RATE_COMPATIBILITY_DEFAULT
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                surface.setFrameRate(
                    targetRate,
                    compatibility,
                    Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS
                )
            } else {
                surface.setFrameRate(targetRate, compatibility)
            }
            true
        }.getOrDefault(false)
    }
}

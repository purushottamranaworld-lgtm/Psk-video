package com.psk.videoplayer.core.common

import android.app.Activity
import android.content.pm.ActivityInfo
import com.psk.videoplayer.core.datastore.OrientationMode

object OrientationController {
    fun applyOrientation(activity: Activity, mode: OrientationMode) {
        activity.requestedOrientation = when (mode) {
            OrientationMode.AUTO_ROTATE -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
            OrientationMode.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            OrientationMode.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            OrientationMode.REVERSE_PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
            OrientationMode.REVERSE_LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
            OrientationMode.SENSOR_LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            OrientationMode.SENSOR_PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            OrientationMode.LOCKED -> ActivityInfo.SCREEN_ORIENTATION_LOCKED
            OrientationMode.FOLLOW_DEVICE -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    fun nextRotatedMode(current: OrientationMode, clockwise: Boolean): OrientationMode {
        val ring = listOf(
            OrientationMode.PORTRAIT,
            OrientationMode.LANDSCAPE,
            OrientationMode.REVERSE_PORTRAIT,
            OrientationMode.REVERSE_LANDSCAPE
        )
        val idx = ring.indexOf(current).let { if (it == -1) 1 else it }
        val next = if (clockwise) (idx + 1) % ring.size else (idx - 1 + ring.size) % ring.size
        return ring[next]
    }
}

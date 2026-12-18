package com.psk.videoplayer

import com.google.common.truth.Truth.assertThat
import com.psk.videoplayer.feature.player.computeLongPressHoldSpeed
import org.junit.Test

class LongPressSpeedGestureTest {
    @Test
    fun slideRightIncreasesSpeed_slideLeftDecreasesSpeed() {
        val base = 2.0f
        val width = 500f

        assertThat(computeLongPressHoldSpeed(base, 0f, width, 1.0f)).isEqualTo(2.0f)

        val faster = computeLongPressHoldSpeed(base, 100f, width, 1.0f)
        assertThat(faster).isGreaterThan(base)
        assertThat(computeLongPressHoldSpeed(base, 500f, width, 1.0f)).isEqualTo(4.0f)

        val slower = computeLongPressHoldSpeed(base, -100f, width, 1.0f)
        assertThat(slower).isLessThan(base)
        assertThat(computeLongPressHoldSpeed(base, -500f, width, 1.0f)).isEqualTo(0.25f)
    }
}

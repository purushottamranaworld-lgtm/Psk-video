package com.psk.videoplayer

import com.google.common.truth.Truth.assertThat
import com.psk.videoplayer.core.common.OrientationController
import com.psk.videoplayer.core.datastore.OrientationMode
import org.junit.Test

class OrientationControllerTest {
    @Test
    fun rotateClockwise_cyclesThroughStandardOrientations() {
        val r1 = OrientationController.nextRotatedMode(OrientationMode.PORTRAIT, clockwise = true)
        assertThat(r1).isEqualTo(OrientationMode.LANDSCAPE)
        val r2 = OrientationController.nextRotatedMode(r1, clockwise = true)
        assertThat(r2).isEqualTo(OrientationMode.REVERSE_PORTRAIT)
        val r3 = OrientationController.nextRotatedMode(r2, clockwise = true)
        assertThat(r3).isEqualTo(OrientationMode.REVERSE_LANDSCAPE)
        val r4 = OrientationController.nextRotatedMode(r3, clockwise = true)
        assertThat(r4).isEqualTo(OrientationMode.PORTRAIT)
    }
}

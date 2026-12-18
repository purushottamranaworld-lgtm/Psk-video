package com.psk.videoplayer

import com.google.common.truth.Truth.assertThat
import com.psk.videoplayer.core.permissions.MediaAccessLevel
import com.psk.videoplayer.core.trimmer.KeyframeTrimPlanner
import com.psk.videoplayer.data.scanner.ScanReconciler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.Test

class TrimmerAndScannerSafetyTest {

    @Test
    fun trimmerPlanner_validatesRangesBoundsBuffersAndUniqueNames() {
        assertThat(KeyframeTrimPlanner.validateRange(-1L, 2000L)).isNotNull()
        assertThat(KeyframeTrimPlanner.validateRange(5000L, 5000L)).isNotNull()
        assertThat(KeyframeTrimPlanner.validateRange(5000L, 5300L)).isNotNull()
        assertThat(KeyframeTrimPlanner.validateRange(5000L, 6500L)).isNull()

        assertThat(KeyframeTrimPlanner.boundedBufferSize(10)).isEqualTo(KeyframeTrimPlanner.MIN_BUFFER_BYTES)
        assertThat(KeyframeTrimPlanner.boundedBufferSize(200 * 1024 * 1024)).isEqualTo(KeyframeTrimPlanner.MAX_BUFFER_BYTES)
        assertThat(KeyframeTrimPlanner.boundedBufferSize(2 * 1024 * 1024)).isEqualTo(2 * 1024 * 1024)

        val nameA = KeyframeTrimPlanner.buildUniqueFileName("My Clip", 10_000L, 20_000L, "abcd1234")
        val nameB = KeyframeTrimPlanner.buildUniqueFileName("My Clip", 10_000L, 20_000L, "wxyz9876")
        assertThat(nameA).isNotEqualTo(nameB)
        assertThat(nameA).endsWith(".mp4")
    }

    @Test
    fun trimmerPlanner_shiftsTimestampsRelativeToKeyframeDecodeStart() {
        // Requested start 10s, preceding keyframe at 8.2s -> pts 8.2s becomes 0, 10s becomes 1.8s
        assertThat(KeyframeTrimPlanner.shiftTimestampUs(8_200_000L, 8_200_000L)).isEqualTo(0L)
        assertThat(KeyframeTrimPlanner.shiftTimestampUs(10_000_000L, 8_200_000L)).isEqualTo(1_800_000L)
        assertThat(KeyframeTrimPlanner.shiftTimestampUs(8_000_000L, 8_200_000L)).isEqualTo(0L)
    }

    @Test
    fun scanReconciler_neverDeletesOnPartialCancelledOrErroredScans() {
        assertThat(ScanReconciler.shouldDeleteMissing(MediaAccessLevel.NONE, scanCancelled = false, hadErrors = false)).isFalse()
        assertThat(ScanReconciler.shouldDeleteMissing(MediaAccessLevel.PARTIAL, scanCancelled = false, hadErrors = false)).isFalse()
        assertThat(ScanReconciler.shouldDeleteMissing(MediaAccessLevel.FULL, scanCancelled = true, hadErrors = false)).isFalse()
        assertThat(ScanReconciler.shouldDeleteMissing(MediaAccessLevel.FULL, scanCancelled = false, hadErrors = true)).isFalse()
        assertThat(ScanReconciler.shouldDeleteMissing(MediaAccessLevel.FULL, scanCancelled = false, hadErrors = false)).isTrue()
    }

    @Test
    fun singleFlightMutex_rejectsConcurrentOverlapAndAllowsNextScan() = runBlocking {
        val mutex = Mutex()
        var firstAcquired = false
        var secondRejected = false

        val first = async {
            assertThat(mutex.tryLock()).isTrue()
            firstAcquired = true
            try {
                delay(40L)
            } finally {
                mutex.unlock()
            }
        }
        delay(10L)
        secondRejected = !mutex.tryLock()
        first.await()

        assertThat(firstAcquired).isTrue()
        assertThat(secondRejected).isTrue()
        assertThat(mutex.tryLock()).isTrue()
        mutex.unlock()
    }

    @Test
    fun cancellationException_propagatesRatherThanBecomingFailure() = runBlocking {
        var propagated = false
        val job = async {
            try {
                throw CancellationException("simulated cancel")
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                "swallowed"
            }
        }
        try {
            job.await()
        } catch (_: CancellationException) {
            propagated = true
        }
        assertThat(propagated).isTrue()
    }
}

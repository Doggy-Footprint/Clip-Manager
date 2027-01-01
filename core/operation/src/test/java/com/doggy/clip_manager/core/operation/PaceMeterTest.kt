package com.doggy.clip_manager.core.operation

import com.doggy.clip_manager.core.data.operation.TransferProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val MB = 1_000_000L

class PaceMeterTest {
    private val meter = PaceMeter()

    private fun at(second: Int, doneMb: Long, totalMb: Long = 100) =
        meter.paceAt(second * 1_000L, TransferProgress(bytesDone = doneMb * MB, bytesTotal = totalMb * MB))

    @Test
    fun theFirstSample_saysNothingYet() {
        assertNull(at(0, 0))
    }

    @Test
    fun aSteadyTransfer_saysItsSpeedAndTheTimeLeft() {
        at(0, 0)
        assertEquals(TransferPace(10 * MB, secondsLeft = 9), at(1, 10))
        assertEquals(TransferPace(10 * MB, secondsLeft = 8), at(2, 20))
    }

    @Test
    fun aTransferThatSlowsDown_forgetsTheFastStartAfterAFewSeconds() {
        at(0, 0)
        at(1, 40)
        (2..7).forEach { at(it, 40L + it) }

        assertEquals(TransferPace(1 * MB, secondsLeft = 52), at(8, 48))
    }

    @Test
    fun anUnknownTotal_saysOnlyTheSpeed() {
        at(0, 0, totalMb = 0)

        assertEquals(TransferPace(5 * MB, secondsLeft = null), at(2, 10, totalMb = 0))
    }

    @Test
    fun aTransferThatStandsStill_saysNothing() {
        at(0, 10)

        assertNull(at(3, 10))
    }

    @Test
    fun workThatCountsOnlyFiles_saysNothing() {
        meter.paceAt(0, TransferProgress(filesTotal = 3))

        assertNull(meter.paceAt(2_000, TransferProgress(filesDone = 1, filesTotal = 3)))
    }

    @Test
    fun aStepBackToTheStartOfAFile_startsMeasuringAgain() {
        at(0, 0)
        at(1, 50)

        assertNull(at(2, 20))
        assertEquals(TransferPace(10 * MB, secondsLeft = 7), at(3, 30))
    }
}

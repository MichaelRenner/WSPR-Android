package de.dd0ul.wspr

import org.junit.Assert.*
import org.junit.Test

class RxTimingTest {
    @Test fun firstEligibleSlotUsesCaptureTolerance() {
        assertEquals(240_000L, RxTiming.firstEligibleSlot(2, 0))
        assertEquals(240_000L, RxTiming.firstEligibleSlot(2, 128))
        assertEquals(360_000L, RxTiming.firstEligibleSlot(2, 129))
        assertEquals(360_000L, RxTiming.firstEligibleSlot(2, 89_999))
    }
    @Test fun countdownAndSlotRollover() {
        assertEquals(RxTiming.Progress(true, 60, 0.5f), RxTiming.progress(300_000L, 360_000L))
        assertEquals(1, RxTiming.progress(359_999L, 360_000L).seconds)
        assertEquals(RxTiming.Progress(false, 0, 0f), RxTiming.progress(360_000L, 360_000L))
        assertEquals(RxTiming.Progress(false, 60, 0.5f), RxTiming.progress(420_000L, 360_000L))
        assertEquals(119, RxTiming.progress(479_999L, 360_000L).seconds)
        assertEquals(RxTiming.Progress(false, 0, 0f), RxTiming.progress(480_000L, 360_000L))
    }
    @Test fun waterfallHistoryCoversTwoMinutes() {
        assertEquals(176, RxSpectrum.HISTORY_ROWS)
        val seconds = RxSpectrum.HISTORY_ROWS * RxSpectrum.SIZE.toDouble() / RxSpectrum.RATE
        assertTrue(seconds >= 120.0 && seconds < 121.0)
    }
    @Test fun capturePublishesFirstEligibleSlotFromSampleClock() {
        val capture = WsprRxDecoder.Capture(1500) { _, _, _ -> fail("Unexpected complete slot") }
        assertNull(capture.firstEligibleSlotMillis)
        capture.feed(ShortArray(64), 300_000L)
        assertEquals(360_000L, capture.firstEligibleSlotMillis ?: -1L)
        val onBoundary = WsprRxDecoder.Capture(1500) { _, _, _ -> fail("Unexpected complete slot") }
        onBoundary.feed(ShortArray(64), 360_000L)
        assertEquals(360_000L, onBoundary.firstEligibleSlotMillis ?: -1L)
    }
}

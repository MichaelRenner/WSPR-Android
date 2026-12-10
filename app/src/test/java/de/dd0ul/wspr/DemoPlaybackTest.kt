package de.dd0ul.wspr
import org.junit.Test
import org.junit.Assert.*
class DemoPlaybackTest {
    @Test fun fullSlotHasSignalAndSilence() {
        val slot = DemoSignal.txSlot()
        assertEquals(120 * WsprAudio.RATE, slot.size)
        assertTrue(slot.take(WsprAudio.RATE).all { it == 0.toShort() })
        assertTrue(slot.sliceArray(WsprAudio.RATE until WsprAudio.RATE + 1000).any { it != 0.toShort() })
        assertTrue(slot.drop(WsprAudio.RATE + WsprAudio.TOTAL).all { it == 0.toShort() })
    }
    @Test fun acceleratedWaterfallProgress() {
        assertEquals(0, DemoSignal.visibleRows(0, 176))
        assertEquals(88, DemoSignal.visibleRows(5000, 176))
        assertEquals(176, DemoSignal.visibleRows(10000, 176))
        assertEquals(176, DemoSignal.visibleRows(12000, 176))
    }
}

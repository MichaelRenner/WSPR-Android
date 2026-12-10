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
    @Test fun txPreviewIsTenSecondsAndUsesOriginalPitch() {
        val samples = DemoSignal.txPreview()
        assertEquals(10 * WsprAudio.RATE, samples.size)
        assertEquals(0.toShort(), samples.first())
        assertEquals(0.toShort(), samples.last())
        val original = WsprAudio.pcm(WsprEncoder.encode(DemoSignal.MESSAGE), DemoSignal.TX_TONE)
        assertArrayEquals(original.copyOfRange(480, 4800), samples.copyOfRange(480, 4800))
    }
    @Test fun acceleratedWaterfallProgress() {
        assertEquals(0, DemoSignal.visibleRows(0, 176))
        assertEquals(88, DemoSignal.visibleRows(5000, 176))
        assertEquals(176, DemoSignal.visibleRows(10000, 176))
        assertEquals(176, DemoSignal.visibleRows(12000, 176))
    }
}

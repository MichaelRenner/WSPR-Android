package de.dd0ul.wspr

import org.junit.Assert.*
import org.junit.Test

class RxTurnaroundTest {
    @Test fun previousSlotCanDecodeWhenTxTakesOverAtBoundary() {
        val slots = mutableListOf<Long>()
        val capture = WsprRxDecoder.Capture(1500) { slot, _, _ -> slots.add(slot) }
        val block = ShortArray(48000)
        repeat(119) { capture.feed(block, 120000) }
        capture.finishBeforeTx()
        capture.finishBeforeTx()
        assertEquals(listOf(120000L), slots)
    }

    @Test fun shortSlotCannotProduceLocalSpot() {
        val capture = WsprRxDecoder.Capture(1500) { _, _, _ -> fail("Partial slot decoded") }
        capture.feed(ShortArray(48000), 120000)
        capture.finishBeforeTx()
    }
}

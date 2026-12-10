package de.dd0ul.wspr
import org.junit.Test
import org.junit.Assert.*
class TxPolicyTest {
    @Test fun alternating() { assertEquals(listOf(0,1,0,1), (0..3).map { TxPolicy.messageIndex(it,2) }); assertEquals(0, TxPolicy.messageIndex(5,1)) }
    @Test fun firstAndSingleTransmissionDoNotDraw() {
        for (p in 1..100) {
            assertEquals(121000L, TxPolicy.plan(121000, 0, true, p) { error("must not draw") }.target)
            assertEquals(121000L, TxPolicy.plan(121000, 1, false, p) { error("must not draw") }.target)
        }
    }
    @Test fun schedulesAndCountsSkippedSlots() {
        val draws = listOf(10, 99, 55, 20, 42, 87, 11, 0).iterator()
        val plan = TxPolicy.plan(121000, 1, true, 10) { draws.next() }
        assertEquals(7, plan.skippedSlots)
        assertEquals(961000L, plan.target)
        assertEquals(0, plan.elapsedSkips(120999))
        assertEquals(1, plan.elapsedSkips(121000))
        assertEquals(4, plan.elapsedSkips(481000))
        assertEquals(7, plan.elapsedSkips(961000))
    }
    @Test fun everySlotAtHundredPercent() {
        assertEquals(0, TxPolicy.plan(121000, 3, true, 100) { error("must not draw") }.skippedSlots)
    }
    @Test fun probability() { for (p in 1..100) assertEquals(p, (0..99).count { TxPolicy.shouldTransmit(p,it) }) }
}

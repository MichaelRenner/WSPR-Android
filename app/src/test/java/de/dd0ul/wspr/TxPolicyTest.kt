package de.dd0ul.wspr
import org.junit.Test
import org.junit.Assert.*
class TxPolicyTest {
    @Test fun alternating() { assertEquals(listOf(0,1,0,1), (0..3).map { TxPolicy.messageIndex(it,2) }); assertEquals(0, TxPolicy.messageIndex(5,1)) }
    @Test fun probability() { for (p in 1..100) assertEquals(p, (0..99).count { TxPolicy.shouldTransmit(p,it) }) }
}

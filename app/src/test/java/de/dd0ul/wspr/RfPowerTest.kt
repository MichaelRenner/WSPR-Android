package de.dd0ul.wspr
import org.junit.Test
import org.junit.Assert.*
class RfPowerTest {
    @Test fun bestMatch() {
        for ((watts, dbm) in listOf(1 to 30, 2 to 33, 5 to 37, 10 to 40, 15 to 43, 25 to 43, 50 to 47, 100 to 50, 200 to 53))
            assertEquals(dbm, RfPower.bestMatch(watts * 1000))
        assertEquals(5012, RfPower.milliwatts(37))
        assertEquals(10000, RfPower.milliwatts(40))
    }
    @Test fun verifiesClassAndStrictUpperLimit() {
        assertTrue(RfPower.verified(37, 5000))
        assertTrue(RfPower.verified(37, 5513))
        assertEquals(37, RfPower.bestMatch(5514))
        assertFalse(RfPower.verified(37, 5514))
        assertEquals(43, RfPower.bestMatch(25000))
        assertFalse(RfPower.verified(43, 25000))
        assertTrue(RfPower.verified(43, 20000))
        assertFalse(RfPower.verified(37, 3000))
        assertFalse(RfPower.verified(37, 0))
        assertFalse(RfPower.verified(36, 5000))
        assertFalse(RfPower.verified(50, Int.MAX_VALUE))
    }
    @Test fun parsesExactMilliwattReadback() {
        assertEquals(5513, RfPower.hamlibReadback("14095600 Hz / USB / 2400 Hz / RF power: 5.513 W") ?: -1)
        assertEquals(5514, RfPower.hamlibReadback("RF power: 5.514 W") ?: -1)
        assertNull(RfPower.hamlibReadback("RF power raw: 0.1"))
        assertNull(RfPower.hamlibReadback("RF power: 0 W"))
    }
    @Test fun asciiCommands() {
        val head = RfPower.parsePc(CatRadio.FTX1, "FA014095600;PC1005;")!!
        assertEquals(RfPower.Pc(5, 1), head)
        assertEquals("PC1010;", RfPower.pcSet(CatRadio.FTX1, head, 40))
        assertTrue(runCatching { RfPower.pcSet(CatRadio.FTX1, head, 50) }.isFailure)
        assertTrue(runCatching { RfPower.pcSet(CatRadio.FTX1, head, 30) }.isFailure)
        val amp = RfPower.parsePc(CatRadio.FTX1, "PC2050;")!!
        assertEquals("PC2020;", RfPower.pcSet(CatRadio.FTX1, amp, 43))
        val kenwood = RfPower.parsePc(CatRadio.TS480, "PC100;")!!
        assertEquals("PC005;", RfPower.pcSet(CatRadio.TS480, kenwood, 37))
        assertNull(RfPower.parsePc(CatRadio.FTX1, "PC1004;"))
        assertNull(RfPower.parsePc(CatRadio.TS480, "PC100"))
        assertNull(RfPower.parsePc(CatRadio.X6100, "PC005;"))
    }
}

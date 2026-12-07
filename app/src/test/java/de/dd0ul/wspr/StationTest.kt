package de.dd0ul.wspr
import org.junit.Test
import org.junit.Assert.*
class StationTest {
    @Test fun standard() { assertEquals(listOf("DD0UL JN58 30"), Station("DD0UL","JN58").messages()) }
    @Test fun compound() { assertEquals(listOf("F/DD0UL 30"), Station("F/DD0UL",type=MessageType.TYPE2).messages()) }
    @Test fun extended() { assertEquals(listOf("<DD0UL> JN58td 30"), Station("DD0UL","JN58TD",type=MessageType.TYPE3).messages()) }
    @Test fun alternate() { assertEquals(listOf("F/DD0UL 30","<F/DD0UL> JN58td 30"), Station("F/DD0UL","JN58TD",type=MessageType.AUTO,autoRatio=1).messages()) }
    @Test fun defaultRatioAndTrim() { assertEquals(listOf("DD0UL JN58 30", "DD0UL JN58 30", "DD0UL JN58 30", "<DD0UL> JN58td 30"), Station(" DD0UL ","JN58TD",type=MessageType.AUTO).messages()) }
    @Test fun formatting() {
        assertEquals("JN58td", formatGrid("jN58TD"))
        assertEquals("JN58t", formatGrid("jn58T"))
        assertArrayEquals(WsprEncoder.encode("<DD0UL> JN58TD 30"), WsprEncoder.encode("<DD0UL> JN58td 30"))
    }
    @Test fun invalid() { assertTrue(Station("DD0UL","ZZ99",power=31).messages().isEmpty()) }
}

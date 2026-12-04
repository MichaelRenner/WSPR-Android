package de.dd0ul.wspr
import org.junit.Test
import org.junit.Assert.*
class StationTest {
    @Test fun standard() { assertEquals(listOf("DD0UL JN58 30"), Station("DD0UL","JN58").messages()) }
    @Test fun compound() { assertEquals(listOf("F/DD0UL 30"), Station("F/DD0UL",type=MessageType.TYPE2).messages()) }
    @Test fun extended() { assertEquals(listOf("<DD0UL> JN58TD 30"), Station("DD0UL","JN58TD",type=MessageType.TYPE3).messages()) }
    @Test fun alternate() { assertEquals(listOf("F/DD0UL 30","<F/DD0UL> JN58TD 30"), Station("F/DD0UL","JN58TD",type=MessageType.AUTO).messages()) }
    @Test fun invalid() { assertTrue(Station("DD0UL","ZZ99",power=31).messages().isEmpty()) }
}

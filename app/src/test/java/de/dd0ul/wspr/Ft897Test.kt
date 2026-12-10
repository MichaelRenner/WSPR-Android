package de.dd0ul.wspr
import org.junit.Test
import org.junit.Assert.*
class Ft897Test {
    @Test fun frequencyCodec() {
        val set = Ft897.setFrequency(14095600)
        assertArrayEquals(byteArrayOf(0x01,0x40,0x95.toByte(),0x60,1), set)
        assertEquals(14095600L, Ft897.frequency(set))
        assertNull(Ft897.frequency(set.copyOf(4)))
        assertNull(Ft897.frequency(byteArrayOf(0x01,0x4f,0x95.toByte(),0x60,1)))
        assertTrue(Dial.forRadio(CatRadio.FT897).any { it.band == "70 cm" })
    }
}

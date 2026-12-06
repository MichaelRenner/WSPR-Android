package de.dd0ul.wspr

import org.junit.Assert.*
import org.junit.Test

class CatRadioTest {
    @Test fun kenwoodReadsCompleteOperatingStatus() {
        val rig = CatRadio.TS480
        assertEquals("IF;", rig.query.toString(Charsets.US_ASCII))
        val response = "IF00014095600     +00000000002000000 ;"
        assertEquals(14095600L, rig.frequency(("IF;" + response).toByteArray()))
        assertNull(rig.frequency(response.dropLast(1).toByteArray()))
        assertNull(rig.frequency(response.replace("095600", "09x600").toByteArray()))
        assertNull(rig.frequency("FA00014095600;".toByteArray()))
    }

    @Test fun yaesuReadsMain() {
        val rig = CatRadio.FTX1
        assertEquals("FA;", rig.query.toString(Charsets.US_ASCII))
        assertEquals(14095600L, rig.frequency("FB007040000;FA014095600;".toByteArray()))
        assertNull(rig.frequency("FA014095600".toByteArray()))
        assertNull(rig.frequency("FA;".toByteArray()))
    }

    @Test fun xieguChecksDirectionAddressAndBcd() {
        val rig = CatRadio.X6100
        val reply = intArrayOf(254,254,224,164,3,0,0x56,0x09,0x14,0,253).map { it.toByte() }.toByteArray()
        assertNull(rig.frequency(rig.query))
        assertEquals(14095600L, rig.frequency(rig.query + reply))
        assertNull(rig.frequency(reply.copyOf(10)))
        reply[5] = 0xff.toByte()
        assertNull(rig.frequency(reply))
    }
}

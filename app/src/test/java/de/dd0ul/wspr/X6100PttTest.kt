package de.dd0ul.wspr

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class X6100PttTest {
    private fun reply(vararg bytes: Int) =
        (intArrayOf(0xfe, 0xfe, 0xe0, 0xa4) + bytes + 0xfd).map { it.toByte() }.toByteArray()

    @Test fun civFramesAndReadback() {
        assertArrayEquals(byteArrayOf(0xfe.toByte(), 0xfe.toByte(), 0xa4.toByte(),
            0xe0.toByte(), 0x1c, 0, 1, 0xfd.toByte()), X6100Ptt.frame(0x1c, 0, 1))
        assertNull(X6100Ptt.state(X6100Ptt.frame(0x1c, 0, 1)))
        assertNull(X6100Ptt.state(reply(0xfb)))
        assertNull(X6100Ptt.state(reply(0x1c, 0, 1).dropLast(1).toByteArray()))
        assertEquals(1, X6100Ptt.state(X6100Ptt.frame(0x1c, 0) + reply(0x1c, 0, 1)))
        assertEquals(0, X6100Ptt.state(reply(0x1c, 0, 0)))
        assertTrue(X6100Ptt.ack(reply(0xfb), true))
        assertTrue(X6100Ptt.ack(reply(0x1c, 0, 1), true))
        assertFalse(X6100Ptt.ack(reply(0x1c, 0, 0), true))
        assertEquals(true, X6100Ptt.digitalUsb(reply(0x26, 0, 1, 1, 1)))
        assertEquals(false, X6100Ptt.digitalUsb(reply(0x26, 0, 1, 0, 1)))
    }

    @Test fun guardAndReleaseOnUnconfirmedTx() {
        val writes = mutableListOf<Boolean>()
        val blocked = VerifiedPtt({ writes.add(it) }, { 0 }, "X6100") { throw IOException("U-DIG required") }
        assertThrows(IOException::class.java) { blocked.key { true } }
        assertTrue(writes.isEmpty())
        val states = listOf(0, null, 0).iterator()
        val ptt = VerifiedPtt({ writes.add(it) }, states::next, "X6100")
        assertThrows(IOException::class.java) { ptt.key { true } }
        assertTrue(ptt.held)
        ptt.release()
        assertFalse(ptt.held)
        assertEquals(listOf(true, false), writes)
    }
}

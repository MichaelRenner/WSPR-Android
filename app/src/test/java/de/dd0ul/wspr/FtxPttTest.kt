package de.dd0ul.wspr

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class FtxPttTest {
    @Test fun keyConfirmAndRelease() {
        val writes = mutableListOf<String>()
        val states = listOf(0, 1, 0).iterator()
        val ptt = FtxPtt({ writes.add(it) }, states::next)
        assertTrue(ptt.key { true })
        ptt.release()
        assertEquals(listOf("TX1;", "TX0;"), writes)
    }

    @Test fun unconfirmedKeyStillReleases() {
        val writes = mutableListOf<String>()
        val states = listOf(0, null, null, 0).iterator()
        val ptt = FtxPtt({ writes.add(it) }, states::next)
        assertThrows(IOException::class.java) { ptt.key { true } }
        ptt.release()
        assertEquals(listOf("TX1;", "TX0;", "TX0;"), writes)
    }

    @Test fun delayedTxConfirmation() {
        val states = listOf(0, 0, null, 1, 0).iterator()
        val writes = mutableListOf<Boolean>()
        val ptt = VerifiedPtt({ writes.add(it) }, states::next, "X6100", txConfirmAttempts = 3)
        assertTrue(ptt.key { true })
        ptt.release()
        assertEquals(listOf(true, false), writes)
    }

    @Test fun confirmationWaitsAndCancellation() {
        val writes = mutableListOf<Boolean>()
        val waits = mutableListOf<Int>()
        val states = listOf(0, 0, 1, 0).iterator()
        val ptt = VerifiedPtt({ writes.add(it) }, states::next, "X6100",
            txConfirmAttempts = 5, beforeConfirm = { waits.add(it) })
        assertTrue(ptt.key { true })
        ptt.release()
        assertEquals(listOf(0, 1), waits)
        assertEquals(listOf(true, false), writes)
    }

    @Test fun cancellationAndExternalPttDoNotKey() {
        val ptt = FtxPtt({ fail(it) }, { 0 })
        assertFalse(ptt.key { false })
        assertThrows(IOException::class.java) { FtxPtt({ fail(it) }, { 2 }).key { true } }
        assertEquals(1, FtxPtt.parse("FA014095600;TX1;"))
        assertNull(FtxPtt.parse("TX1"))
    }
}

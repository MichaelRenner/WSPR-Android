package de.dd0ul.wspr

import org.junit.Assert.*
import org.junit.Test

class HamlibPttSessionTest {
    private fun session(now: () -> Long = { 0L }) = HamlibPttSession(now = now).also {
        it.onSample("14095600 Hz / USB / 2400 Hz / RF power: 5 W")
        assertEquals(HamlibCatalog.PTT_READ, it.nextCommand())
        it.onResult("PTT: OFF")
        assertTrue(it.ready)
    }

    @Test fun rejectsExcessivePowerEvenInSameWsprClass() {
        val s = session()
        assertTrue(s.powerReady(37))
        s.onSample("14095600 Hz / USB / 2400 Hz / RF power: 5.513 W")
        assertTrue(s.powerReady(37))
        s.onSample("14095600 Hz / USB / 2400 Hz / RF power: 5.514 W")
        assertFalse(s.powerReady(37))
        s.onSample("14095600 Hz / PKTUSB / 2400 Hz / RF power: 20.000 W")
        assertTrue(s.powerReady(43))
        s.onSample("14095600 Hz / PKTUSB / 2400 Hz / RF power: 25.000 W")
        assertFalse(s.powerReady(43))
        s.onSample("14095600 Hz / USB / 2400 Hz / RF power read error (-1)")
        assertFalse(s.powerReady(43))
    }

    @Test fun confirmsBeforeAudioAndReleases() {
        val s = session()
        val token = s.requestPtt()
        assertFalse(s.isKeyed(token))
        assertEquals(HamlibCatalog.PTT_ON, s.nextCommand())
        assertFalse(s.isKeyed(token))
        s.onResult("PTT: ON")
        assertTrue(s.isKeyed(token))
        s.releasePtt()
        assertFalse(s.isKeyed(token))
        assertTrue(s.releaseWarning)
        assertEquals(HamlibCatalog.PTT_OFF, s.nextCommand())
        s.onResult("PTT: OFF")
        assertTrue(s.ready)
        assertFalse(s.releaseWarning)
    }

    @Test fun stopDuringKeyingCannotAcceptLateOn() {
        val s = session()
        val token = s.requestPtt()
        assertEquals(HamlibCatalog.PTT_ON, s.nextCommand())
        s.releasePtt()
        s.onResult("PTT: ON")
        assertFalse(s.isKeyed(token))
        assertEquals(HamlibCatalog.PTT_OFF, s.nextCommand())
        s.onResult("PTT failed")
        assertTrue(s.releaseWarning)
        assertEquals(HamlibCatalog.PTT_OFF, s.nextCommand())
        s.onResult("PTT: OFF")
        assertTrue(s.ready)
    }

    @Test fun staleConfirmationAndCleanupFailure() {
        var time = 0L
        val s = session { time }
        val token = s.requestPtt()
        s.nextCommand()
        s.onResult("PTT: ON")
        time = 4001L
        assertFalse(s.isKeyed(token))
        s.releasePtt()
        s.onResult("PTT cleanup: failed")
        s.disconnected()
        assertTrue(s.releaseWarning)
        assertFalse(s.active)
    }

    @Test fun mutedPreflightDoesNotKeyUntilRequested() {
        val s = session()
        s.preparePtt()
        assertEquals(HamlibCatalog.PTT_WAIT, s.nextCommand())
        assertTrue(s.ready)
        assertTrue(s.urgentPolling)
        val token = s.requestPtt()
        assertEquals(HamlibCatalog.PTT_ON, s.nextCommand())
        assertFalse(s.isKeyed(token))
        s.onResult("PTT: ON")
        assertTrue(s.isKeyed(token))
        s.releasePtt()
        assertEquals(HamlibCatalog.PTT_OFF, s.nextCommand())
        s.onResult("PTT: OFF")
        assertTrue(s.ready)
        assertEquals(0L, s.nextCommand())
    }

    @Test fun stoppedPreflightNeverKeys() {
        val s = session()
        s.preparePtt()
        assertEquals(HamlibCatalog.PTT_WAIT, s.nextCommand())
        s.releasePtt()
        assertEquals(0L, s.nextCommand())
        assertTrue(s.ready)
    }

    @Test fun cancelledBeforeDispatchNeverKeys() {
        val s = session()
        val token = s.requestPtt()
        s.releasePtt()
        assertFalse(s.isKeyed(token))
        assertEquals(0L, s.nextCommand())
        assertTrue(s.ready)
    }
}

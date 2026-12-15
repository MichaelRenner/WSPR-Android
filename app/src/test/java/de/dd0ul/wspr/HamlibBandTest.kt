package de.dd0ul.wspr

import org.junit.Assert.*
import org.junit.Test

class HamlibBandTest {
    private val rx = HamlibCatalog.parseRanges("100000,30000000,3;50000000,54000000,1;")
    private val tx = HamlibCatalog.parseRanges("14000000,14350000,2;")
    private val model = HamlibCatalog.Model(3087, "Xiegu", "X6100", rx, tx)

    @Test fun rxAndTxAreIndependentAndModeSpecific() {
        val bands = HamlibCatalog.bands(model)
        assertTrue(bands.any { it.band == "630 m" })
        assertTrue(bands.any { it.band == "6 m" })
        assertFalse(bands.any { it.band == "2 m" })
        val dial = bands.first { it.band == "20 m" }
        assertEquals(HamlibCatalog.PKTUSB, HamlibCatalog.tuneMode(model, dial))
        assertTrue(HamlibCatalog.txAllowed(model, dial.hz, HamlibCatalog.PKTUSB, 1500))
        assertFalse(HamlibCatalog.txAllowed(model, dial.hz, HamlibCatalog.USB, 1500))
        assertFalse(HamlibCatalog.txAllowed(model, 474200L, HamlibCatalog.PKTUSB, 1500))
        assertTrue(HamlibCatalog.bandLabel(model, bands.first { it.band == "630 m" }, 1500, "RX only").endsWith("RX only"))
    }

    @Test fun failClosedOnUnknownRangesAndBandEdges() {
        assertTrue(HamlibCatalog.bands(model.copy(rxRanges = emptyList())).isEmpty())
        assertFalse(HamlibCatalog.txAllowed(model.copy(txRanges = emptyList()), 14095600L, 2, 1500))
        assertFalse(HamlibCatalog.txAllowed(model, 14348495L, 2, 1500))
        assertFalse(HamlibCatalog.txAllowed(model, null, 2, 1500))
        assertTrue(HamlibCatalog.parseRanges("broken;1,0,1;1,2,9;").isEmpty())
        val handheld = HamlibCatalog.Model(9999, "Kenwood", "TH-D74", rx, tx)
        assertFalse(HamlibCatalog.txAllowed(handheld, 14095600L, 2, 1500))
    }

    @Test fun liveSessionChecksReadbackModeAndFrequency() {
        val session = HamlibPttSession(model = model)
        session.onSample("14095600 Hz / PKTUSB / 2400 Hz / RF power: 5 W")
        assertTrue(session.bandAllowsTx(1500))
        session.onSample("14095600 Hz / USB / 2400 Hz / RF power: 5 W")
        assertFalse(session.bandAllowsTx(1500))
        session.onSample("474200 Hz / PKTUSB / 2400 Hz / RF power: 5 W")
        assertFalse(session.bandAllowsTx(1500))
        session.disconnected()
        assertFalse(session.bandAllowsTx(1500))
    }
}

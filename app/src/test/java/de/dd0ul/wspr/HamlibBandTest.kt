package de.dd0ul.wspr

import org.junit.Assert.*
import org.junit.Test

class HamlibBandTest {
    private val rx = HamlibCatalog.parseRanges("100000,30000000,3;50000000,54000000,1;")
    private val tx = HamlibCatalog.parseRanges("14000000,14350000,2;")
    private val model = HamlibCatalog.Model(3087, "Xiegu", "X6100", rx, tx, serial = true, catPtt = true)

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

    @Test fun thd74BandBRxOverrideNeverEnablesTx() {
        val handheld = HamlibCatalog.Model(9999, "Kenwood", "TH-D74",
            HamlibCatalog.parseRanges("118000000,174000000,1;320000000,524000000,1;"))
        val bands = HamlibCatalog.bands(handheld)
        assertTrue(bands.any { it.band == "20 m" })
        assertTrue(bands.any { it.band == "630 m" })
        assertTrue(bands.any { it.band == "6 m" })
        assertTrue(bands.any { it.band == "2 m" && it.hz == 144489000L })
        assertTrue(bands.any { it.band == "70 cm" && it.hz == 432300000L })
        assertNull(HamlibCatalog.tuneMode(handheld, Dial("gap", 100000000L)))
        assertNull(HamlibCatalog.tuneMode(handheld, Dial("edge", 146000000L)))
        assertNull(HamlibCatalog.tuneMode(handheld, Dial("edge", 440000000L)))
        assertFalse(HamlibCatalog.txAllowed(handheld, 144489000L, HamlibCatalog.USB, 1500))
        assertFalse(HamlibCatalog.txAllowed(handheld, 432300000L, HamlibCatalog.USB, 1500))
        assertNull(HamlibCatalog.tuneMode(handheld, Dial("edge", 54000000L)))
        assertTrue(bands.all { HamlibCatalog.bandLabel(handheld, it, 1500, "RX only").endsWith("RX only") })
        assertFalse(HamlibCatalog.txAllowed(handheld, 14095600L, HamlibCatalog.USB, 1500))
        assertTrue(HamlibCatalog.rxOnlySettings(handheld, null, 1500))
    }

    @Test fun ic7610DataModeAndPowerSessionAreTxEligible() {
        val ranges = HamlibCatalog.parseRanges("1800000,2000000,3;7000000,7200000,3;14000000,14350000,3;")
        val ic7610 = HamlibCatalog.Model(3078, "Icom", "IC-7610", ranges, ranges, serial = true, catPtt = true)
        val dial = Dial.all.first { it.band == "20 m" }
        assertEquals(HamlibCatalog.PKTUSB, HamlibCatalog.tuneMode(ic7610, dial))
        assertTrue(HamlibCatalog.txAllowed(ic7610, dial.hz, HamlibCatalog.PKTUSB, 1500))
        assertFalse(HamlibCatalog.txAllowed(ic7610, 144489000L, HamlibCatalog.PKTUSB, 1500))
        val session = HamlibPttSession(model = ic7610)
        session.onSample("14095600 Hz / PKTUSB / 2400 Hz / RF power: 5 W")
        assertTrue(session.bandAllowsTx(1500))
        session.disconnected()
        assertFalse(session.bandAllowsTx(1500))
    }

    @Test fun rxOnlySettingsFollowModelAndKnownBand() {
        assertTrue(HamlibCatalog.rxOnlySettings(null, null, 1500))
        assertFalse(HamlibCatalog.rxOnlySettings(model, null, 1500))
        assertFalse(HamlibCatalog.rxOnlySettings(model, 14095600L, 1500))
        assertTrue(HamlibCatalog.rxOnlySettings(model, 474200L, 1500))
        assertFalse(HamlibCatalog.rxOnlySettings(model, 14095600L, 0))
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

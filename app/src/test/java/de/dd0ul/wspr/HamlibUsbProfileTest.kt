package de.dd0ul.wspr

import org.junit.Assert.*
import org.junit.Test

class HamlibUsbProfileTest {
    private val ranges = HamlibCatalog.parseRanges("14000000,14350000,3;")

    @Test fun capabilityBasedTransmitEligibility() {
        val rigs = listOf(
            HamlibCatalog.Model(1051, "Yaesu", "FTX-1"),
            HamlibCatalog.Model(1035, "Yaesu", "FT-991"),
            HamlibCatalog.Model(3078, "Icom", "IC-7610"),
            HamlibCatalog.Model(9999, "Other", "Generic serial rig")
        )
        rigs.forEach {
            val model = it.copy(serial = true, catPtt = true, rxRanges = ranges, txRanges = ranges)
            assertTrue(HamlibCatalog.supportsUsbRead(model))
            assertTrue(HamlibCatalog.supportsPtt(model))
            assertTrue(HamlibCatalog.supportsTune(model))
            assertTrue(HamlibCatalog.txAllowed(model, 14095600L, HamlibCatalog.USB, 1500))
            assertFalse(HamlibCatalog.supportsPtt(model.copy(catPtt = false)))
            assertFalse(HamlibCatalog.supportsPtt(model.copy(txRanges = emptyList())))
            assertFalse(HamlibCatalog.supportsPtt(model.copy(serial = false)))
        }
        assertFalse(HamlibCatalog.supportsPtt(HamlibCatalog.Model(1, "Hamlib", "Dummy")))
        val handheld = HamlibCatalog.Model(9998, "Kenwood", "TH-D74")
        assertTrue(HamlibCatalog.supportsUsbRead(handheld))
        assertFalse(HamlibCatalog.supportsPtt(handheld))
        assertTrue(HamlibCatalog.genericUsb(rigs.last().copy(serial = true)))
    }

    @Test fun defaultPttLeadTimeIs200ms() {
        assertEquals(200L, HamlibCatalog.DEFAULT_PTT_LEAD_MS)
        assertTrue(HamlibCatalog.DEFAULT_PTT_LEAD_MS in HamlibCatalog.pttLeadOptions)
        assertEquals(200L, HamlibPttSession().leadMs)
    }
}

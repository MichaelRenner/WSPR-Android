package de.dd0ul.wspr

import org.junit.Assert.*
import org.junit.Test

class HamlibUsbProfileTest {
    @Test fun explicitBetaProfilesAndLeadTime() {
        val profiles = listOf(
            HamlibCatalog.Model(1051, "Yaesu", "FTX-1"),
            HamlibCatalog.Model(1035, "Yaesu", "FT-991"),
            HamlibCatalog.Model(1049, "Yaesu", "FT-710"),
            HamlibCatalog.Model(3073, "Icom", "IC-7300"),
            HamlibCatalog.Model(3078, "Icom", "IC-7610"),
            HamlibCatalog.Model(3085, "Icom", "IC-705"),
            HamlibCatalog.Model(3087, "Xiegu", "X6100")
        )
        profiles.forEach {
            assertTrue(HamlibCatalog.supportsUsbRead(it))
            assertTrue(HamlibCatalog.supportsPtt(it))
            assertTrue(HamlibCatalog.supportsTune(it))
            assertEquals(if (it.id == 1051) 3000L else 6000L, HamlibCatalog.txLeadMs(it))
        }
        assertFalse(HamlibCatalog.supportsPtt(HamlibCatalog.Model(1, "Hamlib", "Dummy")))
        val handheld = HamlibCatalog.Model(9999, "Kenwood", "TH-D74")
        assertTrue(HamlibCatalog.supportsUsbRead(handheld))
        assertFalse(HamlibCatalog.supportsPtt(handheld))
        assertFalse(HamlibCatalog.supportsPtt(HamlibCatalog.Model(9998, "Icom", "Other")))
    }
}

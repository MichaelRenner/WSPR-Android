package de.dd0ul.wspr

import org.junit.Assert.*
import org.junit.Test

class TxReportQueryTest {
    @Test fun lookupUsesTransmittedCallAndExactUtcSlot() {
        val sql = ReportQuery.sql("DD0UL/P", 120000L)
        assertTrue(sql.contains("time=toDateTime(120,'UTC')"))
        assertTrue(sql.contains("tx_sign='DD0UL/P'"))
    }

    @Test fun vhfTransmissionExcludesSimultaneousMfSpots() {
        val band = ReportBand.at(144489000)
        assertEquals(ReportBand.B2, band)
        assertTrue(ReportQuery.sql("DD0UL", 120000L, band).contains("frequency BETWEEN 144000000 AND 148000000"))
        assertEquals(ReportBand.MF, ReportBand.at(473000))
        assertFalse(ReportQuery.sql("DD0UL", 120000L, ReportBand.at(null)).contains("BETWEEN"))
    }

    @Test fun invalidStationOrNonSlotIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { ReportQuery.sql("DD0UL'", 0) }
        assertThrows(IllegalArgumentException::class.java) { ReportQuery.sql("DD0UL", 121000) }
    }
}

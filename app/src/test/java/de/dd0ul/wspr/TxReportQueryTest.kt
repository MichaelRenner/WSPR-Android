package de.dd0ul.wspr

import org.junit.Assert.*
import org.junit.Test

class TxReportQueryTest {
    @Test fun lookupUsesTransmittedCallAndExactUtcSlot() {
        val sql = ReportQuery.sql("DD0UL/P", 120000L)
        assertTrue(sql.contains("time=toDateTime(120,'UTC')"))
        assertTrue(sql.contains("tx_sign='DD0UL/P'"))
    }

    @Test fun invalidStationOrNonSlotIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { ReportQuery.sql("DD0UL'", 0) }
        assertThrows(IllegalArgumentException::class.java) { ReportQuery.sql("DD0UL", 121000) }
    }
}

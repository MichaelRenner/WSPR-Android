package de.dd0ul.wspr

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.util.Locale

class SpotUploadTest {
    private val receiver = RxMetadata("DD0UL", "JN58td", 14095600)
    private val spot = WsprRxDecoder.Spot(Instant.parse("2026-12-06T23:58:00Z").toEpochMilli(),
        1501.2, -0.3, "DL1ABC", "JO62", 23, Double.NaN, snrDb = -18.0, drift = -1)
    @Test fun frequencyUtcAndLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMAN)
            val fields = SpotUpload.fields(receiver, spot)
            assertEquals("14.097101", fields["tqrg"])
            assertEquals("14.097100", fields["rqrg"])
            assertEquals("261206", fields["date"])
            assertEquals("2358", fields["time"])
            assertEquals("JN58TD", fields["rgrid"])
            assertEquals("-1", fields["drift"])
            assertEquals("-0.3", fields["dt"])
            assertEquals("2", fields["mode"])
        } finally { Locale.setDefault(previous) }
    }
    @Test fun compoundCallsWithoutGridAndResolvedNativeCalls() {
        assertEquals("", SpotUpload.fields(receiver, spot.copy(call = "F/DD0UL", grid = ""))["tgrid"])
        assertEquals("DD0UL", SpotUpload.fields(receiver, spot.copy(call = "<DD0UL>", grid = "JN58TD"))["tcall"])
        assertTrue(SpotUpload.encode(SpotUpload.fields(receiver, spot.copy(call = "F/DD0UL"))).contains("tcall=F%2FDD0UL"))
    }
    @Test fun rejectsUnknownAndInvalidReports() {
        for (invalid in listOf(spot.copy(call = "<...>"), spot.copy(call = "<#123>"),
            spot.copy(hz = Double.NaN), spot.copy(snrDb = null), spot.copy(dt = Double.NaN),
            spot.copy(hash = 123), spot.copy(utcMillis = spot.utcMillis + 1))) {
            assertTrue(runCatching { SpotUpload.fields(receiver, invalid) }.isFailure)
        }
        assertTrue(runCatching { SpotUpload.fields(receiver.copy(dialHz = 0), spot) }.isFailure)
    }
    @Test fun dedupAndAcknowledgement() {
        val fields = SpotUpload.fields(receiver, spot)
        assertEquals(SpotUpload.key(fields), SpotUpload.key(SpotUpload.fields(receiver, spot.copy(snrDb = -19.0))))
        assertNotEquals(SpotUpload.key(fields), SpotUpload.key(SpotUpload.fields(receiver.copy(dialHz = 7038600), spot)))
        assertTrue(SpotUpload.accepted("<html>1 spot(s) added</html>"))
        assertFalse(SpotUpload.accepted("0 spot(s) added"))
        assertFalse(SpotUpload.accepted("HTTP 200"))
    }
}

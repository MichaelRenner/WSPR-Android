package de.dd0ul.wspr

import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

data class RxMetadata(val call: String, val grid: String, val dialHz: Long, val uploadAllowed: Boolean = true) {
    companion object {
        // Only an explicitly selected WSPR dial is accepted in manual operation.
        internal fun manual(call: String, grid: String, dialHz: Long?): RxMetadata? =
            Dial.manual.firstOrNull { it.hz == dialHz }?.let { RxMetadata(call, grid, it.hz) }

        // Accept only a successful live Hamlib readback in USB/data USB on a known WSPR dial.
        // Keep the dial for local display even when the report cannot be verified.
        internal fun hamlib(call: String, grid: String, sample: String): RxMetadata? {
            val line = sample.lineSequence().firstOrNull().orEmpty()
            val hz = Regex("^([1-9][0-9]*) Hz /").find(line)?.groupValues?.get(1)?.toLongOrNull() ?: return null
            val mode = Regex(" Hz / ([A-Z]+) /").find(line)?.groupValues?.get(1)
            return RxMetadata(call, grid, hz,
                uploadAllowed = mode in listOf("USB", "PKTUSB") && Dial.manual.any { it.hz == hz })
        }
    }
}

internal object SpotUpload {
    private val date = DateTimeFormatter.ofPattern("yyMMdd").withZone(ZoneOffset.UTC)
    private val time = DateTimeFormatter.ofPattern("HHmm").withZone(ZoneOffset.UTC)
    fun fields(receiver: RxMetadata, spot: WsprRxDecoder.Spot): Map<String, String> {
        require(receiver.uploadAllowed) { "RX dial not verified for uploads" }
        val call = spot.call.removeSurrounding("<", ">")
        require(receiver.call.matches(Regex("[A-Z0-9/]{3,16}")) && receiver.call.any(Char::isDigit))
        require(receiver.grid.matches(Regex("[A-R]{2}[0-9]{2}([A-X]{2})?", RegexOption.IGNORE_CASE)))
        require(receiver.dialHz in 10000L..10_000_000_000L)
        require(call.matches(Regex("[A-Z0-9/]{3,12}")) && call.any(Char::isDigit))
        require(spot.hash == null && spot.snrDb?.isFinite() == true && spot.dt.isFinite() && spot.hz.isFinite())
        require(spot.grid.isEmpty() || spot.grid.matches(Regex("[A-R]{2}[0-9]{2}([A-X]{2})?", RegexOption.IGNORE_CASE)))
        require(spot.utcMillis % 120000L == 0L && spot.hz in 100.0..3200.0 && spot.dbm in Station.powers)
        val utc = Instant.ofEpochMilli(spot.utcMillis)
        fun decimal(value: Double, digits: Int) = String.format(Locale.ROOT, "%.${digits}f", value)
        return linkedMapOf("function" to "wspr", "rcall" to receiver.call, "rgrid" to receiver.grid.uppercase(Locale.ROOT),
            "rqrg" to decimal((receiver.dialHz + 1500) / 1e6, 6), "date" to date.format(utc), "time" to time.format(utc),
            "sig" to spot.snrDb!!.toInt().toString(), "dt" to decimal(spot.dt, 1), "drift" to spot.drift.toString(),
            "tqrg" to decimal((receiver.dialHz + spot.hz) / 1e6, 6), "tcall" to call,
            "tgrid" to spot.grid.uppercase(Locale.ROOT), "dbm" to spot.dbm.toString(), "version" to "WSPR-Android 0.2.25", "mode" to "2")
    }
    fun encode(fields: Map<String, String>) = fields.entries.joinToString("&") {
        URLEncoder.encode(it.key, "UTF-8") + "=" + URLEncoder.encode(it.value, "UTF-8")
    }
    fun key(fields: Map<String, String>) = listOf("rcall", "rgrid", "date", "time", "tcall", "tqrg").joinToString("|") { fields[it].orEmpty() }
    fun accepted(body: String) = Regex("\\b[1-9][0-9]* spot\\(s\\) added\\b").containsMatchIn(body)
}

package de.dd0ul.wspr

import androidx.compose.runtime.*
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.URL
import java.net.URLEncoder
import java.net.HttpURLConnection
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

internal enum class ReportBand(val label: String, val fromHz: Long, val toHz: Long) {
    LF("2200 m",135700,137800), MF("630 m",472000,479000), B160("160 m",1800000,2000000),
    B80("80 m",3500000,4000000), B60("60 m",5250000,5450000), B40("40 m",7000000,7300000),
    B30("30 m",10100000,10150000), B20("20 m",14000000,14350000), B17("17 m",18068000,18168000),
    B15("15 m",21000000,21450000), B12("12 m",24890000,24990000), B10("10 m",28000000,29700000),
    B6("6 m",50000000,54000000), B4("4 m",70000000,71000000), B2("2 m",144000000,148000000),
    B70CM("70 cm",420000000,450000000);

    companion object {
        fun at(hz: Long?) = entries.firstOrNull { hz != null && hz in it.fromHz..it.toHz }
    }
}

internal data class RemoteSpot(val reporter: String, val locator: String, val hz: Long, val snr: Int, val km: Int)
internal data class ReportSlot(val utc: Long, val call: String, val band: ReportBand?, val spots: List<RemoteSpot> = emptyList(),
                               val checked: Boolean = false, val failed: Boolean = false, val finished: Boolean = false)

internal object ReportQuery {
    fun sql(call: String, slot: Long, band: ReportBand? = null): String {
        require(call.matches(Regex("[A-Z0-9/]{1,12}")) && slot % 120000L == 0L)
        return "SELECT DISTINCT rx_sign,rx_loc,frequency,snr,distance FROM wspr.rx " +
            "WHERE time=toDateTime(${slot / 1000},'UTC') AND tx_sign='$call' " +
            (band?.let { "AND frequency BETWEEN ${it.fromHz} AND ${it.toHz} " } ?: "") +
            "ORDER BY distance DESC,rx_sign LIMIT 500 FORMAT JSON"
    }

    fun fetch(call: String, slot: Long, band: ReportBand?): List<RemoteSpot> {
        val query = URLEncoder.encode(sql(call, slot, band), "UTF-8")
        val conn = URL("https://db1.wspr.live/?query=$query").openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8000
            conn.readTimeout = 10000
            conn.setRequestProperty("User-Agent", "WSPR-Android/0.1.1")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val rows = JSONObject(body).getJSONArray("data")
            return List(rows.length()) { index ->
                val row = rows.getJSONObject(index)
                RemoteSpot(row.getString("rx_sign"), row.getString("rx_loc"), row.getLong("frequency"),
                    row.getInt("snr"), row.getInt("distance"))
            }
        } finally { conn.disconnect() }
    }
}

internal class TxReports {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val slots = mutableStateListOf<ReportSlot>()
    fun completed(slot: Long, callsign: String, band: ReportBand?) {
        val call = callsign.uppercase(Locale.ROOT)
        if (slots.any { it.utc == slot && it.call == call }) return
        slots.add(0, ReportSlot(slot, call, band))
        if (slots.size > 20) slots.removeAt(slots.lastIndex)
        scope.launch {
            val waits = listOf(0L, 60L, 120L, 180L, 240L)
            for ((i, seconds) in waits.withIndex()) {
                delay(seconds * 1000)
                val result = try { withContext(Dispatchers.IO) { ReportQuery.fetch(call, slot, band) } }
                    catch (e: CancellationException) { throw e }
                    catch (e: Exception) { null }
                val index = slots.indexOfFirst { it.utc == slot && it.call == call }
                if (index < 0) break
                val old = slots[index]
                slots[index] = old.copy(spots = (old.spots + result.orEmpty()).distinct().sortedByDescending { it.km },
                    checked = true, failed = result == null, finished = i == waits.lastIndex)
            }
        }
    }
    fun close() = scope.cancel()
}

private val slotFormat = DateTimeFormatter.ofPattern("dd.MM. HH:mm 'UTC'").withZone(ZoneOffset.UTC)
internal fun reportTime(epoch: Long): String = slotFormat.format(Instant.ofEpochMilli(epoch))

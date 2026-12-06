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

internal data class RemoteSpot(val reporter: String, val locator: String, val hz: Long, val snr: Int, val km: Int)
internal data class ReportSlot(val utc: Long, val call: String, val spots: List<RemoteSpot> = emptyList(),
                               val checked: Boolean = false, val failed: Boolean = false, val finished: Boolean = false)

internal object ReportQuery {
    fun sql(call: String, slot: Long): String {
        require(call.matches(Regex("[A-Z0-9/]{1,12}")) && slot % 120000L == 0L)
        return "SELECT DISTINCT rx_sign,rx_loc,frequency,snr,distance FROM wspr.rx " +
            "WHERE time=toDateTime(${slot / 1000},'UTC') AND tx_sign='$call' " +
            "ORDER BY distance DESC,rx_sign LIMIT 500 FORMAT JSON"
    }

    fun fetch(call: String, slot: Long): List<RemoteSpot> {
        val query = URLEncoder.encode(sql(call, slot), "UTF-8")
        val conn = URL("https://db1.wspr.live/?query=$query").openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8000
            conn.readTimeout = 10000
            conn.setRequestProperty("User-Agent", "WSPR-Android/0.0.15")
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
    fun completed(slot: Long, callsign: String) {
        val call = callsign.uppercase(Locale.ROOT)
        if (slots.any { it.utc == slot && it.call == call }) return
        slots.add(0, ReportSlot(slot, call))
        if (slots.size > 20) slots.removeAt(slots.lastIndex)
        scope.launch {
            val waits = listOf(0L, 60L, 120L, 180L, 240L)
            for ((i, seconds) in waits.withIndex()) {
                delay(seconds * 1000)
                val result = try { withContext(Dispatchers.IO) { ReportQuery.fetch(call, slot) } }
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

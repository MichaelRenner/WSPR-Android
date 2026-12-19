package de.dd0ul.wspr

import android.content.Context
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Durable bounded queue. No replay of the visible RX list when enabling uploads. */
internal class RxUploader(context: Context) {
    private val prefs = context.getSharedPreferences("rx_upload", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    @Volatile private var connection: HttpURLConnection? = null
    private val queue = mutableListOf<Map<String, String>>()
    private val sent = LinkedHashSet<String>()
    var enabled by mutableStateOf(prefs.getBoolean("enabled", false)); private set
    var pending by mutableIntStateOf(0); private set
    var uploaded by mutableIntStateOf(0); private set
    var failed by mutableIntStateOf(0); private set
    var skipped by mutableIntStateOf(0); private set
    var lastResult by mutableStateOf(""); private set
    init {
        runCatching {
            val saved = JSONArray(prefs.getString("queue", "[]"))
            for (i in 0 until minOf(saved.length(), 500)) {
                val obj = saved.getJSONObject(i)
                queue.add(obj.keys().asSequence().associateWith { obj.getString(it) })
            }
            sent.addAll(prefs.getStringSet("sent", emptySet()).orEmpty())
        }
        if (!enabled) queue.clear()
        persist(); drain()
    }
    fun enable(value: Boolean) {
        enabled = value; lastResult = ""; prefs.edit().putBoolean("enabled", value).apply()
        if (!value) { job?.cancel(); connection?.disconnect(); queue.clear(); failed = 0; persist() }
        else drain()
    }
    fun enqueue(receiver: RxMetadata?, spots: List<WsprRxDecoder.Spot>) {
        if (!enabled) return
        for (spot in spots) {
            val result = runCatching { SpotUpload.fields(requireNotNull(receiver) { "RX dial unknown" }, spot) }
            val fields = result.getOrNull()
            if (fields == null) {
                skipped++
                lastResult = "Spot skipped: " + (result.exceptionOrNull()?.message ?: "Invalid RX report")
                continue
            }
            val key = SpotUpload.key(fields)
            if (key in sent || queue.any { SpotUpload.key(it) == key }) continue
            if (queue.size >= 500) { skipped++; continue }
            queue.add(fields)
        }
        persist(); drain()
    }
    private fun persist() {
        pending = queue.size
        prefs.edit().putString("queue", JSONArray(queue.map { JSONObject(it) }).toString())
            .putStringSet("sent", sent.toSet()).apply()
    }
    private fun drain() {
        if (!enabled || job?.isActive == true || queue.isEmpty()) return
        job = scope.launch {
            while (enabled && queue.isNotEmpty()) {
                val fields = queue.first()
                val epoch = ("20" + fields.getValue("date") + fields.getValue("time"))
                val utc = runCatching { java.time.LocalDateTime.parse(epoch, java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmm"))
                    .toInstant(java.time.ZoneOffset.UTC).toEpochMilli() }.getOrDefault(0)
                if (System.currentTimeMillis() - utc > 24 * 3600000L) { queue.removeAt(0); skipped++; persist(); continue }
                var accepted = false
                for (wait in listOf(0L, 10_000L, 30_000L)) {
                    delay(wait)
                    val result = try { withContext(Dispatchers.IO) { post(fields) } }
                        catch (e: CancellationException) { throw e }
                        catch (e: Exception) { Pair(false, "Upload error: " + (e.message ?: e.javaClass.simpleName)) }
                    accepted = result.first
                    lastResult = result.second
                    if (accepted) break
                }
                if (!enabled) break
                queue.removeAt(0)
                if (accepted) {
                    uploaded++; sent.add(SpotUpload.key(fields))
                    while (sent.size > 2000) sent.remove(sent.first())
                } else failed++
                persist(); delay(250)
            }
        }
    }
    private fun post(fields: Map<String, String>): Pair<Boolean, String> {
        val conn = URL("https://wsprnet.org/post/").openConnection() as HttpURLConnection
        connection = conn
        try {
            conn.requestMethod = "POST"; conn.doOutput = true; conn.instanceFollowRedirects = false
            conn.connectTimeout = 8000; conn.readTimeout = 10000
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            conn.setRequestProperty("User-Agent", "WSPR-Android/0.2.25")
            val bytes = SpotUpload.encode(fields).toByteArray(Charsets.UTF_8)
            conn.setFixedLengthStreamingMode(bytes.size)
            conn.outputStream.use { it.write(bytes) }
            val code = conn.responseCode
            if (code !in 200..299) return Pair(false, "WSPRnet HTTP $code")
            val accepted = conn.inputStream.bufferedReader().use { reader ->
                val body = StringBuilder()
                val buffer = CharArray(512)
                while (body.length < 4096) {
                    val count = reader.read(buffer, 0, minOf(buffer.size, 4096 - body.length))
                    if (count < 0) break
                    body.append(buffer, 0, count)
                }
                SpotUpload.accepted(body.toString())
            }
            return Pair(accepted, if (accepted) "WSPRnet HTTP $code: spot accepted" else "WSPRnet HTTP $code: no spot acknowledgement")
        } finally { conn.disconnect(); if (connection === conn) connection = null }
    }
    fun close() { connection?.disconnect(); scope.cancel() }
}

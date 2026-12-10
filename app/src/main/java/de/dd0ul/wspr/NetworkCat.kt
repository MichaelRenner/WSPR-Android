package de.dd0ul.wspr

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.*
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

internal class NetworkCat {
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    @Volatile private var generation = 0
    @Volatile private var wanted: Any? = null
    @Volatile private var keyed: Any? = null
    private val pending = AtomicReference<Dial?>(null)
    val power = PowerExchange()
    var active by mutableStateOf(false); private set
    var frequency by mutableStateOf<Long?>(null); private set
    var status by mutableIntStateOf(R.string.cat_idle); private set
    var detail by mutableStateOf(""); private set
    var tuning by mutableStateOf(false); private set
    var tuneFailed by mutableStateOf(false); private set
    var releaseWarning by mutableStateOf(false); private set
    var pttEnabled by mutableStateOf(false)
    fun requestPtt(): Any {
        check(active && frequency != null && pttEnabled && !releaseWarning)
        return Any().also { wanted = it }
    }
    fun releasePtt() { wanted = null }
    fun isKeyed(token: Any) = wanted === token && keyed === token
    fun tune(dial: Dial) {
        if (!active || frequency == null || wanted != null || tuning || releaseWarning) return
        tuning = true; tuneFailed = false; pending.set(dial)
    }
    fun connect(host: String, port: Int, rxOnly: Boolean = false) {
        stop()
        val session = generation
        active = true; status = R.string.cat_wait
        worker.execute {
            try {
                RigProtocol(host, port).use { rig ->
                    var held = false
                    var started = 0L
                    try {
                        while (session == generation) {
                            val request = wanted
                            if (held && (request == null || request !== keyed)) {
                                rig.setPtt(false); held = false; keyed = null
                            }
                            if (request != null && request !== keyed) {
                                check(!rxOnly)
                                check(rig.ptt() == 0) { "Radio is already transmitting" }
                                if (session != generation || wanted !== request) continue
                                held = true // Also release after a partial/ambiguous key command.
                                started = System.nanoTime()
                                rig.setPtt(true)
                                if (session == generation && wanted === request) keyed = request
                            }
                            if (held && System.nanoTime() - started > 115_000_000_000L)
                                throw IOException("PTT time limit")
                            pending.getAndSet(null)?.let { dial ->
                                check(!held)
                                try {
                                    rig.tune(dial.hz, rxOnly)
                                    main.post { if (session == generation) tuning = false }
                                } catch (e: Exception) {
                                    main.post { if (session == generation) { tuning = false; tuneFailed = true } }
                                    throw e
                                }
                            }
                            val hz = rig.frequency()
                            if (!rxOnly && !held && wanted == null) power.take()?.let { req ->
                                val value = runCatching {
                                    check(req.dial == hz && session == generation && power.isCurrent(req))
                                    PowerReading(hz, rig.rfPower(hz, req.dbm) {
                                        session == generation && wanted == null && power.isCurrent(req)
                                    })
                                }.getOrNull()
                                main.post { if (session == generation) power.finish(req, value) }
                            }
                            if (held && rig.ptt() == 0) throw IOException("PTT was released remotely")
                            main.post { if (session == generation) frequency = hz }
                            val deadline = System.nanoTime() + 200_000_000L
                            while (session == generation && wanted === request && System.nanoTime() < deadline) Thread.sleep(10)
                        }
                    } finally {
                        keyed = null
                        if (held) {
                            val released = runCatching { rig.setPtt(false) }.isSuccess
                            if (!released) main.post { releaseWarning = true }
                        }
                    }
                }
            } catch (e: Exception) {
                main.post { if (session == generation) {
                    val failedTune = tuneFailed
                    stop(); tuneFailed = failedTune
                    status = R.string.cat_error; detail = e.message.orEmpty()
                } }
            }
        }
    }
    fun stop() {
        generation++; wanted = null; keyed = null; pending.set(null); power.reset()
        active = false; frequency = null; tuning = false; tuneFailed = false
        status = R.string.cat_idle; detail = ""
    }
    fun close() { stop(); worker.shutdown() }
}

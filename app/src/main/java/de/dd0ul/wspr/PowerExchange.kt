package de.dd0ul.wspr
import androidx.compose.runtime.*
import java.util.concurrent.atomic.AtomicReference

internal data class PowerReading(val dial: Long, val milliwatts: Int)
internal class PowerRequest(val dial: Long, val dbm: Int?)
internal class PowerExchange {
    private val pending = AtomicReference<PowerRequest?>(null)
    @Volatile private var current: PowerRequest? = null
    var reading by mutableStateOf<PowerReading?>(null); private set
    var busy by mutableStateOf(false); private set
    var failed by mutableStateOf(false); private set
    fun request(dial: Long, dbm: Int? = null) {
        if (busy) return
        val req = PowerRequest(dial, dbm)
        reading = null; busy = true; failed = false
        current = req; pending.set(req)
    }
    fun take() = pending.getAndSet(null)
    fun isCurrent(req: PowerRequest) = current === req
    fun finish(req: PowerRequest, value: PowerReading?) {
        if (!isCurrent(req)) return
        reading = value; failed = value == null; busy = false; current = null
    }
    fun reset() {
        current = null; pending.set(null)
        reading = null; busy = false; failed = false
    }
}

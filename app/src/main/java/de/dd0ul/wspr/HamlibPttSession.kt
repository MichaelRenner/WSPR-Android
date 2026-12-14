package de.dd0ul.wspr

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** One live USB session. Only its Hamlib worker consumes commands and reports results. */
internal class HamlibPttSession(override val leadMs: Long = 3000L, private val now: () -> Long = { System.nanoTime() / 1_000_000L }) : CatController.HamlibSession {
    private data class State(val hz: Long? = null, val power: Int? = null, val usbMode: Boolean = false,
        val off: Boolean = false, val owned: Boolean = false, val wanted: Boolean = false,
        val token: Any? = null, val confirmedAt: Long? = null, val closed: Boolean = false)
    private var state by mutableStateOf(State())
    private var inFlight = 0L
    override val active get() = synchronized(this) { !state.closed && state.hz != null }
    override val frequency get() = synchronized(this) { if (state.closed) null else state.hz }
    override val offConfirmed get() = synchronized(this) { state.off }
    override val ready get() = synchronized(this) { active && state.off && !state.owned && !state.wanted && inFlight == 0L }
    override val releaseWarning get() = synchronized(this) { state.owned && !state.wanted }
    val fastPolling get() = synchronized(this) { state.owned || state.wanted }
    override fun powerReady(dbm: Int): Boolean = synchronized(this) {
        active && state.usbMode && state.power == dbm
    }

    @Synchronized fun onSample(sample: String) {
        if (state.closed) return
        val line = sample.lineSequence().firstOrNull().orEmpty()
        val hz = Regex("^([1-9][0-9]*) Hz /").find(line)?.groupValues?.get(1)?.toLongOrNull()
        val mode = Regex(" Hz / ([A-Z]+) /").find(line)?.groupValues?.get(1)
        val power = Regex("RF power: ([0-9]+(?:[.][0-9]+)?) W").find(line)?.groupValues?.get(1)
            ?.toDoubleOrNull()?.let { (it * 1000).toInt() }?.takeIf { it > 0 }?.let(RfPower::bestMatch)
        state = state.copy(hz = hz, usbMode = mode in setOf("USB", "PKTUSB"), power = power)
    }

    @Synchronized override fun requestPtt(): Any {
        check(ready) { "Hamlib PTT OFF not confirmed" }
        val token = Any()
        state = state.copy(wanted = true, token = token, confirmedAt = null)
        return token
    }

    @Synchronized override fun isKeyed(token: Any): Boolean =
        active && state.wanted && state.owned && state.token === token &&
            state.confirmedAt?.let { now() - it <= 4000L } == true

    @Synchronized override fun releasePtt() {
        state = state.copy(wanted = false, token = null, confirmedAt = null)
    }

    @Synchronized fun nextCommand(): Long {
        if (state.closed || inFlight != 0L) return 0L
        val command = when {
            state.owned && !state.wanted -> HamlibCatalog.PTT_OFF
            state.wanted && !state.owned -> HamlibCatalog.PTT_ON
            state.owned -> HamlibCatalog.PTT_READ
            active && !state.off -> HamlibCatalog.PTT_READ
            else -> 0L
        }
        if (command == HamlibCatalog.PTT_ON) state = state.copy(owned = true, off = false)
        inFlight = command
        return command
    }

    @Synchronized fun onResult(result: String) {
        if (result.startsWith("PTT cleanup:")) {
            inFlight = 0L
            state = state.copy(wanted = false, token = null, confirmedAt = null,
                off = result == "PTT cleanup: OFF", owned = result != "PTT cleanup: OFF")
            return
        }
        if (inFlight == 0L) return
        inFlight = 0L
        state = when (result) {
            "PTT: OFF" -> state.copy(off = true, owned = false, wanted = false, token = null, confirmedAt = null)
            "PTT: ON" -> if (state.owned && state.wanted) state.copy(off = false, confirmedAt = now())
                else state.copy(off = false, confirmedAt = null)
            else -> state.copy(off = false, wanted = false, token = null, confirmedAt = null)
        }
    }

    @Synchronized fun disconnected() {
        state = state.copy(closed = true, wanted = false, token = null, confirmedAt = null, hz = null)
    }
}

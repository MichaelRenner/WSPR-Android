package de.dd0ul.wspr

import java.io.IOException

/** Owned by the serial worker. Release even if a key command only partly succeeded. */
internal class FtxPtt(private val write: (String) -> Unit, private val state: () -> Int?) {
    var held = false
        private set

    fun key(stillWanted: () -> Boolean): Boolean {
        if (state() != 0) throw IOException("FTX-1: RX not confirmed")
        if (!stillWanted()) return false
        held = true
        write("TX1;")
        if (state() != 1) throw IOException("FTX-1: CAT TX not confirmed")
        return stillWanted()
    }

    fun release() {
        if (!held) return
        repeat(2) {
            val result = runCatching { write("TX0;"); state() }.getOrNull()
            if (result == 0) { held = false; return }
        }
        throw IOException("FTX-1: RX unconfirmed; check radio")
    }

    companion object {
        private val reply = Regex("(?:^|;)TX([012]);")
        fun parse(bytes: String): Int? = reply.find(bytes)?.groupValues?.get(1)?.toInt()
    }
}

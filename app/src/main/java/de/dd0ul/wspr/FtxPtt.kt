package de.dd0ul.wspr

import java.io.IOException

/** Owned by the serial worker. Release even if a key command only partly succeeded. */
internal open class VerifiedPtt(private val set: (Boolean) -> Unit, private val state: () -> Int?,
    private val label: String, private val txConfirmAttempts: Int = 1, private val beforeConfirm: (Int) -> Unit = {}, private val beforeKey: () -> Unit = {}) {
    var held = false
        private set

    fun key(stillWanted: () -> Boolean): Boolean {
        if (state() != 0) throw IOException("$label: RX not confirmed")
        if (!stillWanted()) return false
        beforeKey()
        if (!stillWanted()) return false
        held = true
        set(true)
        repeat(txConfirmAttempts) { attempt ->
            if (!stillWanted()) return false
            beforeConfirm(attempt)
            if (!stillWanted()) return false
            if (state() == 1) return stillWanted()
        }
        throw IOException("$label: CAT TX not confirmed")
    }

    fun release() {
        if (!held) return
        repeat(2) {
            val result = runCatching { set(false); state() }.getOrNull()
            if (result == 0) { held = false; return }
        }
        throw IOException("$label: RX unconfirmed; check radio")
    }

}

internal class FtxPtt(write: (String) -> Unit, state: () -> Int?) :
    VerifiedPtt({ write(if (it) "TX1;" else "TX0;") }, state, "FTX-1") {
    companion object {
        private val reply = Regex("(?:^|;)TX([012]);")
        fun parse(bytes: String): Int? = reply.find(bytes)?.groupValues?.get(1)?.toInt()
    }
}

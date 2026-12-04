package de.dd0ul.wspr

object TxPolicy {
    fun messageIndex(completed: Int, count: Int): Int {
        require(completed >= 0 && count > 0)
        return completed % count
    }
    fun shouldTransmit(probability: Int, draw: Int): Boolean {
        require(probability in 1..100 && draw in 0..99)
        return draw < probability
    }
}

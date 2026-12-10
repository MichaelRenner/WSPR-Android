package de.dd0ul.wspr

object TxPolicy {
    fun messageIndex(completed: Int, count: Int): Int {
        require(completed >= 0 && count > 0)
        return completed % count
    }
    const val SLOT_MS = 120000L
    data class Plan(val firstSlot: Long, val skippedSlots: Int) {
        val target: Long get() = firstSlot + skippedSlots * SLOT_MS
        // Count only intentionally skipped slots that have actually started.
        fun elapsedSkips(now: Long): Int =
            if (now < firstSlot || skippedSlots == 0) 0
            else ((now - firstSlot) / SLOT_MS + 1).coerceAtMost(skippedSlots.toLong()).toInt()
    }
    fun plan(firstSlot: Long, completed: Int, repeat: Boolean, probability: Int,
             draw: () -> Int = { kotlin.random.Random.nextInt(100) }): Plan {
        require(completed >= 0 && probability in 1..100)
        if (!repeat || completed == 0 || probability == 100) return Plan(firstSlot, 0)
        var skipped = 0
        while (!shouldTransmit(probability, draw())) skipped++
        return Plan(firstSlot, skipped)
    }
    fun shouldTransmit(probability: Int, draw: Int): Boolean {
        require(probability in 1..100 && draw in 0..99)
        return draw < probability
    }
}

package de.dd0ul.wspr

/** UI timing follows UTC slot boundaries, not the TX start at even minute + 1 s. */
internal object RxTiming {
    const val SLOT_MS = 120_000L
    const val MAX_MISSING_INITIAL_SAMPLES = 128
    fun firstEligibleSlot(slotIndex: Long, firstSampleInSlot: Int): Long =
        (slotIndex + if (firstSampleInSlot <= MAX_MISSING_INITIAL_SAMPLES) 0L else 1L) * SLOT_MS

    data class Progress(val waiting: Boolean, val seconds: Int, val fraction: Float)

    fun progress(nowMillis: Long, firstSlotMillis: Long): Progress {
        val phase = Math.floorMod(nowMillis, SLOT_MS)
        val fraction = phase.toFloat() / SLOT_MS.toFloat()
        return if (nowMillis < firstSlotMillis) {
            Progress(true, ((firstSlotMillis - nowMillis + 999L) / 1000L).toInt(), fraction)
        } else {
            Progress(false, (phase / 1000L).toInt(), fraction)
        }
    }
}

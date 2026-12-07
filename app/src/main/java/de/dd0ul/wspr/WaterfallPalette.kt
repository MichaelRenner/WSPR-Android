package de.dd0ul.wspr

/** Display mapping only; never alters captured samples or decoder input. */
internal object WaterfallPalette {
    private val stops = intArrayOf(0x020824, 0x003cff, 0x00ffff, 0x00d040, 0xffff00, 0xff2000)
    fun rgb(db: Float, gain: Float = 0f, black: Float = -100f): Int {
        val position = if (db.isFinite()) ((db + gain - black) / 80f).coerceIn(0f, 1f) * stops.lastIndex else 0f
        val index = position.toInt().coerceAtMost(stops.lastIndex - 1)
        val fraction = position - index
        fun channel(shift: Int): Int {
            val a = (stops[index] shr shift) and 255
            val b = (stops[index + 1] shr shift) and 255
            return (a + (b - a) * fraction).toInt()
        }
        return (255 shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }
}

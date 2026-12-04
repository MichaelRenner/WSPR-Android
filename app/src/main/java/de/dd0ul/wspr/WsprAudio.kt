package de.dd0ul.wspr

import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.floor

object WsprAudio {
    const val RATE = 48000
    const val SAMPLES_PER_SYMBOL = 32768
    const val SPACING = 12000.0 / 8192
    const val TOTAL = 162 * SAMPLES_PER_SYMBOL
    fun pcm(symbols: IntArray, frequency: Int, cancelled: () -> Boolean = { false }): ShortArray {
        require(symbols.size == 162 && symbols.all { it in 0..3 })
        require(frequency in 200..3000)
        val result = ShortArray(TOTAL)
        var phase = 0.0
        for ((i, symbol) in symbols.withIndex()) {
            check(!cancelled()) { "Cancelled" }
            val step = 2 * PI * (frequency + symbol * SPACING) / RATE
            for (j in 0 until SAMPLES_PER_SYMBOL) {
                result[i * SAMPLES_PER_SYMBOL + j] = (sin(phase) * 32767).toInt().toShort()
                phase += step
                if (phase >= 2 * PI) phase -= 2 * PI
            }
        }
        return result
    }
    fun nextSlot(nowMillis: Long): Long {
        val slot = Math.floorDiv(nowMillis, 120000L) * 120000L + 1000L
        return if (slot > nowMillis) slot else slot + 120000L
    }
}

object Maidenhead {
    fun locator(latitude: Double, longitude: Double): String {
        require(latitude.isFinite() && longitude.isFinite() && latitude in -90.0..90.0 && longitude in -180.0..180.0)
        val x = if (longitude == 180.0) Math.nextDown(360.0) else longitude + 180
        val y = if (latitude == 90.0) Math.nextDown(180.0) else latitude + 90
        val a = floor(x / 20).toInt(); val b = floor(y / 10).toInt()
        val c = floor((x - a * 20) / 2).toInt(); val d = floor(y - b * 10).toInt()
        val e = floor((x - a * 20 - c * 2) * 12).toInt().coerceIn(0,23)
        val f = floor((y - b * 10 - d) * 24).toInt().coerceIn(0,23)
        return "${'A'+a}${'A'+b}$c$d${'a'+e}${'a'+f}"
    }
}

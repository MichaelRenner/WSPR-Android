package de.dd0ul.wspr

import kotlin.math.*

/** Hann-windowed FFT, peak-normalized dBFS (a full-scale sine is 0 dBFS). */
object RxSpectrum {
    const val RATE = 48000
    const val SIZE = 32768
    // Round up to cover a complete 120-second slot at one row per FFT block.
    const val HISTORY_ROWS = (120 * RATE + SIZE - 1) / SIZE
    const val LOW = 1400
    const val HIGH = 1600
    const val BINS = 137
    private val window = DoubleArray(SIZE) { 0.5 - 0.5 * cos(2 * PI * it / (SIZE - 1)) }
    private val scale = 2.0 / window.sum()
    fun spectrum(samples: ShortArray, center: Int = 1500): FloatArray {
        require(samples.size == SIZE)
        val re = DoubleArray(SIZE) { samples[it] / 32768.0 * window[it] }
        val im = DoubleArray(SIZE)
        var j = 0
        for (i in 1 until SIZE) {
            var bit = SIZE shr 1
            while ((j and bit) != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) { val t = re[i]; re[i] = re[j]; re[j] = t }
        }
        var len = 2
        while (len <= SIZE) {
            val a = -2 * PI / len
            val c = cos(a); val s = sin(a)
            for (base in 0 until SIZE step len) {
                var wr = 1.0; var wi = 0.0
                for (k in 0 until len / 2) {
                    val x = base + k; val y = x + len / 2
                    val tr = wr * re[y] - wi * im[y]; val ti = wr * im[y] + wi * re[y]
                    re[y] = re[x] - tr; im[y] = im[x] - ti
                    re[x] += tr; im[x] += ti
                    val nr = wr * c - wi * s; wi = wr * s + wi * c; wr = nr
                }
            }
            len *= 2
        }
        return FloatArray(BINS) { i ->
            val f = center - 100 + 200.0 * i / (BINS - 1)
            val k = (f * SIZE / RATE).roundToInt().coerceIn(1, SIZE / 2 - 1)
            (20 * log10((hypot(re[k], im[k]) * scale).coerceAtLeast(1e-8))).toFloat().coerceIn(-160f, 0f)
        }
    }
    fun rms(samples: ShortArray): Float = (20 * log10(sqrt(samples.sumOf { (it / 32768.0).pow(2) } / samples.size).coerceAtLeast(1e-8))).toFloat().coerceIn(-160f, 0f)
}

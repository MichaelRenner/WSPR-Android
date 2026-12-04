package de.dd0ul.wspr
import org.junit.Test
import org.junit.Assert.*
import kotlin.math.*
class RxSpectrumTest {
    @Test fun tone() {
        val samples = ShortArray(RxSpectrum.SIZE) { (16384 * sin(2 * PI * 1500 * it / RxSpectrum.RATE)).toInt().toShort() }
        val spec = RxSpectrum.spectrum(samples)
        assertEquals(68, spec.indices.maxByOrNull { spec[it] }!!)
        assertEquals(-6.02, spec[68].toDouble(), 0.1)
        assertEquals(-9.03, RxSpectrum.rms(samples).toDouble(), 0.1)
    }
    @Test fun silence() { assertTrue(RxSpectrum.spectrum(ShortArray(RxSpectrum.SIZE)).all { it == -160f }) }
}

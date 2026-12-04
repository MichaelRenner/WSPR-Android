package de.dd0ul.wspr
import org.junit.Assert.*
import org.junit.Test
class WsprAudioTest {
    @Test fun locators() {
        assertEquals("JJ00aa", Maidenhead.locator(0.0, 0.0))
        assertEquals("AA00aa", Maidenhead.locator(-90.0, -180.0))
        assertEquals("RR99xx", Maidenhead.locator(90.0, 180.0))
        assertEquals("JN58", Maidenhead.locator(48.137, 11.575).take(4))
    }
    @Test fun slot() {
        assertEquals(1000L, WsprAudio.nextSlot(0L))
        assertEquals(121000L, WsprAudio.nextSlot(1000L))
        assertEquals(121000L, WsprAudio.nextSlot(120000L))
    }
    @Test fun waveform() {
        val pcm = WsprAudio.pcm(IntArray(162) { it % 4 }, 1500)
        assertEquals(5308416, pcm.size)
        assertEquals(0, pcm[0].toInt())
        assertTrue(pcm.any { it > 30000 })
        assertEquals(110.592, pcm.size / 48000.0, 1e-9)
    }
}

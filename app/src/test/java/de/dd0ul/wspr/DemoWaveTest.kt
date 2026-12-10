package de.dd0ul.wspr
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Test
import org.junit.Assert.*

class DemoWaveTest {
    @Test fun wavHeaderAndSamples() {
        val file = File.createTempFile("demo-wave", ".wav")
        try {
            DemoWave.write(file, shortArrayOf(0, 123, -456))
            val bytes = file.readBytes()
            val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(50, bytes.size)
            assertEquals("RIFF", String(bytes, 0, 4, Charsets.US_ASCII))
            assertEquals(42, b.getInt(4))
            assertEquals("WAVE", String(bytes, 8, 4, Charsets.US_ASCII))
            assertEquals(1, b.getShort(20).toInt())
            assertEquals(1, b.getShort(22).toInt())
            assertEquals(48000, b.getInt(24))
            assertEquals(16, b.getShort(34).toInt())
            assertEquals(6, b.getInt(40))
            assertEquals(123, b.getShort(46).toInt())
            assertEquals(-456, b.getShort(48).toInt())
        } finally { file.delete() }
    }
    @Test fun privacyAnchors() {
        for (lang in listOf("en", "de", "fr")) {
            assertTrue(PrivacyLanguage.url(lang).endsWith("#" + lang))
            assertTrue(PrivacyLanguage.allowed(PrivacyLanguage.url(lang)))
        }
        assertEquals(PrivacyLanguage.url("en"), PrivacyLanguage.url("it"))
        assertFalse(PrivacyLanguage.allowed("https://example.org"))
        assertFalse(PrivacyLanguage.allowed("file:///data/local/tmp/private"))
    }
}

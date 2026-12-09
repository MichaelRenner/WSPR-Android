package de.dd0ul.wspr

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Standard PCM WAV, mono, signed 16-bit, 48 kHz. No Android dependency. */
internal object DemoWave {
    fun write(file: File, samples: ShortArray, cancelled: () -> Boolean = { false }) {
        val bytes = samples.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII)); putInt(36 + bytes)
            put("WAVEfmt ".toByteArray(Charsets.US_ASCII)); putInt(16)
            putShort(1); putShort(1); putInt(WsprAudio.RATE); putInt(WsprAudio.RATE * 2)
            putShort(2); putShort(16); put("data".toByteArray(Charsets.US_ASCII)); putInt(bytes)
        }
        file.outputStream().buffered().use { out ->
            out.write(header.array())
            val buffer = ByteBuffer.allocate(8192).order(ByteOrder.LITTLE_ENDIAN)
            var offset = 0
            while (offset < samples.size) {
                check(!cancelled())
                buffer.clear()
                val count = minOf(buffer.capacity() / 2, samples.size - offset)
                repeat(count) { buffer.putShort(samples[offset + it]) }
                out.write(buffer.array(), 0, count * 2)
                offset += count
            }
        }
    }
}

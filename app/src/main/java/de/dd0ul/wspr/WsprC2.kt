package de.dd0ul.wspr

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.*

/** Converts the existing 750 Hz complex capture to wsprd's 375 Hz C2 input. */
object WsprC2 {
    private val format = DateTimeFormatter.ofPattern("yyMMdd_HHmm").withZone(ZoneOffset.UTC)
    private val taps = DoubleArray(129) { i ->
        val x = i - 64
        val fc = 150.0 / 750.0
        (if (x == 0) 2 * fc else sin(2 * PI * fc * x) / (PI * x)) *
            (0.42 - 0.5 * cos(2 * PI * i / 128) + 0.08 * cos(4 * PI * i / 128))
    }.let { a -> val sum = a.sum(); DoubleArray(a.size) { a[it] / sum } }
    fun write(dir: File, utc: Long, re: FloatArray, im: FloatArray): File {
        require(re.size == 90000 && im.size == 90000)
        require(dir.isDirectory || dir.mkdirs())
        val file = File(dir, format.format(Instant.ofEpochMilli(utc)) + ".c2")
        val data = ByteBuffer.allocate(26 + 45000 * 8).order(ByteOrder.LITTLE_ENDIAN)
        data.put(file.name.toByteArray(Charsets.US_ASCII).copyOf(14))
        data.putInt(2)
        // Synthetic reference frequency; subtract this from wsprd's reported RF frequency.
        data.putDouble(0.0)
        for (i in 0 until 45000) {
            var r = 0.0; var q = 0.0
            for (j in taps.indices) {
                val k = 2 * i + j - 64
                if (k in re.indices) { r += re[k] * taps[j]; q += im[k] * taps[j] }
            }
            data.putFloat(r.toFloat()); data.putFloat(-q.toFloat())
        }
        file.writeBytes(data.array())
        return file
    }
}

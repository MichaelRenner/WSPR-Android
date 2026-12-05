package de.dd0ul.wspr

import org.junit.Test
import org.junit.Assume.assumeTrue
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import kotlin.math.abs

class WsprNativeTest {
    @Test fun parser() {
        val spot = WsprNative.parse("0000 -12 0.1 0.001560 0 DD0UL JN58 37\n<DecodeFinished>", 0, 1500).single()
        check(spot.call == "DD0UL" && spot.grid == "JN58" && spot.dbm == 37 && abs(spot.hz-1560)<0.01 && spot.snrDb == -12.0)
        check(WsprNative.parse("0000 -12 0.1 0.001560 0 DD0UL JN58 99", 0, 1500).isEmpty())
    }
    @Test fun upstreamFixture() {
        val native = System.getenv("WSPRD_HOST")
        val fixture = System.getenv("WSPR_FIXTURE")
        assumeTrue(native != null && fixture != null)
        val dir = Files.createTempDirectory("wsprd-test-").toFile()
        try {
            for (offset in listOf(60, -60)) {
                val raw = File(dir, "fixture.iq")
                val p = ProcessBuilder(fixture!!, raw.absolutePath, offset.toString()).inheritIO().start()
                check(p.waitFor(15, TimeUnit.SECONDS) && p.exitValue()==0)
                val bytes = raw.readBytes()
                check(bytes.size == 90000*8)
                val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                val re = FloatArray(90000); val im = FloatArray(90000)
                for (i in re.indices) { re[i]=b.float; im[i]=b.float }
                val spots = WsprNative.decode(File(native!!), dir, 0, 1500, re, im)
                println("Native decode at offset $offset: $spots")
                check(spots.any { it.call == "DD0UL" && it.grid == "JN58" && it.dbm == 37 && abs(it.hz-(1500+offset)) <= 3 })
            }
        } finally { dir.deleteRecursively() }
    }
}

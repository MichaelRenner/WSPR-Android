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

    private fun fixtureDecode(vararg args: String): List<WsprRxDecoder.Spot> {
        val native = System.getenv("WSPRD_HOST")
        val fixture = System.getenv("WSPR_FIXTURE")
        if (System.getenv("GITHUB_ACTIONS") == "true") {
            check(native != null && fixture != null) { "Missing native test tools in CI" }
        }
        assumeTrue(native != null && fixture != null)
        val dir = Files.createTempDirectory("wsprd-test-").toFile()
        try {
            val raw = File(dir, "fixture.iq")
            val p = ProcessBuilder(listOf(fixture!!, raw.absolutePath) + args).inheritIO().start()
            try {
                check(p.waitFor(15, TimeUnit.SECONDS) && p.exitValue()==0) { "Fixture failed: ${args.toList()}" }
            } finally { if (p.isAlive) p.destroyForcibly() }
            val bytes = raw.readBytes()
            check(bytes.size == 90000*8)
            val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val re = FloatArray(90000); val im = FloatArray(90000)
            for (i in re.indices) { re[i]=b.float; im[i]=b.float }
            val spots = WsprNative.decode(File(native!!), dir, 0, 1500, re, im)
            println("Native decode fixture ${args.toList()}: $spots")
            return spots
        } finally { dir.deleteRecursively() }
    }

    private fun requireSpot(spots: List<WsprRxDecoder.Spot>, call: String, grid: String, power: Int, hz: Int) {
        check(spots.any { it.call == call && it.grid == grid && it.dbm == power && abs(it.hz-hz) <= 3 && it.snrDb?.isFinite() == true }) {
            "Expected $call $grid $power at $hz Hz; got $spots"
        }
    }

    @Test fun upstreamFixture() {
        for (offset in listOf(60, -60)) {
            requireSpot(fixtureDecode(offset.toString()), "DD0UL", "JN58", 37, 1500+offset)
        }
    }

    @Test fun weakSignalMinus12() {
        requireSpot(fixtureDecode("60", "-12"), "DD0UL", "JN58", 37, 1560)
    }

    @Test fun weakSignalMinus18() {
        requireSpot(fixtureDecode("-60", "-18"), "DD0UL", "JN58", 37, 1440)
    }

    @Test fun simultaneousStations() {
        val spots = fixtureDecode("-60", "-12", "60", "-15")
        requireSpot(spots, "DD0UL", "JN58", 37, 1440)
        requireSpot(spots, "K1JT", "FN20", 30, 1560)
    }
}

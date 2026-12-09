package de.dd0ul.wspr

import java.io.File
import java.nio.file.Files
import org.junit.Test
import org.junit.Assume.assumeTrue
import kotlin.math.abs

class DemoSignalTest {
    @Test fun deterministicSignalAndEncoder() {
        val (re, im) = DemoSignal.iq()
        val (re2, im2) = DemoSignal.iq()
        check(re.size == 90000 && im.size == 90000)
        check(re.contentEquals(re2) && im.contentEquals(im2))
        check(WsprEncoder.encode(DemoSignal.MESSAGE).size == 162)
    }

    @Test fun actualNativeDemoDecode() {
        val exe = System.getenv("WSPRD_HOST")
        if (System.getenv("GITHUB_ACTIONS") == "true") check(exe != null)
        assumeTrue(exe != null)
        val cache = Files.createTempDirectory("demo-test").toFile()
        try {
            val (re, im) = DemoSignal.iq()
            val spots = WsprNative.decode(File(exe!!), cache, 0, DemoSignal.CENTER, re, im)
            check(spots.any { it.call == "DD0UL" && it.grid == "JN58" && it.dbm == 37 &&
                abs(it.hz - 1560.0) < 3 }) { "Native demo decode failed: $spots" }
        } finally { cache.deleteRecursively() }
    }
}

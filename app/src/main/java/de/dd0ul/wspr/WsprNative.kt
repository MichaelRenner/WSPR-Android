package de.dd0ul.wspr

import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/** Run the upstream command-line decoder in an isolated process per UTC slot. */
object WsprNative {
    private val spaces = Regex("\\s+")
    private val call = Regex("(?:[A-Z0-9/]{3,12}|<[A-Z0-9/]{3,12}>|<\\.\\.\\.>)")
    private val grid = Regex("[A-R]{2}[0-9]{2}(?:[A-X]{2})?", RegexOption.IGNORE_CASE)
    fun parse(stdout: String, utc: Long, center: Int): List<WsprRxDecoder.Spot> = stdout.lineSequence().mapNotNull { line ->
        val p = line.trim().split(spaces)
        if (p.size !in 7..8 || !p[0].matches(Regex("[0-9]{4}"))) return@mapNotNull null
        val snr = p[1].toDoubleOrNull() ?: return@mapNotNull null
        val dt = p[2].toDoubleOrNull() ?: return@mapNotNull null
        val mhz = p[3].toDoubleOrNull() ?: return@mapNotNull null
        val drift = p[4].toIntOrNull() ?: return@mapNotNull null
        val cs = p[5]
        val loc = if (p.size == 8) p[6] else ""
        val power = p.last().toIntOrNull() ?: return@mapNotNull null
        // The C2 reference is 0 MHz. wsprd adds the standard 1500 Hz IF.
        val offset = mhz * 1e6 - 1500.0
        if (!snr.isFinite() || !dt.isFinite() || !offset.isFinite() || abs(offset) > 160 || abs(drift) > 20 ||
            !call.matches(cs) || (loc.isNotEmpty() && !grid.matches(loc)) || power !in 0..60 || power % 10 !in listOf(0, 3, 7)) return@mapNotNull null
        WsprRxDecoder.Spot(utc, center + offset, dt, cs, loc, power, Double.NaN, snrDb = snr, drift = drift)
    }.toList()

    fun decode(executable: File, cache: File, utc: Long, center: Int, re: FloatArray, im: FloatArray,
               cancelled: () -> Boolean = { false }): List<WsprRxDecoder.Spot> {
        if (cancelled()) return emptyList()
        check(executable.isFile && executable.canExecute()) { "Native wsprd executable missing or not executable" }
        val dir = Files.createTempDirectory(cache.toPath(), "wsprd-").toFile()
        var child: Process? = null
        try {
            val input = WsprC2.write(dir, utc, re, im)
            if (cancelled()) return emptyList()
            val log = File(dir, "stdout.txt")
            val err = File(dir, "stderr.txt")
            val proc = ProcessBuilder(executable.absolutePath, "-H", "-a", ".", input.name)
                .directory(dir).redirectOutput(log).redirectError(err).apply {
                    environment()["LC_ALL"] = "C"
                }.start()
            child = proc
            val start = System.nanoTime()
            while (!proc.waitFor(200, TimeUnit.MILLISECONDS)) {
                if (cancelled()) return emptyList()
                check(System.nanoTime() - start < 90_000_000_000L) { "wsprd timed out" }
            }
            check(proc.exitValue() == 0) { "wsprd exit ${proc.exitValue()}: ${err.readText().takeLast(1000)}" }
            val output = log.readText()
            check(output.contains("<DecodeFinished>")) { "Missing wsprd completion marker: ${output.takeLast(500)}" }
            return if (cancelled()) emptyList() else parse(output, utc, center)
        } finally {
            child?.let { if (it.isAlive) { it.destroyForcibly(); it.waitFor(2, TimeUnit.SECONDS) } }
            dir.deleteRecursively()
        }
    }
}

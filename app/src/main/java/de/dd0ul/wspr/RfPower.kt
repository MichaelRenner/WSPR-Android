package de.dd0ul.wspr
import kotlin.math.*
import java.util.Locale

internal object RfPower {
    fun milliwatts(dbm: Int): Int {
        require(dbm in Station.powers)
        return 10.0.pow(dbm / 10.0).roundToInt()
    }
    fun bestMatch(mw: Int): Int {
        require(mw > 0)
        val dbm = 10 * log10(mw.toDouble())
        return Station.powers.minByOrNull { abs(it - dbm) }!!
    }
    // WSPR quantizes dBm, but a matching quantized class alone is not a power limit.
    // Use integer milliwatts so the upper tolerance is exactly 10%, without rounding up.
    fun verified(dbm: Int, actualMw: Int): Boolean =
        dbm in Station.powers && actualMw > 0 && bestMatch(actualMw) == dbm &&
            actualMw.toLong() * 10 <= milliwatts(dbm).toLong() * 11

    fun hamlibReadback(line: String): Int? =
        Regex("RF power: ([0-9]+(?:[.][0-9]+)?) W").find(line)?.groupValues?.get(1)
            ?.toDoubleOrNull()?.let { it * 1000.0 }
            ?.takeIf { it.isFinite() && it in 1.0..1000000.0 }?.roundToInt()

    data class Pc(val watts: Int, val amplifier: Int? = null)
    fun parsePc(model: CatRadio, bytes: String): Pc? = when (model) {
        CatRadio.TS480 -> Regex("(?:^|;)PC([0-9]{3});").findAll(bytes).lastOrNull()
            ?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 5..200 }?.let { Pc(it) }
        CatRadio.FTX1 -> Regex("(?:^|;)PC([12])([0-9]{3});").findAll(bytes).lastOrNull()?.let {
            val amp = it.groupValues[1].toInt()
            val watts = it.groupValues[2].toInt()
            if (watts in 5..(if (amp == 1) 10 else 100)) Pc(watts, amp) else null
        }
        else -> null
    }
    fun pcSet(model: CatRadio, current: Pc, dbm: Int): String {
        val watts = (milliwatts(dbm) / 1000.0).roundToInt()
        val max = when (model) {
            CatRadio.FTX1 -> when (current.amplifier) { 1 -> 10; 2 -> 100; else -> error("Unknown FTX-1 amplifier") }
            CatRadio.TS480 -> 200
            else -> error("RF power CAT unsupported")
        }
        require(watts in 5..max) { "Requested RF power outside supported CAT range" }
        return String.format(Locale.ROOT, "PC%s%03d;", if (model == CatRadio.FTX1) current.amplifier.toString() else "", watts)
    }
    fun kenwoodReceiving(bytes: String): Boolean =
        Regex("(?:^|;)(IF[0-9]{11} {5}[ 0-9+-]{18} ;)").findAll(bytes).lastOrNull()
            ?.groupValues?.get(1)?.getOrNull(28) == '0'
}

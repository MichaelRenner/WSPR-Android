package de.dd0ul.wspr

import java.io.IOException
import java.util.Locale

/** TH-D74/D75 CR-terminated PC protocol. Band B only; no TX or PTT commands. */
internal class HandheldCat(private val model: CatRadio, private val exchange: (String) -> String) {
    init { require(model.handheld) }
    fun identify() {
        val expected = if (model == CatRadio.THD74) "ID TH-D74" else "ID TH-D75"
        if (exchange("ID") != expected) throw IOException("Expected $expected")
    }
    fun snapshot(): Pair<Long, Boolean> {
        val reply = exchange("FO 1")
        val hz = record(reply)?.get(1)?.toLongOrNull() ?: throw IOException("Invalid Band B frequency")
        val vfo = exchange("VM 1")
        val mode = exchange("MD 1")
        return hz to (vfo == "VM 1,0" && mode == "MD 1,4")
    }
    fun tune(hz: Long) {
        require(hz in 100000L..524000000L)
        // Explicit band selection only. Preserve the existing FO record and all unrelated fields.
        if (exchange("VM 1") != "VM 1,0") {
            if (exchange("VM 1,0") != "VM 1,0" || exchange("VM 1") != "VM 1,0")
                throw IOException("Band B VFO mode unconfirmed")
        }
        val fields = record(exchange("FO 1"))?.toMutableList() ?: throw IOException("Invalid Band B record")
        fields[1] = String.format(Locale.ROOT, "%010d", hz)
        if (record(exchange("FO " + fields.joinToString(","))) == null)
            throw IOException("Band B tuning rejected")
        if (exchange("MD 1,4") != "MD 1,4" || exchange("MD 1") != "MD 1,4")
            throw IOException("Band B USB mode unconfirmed")
        val (actual, usb) = snapshot()
        if (actual != hz || !usb) throw IOException("Band B frequency/mode mismatch; enable fine tuning")
    }
    companion object {
        private fun record(line: String): List<String>? {
            if (!line.startsWith("FO ")) return null
            val fields = line.substring(3).split(',')
            if (fields.size != 21 || fields[0] != "1" ||
                !fields[1].matches(Regex("[0-9]{10}")) ||
                fields[1].toLong() !in 100000L..524000000L ||
                !fields[2].matches(Regex("[0-9]{10}")) ||
                fields.any { field -> field.any { it !in ' '..'~' } }) return null
            return fields
        }
        fun frequency(text: String): Long? = text.split('\r').dropLast(1).asReversed()
            .firstNotNullOfOrNull { record(it.trimStart('\n'))?.get(1)?.toLongOrNull() }
    }
}

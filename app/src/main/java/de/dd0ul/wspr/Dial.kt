package de.dd0ul.wspr

import java.io.IOException
import java.util.Locale

internal data class Dial(val band: String, val hz: Long) {
    val label get() = String.format(Locale.ROOT, "%s · %.6f MHz", band, hz / 1e6)
    companion object {
        val all = listOf(Dial("160 m", 1836600), Dial("80 m", 3568600), Dial("60 m", 5364700),
            Dial("40 m", 7038600), Dial("30 m", 10138700), Dial("20 m", 14095600),
            Dial("17 m", 18104600), Dial("15 m", 21094600), Dial("12 m", 24924600),
            Dial("10 m", 28124600), Dial("6 m", 50293000), Dial("2 m", 144489000), Dial("70 cm", 432300000))
        // Manual operation is not restricted by the selected CAT radio profile.
        val manual = listOf(Dial("2200 m", 136000), Dial("630 m", 474200)) + all
        fun forRadio(model: CatRadio) = all.filter { when (model) {
            CatRadio.FTX1, CatRadio.FT897, CatRadio.IC705, CatRadio.IC706MKIIG, CatRadio.THD74, CatRadio.THD75 -> true
            CatRadio.IC706, CatRadio.IC706MKII -> it.hz < 150000000
            else -> it.hz < 54000000
        } }
    }
}

/** All I/O runs on the existing serial worker, one request and response at a time. */
internal class DialTuner(private val send: (ByteArray) -> Unit, private val readUntil: ((ByteArray) -> Boolean) -> Unit) {
    private fun ascii(command: String) = send(command.toByteArray(Charsets.US_ASCII))
    private fun setting(set: String, query: String) {
        ascii(set)
        ascii(query)
        readUntil { data -> data.toString(Charsets.US_ASCII).split(';').dropLast(1).contains(set.dropLast(1)) }
    }

    private fun civ(model: CatRadio, vararg payload: Int) {
        val frame = intArrayOf(254,254,requireNotNull(model.civAddress),224) + payload + 253
        send(frame.map { it.toByte() }.toByteArray())
        readUntil { data ->
            for (i in 0..data.size - 6) {
                if (data[i] == 0xfe.toByte() && data[i+1] == 0xfe.toByte() && data[i+2] == 0xe0.toByte()
                    && data[i+3] == model.civAddress?.toByte() && data[i+5] == 0xfd.toByte()) {
                    if (data[i+4] == 0xfa.toByte()) throw IOException("CI-V NAK")
                    if (data[i+4] == 0xfb.toByte()) return@readUntil true
                }
            }
            false
        }
    }

    fun tune(model: CatRadio, dial: Dial) {
        require(dial in Dial.forRadio(model))
        when (model) {
            CatRadio.FT897 -> {
                fun set(bytes: ByteArray) {
                    send(bytes)
                    readUntil { it.size == 1 && it[0] == 0.toByte() }
                }
                set(Ft897.command(0x82))
                set(Ft897.command(0x85))
                set(Ft897.setFrequency(dial.hz))
                set(Ft897.command(0x07, 1))
                send(model.query)
                readUntil { Ft897.frequency(it) == dial.hz && it[4] == 1.toByte() }
                return
            }
            CatRadio.FTX1 -> {
                setting("VS0;", "VS;")
                setting("ST0;", "ST;")
                ascii("FA" + dial.hz.toString().padStart(9, '0') + ";")
                setting("MD02;", "MD0;")
            }
            CatRadio.TS480 -> {
                setting("FR0;", "FR;")
                setting("FT0;", "FT;")
                ascii("FA" + dial.hz.toString().padStart(11, '0') + ";")
                setting("MD2;", "MD;")
            }
            CatRadio.THD74, CatRadio.THD75 -> throw IOException("Use dedicated Band B CAT worker")
            else -> {
                civ(model, 0x0f, 0)
                val digits = dial.hz.toString().padStart(10, '0').chunked(2).reversed()
                civ(model, 5, *digits.map { it.toInt(16) }.toIntArray())
                if (model != CatRadio.X6100) civ(model, 6, 1)
            }
        }
        send(model.query)
        readUntil { model.frequency(it) == dial.hz }
    }
}

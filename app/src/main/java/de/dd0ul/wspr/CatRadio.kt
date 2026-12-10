package de.dd0ul.wspr

internal enum class CatRadio(val label: String, val baud: Int, val port: Int, val civAddress: Int? = null, val rxOnly: Boolean = false, val networkOnly: Boolean = false) {
    FTX1("Yaesu FTX-1", 38400, 0),
    FT897("Yaesu FT-897", 4800, 0),
    X6100("Xiegu X6100", 19200, 1, 0xa4),
    IC705("Icom IC-705", 19200, 0, 0xa4),
    IC706("Icom IC-706", 9600, 0, 0x48),
    IC706MKII("Icom IC-706MkII", 9600, 0, 0x4e),
    IC706MKIIG("Icom IC-706MkIIG", 9600, 0, 0x58),
    THD74("Kenwood TH-D74 (RX only)", 9600, 0, rxOnly = true),
    THD75("Kenwood TH-D75 (RX only)", 9600, 0, rxOnly = true),
    TS480("Kenwood TS-480HX / TS-480SAT", 9600, 0);

    val handheld get() = this == THD74 || this == THD75
    val query: ByteArray get() = when (this) {
        FT897 -> Ft897.command(0x03)
        TS480 -> "IF;".toByteArray(Charsets.US_ASCII)
        FTX1 -> "FA;".toByteArray(Charsets.US_ASCII)
        THD74, THD75 -> "FO 1\r".toByteArray(Charsets.US_ASCII)
        else -> byteArrayOf(0xfe.toByte(), 0xfe.toByte(), requireNotNull(civAddress).toByte(), 0xe0.toByte(), 3, 0xfd.toByte())
    }

    // Only accept a complete reply to the frequency query. CI-V can echo requests.
    fun frequency(data: ByteArray): Long? {
        if (this == FT897) return Ft897.frequency(data)
        if (handheld) return HandheldCat.frequency(data.toString(Charsets.US_ASCII))
        if (this == TS480) {
            return kenwoodReply.findAll(data.toString(Charsets.US_ASCII)).lastOrNull()
                ?.groupValues?.get(1)?.toLong()?.takeIf { it > 0 }
        }
        if (this == FTX1) {
            return yaesuReply.findAll(data.toString(Charsets.US_ASCII)).lastOrNull()
                ?.groupValues?.get(1)?.toLong()?.takeIf { it in 30000L..470000000L }
        }
        for (start in data.size - 11 downTo 0) {
            fun octet(offset: Int) = data[start + offset].toInt() and 255
            if (octet(0) != 254 || octet(1) != 254 || octet(2) != 224 ||
                octet(3) != civAddress || octet(4) != 3 || octet(10) != 253) continue
            var hz = 0L
            var valid = true
            for (offset in 9 downTo 5) {
                val hi = octet(offset) ushr 4
                val lo = octet(offset) and 15
                if (hi > 9 || lo > 9) { valid = false; break }
                hz = hz * 100 + hi * 10 + lo
            }
            if (valid && hz > 0) return hz
        }
        return null
    }

    companion object {
        private val yaesuReply = Regex("FA([0-9]{9});")
        private val kenwoodReply = Regex("IF([0-9]{11}) {5}[ 0-9+-]{18} ;")
    }
}

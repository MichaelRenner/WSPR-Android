package de.dd0ul.wspr

/** X6100 CI-V frames, matching Hamlib's 0x1c/0x00 PTT transaction. */
internal object X6100Ptt {
    fun frame(vararg payload: Int): ByteArray =
        (intArrayOf(0xfe, 0xfe, 0xa4, 0xe0) + payload + 0xfd).map { it.toByte() }.toByteArray()

    // Only accept complete replies from the radio, never our echoed commands.
    fun replies(data: ByteArray): List<List<Int>> {
        val bytes = data.map { it.toInt() and 255 }
        return bytes.indices.mapNotNull { i ->
            if (i + 5 >= bytes.size || bytes.subList(i, i + 4) != listOf(0xfe, 0xfe, 0xe0, 0xa4))
                return@mapNotNull null
            val end = (i + 4 until bytes.size).firstOrNull { bytes[it] == 0xfd } ?: return@mapNotNull null
            bytes.subList(i + 4, end).takeUnless { 0xfe in it }
        }
    }

    fun state(data: ByteArray): Int? = replies(data).lastOrNull {
        it.size == 3 && it[0] == 0x1c && it[1] == 0 && it[2] in 0..1
    }?.get(2)

    fun ack(data: ByteArray, tx: Boolean): Boolean = replies(data).any {
        it == listOf(0xfb) || it == listOf(0x1c, 0, if (tx) 1 else 0)
    }

    fun digitalUsb(data: ByteArray): Boolean? = replies(data).lastOrNull {
        it.size == 5 && it[0] == 0x26 && it[1] == 0
    }?.let { it[2] == 1 && it[3] == 1 }
}

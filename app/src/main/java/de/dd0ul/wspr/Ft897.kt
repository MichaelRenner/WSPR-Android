package de.dd0ul.wspr

internal object Ft897 {
    fun command(opcode: Int, first: Int = 0): ByteArray =
        byteArrayOf(first.toByte(), 0, 0, 0, opcode.toByte())

    fun setFrequency(hz: Long): ByteArray {
        require(hz in 100000L..470000000L && hz % 10 == 0L)
        return ((hz / 10).toString().padStart(8, '0').chunked(2)
            .map { it.toInt(16).toByte() } + 1.toByte()).toByteArray()
    }

    fun frequency(data: ByteArray): Long? {
        if (data.size != 5 || (data[4].toInt() and 255) !in listOf(0,1,2,3,4,6,8,10,12,136)) return null
        var value = 0L
        for (i in 0..3) {
            val b = data[i].toInt() and 255
            if ((b shr 4) > 9 || (b and 15) > 9) return null
            value = value * 100 + (b shr 4) * 10 + (b and 15)
        }
        return (value * 10).takeIf { it in 100000L..470000000L }
    }
}

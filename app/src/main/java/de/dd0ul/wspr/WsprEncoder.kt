package de.dd0ul.wspr

/** WSPR 50-bit payload, rate-1/2 convolutional code and bit-reversal interleaver.
 * Protocol reference: WSJT WSPR packpfx/genwspr and wsprd/wsprsim_utils.c.
 * Callsign hash uses Bob Jenkins' public-domain lookup3, seed 146, low 15 bits.
 */
object WsprEncoder {
    private val alphabet = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ "
    private val sync = ("11000000100011100010" + "01011110000000100101" +
        "00000010110011010001" + "10100001101010101001" +
        "00101100011010100010" + "00001001001110110011" +
        "01000111000001010011" + "00000001101011000110" + "00").map { it - '0' }
    private fun code(c: Char) = alphabet.indexOf(c).also { require(it >= 0) }
    fun packCall(call: String): Int {
        val padded = if (call.getOrNull(2)?.isDigit() == true) call else " $call"
        require(padded.length <= 6)
        val s = padded.padEnd(6)
        require(s[0] in alphabet && s[1] in alphabet.take(36) && s[2] in '0'..'9' && s.substring(3).all { it in 'A'..'Z' || it == ' ' }) { "Callsign cannot be packed" }
        var n = code(s[0]) * 36 + code(s[1]); n = n * 10 + code(s[2])
        for (i in 3..5) n = n * 27 + code(s[i]) - 10
        return n
    }
    private fun compound(call: String): Triple<Int,Int,Int> {
        val parts = call.split('/'); require(parts.size == 2)
        val (a,b) = parts
        if (b.length == 1) return Triple(packCall(a), 60000-32768+code(b[0]), 1)
        if (b.length == 2 && b.all { it in '0'..'9' }) {
            // Numerical suffixes use the upper half of the 16-bit grid field.
            require(b.toInt() >= 10)
            return Triple(packCall(a), 60000+26+b.toInt()-32768, 1)
        }
        require(a.length in 1..3 && a.all { it in alphabet.take(36) } && b.length >= 3)
        val p = a.padStart(3).fold(0) { n,c -> n*37+code(c) }
        return Triple(packCall(b), p and 32767, p ushr 15)
    }
    fun hash(call: String): Int {
        val bytes = call.toByteArray(Charsets.US_ASCII); require(bytes.size in 1..12)
        var a = 0xdeadbeef.toInt() + bytes.size + 146; var b = a; var c = a
        for (i in bytes.indices) { val v = (bytes[i].toInt() and 255) shl (8*(i%4)); when(i/4) { 0 -> a += v; 1 -> b += v; else -> c += v } }
        fun rot(x:Int,k:Int) = Integer.rotateLeft(x,k)
        c = (c xor b) - rot(b,14); a = (a xor c) - rot(c,11); b = (b xor a) - rot(a,25)
        c = (c xor b) - rot(b,16); a = (a xor c) - rot(c,4); b = (b xor a) - rot(a,14); c = (c xor b) - rot(b,24)
        return c and 32767
    }
    fun payload(message: String): Pair<Int,Int> {
        val fields = message.split(' '); val call = fields.first(); val p = fields.last().toInt(); require(p in Station.powers)
        return when {
            call.startsWith('<') -> { require(fields.size == 3 && call.endsWith('>')); val g = fields[1].uppercase(java.util.Locale.ROOT); require(Regex("[A-R]{2}[0-9]{2}[A-X]{2}").matches(g)); packCall(g.drop(1)+g[0]) to (128*hash(call.substring(1,call.length-1))+63-p) }
            '/' in call -> { require(fields.size == 2); val (n,g,a) = compound(call); n to (128*g+p+65+a) }
            else -> { require(fields.size == 3); val g = fields[1].uppercase(java.util.Locale.ROOT); require(Regex("[A-R]{2}[0-9]{2}").matches(g)); val m = (179-10*(g[0]-'A')-(g[2]-'0'))*180+10*(g[1]-'A')+(g[3]-'0'); packCall(call) to (128*m+p+64) }
        }.also { require(it.first in 0 until (1 shl 28) && it.second in 0 until (1 shl 22)) }
    }
    fun encode(message: String): IntArray {
        val (n,m) = payload(message); val data = (n.toLong() shl 22) or m.toLong()
        var register = 0; val bits = IntArray(162)
        for (i in 0..80) {
            val bit = if(i<50) ((data ushr (49-i)) and 1).toInt() else 0
            register = (register shl 1) or bit
            bits[2*i] = Integer.bitCount(register and 0xf2d05351.toInt()) and 1
            bits[2*i+1] = Integer.bitCount(register and 0xe4613c47.toInt()) and 1
        }
        val out = IntArray(162); var j=0
        for(i in 0..255) { val r=Integer.reverse(i) ushr 24; if(r<162) out[r]=2*bits[j++]+sync[r] }
        check(j==162); return out
    }
}

package de.dd0ul.wspr

import kotlin.math.*

/** Experimental offline, narrowband decoder. No dependency on Android or native libraries. */
object WsprRxDecoder {
    const val RATE = 750
    const val SLOT = 120 * RATE
    private const val N = 2048
    private const val SYMBOL = 512
    private const val STEP = 750.0 / N
    private const val TAPS = 513
    private const val DECIMATION = 64
    private val lowpass = DoubleArray(TAPS) { i ->
        val x = i - (TAPS - 1) / 2
        val fc = 230.0 / 48000
        (if (x == 0) 2 * fc else sin(2 * PI * fc * x) / (PI * x)) *
            (0.5 - 0.5 * cos(2 * PI * i / (TAPS - 1)))
    }.let { a -> val sum = a.sum(); DoubleArray(a.size) { a[it] / sum } }
    private val sync = ("110000001000111000100101111000000010010100000010110011" +
        "010001101000011010101010010010110001101010001000001001" +
        "001110110011010001110000010100110000000110101100011000").map { it - '0' }.toIntArray()
    private val powers = (0..60).filter { it % 10 in listOf(0,3,7) }
    private val chars = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ "
    data class Spot(val utcMillis: Long, val hz: Double, val dt: Double, val call: String, val grid: String, val dbm: Int, val quality: Double, val hash: Int? = null, val snrDb: Double? = null, val drift: Int = 0, val dialHz: Long? = null)
    data class Message(val call: String, val grid: String, val dbm: Int, val hash: Int? = null)
    private data class Candidate(val bin: Int, val start: Int, val quality: Double, val soft: FloatArray)
    private data class Path(val reg: Int, val bits: Long, val score: Double)

    /** Complex downconversion and Hann-windowed FIR decimation: 48 kHz -> 750 Hz. */
    class Capture(private val center: Int, private val onSlot: (Long, FloatArray, FloatArray) -> Unit) {
        private val re = FloatArray(SLOT); private val im = FloatArray(SLOT)
        private var slot = Long.MIN_VALUE; private var last = -1; private var first = -1
        var firstEligibleSlotMillis: Long? = null; private set
        private var sampleIndex = 0L; private var origin = 0L
        private var r = 1.0; private var q = 0.0
        private val c = cos(-2 * PI * center / 48000); private val s = sin(-2 * PI * center / 48000)
        private val ringRe = DoubleArray(2 * TAPS); private val ringIm = DoubleArray(2 * TAPS)
        private var ring = 0; private var count = 0
        // A TX pre-roll can stop capture just before the next UTC boundary.
        // Keep a slot with 118 seconds of valid input; its WSPR waveform has already ended.
        fun finishBeforeTx() {
            if (first in 0..RxTiming.MAX_MISSING_INITIAL_SAMPLES && last >= SLOT - 2 * RATE) {
                onSlot(slot * 120000, re.copyOf(), im.copyOf())
                first = -1
            }
        }
        fun feed(pcm: ShortArray, firstSampleMillis: Long) {
            if (sampleIndex == 0L) origin = firstSampleMillis
            for (v in pcm) {
                val vr = v * r; val vi = v * q
                ringRe[ring] = vr; ringRe[ring + TAPS] = vr
                ringIm[ring] = vi; ringIm[ring + TAPS] = vi
                ring++; if (ring == TAPS) ring = 0
                val nr = r*c-q*s; q = r*s+q*c; r = nr
                count++; sampleIndex++
                if (count == DECIMATION) {
                    // Subtract the FIR group delay (four output samples).
                    val tick = origin * RATE / 1000 + sampleIndex / DECIMATION - 1 - (TAPS - 1) / 2 / DECIMATION
                    val t = Math.floorDiv(tick, SLOT.toLong()); val k = Math.floorMod(tick, SLOT.toLong()).toInt()
                    if (firstEligibleSlotMillis == null) firstEligibleSlotMillis = RxTiming.firstEligibleSlot(t, k)
                    if (t != slot) {
                        if (first <= RxTiming.MAX_MISSING_INITIAL_SAMPLES && last >= SLOT-2 && first >= 0) onSlot(slot*120000, re.copyOf(), im.copyOf())
                        re.fill(0f); im.fill(0f); first = k; slot = t
                    }
                    var sr = 0.0; var si = 0.0
                    for (i in 0 until TAPS) { sr += ringRe[ring+i]*lowpass[i]; si += ringIm[ring+i]*lowpass[i] }
                    re[k] = sr.toFloat(); im[k] = si.toFloat(); last = k
                    count = 0
                }
            }
        }
    }
    private fun fft(re: DoubleArray, im: DoubleArray) {
        var j=0
        for(i in 1 until N) {
            var bit=N shr 1
            while ((j and bit)!=0) { j=j xor bit; bit=bit shr 1 }; j=j xor bit
            if(i<j) { val a=re[i]; re[i]=re[j]; re[j]=a; val b=im[i]; im[i]=im[j]; im[j]=b }
        }
        var len=2
        while(len<=N) {
            val c=cos(-2*PI/len); val s=sin(-2*PI/len)
            for(base in 0 until N step len) {
                var r=1.0; var q=0.0
                for(k in 0 until len/2) {
                    val a=base+k; val b=a+len/2; val tr=r*re[b]-q*im[b]; val ti=r*im[b]+q*re[b]
                    re[b]=re[a]-tr; im[b]=im[a]-ti; re[a]+=tr; im[a]+=ti
                    val nr=r*c-q*s; q=r*s+q*c; r=nr
                }
            }; len*=2
        }
    }
    fun decode(utc: Long, center: Int, re: FloatArray, im: FloatArray, cancelled: () -> Boolean = { false }): List<Spot> {
        require(re.size == SLOT && im.size == SLOT && sync.size == 162)
        val candidates = mutableListOf<Candidate>()
        val low = ceil(-100 / STEP).toInt(); val high = floor((100-3*4*STEP)/STEP).toInt()
        // A 4x zero-padded FFT for each quarter-symbol offset. Reuse FFTs across timing hypotheses.
        val hop = SYMBOL / 4
        val maxStart = 2560
        val frames = (maxStart + 161 * SYMBOL) / hop + 1
        val spectra = ArrayList<FloatArray>(frames)
        val a = DoubleArray(N); val b = DoubleArray(N)
        for (frame in 0 until frames) {
            if (cancelled()) return emptyList()
            val offset = frame * hop
            a.fill(0.0); b.fill(0.0)
            for (k in 0 until SYMBOL) { a[k] = re[offset+k].toDouble(); b[k] = im[offset+k].toDouble() }
            fft(a,b)
            spectra.add(FloatArray(high-low+13) { k -> val f=(low+k+N)%N; hypot(a[f],b[f]).toFloat() })
        }
        for (start in 0..maxStart step hop) {
            if(cancelled()) return emptyList()
            val frame = start / hop
            for(bin in low..high) {
                var corr=0.0; var total=0.0
                val k=bin-low
                for(i in 0 until 162) {
                    val p=spectra[frame+i*4]
                    val even=p[k]+p[k+8]; val odd=p[k+4]+p[k+12]
                    corr+=(if(sync[i]==1) odd-even else even-odd); total+=even+odd
                }
                val quality=corr/total.coerceAtLeast(1e-10)
                if(quality>0.22) {
                    val soft = FloatArray(162) { i -> val p=spectra[frame+i*4]; p[k+sync[i]*4+8]-p[k+sync[i]*4] }
                    candidates.add(Candidate(bin,start,quality,soft))
                }
            }
        }
        val spots=mutableListOf<Spot>()
        val tried=mutableListOf<Candidate>()
        for(c in candidates.sortedByDescending { it.quality }) {
            if(cancelled()) break
            if(tried.size>=24) break
            if(tried.any { abs(it.bin-c.bin)<=2 && abs(it.start-c.start)<=256 }) continue
            tried.add(c)
            if(spots.any { abs(it.hz-(center+c.bin*STEP))<2 }) continue
            val decoded=decodeSoft(c.soft) ?: continue
            val fields=unpack(decoded) ?: continue
            spots.add(Spot(utc,center+c.bin*STEP,c.start.toDouble()/RATE-1,fields.call,fields.grid,fields.dbm,c.quality,fields.hash,estimateSnr(spectra, c.start / hop, c.bin-low, decoded)))
        }
        return spots.distinctBy { it.call to it.grid }.sortedBy { it.hz }
    }
    /** Approximate WSJT-style S/N in a 2500 Hz reference bandwidth.
     * Compare the re-encoded tone to a robust local noise estimate; no calibration claim. */
    private fun estimateSnr(spectra: List<FloatArray>, frame: Int, bin: Int, bits: Long): Double? {
        val symbols = channelSymbols(bits)
        val noise = ArrayList<Double>(162 * 8)
        var power = 0.0
        for (i in 0 until 162) {
            val p = spectra[frame + 4*i]
            val v = p[bin+4*symbols[i]].toDouble()
            power += v*v / 162
            for (off in intArrayOf(-88,-72,-56,-40,40,56,72,88)) {
                val k = bin + off
                if (k in p.indices) { val x=p[k].toDouble(); noise.add(x*x) }
            }
        }
        if (noise.isEmpty()) return null
        noise.sort()
        // Exponential power distribution of Gaussian noise: median = mean * ln(2).
        val floor = noise[noise.size/2] / ln(2.0)
        if (floor <= 0.0 || power <= floor) return null
        return (10*log10((power/floor-1) * (RATE.toDouble()/SYMBOL) / 2500.0)).takeIf { it.isFinite() }
    }
    private fun channelSymbols(bits: Long): IntArray {
        val coded=IntArray(162); var reg=0
        for(i in 0 until 81) {
            val b=if(i<50) ((bits ushr (49-i)) and 1L).toInt() else 0
            reg=(reg shl 1) or b
            coded[2*i]=parity(reg and 0xf2d05351.toInt()); coded[2*i+1]=parity(reg and 0xe4613c47.toInt())
        }
        val symbols=sync.copyOf(); var index=0
        for(i in 0..255) { val j=Integer.reverse(i) ushr 24; if(j<162) symbols[j]+=2*coded[index++] }
        return symbols
    }
    private fun parity(v:Int)=Integer.bitCount(v) and 1
    internal fun decodeSoft(interleaved: FloatArray): Long? {
        val soft=FloatArray(162); var index=0
        for(i in 0..255) { val j=Integer.reverse(i) ushr 24; if(j<162) soft[index++]=interleaved[j] }
        val norm=soft.sumOf { abs(it).toDouble() }; if(norm<=0) return null
        var paths=listOf(Path(0,0,0.0))
        for(i in 0 until 81) {
            val next=ArrayList<Path>(paths.size*2)
            for(p in paths) for(bit in 0..(if(i<50) 1 else 0)) {
                val reg=(p.reg shl 1) or bit
                val x=parity(reg and 0xf2d05351.toInt()); val y=parity(reg and 0xe4613c47.toInt())
                val score=p.score+(if(x==1) soft[2*i] else -soft[2*i])+(if(y==1) soft[2*i+1] else -soft[2*i+1])
                next.add(Path(reg,if(i<50) (p.bits shl 1) or bit.toLong() else p.bits,score))
            }
            paths=next.sortedByDescending { it.score }.take(256)
        }
        val best=paths.first(); return best.bits.takeIf { best.score/norm>=0.76 && (paths.size==1 || (best.score-paths[1].score)/norm>0.025) }
    }
    private fun rawCall(n0:Int):String? {
        if(n0 !in 0 until 262177560) return null
        var n=n0; val c=CharArray(6)
        for(i in 5 downTo 3) { c[i]=chars[10+n%27]; n/=27 }
        c[2]=chars[n%10]; n/=10; c[1]=chars[n%36]; n/=36; c[0]=chars[n]
        return String(c)
    }
    internal fun unpack(bits:Long):Message? {
        val n=(bits ushr 22).toInt(); val m=(bits and 0x3fffff).toInt(); val type=(m and 127)-64; val g=m ushr 7
        val raw=rawCall(n) ?: return null
        if(type<0) {
            val power=-type-1
            if(power !in powers) return null
            val grid=(raw.last()+raw.take(5)).trimEnd()
            if(!grid.matches(Regex("[A-R]{2}[0-9]{2}([A-X]{2})?"))) return null
            val formatted=grid.take(4)+grid.drop(4).lowercase(java.util.Locale.ROOT)
            return Message("<#$g>",formatted,power,g)
        }
        val call=raw.trim()
        if(!call.matches(Regex("[A-Z0-9]{1,2}[0-9][A-Z]{1,3}"))) return null
        if(type in powers) {
            if(g>=32400) return null
            val x=179-g/180; val y=g%180
            val grid="${'A'+x/10}${'A'+y/10}${x%10}${y%10}"
            return Message(call,grid,type)
        }
        if(type !in 1..62) return null
        val digit=type%10
        val add=when { digit>7 -> digit-7; digit>3 -> digit-3; else -> digit }
        if(add !in 1..2 || type-add !in powers) return null
        val packed=g+32768*(add-1)
        val compound=when(packed) {
            in 0 until 37*37*37 -> {
                val prefix="${chars[packed/(37*37)]}${chars[(packed/37)%37]}${chars[packed%37]}".trim()
                if(!prefix.matches(Regex("[A-Z0-9]{1,3}"))) return null
                "$prefix/$call"
            }
            in 60000..60035 -> "$call/${chars[packed-60000]}"
            in 60036..60125 -> "$call/${packed-60000-26}"
            else -> return null
        }
        return Message(compound,"",type-add)
    }

    /** Bob Jenkins lookup3/nhash (public-domain algorithm); WSPR uses seed 146 and 15 bits.
     * Standard/compound WSPR calls fit into one 12-byte block. */
    fun hash(call:String):Int {
        require(call.length in 1..12 && call.all { it in 'A'..'Z' || it in '0'..'9' || it=='/' })
        val init=0xdeadbeef.toInt()+call.length+146
        fun word(offset:Int):Int {
            var value=0
            for(i in 0..3) if(offset+i<call.length) value=value or (call[offset+i].code shl (8*i))
            return value
        }
        var a=init+word(0); var b=init+word(4); var c=init+word(8)
        c=(c xor b)-Integer.rotateLeft(b,14)
        a=(a xor c)-Integer.rotateLeft(c,11)
        b=(b xor a)-Integer.rotateLeft(a,25)
        c=(c xor b)-Integer.rotateLeft(b,16)
        a=(a xor c)-Integer.rotateLeft(c,4)
        b=(b xor a)-Integer.rotateLeft(a,14)
        c=(c xor b)-Integer.rotateLeft(b,24)
        return c and 32767
    }
}

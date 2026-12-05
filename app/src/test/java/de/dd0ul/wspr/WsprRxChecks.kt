package de.dd0ul.wspr

import kotlin.math.*
import java.util.Random

/** Fixtures produced separately using the published WSPR protocol and the reference payload
 * M0SUP / IO90 / 30 (259435617, 2091614). Not captured off-air and not wsprd-tested here. */
internal object WsprRxChecks {
    private const val STANDARD_BITS = 1088151848217182L
    private const val STANDARD_SYMBOLS = "330222201002333022100301113220200210030120200232112031032221323022213210323030232030132223123012203200221201001112312211010023312202010120312002200110323300231222"
    private const val STANDARD2_BITS = 403783894791511L
    private const val STANDARD2_SYMBOLS = "130020001202133220302121111220222032210120202230130231210223103220031210103230032030312223301030201220223223003330330211230003330022012322110000002332323100213000"
    private const val SUFFIX_BITS = 1088151849614560L
    private const val SUFFIX_SYMBOLS = "310222201002333022120103131020000212010120220230132033232001301020233232303032012230110021123030203200221001021112312033032023312000030322332220220312103322213022"
    private const val NUM_SUFFIX_BITS = 1088151849620064L
    private const val NUM_SUFFIX_SYMBOLS = "330022201200331020100101131220200012010320220230132031232203321022213230323030012232110023103230203002201003001112332013012023312202030320312200220312103320213020"
    private const val PREFIX_BITS = 1086526029314663L
    private const val PREFIX_SYMBOLS = "310220001022131020100123131220220230030322022010130031010003323222013010301210032032112203323030223022021023001310310031230021332000010120112222222132323102011022"
    private const val HASHED_BITS = 720718270492833L
    private const val HASHED_SYMBOLS = "332222201220331002102321333002222010012320202030310233032003303202033212121010232232332203103212001022001003201312132211030001132202230122310200200310101120033222"
    private const val HASH = 32225
    private fun soft(symbols:String) = FloatArray(162) { if(symbols[it]-'0' >= 2) 1f else -1f }
    fun protocol() {
        val expected = listOf(
            Triple(STANDARD_BITS, STANDARD_SYMBOLS, WsprRxDecoder.Message("M0SUP", "IO90", 30)),
            Triple(STANDARD2_BITS, STANDARD2_SYMBOLS, WsprRxDecoder.Message("DL1ABC", "JO62", 23)),
            Triple(SUFFIX_BITS, SUFFIX_SYMBOLS, WsprRxDecoder.Message("M0SUP/P", "", 30)),
            Triple(NUM_SUFFIX_BITS, NUM_SUFFIX_SYMBOLS, WsprRxDecoder.Message("M0SUP/42", "", 30)),
            Triple(PREFIX_BITS, PREFIX_SYMBOLS, WsprRxDecoder.Message("PJ4/K1ABC", "", 37)),
            Triple(HASHED_BITS, HASHED_SYMBOLS, WsprRxDecoder.Message("<#$HASH>", "IO90ab", 30, HASH))
        )
        for ((bits, symbols, message) in expected) {
            check(WsprRxDecoder.decodeSoft(soft(symbols)) == bits) { "Channel decode mismatch: $message" }
            check(WsprRxDecoder.unpack(bits) == message) { "Payload unpack mismatch: $message vs ${WsprRxDecoder.unpack(bits)}" }
        }
        val corrupted = soft(STANDARD_SYMBOLS)
        for (i in listOf(4, 33, 75, 141)) corrupted[i] *= -0.5f
        check(WsprRxDecoder.decodeSoft(corrupted) == STANDARD_BITS) { "FEC error correction failed" }
        check(WsprRxDecoder.hash("M0SUP/P") == HASH)
        check(WsprRxDecoder.decodeSoft(FloatArray(162)) == null)
        check(WsprRxDecoder.unpack((STANDARD_BITS and 0x3fffffL.inv()) or ((32400L shl 7) + 94)) == null)
    }
    private data class Signal(val symbols: String, val hz: Double, val dt: Double, val amp: Double) {
        var phase = 0.0
        val offset = ((1.0+dt)*48000).roundToInt()
        fun at(n:Int):Double {
            val k = n - offset
            if(k<0 || k>=162*32768) return 0.0
            val tone = symbols[k/32768]-'0'
            phase += 2*PI*(hz+tone*48000.0/32768)/48000
            if(phase>2*PI) phase-=2*PI
            return amp*cos(phase)
        }
    }
    /** Tests the actual 48 kHz PCM capture, FIR, slot alignment, FFT and FEC. */
    fun pcmSlot():List<WsprRxDecoder.Spot> {
        val found = mutableListOf<WsprRxDecoder.Spot>()
        val slots = mutableListOf<Long>()
        val slotTime = 120000L * 15000000L
        val center = 1500
        val cap = WsprRxDecoder.Capture(center) { t, re, im ->
            slots.add(t); found.addAll(WsprRxDecoder.decode(t,center,re,im))
        }
        val sig = listOf(Signal(STANDARD_SYMBOLS,1463.7,0.2,135.0), Signal(STANDARD2_SYMBOLS,1548.2,0.7,100.0))
        val rng=Random(1707)
        val block=ShortArray(32768)
        var offset=0
        // Advance through one entire slot and enough following samples to close the frame.
        while(offset < 120*48000+32768) {
            for(i in block.indices) {
                val n=offset+i
                val v = sig.sumOf { it.at(n) } + rng.nextGaussian()*2400.0
                block[i] = v.roundToInt().coerceIn(-32768,32767).toShort()
            }
            cap.feed(block,slotTime)
            offset+=block.size
        }
        check(slots == listOf(slotTime)) { "Unexpected UTC slots: $slots" }
        val a=found.singleOrNull { it.call=="M0SUP" && it.grid=="IO90" && it.dbm==30 }
        val b=found.singleOrNull { it.call=="DL1ABC" && it.grid=="JO62" && it.dbm==23 }
        check(a != null && b != null && found.size == 2) { "Expected two stations, got: $found" }
        check(abs(a.hz-1463.7)<1.0 && abs(b.hz-1548.2)<1.0)
        check(abs(a.dt-0.2)<0.4 && abs(b.dt-0.7)<0.4)
        // White noise: reference bandwidth is 2500 Hz out of a 24 kHz real-PCM Nyquist band.
        val expectedA = 10*log10((135.0*135.0/2)/(2400.0*2400.0*2500/24000))
        val expectedB = 10*log10((100.0*100.0/2)/(2400.0*2400.0*2500/24000))
        check(a.snrDb?.let { abs(it-expectedA)<3 } == true && b.snrDb?.let { abs(it-expectedB)<3 } == true) { "SNR estimate mismatch: $found" }
        return found
    }
    fun noiseAndCarrier() {
        val rng=Random(811)
        val re=FloatArray(WsprRxDecoder.SLOT) { rng.nextGaussian().toFloat() }
        val im=FloatArray(WsprRxDecoder.SLOT) { rng.nextGaussian().toFloat() }
        // Add an unmodulated carrier in the passband: it is not WSPR.
        for(i in re.indices) { val p=2*PI*35*i/750; re[i]+=(5*cos(p)).toFloat(); im[i]+=(5*sin(p)).toFloat() }
        check(WsprRxDecoder.decode(0L,1500,re,im).isEmpty()) { "Unexpected noise/CW decode" }
        check(WsprRxDecoder.decode(0L,1500,re,im) { true }.isEmpty())
    }
    fun partialSlot() {
        val slots=mutableListOf<Long>()
        val capture=WsprRxDecoder.Capture(1500) { t,_,_ -> slots.add(t) }
        val block=ShortArray(48000)
        // Start 118 s into a slot; the short partial slot must not be sent to decoder.
        repeat(123) { capture.feed(block,118000L) }
        check(slots==listOf(120000L)) { "Incomplete first slot not skipped: $slots" }
    }
}

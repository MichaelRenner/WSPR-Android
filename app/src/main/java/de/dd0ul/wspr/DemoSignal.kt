package de.dd0ul.wspr

import kotlin.math.*
import kotlin.random.Random

/** Deterministic local input only. Never connected to the radio or uploader. */
internal object DemoSignal {
    const val MESSAGE = "DD0UL JN58 37"
    const val CENTER = 1500
    const val OFFSET = 60
    const val DIAL = 14095600L
    const val SLOT_SECONDS = 120
    const val RX_PREVIEW_MS = 10000L
    const val TX_PREVIEW_MS = 10000L
    const val TX_TONE = 1558
    /** One second of silence, 110.592 s WSPR, then silence to the end of the slot. */
    fun txSlot(cancelled: () -> Boolean = { false }): ShortArray {
        val signal = WsprAudio.pcm(WsprEncoder.encode(MESSAGE), TX_TONE, cancelled)
        return ShortArray(WsprAudio.RATE * SLOT_SECONDS).also { signal.copyInto(it, WsprAudio.RATE) }
    }
    /** Ten seconds of real-pitch WSPR audio, not a complete decodable frame. Demo only. */
    fun txPreview(cancelled: () -> Boolean = { false }): ShortArray {
        val count = (WsprAudio.RATE * TX_PREVIEW_MS / 1000).toInt()
        val symbols = WsprEncoder.encode(MESSAGE)
        val output = ShortArray(count)
        var phase = 0.0
        for (i in output.indices) {
            if (i % 1024 == 0) check(!cancelled())
            val symbol = symbols[i / WsprAudio.SAMPLES_PER_SYMBOL]
            val step = 2 * PI * (TX_TONE + symbol * WsprAudio.SPACING) / WsprAudio.RATE
            // Brief edge fade prevents clicks when the excerpt starts and stops.
            val gain = minOf(1.0, i / 480.0, (output.lastIndex - i) / 480.0)
            output[i] = (sin(phase) * 32767 * gain).toInt().toShort()
            phase += step
            if (phase >= 2 * PI) phase -= 2 * PI
        }
        return output
    }
    fun visibleRows(elapsedMs: Long, totalRows: Int): Int =
        (elapsedMs.coerceIn(0, RX_PREVIEW_MS) * totalRows / RX_PREVIEW_MS).toInt()
    fun iq(cancelled: () -> Boolean = { false }): Pair<FloatArray, FloatArray> {
        val symbols = WsprEncoder.encode(MESSAGE)
        val re = FloatArray(WsprRxDecoder.SLOT)
        val im = FloatArray(re.size)
        val rng = Random(42)
        var phase = 0.0
        for (i in re.indices) {
            if (i % 512 == 0) check(!cancelled())
            val symbol = if (i >= 750) (i - 750) / 512 else -1
            if (symbol in symbols.indices) {
                phase += 2 * PI * (OFFSET + (symbols[symbol] - 1.5) * WsprAudio.SPACING) / WsprRxDecoder.RATE
                re[i] = (0.6 * cos(phase)).toFloat()
                im[i] = (0.6 * sin(phase)).toFloat()
            }
            re[i] += (rng.nextDouble(-0.02, 0.02)).toFloat()
            im[i] += (rng.nextDouble(-0.02, 0.02)).toFloat()
        }
        return re to im
    }
    /** Real FFT of the same symbol sequence, at 48 kHz, with deterministic local noise. */
    fun waterfall(cancelled: () -> Boolean = { false }): List<FloatArray> {
        val symbols = WsprEncoder.encode(MESSAGE)
        val rng = Random(42)
        var phase = 0.0
        return List(RxSpectrum.HISTORY_ROWS) { row ->
            check(!cancelled())
            val symbol = row - 2
            val step = 2 * PI * (CENTER + OFFSET - 1.5 * WsprAudio.SPACING +
                symbols.getOrElse(symbol) { 0 } * WsprAudio.SPACING) / WsprAudio.RATE
            val pcm = ShortArray(RxSpectrum.SIZE) {
                phase += step
                if (phase > 2 * PI) phase -= 2 * PI
                val signal = if (symbol in symbols.indices) 180 * sin(phase) else 0.0
                (signal + rng.nextDouble(-120.0, 120.0)).toInt().toShort()
            }
            RxSpectrum.spectrum(pcm, CENTER)
        }
    }
}

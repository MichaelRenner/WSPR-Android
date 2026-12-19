package de.dd0ul.wspr

import android.annotation.SuppressLint
import android.content.Context
import android.media.*
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.*
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Main-thread lifecycle; capture and FFT run on a single worker. */
class RxController(context: Context) {
    private val nativeExecutable = java.io.File(context.applicationInfo.nativeLibraryDir, "libwsprd.so")
    private val nativeCache = context.cacheDir
    internal var onDecoded: ((RxMetadata?, List<WsprRxDecoder.Spot>) -> Unit)? = null
    private val manager = context.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val decoderWorker = Executors.newSingleThreadExecutor()
    private val decoderBusy = AtomicBoolean(false)
    private val hashes = context.getSharedPreferences("wspr_rx_hashes", Context.MODE_PRIVATE)
    var spots by mutableStateOf<List<WsprRxDecoder.Spot>>(emptyList()); private set
    var decoding by mutableStateOf(false); private set
    var lastDecodedSlot by mutableStateOf<Long?>(null); private set
    var lastDecodedCount by mutableIntStateOf(0); private set
    var decodeError by mutableStateOf(false); private set
    @Volatile private var generation = 0L
    @Volatile private var decodeGeneration = 0L
    @Volatile private var finishForTx = -1L
    private var record: AudioRecord? = null
    var active by mutableStateOf(false); private set
    var firstEligibleSlotMillis by mutableStateOf<Long?>(null); private set
    var status by mutableStateOf("Idle"); private set
    var rows by mutableStateOf<List<FloatArray>>(emptyList()); private set
    var level by mutableStateOf(-160f); private set
    var center by mutableStateOf(1500); private set
    var route by mutableStateOf(""); private set
    /** Learn known calls first; never resolve a known hash collision arbitrarily. */
    private fun learnCalls(newSpots: List<WsprRxDecoder.Spot>) {
        val learned = newSpots.filter { it.hash == null && !it.call.startsWith("<") }.groupBy { WsprRxDecoder.hash(it.call).toString() }
        if (learned.isNotEmpty()) {
            val editor = hashes.edit()
            for ((key, group) in learned) {
                val calls = (hashes.getStringSet(key, emptySet()) ?: emptySet()).toMutableSet()
                calls.addAll(group.map { it.call })
                editor.putStringSet(key, calls)
            }
            editor.apply()
        }
    }
    private fun resolveCall(spot: WsprRxDecoder.Spot): WsprRxDecoder.Spot {
        val h = spot.hash ?: return spot
        return spot.copy(call = hashes.getStringSet(h.toString(), emptySet())?.singleOrNull()?.let { "<$it>" } ?: "<#$h>")
    }
    fun clearSpots() { spots = emptyList() }
    private fun queueDecode(token: Long, slot: Long, hz: Int, re: FloatArray, im: FloatArray, metadata: RxMetadata?) {
        if (decodeGeneration != token || !decoderBusy.compareAndSet(false, true)) return
        handler.post { if (decodeGeneration == token) { decoding = true; decodeError = false } }
        try {
            decoderWorker.execute {
                try {
                    val found = WsprNative.decode(nativeExecutable, nativeCache, slot, hz, re, im) { decodeGeneration != token }.map { it.copy(dialHz = metadata?.dialHz) }
                    handler.post {
                        if (decodeGeneration == token) {
                            learnCalls(found)
                            // Publish local results irrespective of upload configuration or errors.
                            spots = (found + spots).take(100).map(::resolveCall)
                            lastDecodedSlot = slot; lastDecodedCount = found.size
                            decoding = false
                            runCatching { onDecoded?.invoke(metadata, found) }.onFailure {
                                android.util.Log.w("WsprRx", "Upload enqueue failed", it)
                            }
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.w("WsprRx", "Decode failed", e)
                    handler.post { if (decodeGeneration == token) { decodeError = true; decoding = false } }
                } finally { decoderBusy.set(false) }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) { decoderBusy.set(false) }
    }
    @SuppressLint("MissingPermission")
    fun start(key: String, frequency: Int, audio: AudioController, metadata: RxMetadata? = null) {
        if (active || audio.playing) return
        center = frequency.coerceIn(200, 3000); rows = emptyList(); level = -160f; lastDecodedSlot = null; lastDecodedCount = 0; decodeError = false
        val device = if (key.isEmpty()) null else manager.getDevices(AudioManager.GET_DEVICES_INPUTS).singleOrNull { audio.key(it) == key }
        if (key.isNotEmpty() && device == null) { status = "Selected input unavailable / ambiguous"; return }
        try {
            val min = AudioRecord.getMinBufferSize(RxSpectrum.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            check(min > 0) { "48 kHz mono input unavailable" }
            val source = if (manager.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true") MediaRecorder.AudioSource.UNPROCESSED else MediaRecorder.AudioSource.VOICE_RECOGNITION
            val r = AudioRecord.Builder().setAudioSource(source).setAudioFormat(AudioFormat.Builder().setSampleRate(RxSpectrum.RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_IN_MONO).build()).setBufferSizeInBytes(maxOf(min * 2, RxSpectrum.SIZE * 4)).build()
            record = r
            check(r.state == AudioRecord.STATE_INITIALIZED) { "Audio input initialization failed" }
            if (device != null) check(r.setPreferredDevice(device)) { "Android rejected selected input" }
            r.startRecording(); check(r.recordingState == AudioRecord.RECORDSTATE_RECORDING)
            active = true; status = "Checking input route"; val token = generation; val decodeToken = decodeGeneration; val expected = device?.id; val hz = center
            worker.execute {
                try {
                    val samples = ShortArray(RxSpectrum.SIZE); var confirmed: Int? = null
                    val capture = WsprRxDecoder.Capture(hz) { slot, re, im -> queueDecode(decodeToken, slot, hz, re, im, metadata) }
                    var firstBlock = true
                    var originMillis = 0L
                    while (generation == token) {
                        var filled = 0
                        while (filled < samples.size && generation == token) {
                            val n = r.read(samples, filled, samples.size - filled, AudioRecord.READ_BLOCKING)
                            if (generation != token) break
                            check(n > 0) { "Audio read failed ($n)" }; filled += n
                        }
                        if (generation != token) break
                        val d = r.routedDevice ?: error("Input route unavailable")
                        check((expected == null || d.id == expected) && (confirmed == null || d.id == confirmed)) { "Input route changed" }
                        confirmed = d.id
                        if (firstBlock) {
                            val timestamp = AudioTimestamp()
                            val wall = System.currentTimeMillis()
                            val mono = System.nanoTime()
                            val fallback = wall - samples.size * 1000L / RxSpectrum.RATE
                            val estimate = if (r.getTimestamp(timestamp, AudioTimestamp.TIMEBASE_MONOTONIC) == AudioRecord.SUCCESS && timestamp.nanoTime > 0) {
                                wall + (timestamp.nanoTime - mono) / 1_000_000L - timestamp.framePosition * 1000L / RxSpectrum.RATE
                            } else fallback
                            originMillis = if (kotlin.math.abs(estimate - fallback) <= 5000L) estimate else fallback
                            firstBlock = false
                        }
                        capture.feed(samples, originMillis)
                        val line = RxSpectrum.spectrum(samples, hz); val rms = RxSpectrum.rms(samples); val name = audio.label(d)
                        val firstSlot = capture.firstEligibleSlotMillis
                        handler.post { if (generation == token) {
                            firstEligibleSlotMillis = firstSlot
                            rows = (rows + listOf(line)).takeLast(RxSpectrum.HISTORY_ROWS)
                            level = rms; route = name; status = "Receiving"
                        } }
                    }
                    if (finishForTx == token) capture.finishBeforeTx()
                } catch (e: Exception) { handler.post { if (generation == token) stop(e.message ?: "Capture failed") } }
                finally { runCatching { r.release() } }
            }
        } catch (e: Exception) { val r = record; stop(e.message ?: "Capture failed"); runCatching { r?.release() } }
    }
    fun suspendForPlayback() {
        if (active) {
            finishForTx = generation
            stopCapture("TX")
        }
    }
    fun stop(message: String = "Idle") {
        decodeGeneration++
        decoding = false
        stopCapture(message)
    }
    private fun stopCapture(message: String) {
        generation++; active = false; firstEligibleSlotMillis = null; status = message; route = ""
        val r = record; record = null
        if (r != null) runCatching { r.stop() }
    }
    fun close() { stop(); worker.shutdown(); decoderWorker.shutdown() }
}

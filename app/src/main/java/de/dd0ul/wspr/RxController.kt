package de.dd0ul.wspr

import android.annotation.SuppressLint
import android.content.Context
import android.media.*
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.*
import java.util.concurrent.Executors

/** Main-thread lifecycle; capture and FFT run on a single worker. */
class RxController(context: Context) {
    private val manager = context.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    @Volatile private var generation = 0L
    private var record: AudioRecord? = null
    var active by mutableStateOf(false); private set
    var status by mutableStateOf("Idle"); private set
    var rows by mutableStateOf<List<FloatArray>>(emptyList()); private set
    var level by mutableStateOf(-160f); private set
    var center by mutableStateOf(1500); private set
    var route by mutableStateOf(""); private set
    @SuppressLint("MissingPermission")
    fun start(key: String, frequency: Int, audio: AudioController) {
        stop(); audio.stop()
        center = frequency.coerceIn(200, 3000); rows = emptyList(); level = -160f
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
            active = true; status = "Checking input route"; val token = generation; val expected = device?.id; val hz = center
            worker.execute {
                try {
                    val samples = ShortArray(RxSpectrum.SIZE); var confirmed: Int? = null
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
                        val line = RxSpectrum.spectrum(samples, hz); val rms = RxSpectrum.rms(samples); val name = audio.label(d)
                        handler.post { if (generation == token) { rows = (rows + listOf(line)).takeLast(120); level = rms; route = name; status = "Receiving" } }
                    }
                } catch (e: Exception) { handler.post { if (generation == token) stop(e.message ?: "Capture failed") } }
                finally { runCatching { r.release() } }
            }
        } catch (e: Exception) { val r = record; stop(e.message ?: "Capture failed"); runCatching { r?.release() } }
    }
    fun stop(message: String = "Idle") {
        generation++; active = false; status = message; route = ""
        val r = record; record = null
        if (r != null) runCatching { r.stop() }
    }
    fun close() { stop(); worker.shutdown() }
}

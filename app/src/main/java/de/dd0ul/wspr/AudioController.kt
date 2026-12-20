package de.dd0ul.wspr

import android.content.Context
import android.media.*
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.PI
import kotlin.math.sin

/** Main-thread owned audio controller. No microphone capture in this release. */
class AudioController internal constructor(context: Context, private val cat: CatController,
    private val beforePlayback: () -> Unit, private val onCompleted: (Long, String, ReportBand?) -> Unit) {
    private val manager = context.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    var outputs by mutableStateOf(emptyList<AudioDeviceInfo>()); private set
    var inputs by mutableStateOf(emptyList<AudioDeviceInfo>()); private set
    var active by mutableStateOf(false); private set
    var playing by mutableStateOf(false); private set
    var tuningTone by mutableStateOf(false); private set
    var mediaVolumePercent by mutableStateOf(0); private set
    fun refreshMediaVolume() {
        mediaVolumePercent = runCatching {
            val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            100 * manager.getStreamVolume(AudioManager.STREAM_MUSIC) / max
        }.getOrDefault(0)
    }
    var status by mutableStateOf("Idle"); private set
    private var track: AudioTrack? = null
    private var expected: Int? = null
    private var confirmed: Int? = null
    private var started = 0L
    private var level = 0f
    var progress by mutableStateOf(0f); private set
    private var wspr = false
    private var usePtt = false
    private var pttToken: Any? = null
    private var pttRequestedAt = 0L
    private var hamlibReserved = false
    private var audible = false
    private var armed = false
    @Volatile private var generation = 0L
    private var scheduled: Runnable? = null
    private var txBand: ReportBand? = null
    private var target = 0L
    // Keep the UTC WSPR start unchanged; allow the selected CAT backend to key up first.
    internal val txLeadMs get() = if (cat.hamlibTx) cat.hamlibLeadMs + 1500L else if (!cat.none && !cat.network && cat.radio == CatRadio.X6100) 4000L else 1000L
    private var preRollMs = 1000L
    private val preRollFrames get() = (WsprAudio.RATE * preRollMs / 1000L).toInt()
    private val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var session: Station? = null
    var completed by mutableStateOf(0); private set
    var skipped by mutableStateOf(0); private set
    var nextTxSlot by mutableStateOf<Long?>(null); private set
    fun arm(station: Station) {
        if (cat.rxOnly) return
        stop()
        completed = 0; skipped = 0
        usePtt = cat.pttEnabled
        if (cat.hamlibTx && !cat.hamlibTxReady) { stop("Hamlib PTT not ready"); return }
        if (cat.hamlibTx && !cat.hamlibBandAllowsTx(station.frequency.toIntOrNull() ?: 0)) { stop("Hamlib TX frequency not supported"); return }
        if (!cat.none && !cat.network && cat.radio == CatRadio.X6100 && !usePtt) { stop("Enable CAT PTT for X6100"); return }
        if (cat.releaseWarning || !cat.powerReady(station.power)) { stop("RF power or CAT release unconfirmed"); return }
        if (usePtt && (!cat.active || cat.frequency == null)) { stop("CAT unavailable"); return }
        session = station
        level = station.level.coerceIn(0,100) / 100f
        prepareNext(station)
    }
    private fun prepareNext(station: Station) {
        val token = generation
        val messages = station.messages()
        if (messages.isEmpty()) { stop("Invalid message"); return }
        val message = messages[TxPolicy.messageIndex(completed, messages.size)]
        val symbols = try { WsprEncoder.encode(message) } catch (e: Exception) { stop("Encoding failed: ${e.message}"); return }
        val frequency = station.frequency.toIntOrNull() ?: run { stop("Invalid frequency"); return }
        active = true; armed = true; wspr = true; status = "Preparing WSPR audio"
        executor.execute {
            val result = runCatching { WsprAudio.pcm(symbols, frequency) { generation != token || Thread.currentThread().isInterrupted } }
            handler.post {
                if (generation == token && armed) result.fold(onSuccess = { prepareWspr(it, station, message) }, onFailure = { stop("PCM error: ${it.message}") })
            }
        }
    }
    private fun prepareWspr(samples: ShortArray, station: Station, message: String) {
        try {
            refresh()
            val device = if (station.output.isEmpty()) null else outputs.singleOrNull { key(it) == station.output }
            check(station.output.isEmpty() || device != null) { "Selected output unavailable / ambiguous" }
            if (!cat.none && !cat.network && cat.radio == CatRadio.X6100)
                check(device != null && device.type in setOf(AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY)) { "Select X6100 USB audio output in Settings" }
            if (cat.hamlibTx)
                check(device != null && device.type in setOf(AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY)) { "Select transceiver USB audio output in Settings" }
            preRollMs = txLeadMs
            val t = AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(WsprAudio.RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes((samples.size + preRollFrames) * 2).build()
            track = t
            val buffer = ShortArray(samples.size + preRollFrames)
            samples.copyInto(buffer, preRollFrames)
            check(t.write(buffer, 0, buffer.size) == buffer.size) { "Audio buffer write failed" }
            check(t.setVolume(0f) == AudioTrack.SUCCESS)
            if (device != null) check(t.setPreferredDevice(device)) { "Android rejected selected output" }
            expected = device?.id; confirmed = null
            t.addOnRoutingChangedListener(listener, handler)
            val plan = TxPolicy.plan(WsprAudio.nextSlot(System.currentTimeMillis() + preRollMs + 500),
                completed, station.repeat, station.txProbability)
            target = plan.target
            nextTxSlot = target
            val previousSkips = skipped
            status = "Waiting for UTC slot: $message"
            val run = object : Runnable {
                override fun run() {
                    if (!armed || track !== t) return
                    val now = System.currentTimeMillis()
                    val elapsed = previousSkips + plan.elapsedSkips(now)
                    if (elapsed > skipped) skipped = elapsed
                    val remaining = target - preRollMs - now
                    if (remaining > 0) { handler.postDelayed(this, minOf(remaining, 100)); return }
                    if (remaining < -250) { stop("Missed UTC slot; arm again"); return }
                    if (cat.hamlibTx && !cat.hamlibBandAllowsTx(station.frequency.toIntOrNull() ?: 0)) { stop("Hamlib TX frequency not supported"); return }
                    if ((cat.hamlibTx && !cat.hamlibTxReady) || !cat.powerReady(station.power) || cat.releaseWarning) { stop("RF power or CAT release unconfirmed"); return }
                    try {
                        txBand = ReportBand.at(cat.frequency); beforePlayback()
                        if (cat.hamlibTx && usePtt) { cat.prepareHamlibPtt(); hamlibReserved = true }
                        playing = true; nextTxSlot = null; armed = false; started = SystemClock.elapsedRealtime(); t.play(); handler.post(poll)
                    }
                    catch (e: Exception) { stop("Playback error: ${e.message}") }
                }
            }
            scheduled = run; handler.post(run)
        } catch (e: Exception) { stop("Audio preparation failed: ${e.message}") }
    }
    private val listener = AudioRouting.OnRoutingChangedListener { checkRoute() }
    private val poll = object : Runnable {
        override fun run() { checkRoute(); if (track != null && !armed) handler.postDelayed(this, if (cat.hamlibTx && !audible) 20L else 100L) }
    }
    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) { refresh() }
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            val ids = removedDevices.map { it.id }
            if (track != null && (ids.any { it == expected || it == confirmed })) stop("Output disconnected; tone stopped")
            refresh()
        }
    }
    init { refresh(); refreshMediaVolume(); manager.registerAudioDeviceCallback(callback, handler) }
    fun refresh() {
        outputs = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        inputs = manager.getDevices(AudioManager.GET_DEVICES_INPUTS).toList()
    }
    fun key(d: AudioDeviceInfo) = "${d.type}|${d.address}|${d.productName}"
    fun label(d: AudioDeviceInfo): String {
        val kind = when(d.type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Speaker"
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Earpiece"
            AudioDeviceInfo.TYPE_BUILTIN_MIC -> "Microphone"
            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY -> "USB"
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired"
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth"
            else -> "Type ${d.type}"
        }
        return "$kind · ${d.productName} (${d.id})"
    }
    fun selectedLabel(savedKey: String, devices: List<AudioDeviceInfo>): String {
        if (savedKey.isEmpty()) return "Android default"
        return devices.singleOrNull { key(it) == savedKey }?.let { label(it) } ?: "Saved device unavailable / ambiguous"
    }
    // Developer audio-only test, intentionally does not key the rig.
    fun start(frequency: Int, percent: Int, output: String) {
        if (cat.rxOnly || cat.powerSync || cat.hamlibTx || active) return
        startTone(frequency, percent, output, null)
    }

    /** Operator-initiated Tune uses the same USB routing and CAT/PTT safeguards as WSPR. */
    fun tune(station: Station) {
        if (active || cat.rxOnly || cat.tuning || cat.tuneFailed || cat.releaseWarning || !cat.powerReady(station.power)) return
        val frequency = station.frequency.toIntOrNull() ?: return
        if (cat.hamlibTx && (!cat.hamlibTxReady || !cat.hamlibBandAllowsTx(frequency))) return
        if (cat.pttEnabled && (!cat.active || cat.frequency == null)) return
        if (!cat.none && !cat.network && cat.radio == CatRadio.X6100 && !cat.pttEnabled) return
        startTone(frequency, station.level, station.output, station)
    }

    private fun startTone(frequency: Int, percent: Int, output: String, station: Station?) {
        stop()
        if (frequency !in 200..3000) { status = "Frequency must be 200–3000 Hz"; return }
        refresh()
        val device = if (output.isEmpty()) null else outputs.singleOrNull { key(it) == output }
        if (output.isNotEmpty() && device == null) { status = "Selected output unavailable / ambiguous"; return }
        try {
            if (station != null && (cat.hamlibTx || (!cat.none && !cat.network && cat.radio == CatRadio.X6100)))
                check(device != null && device.type in setOf(AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY)) { "Select transceiver USB audio output in Settings" }
            tuningTone = station != null
            session = station
            usePtt = tuningTone && cat.pttEnabled
            preRollMs = txLeadMs
            val rate = 48000
            val samples = ShortArray(rate) { (sin(2 * PI * frequency * it / rate) * 32767).toInt().toShort() }
            val t = AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(samples.size * 2).build()
            track = t
            check(t.write(samples, 0, samples.size) == samples.size) { "Audio buffer write failed" }
            check(t.setLoopPoints(0, samples.size, -1) == AudioTrack.SUCCESS) { "Audio loop failed" }
            check(t.setVolume(0f) == AudioTrack.SUCCESS) { "Cannot mute output" }
            if (device != null) check(t.setPreferredDevice(device)) { "Android rejected selected output" }
            expected = device?.id; confirmed = null; level = percent.coerceIn(0,100) / 100f
            started = SystemClock.elapsedRealtime(); active = true; status = "Checking audio route (muted)"
            t.addOnRoutingChangedListener(listener, handler)
            beforePlayback(); playing = true
            if (cat.hamlibTx && usePtt) { cat.prepareHamlibPtt(); hamlibReserved = true }
            t.play(); handler.post(poll)
        } catch (e: Exception) { stop("Audio error: ${e.message ?: e.javaClass.simpleName}") }
    }
    private fun checkRoute() {
        val t = track ?: return
        if (armed) return
        if (tuningTone && SystemClock.elapsedRealtime() - started >= 30000) {
            stop("Tune finished (30 s)"); return
        }
        if ((wspr || tuningTone) && cat.hamlibTx && !cat.hamlibBandAllowsTx(session?.frequency?.toIntOrNull() ?: 0)) { stop("Hamlib TX frequency not supported"); return }
        if ((wspr || tuningTone) && session?.let { !cat.powerReady(it.power) } == true) { stop("RF power unconfirmed"); return }
        try {
            val d = t.routedDevice
            if (d == null) {
                if (confirmed != null || SystemClock.elapsedRealtime() - started > (if (wspr) preRollMs - 250L else 2000L)) stop("Audio route unavailable; tone stopped")
                return
            }
            if ((expected != null && d.id != expected) || (confirmed != null && d.id != confirmed)) {
                stop("Audio route changed; tone stopped"); return
            }
            if (confirmed == null) {
                if (wspr && (t.playbackHeadPosition >= preRollFrames || SystemClock.elapsedRealtime() - started > preRollMs - 250)) { stop("Audio route confirmed too late; arm again"); return }
                confirmed = d.id
                if ((wspr || tuningTone) && usePtt && !cat.hamlibTx) pttToken = cat.requestPtt()
            }
            if ((wspr || tuningTone) && usePtt) {
                if (!cat.active) { stop("CAT disconnected"); return }
                val elapsed = SystemClock.elapsedRealtime() - started
                val tooLate = if (cat.hamlibTx) {
                    if (wspr) elapsed >= preRollMs || t.playbackHeadPosition >= preRollFrames
                    else elapsed >= 8000L
                } else elapsed > preRollMs - 150 || (wspr && t.playbackHeadPosition >= preRollFrames)
                if (cat.hamlibTx && pttToken == null) {
                    // The muted audio route is preflighted separately from PTT lead time.
                    // Never move the scheduled WSPR slot to compensate for slow CAT.
                    if (tooLate) { stop("CAT PTT too late; increase PTT lead time"); return }
                    if (wspr && elapsed < preRollMs - cat.hamlibLeadMs) return
                    pttRequestedAt = SystemClock.elapsedRealtime()
                    pttToken = cat.requestPtt()
                }
                if (pttToken?.let(cat::isKeyed) != true) {
                    if (audible || tooLate) stop(if (cat.hamlibTx && !audible) "CAT PTT unconfirmed; increase PTT lead time" else "CAT PTT unconfirmed")
                    return
                }
                if (!audible && tooLate) { stop("CAT PTT too late; arm again"); return }
                if (cat.hamlibTx && tuningTone && SystemClock.elapsedRealtime() - pttRequestedAt < cat.hamlibLeadMs) return
            }
            if (!audible) {
                check(t.setVolume(level) == AudioTrack.SUCCESS) { "Cannot set audio level" }
                audible = true
                status = "${if (wspr) "WSPR TX" else if (tuningTone) "Tune" else "Test tone"} → ${label(d)}"
            }
            if (wspr) {
                val frames = t.playbackHeadPosition
                progress = ((frames - preRollFrames).toFloat() / WsprAudio.TOTAL).coerceIn(0f, 1f)
                if (frames >= WsprAudio.TOTAL + preRollFrames) finishTransmission()
                else if (SystemClock.elapsedRealtime() - started > 113000 + preRollMs) stop("WSPR playback timeout")
            } else {
                val elapsed = SystemClock.elapsedRealtime() - started
                if (tuningTone) progress = (elapsed / 30000f).coerceIn(0f, 1f)
                if (elapsed >= 30000) stop(if (tuningTone) "Tune finished (30 s)" else "Test tone finished (30 s)")
            }
        } catch (e: Exception) { stop("Audio error: ${e.message}") }
    }
    private fun finishTransmission() {
        session?.let { onCompleted(target - 1000L, it.call, txBand) }
        completed++
        val current = session
        if (current == null || !current.repeat) { stop("WSPR transmission complete"); return }
        releaseTrack()
        prepareNext(current)
    }
    fun setLevel(percent: Int) {
        level = percent.coerceIn(0,100) / 100f
        if (audible) runCatching { track?.setVolume(level) }
    }
    private fun releaseTrack() {
        if (pttToken != null || hamlibReserved) {
            runCatching { track?.setVolume(0f) }
            cat.releasePtt()
        }
        playing = false
        pttToken = null
        hamlibReserved = false
        pttRequestedAt = 0L
        audible = false
        handler.removeCallbacks(poll)
        scheduled?.let { handler.removeCallbacks(it) }; scheduled = null
        generation++; armed = false; wspr = false; tuningTone = false; progress = 0f; nextTxSlot = null
        val t = track; track = null; active = false; expected = null; confirmed = null
        if (t != null) {
            runCatching { t.setVolume(0f) }; runCatching { t.removeOnRoutingChangedListener(listener) }
            runCatching { t.stop() }; runCatching { t.release() }
        }
    }
    fun stop(message: String = "Idle") {
        releaseTrack(); session = null; status = message
    }
    fun close() { stop(); executor.shutdownNow(); manager.unregisterAudioDeviceCallback(callback) }
}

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
class AudioController(context: Context) {
    private val manager = context.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    var outputs by mutableStateOf(emptyList<AudioDeviceInfo>()); private set
    var inputs by mutableStateOf(emptyList<AudioDeviceInfo>()); private set
    var active by mutableStateOf(false); private set
    var status by mutableStateOf("Idle"); private set
    private var track: AudioTrack? = null
    private var expected: Int? = null
    private var confirmed: Int? = null
    private var started = 0L
    private var level = 0f
    private val listener = AudioRouting.OnRoutingChangedListener { checkRoute() }
    private val poll = object : Runnable {
        override fun run() { checkRoute(); if (track != null) handler.postDelayed(this, 100) }
    }
    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) { refresh() }
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            val ids = removedDevices.map { it.id }
            if (track != null && (ids.any { it == expected || it == confirmed })) stop("Output disconnected; tone stopped")
            refresh()
        }
    }
    init { refresh(); manager.registerAudioDeviceCallback(callback, handler) }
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
    fun start(frequency: Int, percent: Int, output: String) {
        stop()
        if (frequency !in 200..3000) { status = "Frequency must be 200–3000 Hz"; return }
        refresh()
        val device = if (output.isEmpty()) null else outputs.singleOrNull { key(it) == output }
        if (output.isNotEmpty() && device == null) { status = "Selected output unavailable / ambiguous"; return }
        try {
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
            t.play(); handler.post(poll)
        } catch (e: Exception) { stop("Audio error: ${e.message ?: e.javaClass.simpleName}") }
    }
    private fun checkRoute() {
        val t = track ?: return
        try {
            val d = t.routedDevice
            if (d == null) {
                if (confirmed != null || SystemClock.elapsedRealtime() - started > 2000) stop("Audio route unavailable; tone stopped")
                return
            }
            if ((expected != null && d.id != expected) || (confirmed != null && d.id != confirmed)) {
                stop("Audio route changed; tone stopped"); return
            }
            if (confirmed == null) {
                confirmed = d.id
                check(t.setVolume(level) == AudioTrack.SUCCESS) { "Cannot set audio level" }
                status = "Test tone → ${label(d)}"
            }
            if (SystemClock.elapsedRealtime() - started >= 30000) stop("Test tone finished (30 s)")
        } catch (e: Exception) { stop("Audio error: ${e.message}") }
    }
    fun setLevel(percent: Int) {
        level = percent.coerceIn(0,100) / 100f
        if (confirmed != null) runCatching { track?.setVolume(level) }
    }
    fun stop(message: String = "Idle") {
        handler.removeCallbacks(poll)
        val t = track; track = null; active = false; expected = null; confirmed = null
        if (t != null) {
            runCatching { t.setVolume(0f) }; runCatching { t.removeOnRoutingChangedListener(listener) }
            runCatching { t.stop() }; runCatching { t.release() }
        }
        status = message
    }
    fun close() { stop(); manager.unregisterAudioDeviceCallback(callback) }
}

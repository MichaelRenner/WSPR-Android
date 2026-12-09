package de.dd0ul.wspr

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRouting
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.*
import java.io.IOException

/** Demo-only player. Never uses the configured radio audio route or CAT. Main-thread owned. */
internal class DemoSpeaker(context: Context) {
    private val manager = context.getSystemService(AudioManager::class.java)
    private var track: AudioTrack? = null
    private var listener: AudioRouting.OnRoutingChangedListener? = null

    suspend fun play(progress: (Float) -> Unit) {
        stop()
        val samples = withContext(Dispatchers.Default) {
            val job = currentCoroutineContext()
            DemoSignal.txSlot { !job.isActive }
        }
        currentCoroutineContext().ensureActive()
        val speaker = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            ?: throw IOException("Built-in speaker unavailable")
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(WsprAudio.RATE)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(samples.size * 2).build()
        track = t
        var routeLost = false
        var verified = false
        try {
            check(t.state == AudioTrack.STATE_INITIALIZED)
            check(t.setVolume(0f) == AudioTrack.SUCCESS)
            check(t.setPreferredDevice(speaker)) { "Speaker route rejected" }
            check(t.write(samples, 0, samples.size) == samples.size)
            val callback = AudioRouting.OnRoutingChangedListener {
                if (track === t) {
                    val device = t.routedDevice
                    if ((verified && device?.id != speaker.id) ||
                        (device != null && device.id != speaker.id)) {
                        routeLost = true
                        t.setVolume(0f)
                    }
                }
            }
            listener = callback
            t.addOnRoutingChangedListener(callback, Handler(Looper.getMainLooper()))
            val started = SystemClock.elapsedRealtime()
            t.play()
            while (true) {
                currentCoroutineContext().ensureActive()
                if (track !== t) throw CancellationException("Demo stopped")
                if (routeLost) throw IOException("Speaker route lost")
                val frames = t.playbackHeadPosition
                val device = t.routedDevice
                if (!verified) {
                    if (device != null && device.id != speaker.id) throw IOException("Not routed to built-in speaker")
                    if (frames >= WsprAudio.RATE || SystemClock.elapsedRealtime() - started > 900)
                        throw IOException("Speaker not confirmed during pre-roll")
                    if (device?.id == speaker.id) {
                        check(t.setVolume(0.20f) == AudioTrack.SUCCESS)
                        verified = true
                    }
                } else if (device?.id != speaker.id) throw IOException("Speaker route changed")
                progress((frames.toFloat() / samples.size).coerceIn(0f, 1f))
                if (frames >= samples.size) break
                if (SystemClock.elapsedRealtime() - started > 123000) throw IOException("Demo audio timeout")
                delay(50)
            }
        } finally {
            if (track === t) stop()
        }
    }

    fun stop() {
        val t = track ?: return
        track = null
        runCatching { t.setVolume(0f) }
        listener?.let { runCatching { t.removeOnRoutingChangedListener(it) } }
        listener = null
        runCatching { t.stop() }
        runCatching { t.release() }
    }
}

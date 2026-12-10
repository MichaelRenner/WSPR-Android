package de.dd0ul.wspr

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.SystemClock
import kotlinx.coroutines.*
import java.io.File
import java.io.IOException

/** Demo-only media playback. Android selects the ordinary media output. No CAT or live radio settings. */
internal class DemoSpeaker(context: Context) {
    private val cache = context.cacheDir
    private var player: MediaPlayer? = null

    suspend fun play(progress: (Float) -> Unit) {
        stop()
        val file = File.createTempFile("wspr-demo-", ".wav", cache)
        try {
            withContext(Dispatchers.IO) {
                val job = currentCoroutineContext()
                DemoWave.write(file, DemoSignal.txPreview { !job.isActive }) { !job.isActive }
            }
            currentCoroutineContext().ensureActive()
            val media = MediaPlayer()
            player = media
            var complete = false
            var failure: String? = null
            try {
                media.setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                media.setDataSource(file.absolutePath)
                media.setOnCompletionListener { complete = true }
                media.setOnErrorListener { _, what, extra ->
                    failure = "MediaPlayer error $what/$extra"; true
                }
                media.prepare()
                media.setVolume(0.5f, 0.5f)
                media.start()
                val started = SystemClock.elapsedRealtime()
                while (!complete) {
                    currentCoroutineContext().ensureActive()
                    if (player !== media) throw CancellationException("Demo stopped")
                    failure?.let { throw IOException(it) }
                    progress((media.currentPosition / DemoSignal.TX_PREVIEW_MS.toFloat()).coerceIn(0f, 1f))
                    if (SystemClock.elapsedRealtime() - started > DemoSignal.TX_PREVIEW_MS + 10000L) throw IOException("Demo audio timeout")
                    delay(100)
                }
                failure?.let { throw IOException(it) }
                progress(1f)
            } finally {
                if (player === media) stop()
            }
        } finally {
            file.delete()
        }
    }

    fun stop() {
        val media = player ?: return
        player = null
        runCatching { media.setVolume(0f, 0f) }
        runCatching { media.stop() }
        runCatching { media.release() }
    }
}

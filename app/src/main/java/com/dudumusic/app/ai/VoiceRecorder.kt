package com.dudumusic.app.ai

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Records one spoken request and stops by itself ~1.3 s after the driver stops talking
 * (or after 12 s, or when [stop] is called). Returns a 16 kHz mono WAV, or null if nobody spoke.
 */
object VoiceRecorder {
    private const val RATE = 16000
    val level = MutableStateFlow(0f)
    @Volatile private var stopRequested = false

    fun stop() { stopRequested = true }

    @SuppressLint("MissingPermission") // caller checks RECORD_AUDIO
    suspend fun record(source: Int): ByteArray? = withContext(Dispatchers.IO) {
        stopRequested = false
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = AudioRecord(source, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(min, 4096) * 2)
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            throw IllegalStateException("Không mở được mic")
        }
        val pcm = ByteArrayOutputStream()
        val buf = ShortArray(RATE / 20)          // 50 ms frames
        val bytes = ByteBuffer.allocate(buf.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        var frames = 0
        var floor = 0.0
        var spoke = false
        var silentFrames = 0
        rec.startRecording()
        try {
            while (coroutineContext.isActive && !stopRequested) {
                val n = rec.read(buf, 0, buf.size)
                if (n <= 0) break
                var sum = 0.0
                bytes.clear()
                for (i in 0 until n) { val v = buf[i].toDouble(); sum += v * v; bytes.putShort(buf[i]) }
                pcm.write(bytes.array(), 0, n * 2)
                val rms = sqrt(sum / n)
                level.value = (rms / 6000.0).coerceIn(0.0, 1.0).toFloat()
                frames++
                if (frames <= 6) { floor = max(floor, rms); continue }   // first 300 ms = background noise
                val threshold = max(floor * 2.5, 400.0)
                if (rms > threshold) { spoke = true; silentFrames = 0 } else silentFrames++
                if (spoke && silentFrames >= 26) break                    // ~1.3 s of quiet after speech
                if (!spoke && frames >= 140) break                         // 7 s and nothing said
                if (frames >= 240) break                                   // 12 s max
            }
        } finally {
            rec.stop(); rec.release()
            level.value = 0f
        }
        if (!spoke && !stopRequested) return@withContext null
        wav(pcm.toByteArray())
    }

    private fun wav(data: ByteArray): ByteArray {
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray()).putInt(36 + data.size).put("WAVE".toByteArray())
        h.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16)
        h.put("data".toByteArray()).putInt(data.size)
        return h.array() + data
    }
}

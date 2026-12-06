package com.dudumusic.app.probe

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/** Records a few seconds from the car microphone and plays it back. */
object MicProbe {
    private const val RATE = 16000
    val level = MutableStateFlow(0f)          // 0..1 live peak
    val status = MutableStateFlow("Chua ghi am")
    val busy = MutableStateFlow(false)
    @Volatile private var last: ShortArray? = null

    fun sourceName(src: Int) = when (src) {
        MediaRecorder.AudioSource.MIC -> "MIC"
        MediaRecorder.AudioSource.VOICE_RECOGNITION -> "VOICE_RECOGNITION"
        MediaRecorder.AudioSource.VOICE_COMMUNICATION -> "VOICE_COMMUNICATION"
        MediaRecorder.AudioSource.CAMCORDER -> "CAMCORDER"
        else -> "nguon $src"
    }

    @SuppressLint("MissingPermission") // caller checks RECORD_AUDIO
    suspend fun record(src: Int, seconds: Int = 5) = withContext(Dispatchers.IO) {
        busy.value = true
        try {
            val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val rec = AudioRecord(src, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(min, 4096) * 2)
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                status.value = "${sourceName(src)}: KHONG mo duoc mic"
                EventLog.add("MIC", status.value)
                rec.release()
                return@withContext
            }
            val out = ShortArray(RATE * seconds)
            val buf = ShortArray(1024)
            var n = 0
            var peak = 0
            var sumSq = 0.0
            rec.startRecording()
            status.value = "Dang ghi ${seconds}s (${sourceName(src)})... noi gi do di"
            while (n < out.size) {
                val r = rec.read(buf, 0, minOf(buf.size, out.size - n))
                if (r <= 0) break
                var p = 0
                for (i in 0 until r) {
                    val v = buf[i].toInt()
                    out[n + i] = buf[i]
                    val a = if (v < 0) -v else v
                    if (a > p) p = a
                    sumSq += v.toDouble() * v
                }
                if (p > peak) peak = p
                level.value = p / 32768f
                n += r
            }
            rec.stop(); rec.release()
            level.value = 0f
            last = out.copyOf(n)
            val rms = sqrt(sumSq / max(n, 1))
            val db = if (rms > 0) 20 * log10(rms / 32768.0) else -99.0
            val verdict = when {
                n == 0 -> "KHONG thu duoc gi"
                peak < 200 -> "gan nhu IM LANG (mic co the khong noi vao app)"
                peak < 2000 -> "rat nho"
                else -> "CO TIENG"
            }
            status.value = "${sourceName(src)}: ${n / RATE}s, dinh=$peak, muc=${"%.1f".format(db)} dBFS -> $verdict"
            EventLog.add("MIC", status.value)
        } catch (e: Exception) {
            status.value = "Loi mic: ${e.message}"
            EventLog.add("LOI", status.value)
        } finally {
            busy.value = false
        }
    }

    suspend fun playBack() = withContext(Dispatchers.IO) {
        val data = last ?: run { status.value = "Chua co ban ghi"; return@withContext }
        busy.value = true
        try {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
                )
                .setAudioFormat(
                    AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(data.size * 2)
                .build()
            track.write(data, 0, data.size)
            track.play()
            Thread.sleep(data.size * 1000L / RATE + 300)
            track.stop(); track.release()
        } catch (e: Exception) {
            EventLog.add("LOI", "Phat lai ban ghi loi: ${e.message}")
        } finally {
            busy.value = false
        }
    }
}

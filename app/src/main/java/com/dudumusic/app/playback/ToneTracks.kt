package com.dudumusic.app.playback

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Three short generated melodies (WAV) so the probe can play something with no files and no network. */
object ToneTracks {
    private const val RATE = 22050
    data class Tone(val file: File, val title: String)

    private val scales = listOf(
        intArrayOf(0, 2, 4, 7, 9, 12, 9, 7, 4, 2),      // pentatonic up/down
        intArrayOf(12, 9, 7, 4, 2, 0, 2, 4, 7, 9),
        intArrayOf(0, 4, 7, 12, 7, 4, 0, 5, 9, 12),
    )
    private val roots = doubleArrayOf(261.63, 293.66, 220.0)

    fun ensure(ctx: Context): List<Tone> {
        val dir = File(ctx.filesDir, "tones").apply { mkdirs() }
        return (0 until 3).map { i ->
            val f = File(dir, "bai_thu_${i + 1}.wav")
            if (!f.exists() || f.length() < 1000) write(f, roots[i], scales[i], seconds = 40)
            Tone(f, "Bai thu ${i + 1}")
        }
    }

    private fun write(f: File, root: Double, steps: IntArray, seconds: Int) {
        val total = RATE * seconds
        val pcm = ByteBuffer.allocate(total * 2).order(ByteOrder.LITTLE_ENDIAN)
        val noteLen = (RATE * 0.4).toInt()
        for (n in 0 until total) {
            val idx = (n / noteLen) % steps.size
            val t = (n % noteLen).toDouble() / RATE
            val freq = root * Math.pow(2.0, steps[idx] / 12.0)
            val env = exp(-t * 5.0) * 0.35
            val v = env * (sin(2 * PI * freq * t) + 0.3 * sin(4 * PI * freq * t))
            pcm.putShort((v.coerceIn(-1.0, 1.0) * 32767).toInt().toShort())
        }
        val dataLen = total * 2
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray()).putInt(36 + dataLen).put("WAVE".toByteArray())
        h.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(RATE)
            .putInt(RATE * 2).putShort(2).putShort(16)
        h.put("data".toByteArray()).putInt(dataLen)
        FileOutputStream(f).use { it.write(h.array()); it.write(pcm.array()) }
    }
}

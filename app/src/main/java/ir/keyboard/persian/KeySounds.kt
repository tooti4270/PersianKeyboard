package ir.keyboard.persian

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * 50 synthesized key-press sounds in 5 families of 10 (no audio files needed —
 * each click is generated as a tiny WAV and played through a SoundPool).
 * Preset 0 is the system default click and is not handled here.
 */
object KeySounds {

    const val COUNT = 50

    private val families = listOf("مکانیکی", "حبابی", "چوبی", "دیجیتال", "نرم")

    fun familyOf(preset: Int): String = families[((preset - 1) / 10).coerceIn(0, 4)]
    fun nameOf(preset: Int): String = "${familyOf(preset)} ${((preset - 1) % 10) + 1}"

    private var pool: SoundPool? = null
    private val soundIds = mutableMapOf<Int, Int>()
    private var loaded = false

    @Synchronized
    fun ensure(context: Context) {
        if (loaded) return
        try {
            val dir = File(context.cacheDir, "keysounds_v2").apply { mkdirs() }
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val sp = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(attrs).build()
            for (preset in 1..COUNT) {
                val f = File(dir, "key_$preset.wav")
                if (!f.exists()) {
                    FileOutputStream(f).use { it.write(synthWav(preset)) }
                }
                soundIds[preset] = sp.load(f.absolutePath, 1)
            }
            pool = sp
            loaded = true
        } catch (e: Exception) {
            // sounds are decorative; never crash the keyboard over them
        }
    }

    fun play(context: Context, preset: Int) {
        if (preset < 1 || preset > COUNT) return
        ensure(context)
        val id = soundIds[preset] ?: return
        try {
            pool?.play(id, 1f, 1f, 1, 0, 1f)
        } catch (e: Exception) {
            // ignore
        }
    }

    // ------------------------------------------------------------ synthesis

    private fun synthWav(preset: Int): ByteArray {
        val family = (preset - 1) / 10 // 0..4
        val variant = (preset - 1) % 10 // 0..9
        val sr = 22050
        val duration = when (family) {
            0 -> 0.050 // mechanical
            1 -> 0.075 // bubble
            2 -> 0.045 // wood
            3 -> 0.040 // digital
            else -> 0.090 // soft
        }
        val n = (sr * duration).toInt()
        // each variant steps up a clear pitch ladder, so the 10 sounds of a
        // family are unmistakably different from one another
        val ladder = Math.pow(2.0, variant * 1.5 / 12.0) // +1.5 semitones per step
        val baseFreq = when (family) {
            0 -> 130.0
            1 -> 480.0
            2 -> 190.0
            3 -> 520.0
            else -> 210.0
        } * ladder
        val rnd = Random(preset * 7919L)
        val samples = ShortArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / sr
            val progress = i.toDouble() / n
            val decay = when (family) {
                4 -> (1 - progress) * (1 - progress)
                else -> Math.exp(-progress * 5.0)
            }
            val freq = if (family == 1) baseFreq * (1.0 - 0.7 * progress) else baseFreq
            phase += 2 * PI * freq / sr
            val tone = when (family) {
                0 -> if (sin(phase) >= 0) 0.55 else -0.55 // square-ish click body
                2 -> sin(phase) * 0.8 + sin(phase * 2.7) * 0.2
                3 -> if (sin(phase) >= 0) 0.4 else -0.4
                else -> sin(phase)
            }
            val noiseAmt = when (family) {
                0 -> 0.5
                2 -> 0.35
                3 -> 0.12
                else -> 0.03
            }
            val noise = (rnd.nextDouble() * 2 - 1) * noiseAmt * Math.exp(-progress * 9.0)
            val v = ((tone * decay) + noise) * 0.85
            samples[i] = (v.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return wavBytes(samples, sr)
    }

    private fun wavBytes(samples: ShortArray, sampleRate: Int): ByteArray {
        val dataSize = samples.size * 2
        val out = java.io.ByteArrayOutputStream(44 + dataSize)
        fun writeStr(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))
        fun writeInt(v: Int) {
            out.write(v and 0xFF); out.write((v shr 8) and 0xFF)
            out.write((v shr 16) and 0xFF); out.write((v shr 24) and 0xFF)
        }
        fun writeShort(v: Int) {
            out.write(v and 0xFF); out.write((v shr 8) and 0xFF)
        }
        writeStr("RIFF"); writeInt(36 + dataSize); writeStr("WAVE")
        writeStr("fmt "); writeInt(16); writeShort(1); writeShort(1)
        writeInt(sampleRate); writeInt(sampleRate * 2); writeShort(2); writeShort(16)
        writeStr("data"); writeInt(dataSize)
        for (sm in samples) writeShort(sm.toInt())
        return out.toByteArray()
    }
}

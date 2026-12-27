package com.jeiel85.sseolmae.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.util.Log
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** What the slope asks to hear. The screen knows only this, so that it can be drawn where nothing can sound (the previews). */
interface Sounds {
    /** One of the three numbers before the sled is off. */
    fun count()
    /** The sled is off. */
    fun go()
    /** A gift is taken. */
    fun gift()
    /** Into a tree, a snowman or a rock. */
    fun bump()
    /** Over the finish line. */
    fun arrive()
}

/** Small sounds made here instead of shipped as files. */
class Sound(context: Context) : Sounds {
    var on = true
    private val pool = SoundPool.Builder().setMaxStreams(6).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
    ).build()
    private val dir = context.cacheDir
    @Volatile private var tock: Int? = null
    @Volatile private var swish: Int? = null
    @Volatile private var ting: Int? = null
    @Volatile private var thud: Int? = null
    @Volatile private var home: Int? = null

    init {
        // Making the waves takes a moment on a slow phone, so the game starts without waiting for them.
        thread(name = "sound", priority = Thread.MIN_PRIORITY) {
            /** A hiss that is the same every time: a number between -1 and 1 for each sample. */
            fun hiss(t: Double) = (sin((t * RATE).toInt() * 12.9898) * 43758.5453).let { it - Math.floor(it) } * 2 - 1
            /** A soft struck note. */
            fun note(t: Double, at: Double, pitch: Double) = if (t < at) 0.0 else (t - at).let { d -> (sin(2 * PI * pitch * d) + .3 * sin(4 * PI * pitch * d)) * exp(-7 * d) * (d / .004).coerceAtMost(1.0) }
            // A number counted: one short note on wood.
            tock = load("tock-v1", .16) { t -> sin(2 * PI * 660 * t) * exp(-38 * t) * (t / .002).coerceAtMost(1.0) * .4 }
            // Off: runners biting into snow, a hiss that swells and fades.
            swish = load("swish-v1", .5) { t -> hiss(t) * sin(PI * t / .5) * sin(PI * t / .5) * .22 }
            // A gift: two small high notes.
            ting = load("ting-v1", .5) { t -> (note(t, 0.0, 1046.5) + note(t, .07, 1568.0)) * .24 }
            // A fall: a low knock and a puff of snow.
            thud = load("thud-v1", .4) { t -> (sin(2 * PI * (150 - 160 * t) * t) * exp(-16 * t) * .7 + hiss(t) * exp(-12 * t) * (t / .015).coerceAtMost(1.0) * .3) * (t / .003).coerceAtMost(1.0) }
            // The finish: four notes going up, the last left to ring.
            home = load("home-v1", 1.3) { t -> (note(t, 0.0, 523.3) + note(t, .12, 659.3) + note(t, .24, 784.0) + note(t, .36, 1046.5)) * .22 }
        }
    }

    override fun count() = play(tock, .5f)
    override fun go() = play(swish, .5f)
    override fun gift() = play(ting, .55f)
    override fun bump() = play(thud, .7f)
    override fun arrive() = play(home, .6f)
    fun release() = pool.release()

    private fun play(id: Int?, volume: Float) { if (on && id != null) pool.play(id, volume, volume, 1, 0, 1f) }

    private fun load(name: String, seconds: Double, wave: (Double) -> Double): Int? = try {
        val file = File(dir, "$name.wav"); val n = (RATE * seconds).toInt()
        // Written once and kept; a half-written file from a killed app never gets the final name.
        if (!file.exists()) {
            val part = File.createTempFile(name, ".part", dir)
            DataOutputStream(part.outputStream().buffered()).use { o ->
                fun le(v: Int, bytes: Int) = repeat(bytes) { o.write(v shr (8 * it)) }
                o.writeBytes("RIFF"); le(36 + n * 2, 4); o.writeBytes("WAVEfmt "); le(16, 4); le(1, 2); le(1, 2); le(RATE, 4); le(RATE * 2, 4); le(2, 2); le(16, 2); o.writeBytes("data"); le(n * 2, 4)
                for (i in 0 until n) le((wave(i / RATE.toDouble()).coerceIn(-1.0, 1.0) * ((n - i) / 1500.0).coerceAtMost(1.0) * 32000).toInt(), 2)
            }
            if (!part.renameTo(file)) throw IOException("cannot rename $part")
        }
        pool.load(file.path, 1)
    } catch (e: IOException) { Log.w("Sseolmae", "no sound: $name could not be written", e); null }

    private companion object { const val RATE = 22050 }
}

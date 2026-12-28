package com.jeiel85.sseolmae.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** What stands, lies or waits on a slope: how wide it is to whoever hits it, how high (whoever flies higher passes over it). */
enum class Sort(val r: Float, val high: Float, val solid: Boolean) {
    TREE(.62f, 5f, true), ROCK(.78f, 1.1f, true), /** Lies across the way: hit anywhere on its length. */ LOG(1.9f, .7f, true), /** Rolls down across the slope. */ BALL(.95f, 1.6f, true),
    /** Falls apart when hit, and that is what it is for. */ SNOWMAN(.7f, 1.6f, false), RAMP(1.5f, 0f, false), /** Hard to steer on. */ ICE(2.6f, 0f, false), COIN(.45f, 1.2f, false), /** Somebody waiting to be picked up. */ PAL(.75f, 1.6f, false), /** The end of a slope. */ HUT(9f, 0f, false)
}
class Thing(val id: Int, val sort: Sort, var x: Float, val z: Float, val look: Int = 0, val pal: Pal? = null, val vx: Float = 0f, /** How high it hangs. */ val up: Float = 0f) {
    var gone = false; /** Whether it was passed closely already. */ var brushed = false
}

/** The way down, made up as it is needed: always the same for the same seed. There is always a way through: nothing solid ever stands on `safe`. */
class Slope(private val seed: Int, private val pals: List<Pal>) {
    private val dice = Random(seed); private var next = 1; private var made = 0f; private var row = 0
    val things = ArrayList<Thing>()
    var slope = 1; private set
    /** Where the whistle became louder: how far the slope had been laid out by then, and how loud. (With these the very same slope can be laid out again.) */
    val marks = ArrayList<Pair<Float, Int>>()
    var whistle = 0; set(v) { if (v != field) { field = v; marks += made to v } }
    /** Where the slope being laid out ends. */
    private var end = Rules.LONG
    private var safe = 0f
    private var lastPal = 0f

    /** What tells one winding of the piste from another (the picture of the slope needs it too: assets/shader/hill.vert). */
    val turn = (seed % 7).toFloat(); val wind = (seed % 5).toFloat(); val roll = (seed % 3).toFloat()
    /** The middle of the piste, half its width, and how high the snow lies there (only to be seen). */
    fun middle(z: Float) = 3.2f * sin(z * .021f + turn) + 2.1f * sin(z * .047f + wind)
    fun half(z: Float) = 5.6f + .9f * sin(z * .033f + 2)
    fun lump(x: Float, z: Float): Float { val off = max(0f, abs(x - middle(z)) - half(z)); return .55f * sin(z * .085f + roll) + .22f * sin(z * .21f + x * .35f) + .16f * sin(x * .8f - z * .12f) + min(2.4f, off * .42f) }

    private fun put(s: Sort, x: Float, z: Float, look: Int = dice.nextInt(3), pal: Pal? = null, vx: Float = 0f, up: Float = 0f) { things += Thing(next++, s, x, z, look, pal, vx, up) }
    /** Whether nothing stands so near. */
    private fun free(x: Float, z: Float, r: Float) = things.none { abs(it.z - z) < r + it.sort.r && abs(it.x - x) < r + it.sort.r && it.sort != Sort.ICE && it.sort != Sort.HUT }

    /** Lays out everything up to `z`. */
    fun upTo(z: Float) { while (made < z) lay() }
    fun again(marks: List<Pair<Float, Int>>) { for ((far, loud) in marks) { upTo(far); whistle = loud } }
    private fun lay() {
        val gap = Rules.rows(slope); val z = made + gap; row++
        if (z > end - 16f) { put(Sort.HUT, middle(end), end); for (k in -3..3) put(Sort.COIN, middle(end - 8f) + k * .9f, end - 8f - abs(k) * .6f); made = end + 14f; safe = middle(made); slope++; end += Rules.LONG; row = 0; return }
        val m = middle(z); val h = half(z); val place = Rules.place(slope); val from = safe
        // The way through wanders, but never faster than one can follow.
        safe = (safe + (dice.nextFloat() * 2 - 1) * min(4.4f, gap * .42f)).coerceIn(m - h + 1.2f, m + h - 1.2f); val way = if (row <= 2) 0 else 1 + dice.nextInt(11)
        when (way) {
            0 -> { trees(z, m, h, 1); for (k in 0..3) put(Sort.COIN, lerp(from, safe, k / 4f), made + gap * k / 4f) }
            1, 2 -> { trees(z, m, h, 2 + min(2, slope / 4)); coins(from, z, gap) }
            3 -> { val x = from + (if (dice.nextBoolean()) 1 else -1) * (2.0f + dice.nextFloat()); for (k in 0 until 4 + dice.nextInt(3)) { val a = x + (k % 3 - 1) * 1.35f; val b = z - gap * .3f + (k / 3) * 1.8f; if (abs(a - m) < h && free(a, b, .3f)) put(Sort.SNOWMAN, a, b) } }
            4, 5 -> { rocks(z, m, h); coins(from, z, gap) }
            6 -> if (place == Place.PINES && slope < 2) trees(z, m, h, 2) else logs(z, m, h)
            7 -> { val x = safe.coerceIn(m - h + 2f, m + h - 2f); put(Sort.RAMP, x, z - gap * .5f); for (k in 0..6) put(Sort.COIN, x + (safe - x) * k / 6f, z - gap * .5f + 3f + k * Rules.cruise(slope) * .11f, up = 1.0f + 1.7f * sin(k / 6f * PI.toFloat())); for (k in -1..1) if (abs(x + k * 2.4f - m) < h) put(Sort.ROCK, x + k * 2.2f, z + 1.5f) }
            8 -> if (place == Place.ICE || slope > 5) { put(Sort.ICE, safe, z - gap * .3f); put(Sort.ICE, (safe + from) / 2, z - gap * .3f + 3.6f); rocks(z + 1f, m, h) } else trees(z, m, h, 3)
            9 -> if (slope >= 4) { val s = if (dice.nextBoolean()) 1 else -1; put(Sort.BALL, m + s * (h + 3f), z, vx = -s * (2.6f + dice.nextFloat() * 1.4f)); coins(from, z, gap) } else rocks(z, m, h)
            else -> { trees(z, m, h, 1); rocks(z + gap * .4f, m, h, 1) }
        }
        // Somebody waits a step or two beside the way.
        if (z - lastPal > (34f - 6f * whistle) && row > 1) { val s = if (dice.nextBoolean()) 1 else -1; val x = (safe + s * (1.1f + dice.nextFloat() * 1.6f)).coerceIn(m - h + .8f, m + h - .8f); val b = z + gap * .35f; if (free(x, b, .8f)) { put(Sort.PAL, x, b, pal = pals[dice.nextInt(pals.size)]); lastPal = z } }
        // The wood beside the piste.
        for (s in intArrayOf(-1, 1)) { var a = made; while (a < z) { put(Sort.TREE, middle(a) + s * (half(a) + 1.3f + dice.nextFloat() * 1.2f), a); if (dice.nextFloat() < .6f) put(Sort.TREE, middle(a) + s * (half(a) + 3.6f + dice.nextFloat() * 2.4f), a + 1f); a += 2.6f + dice.nextFloat() * 2f } }
        made = z
    }
    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
    private fun beside(m: Float, h: Float, r: Float): Float? { repeat(12) { val x = m + (dice.nextFloat() * 2 - 1) * (h - .3f); if (abs(x - safe) > r + 1.05f) return x }; return null }
    private fun trees(z: Float, m: Float, h: Float, n: Int) = repeat(n) { beside(m, h, Sort.TREE.r)?.let { x -> val b = z + (dice.nextFloat() - .5f) * 2.4f; if (free(x, b, .8f)) put(Sort.TREE, x, b) } }
    private fun rocks(z: Float, m: Float, h: Float, n: Int = 2 + min(2, slope / 4)) = repeat(n) { beside(m, h, Sort.ROCK.r)?.let { x -> val b = z + (dice.nextFloat() - .5f) * 2f; if (free(x, b, .8f)) put(Sort.ROCK, x, b) } }
    private fun logs(z: Float, m: Float, h: Float) { for (s in intArrayOf(-1, 1)) { val x = safe + s * (Sort.LOG.r + 1.25f); if (abs(x - m) < h + 1f) put(Sort.LOG, x, z); val y = x + s * 3.9f; if (abs(y - m) < h) put(Sort.LOG, y, z) } }
    /** Coins show the way, or lead a little off it. */
    private fun coins(from: Float, z: Float, gap: Float) { if (dice.nextFloat() < .3f) return; val off = (dice.nextFloat() - .5f) * 1.8f; for (k in 0..4) { val t = k / 5f; val x = lerp(from, safe, t) + off * sin(t * PI.toFloat()); val b = z - gap + gap * t; if (free(x, b, .1f)) put(Sort.COIN, x, b) } }
    /** Forgets what lies behind. */
    fun drop(z: Float) { things.removeAll { it.z < z } }
}

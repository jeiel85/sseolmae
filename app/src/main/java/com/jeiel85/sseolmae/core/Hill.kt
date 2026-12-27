package com.jeiel85.sseolmae.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** Time goes in ticks. Lengths are in metres: across the slope (0 at its left bank) and down it (0 at the start). */
const val TICKS = 60
/** How wide the slope is, and half the width of the sled. */
const val WIDE = 10f
const val HALF = .55f
const val LEFT = -1
const val RIGHT = 1

const val TREE = 0
const val SNOWMAN = 1
const val ROCK = 2
const val GIFT = 3
/** How far around its foot each kind of thing reaches. */
val RADIUS = floatArrayOf(.8f, .7f, .85f, .5f)

/** The sled gains this much speed a second until it is as fast as the hill lets it be, and loses this much a second after the finish. */
const val ACC = 5f
const val BRAKE = 6f
/** Held to a side the sled slides that way at up to this speed; each tick it takes up this part of what is missing (snow gives way slowly). */
const val SIDE = 5f
const val GRIP = .14f
/** How long the sled lies still after running into something, in ticks. */
const val TUMBLE = 45
/** Where the first row of things stands, and how much of the hill before the finish is left bare. */
const val FIRST = 16f
const val BARE = 12f
/** How far the safe way keeps from the foot of anything beyond the sled's own half width, and what part of the sled's sideways reach between two rows it may ask for. */
const val CLEAR = .9f
const val REACH = .5f

/** What a tick did. */
const val GOT = 1
const val BUMPED = 2
const val ARRIVED = 4

/**
 * A hill: how long it is, how far its rows of things stand apart, how fast a sled gets on it,
 * how often a row has two things (one row in `two`), how many gifts lie on it, and the seed its course is laid from.
 */
class Hill(val name: String, val length: Int, val every: Float, val top: Float, val two: Int, val gifts: Int, val seed: Int)

val HILLS = listOf(
    Hill("동산", 300, 9f, 8f, 5, 8, 11),
    Hill("뒷산", 500, 7.5f, 10f, 3, 12, 23),
    Hill("큰산", 800, 6.5f, 12f, 2, 18, 37),
)

class Thing(val kind: Int, val x: Float, val at: Float) { val r get() = RADIUS[kind] }

/**
 * What stands on a hill, the same every time for the same hill.
 * A safe way winds down it: from row to row it moves no further than a sled at full speed can slide, and nothing but gifts stands near it.
 * Each row stands as a gate beside the safe way, so the way has to be found; the gifts lie between rows, a little off it.
 */
class Course(val hill: Hill) {
    /** How far down each row is, and where the safe way crosses it. */
    val rows: FloatArray
    val way: FloatArray
    /** Everything on the hill, from the top down. */
    val things: List<Thing>

    init {
        val rng = Random(hill.seed); val reach = SIDE * hill.every / hill.top * REACH
        val count = ((hill.length - BARE - FIRST) / hill.every).toInt() + 1
        rows = FloatArray(count) { FIRST + it * hill.every }; way = FloatArray(count)
        val all = ArrayList<Thing>(); var px = WIDE / 2
        for (k in 0 until count) {
            px = (px + (rng.nextFloat() * 2 - 1) * reach).coerceIn(2f, WIDE - 2f); way[k] = px
            val side = if (rng.nextBoolean()) 1 else -1; val pair = rng.nextInt(hill.two) == 0
            // One thing close beside the way, on the side there is room for it (there always is on one).
            val kind = rng.nextInt(3); val r = RADIUS[kind]; val off = r + HALF + CLEAR + rng.nextFloat() * 1.2f
            val first = Thing(kind, if (px + side * off in r..WIDE - r) px + side * off else px - side * off, rows[k]); all += first
            // In some rows another: across the way, a little further off, or where there is no room for that, behind the first one.
            if (pair) {
                val kind2 = rng.nextInt(3); val r2 = RADIUS[kind2]; val across = if (first.x > px) -1 else 1
                val there = px + across * (r2 + HALF + CLEAR + rng.nextFloat() * 2f); val behind = first.x - across * (first.r + r2 + .3f + rng.nextFloat())
                if (there in r2..WIDE - r2) all += Thing(kind2, there, rows[k]) else if (behind in r2..WIDE - r2) all += Thing(kind2, behind, rows[k])
            }
        }
        // The gifts: spread evenly down the hill, each halfway between two rows and a step to a side of the way.
        for (g in 0 until hill.gifts) {
            val k = ((g + .5f) * (count - 1) / hill.gifts).toInt()
            val off = (.4f + rng.nextFloat() * 1.4f) * if (rng.nextBoolean()) 1 else -1
            all += Thing(GIFT, ((way[k] + way[k + 1]) / 2 + off).coerceIn(.8f, WIDE - .8f), rows[k] + hill.every / 2)
        }
        things = all.sortedBy { it.at }
    }

    /** Where the safe way is, this far down. */
    fun safe(at: Float): Float {
        val f = ((at - FIRST) / hill.every).coerceIn(0f, rows.size - 1f); val k = f.toInt().coerceAtMost(rows.size - 2)
        return way[k] + (way[k + 1] - way[k]) * (f - k)
    }
}

/** One ride down a hill. Nothing moves before `go`; after the finish the clock stands and the sled runs out. */
class Run(val which: Int = 0) {
    val hill = HILLS[which]
    val course = Course(hill)
    val things get() = course.things
    /** A gift that has been taken, or a thing the sled can no longer run into (it already has, or lay right behind one it has). */
    val gone = BooleanArray(things.size)
    var x = WIDE / 2; private set
    /** How fast the sled goes sideways and down the hill, in metres a second, and how far down it is. */
    var slide = 0f; private set
    var speed = 0f; private set
    var at = 0f; private set
    /** The ticks the ride has taken, which is its time. */
    var ticks = 0; private set
    var began = false; private set
    var done = false; private set
    /** The ticks the sled still lies where it ran into something. */
    var tumble = 0; private set
    var gifts = 0; private set
    var bumps = 0; private set
    /** Which thing the last tick was about (the gift taken, or what was run into). */
    var last = -1; private set
    private var aside = x
    private var next = 0

    fun go() { began = true }

    /**
     * Which side a careful rider would hold now, holding `held` (LEFT, RIGHT, 0 for neither): toward a gift that lies just ahead, else along the safe way.
     * A side once taken is held until the sled is where it should be, as a thumb does it. (The page that shows how to play rides by it.)
     */
    fun steer(held: Int = 0): Int {
        val gift = things.indices.firstOrNull { things[it].kind == GIFT && !gone[it] && things[it].at - at in -.3f..hill.every * .45f }
        val off = (if (gift != null) things[gift].x else course.safe(at + speed * .15f)) - x
        return if (held != 0 && off * held > .1f) held else if (off > .3f) RIGHT else if (off < -.3f) LEFT else 0
    }

    /** A tick with the sled held to a side (LEFT, RIGHT) or not at all (0). Says what happened: GOT, BUMPED, ARRIVED, added up. */
    fun tick(steer: Int): Int {
        if (!began) return 0
        val dt = 1f / TICKS
        if (done) { speed = max(0f, speed - BRAKE * dt); at += speed * dt; return 0 }
        ticks++
        // Lying in the snow: the sled is set down beside what it ran into.
        if (tumble > 0) { tumble--; x += (aside - x) * .12f; return 0 }
        speed = min(hill.top, speed + ACC * dt)
        slide += (steer.coerceIn(LEFT, RIGHT) * SIDE - slide) * GRIP
        x += slide * dt
        if (x < HALF) { x = HALF; slide = 0f } else if (x > WIDE - HALF) { x = WIDE - HALF; slide = 0f }
        at += speed * dt
        var did = 0
        while (next < things.size && things[next].at < at - 3f) next++
        var i = next
        while (i < things.size && things[i].at < at + 3f) {
            val t = things[i]; val dx = t.x - x; val dy = t.at - at; val reach = t.r + HALF
            if (!gone[i] && dx * dx + dy * dy < reach * reach) {
                last = i
                if (t.kind == GIFT) { gone[i] = true; gifts++; did = did or GOT } else { bump(t); did = did or BUMPED; break }
            }
            i++
        }
        if (at >= hill.length) { done = true; slide = 0f; did = did or ARRIVED }
        return did
    }

    private fun bump(t: Thing) {
        bumps++; tumble = TUMBLE; speed = 0f; slide = 0f
        // Set down on the side it came from, or on the other one if the bank is in the way; nothing this near can be run into again.
        val to = if (x >= t.x) 1 else -1; val off = t.r + HALF + .1f
        aside = if (t.x + to * off in HALF..WIDE - HALF) t.x + to * off else t.x - to * off
        for (i in things.indices) if (things[i].kind != GIFT && abs(things[i].at - at) < 3f) gone[i] = true
    }
}

/** A time as it is written: seconds and tenths. */
fun seconds(ticks: Int) = (ticks * 10 / TICKS).let { "${it / 10}.${it % 10}" }

/** What is remembered between rides: for each hill the fastest ride, in ticks (0 for none yet), and the most gifts brought down. */
class Best(saved: String = "") {
    val fastest = IntArray(HILLS.size)
    val most = IntArray(HILLS.size)

    init {
        val p = saved.split(";").map { it.toIntOrNull() }
        if (p.size == 1 + 2 * HILLS.size && p[0] == 1 && p.all { it != null && it >= 0 }) {
            val f = IntArray(HILLS.size) { p[1 + 2 * it]!! }; val m = IntArray(HILLS.size) { p[2 + 2 * it]!! }
            // (No ride is faster than the hill at full speed all the way, and none brings more gifts than there are; no gifts without a ride.)
            if (HILLS.indices.all { (f[it] == 0 && m[it] == 0) || (f[it] >= HILLS[it].length / HILLS[it].top * TICKS && m[it] <= HILLS[it].gifts) }) { f.copyInto(fastest); m.copyInto(most) }
        }
    }

    /** Writes a finished ride down. Says whether it beat a time that was there. */
    fun note(hill: Int, ticks: Int, gifts: Int): Boolean {
        val had = fastest[hill]; if (had == 0 || ticks < had) fastest[hill] = ticks
        if (gifts > most[hill]) most[hill] = gifts
        return had != 0 && ticks < had
    }

    /** Forgets every ride. */
    fun wipe() { fastest.fill(0); most.fill(0) }

    val log get() = "1;" + HILLS.indices.joinToString(";") { "${fastest[it]};${most[it]}" }
}

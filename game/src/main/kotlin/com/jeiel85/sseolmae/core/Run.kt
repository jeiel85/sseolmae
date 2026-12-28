package com.jeiel85.sseolmae.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

enum class Phase { /** The first moments: standing at the top. */ READY, SLIDE, /** In a hut between two slopes. */ HUT, LOST }

/** Somebody in the train: who, how large (0 to 2). */
class Rider(val id: Int, val pal: Pal, var size: Int) { /** How far behind the first sled, in metres; moves up when there is room. */ var back = 0f }

/** What happened, for whoever shows it. */
sealed class Event {
    class Coin(val t: Thing) : Event()
    class Joined(val r: Rider, val x: Float, val z: Float, val double: Boolean) : Event()
    class Merged(val r: Rider, val gone: List<Rider>) : Event()
    class Brush(val t: Thing, val row: Int) : Event()
    /** Something was smashed (by high spirits, a wrestler, a crash landing, or because it is a snowman). */
    class Smash(val t: Thing) : Event()
    /** Hit something hard; `held`: a bear or a helmet took it. */
    class Crash(val t: Thing, val held: Boolean) : Event()
    class Jump(val x: Float, val z: Float) : Event()
    class Land(val x: Float, val z: Float, val hard: Boolean) : Event()
    class Eaten(val r: Rider) : Event()
    object Full : Event()
    class Boost(val long: Float) : Event()
    class Hut(val slope: Int, val gain: Int, val people: Int) : Event()
    object Lost : Event()
}

/** A run down the mountain: the first sled is steered, everybody else follows in its track, the avalanche comes behind. */
class Run(val seed: Int, private val gear: IntArray = IntArray(Gear.entries.size), sled: Sled = Sled.SACK, val tricks: IntArray = IntArray(Trick.entries.size)) {
    private var dice = Random(seed + 1)
    /** Whom one may meet in this run: five of eight, so that three of a kind come together. */
    val pals = Pal.entries.shuffled(Random(seed + 2)).take(5)
    var slope = Slope(seed, pals); private set
    var phase = Phase.READY; private set
    /** What is special about this slope, and about the one that is `n`. Thrown by itself for each, so that it is the same however one gets there; never the same twice in a row. */
    var twist = Twist.PLAIN; private set
    fun twist(n: Int): Twist = thrown(n).takeIf { it == Twist.PLAIN || it != thrown(n - 1) } ?: Twist.PLAIN
    private fun thrown(n: Int) = if (n < Rules.TWISTS) Twist.PLAIN else Random(seed * 61 + n).nextInt(10).let { if (it < 4) Twist.PLAIN else if (it < 6) Twist.COINS else if (it < 8) Twist.ANGRY else Twist.PARTY }
    var at = 1; private set(n) { field = n; twist = twist(n) }
    var x = 0f; private set
    var z = 2f; private set
    var vx = 0f; private set
    var v = 0f; private set
    /** How high it flies, and how fast upwards. */
    var up = 0f; private set
    var rise = 0f; private set
    /** How far behind the avalanche is. */
    var gap = 0f; private set
    var spirit = 0f; private set
    /** Seconds of high spirits left. */
    var boost = 0f; private set
    var coins = 0; private set
    var score = 0; private set
    /** Narrow misses in a row. */
    var brushes = 0; private set
    var bestTrain = 0; private set
    var smashed = 0; private set
    var picked = 0; private set
    val riders = ArrayList<Rider>()
    val events = ArrayList<Event>()
    val met = IntArray(Pal.entries.size)
    private var next = 1; private var push = 0f; private var dazed = 0f; private var ice = 0f; private var hold = 0f; private var guard = 0; private var muscle = 0f; private var helmet = false; private var ready = 1.6f; private var sat = 0f; private var part = 0f
    private var owed = 0f
    /** The track of the first sled: distance slid, x, z, height; newest last. */
    val track = ArrayDeque<FloatArray>()
    var slid = 0f; private set

    init { sled.trick?.let { tricks[it.ordinal]++ }; x = slope.middle(0f); open(); track += floatArrayOf(0f, x, z - 40f, 0f); slid = 40f; track += floatArrayOf(slid, x, z, 0f); repeat(gear[Gear.FRIEND.ordinal]) { join(pals[dice.nextInt(pals.size)], 0, x, z, false) }; events.clear() }
    operator fun get(t: Trick) = tricks[t.ordinal]
    /** How much of a kind there is in the train: 1 for a small one, 3 and 9 for larger ones. */
    fun power(p: Pal): Int { var n = 0; for (r in riders) if (r.pal == p) n += when (r.size) { 0 -> 1; 1 -> 3; else -> 9 }; return n }
    val people get() = riders.sumOf { Rules.worth(it.size) }
    val place get() = Rules.place(at)
    val lost get() = phase == Phase.LOST
    /** How far this slope still is, from 1 to 0. */
    val left get() = ((at * Rules.LONG - z) / Rules.LONG).coerceIn(0f, 1f)
    val start get() = Rules.AHEAD + 3f * this[Trick.COCOA] + 1.5f * gear[Gear.COCOA.ordinal] + if (at == 1) 5f else 0f
    val cruise get() = Rules.cruise(at) * (1 + .008f * min(9, power(Pal.DEER)))
    val slippery get() = ice > 0f
    private val reach get() = .45f + .55f * this[Trick.BELL] + .25f * gear[Gear.BELL.ordinal] + .18f * min(9, power(Pal.DOG)) + if (boost > 0f) 1.2f else 0f
    val long get() = 2.6f + .8f * this[Trick.ROCKET]

    private fun open() { gap = start; helmet = this[Trick.HELMET] > 0; guard = 0; slope.whistle = this[Trick.WHISTLE]; slope.upTo(z + 90f) }
    /** The sled heads for this place across the slope. */
    var aim = 0f
    fun spur() { if (phase == Phase.SLIDE && spirit >= 1f) { spirit = 0f; boost = long; events += Event.Boost(long) } }

    fun step(dt: Float) { owed += dt; var n = 0; while (owed >= DT && n++ < 60) { owed -= DT; tick() }; if (n >= 60) owed = 0f }
    private fun tick() {
        if (phase == Phase.READY) { ready -= DT; if (ready <= 0f) { phase = Phase.SLIDE; v = max(v, 9f) }; return }; if (phase != Phase.SLIDE) return
        // How fast: towards the usual speed; pushed by narrow misses and high spirits; held up by a crash and by deep snow.
        val m = slope.middle(z); val h = slope.half(z); val deep = max(0f, abs(x - m) - h); boost = max(0f, boost - DT); push = max(0f, push - DT * 2.2f); dazed = max(0f, dazed - DT); ice = max(0f, ice - DT)
        val penguin = if (ice > 0f) .05f * min(9, power(Pal.PENGUIN)) else 0f
        val want = cruise * (1 + (if (boost > 0f) .62f else 0f) + penguin) + push - min(5f, deep * 3f); v += (want - v) * DT * (if (dazed > 0f) .9f else if (boost > 0f) 5f else 2.4f)
        val sharp = 1 + .14f * this[Trick.EDGE]; val slip = ice > 0f && up <= 0f && boost <= 0f; val grip = if (slip) 1.5f + .8f * this[Trick.EDGE] + .5f * min(9, power(Pal.PENGUIN)) else if (up > 0f) 3f else 13f
        val side = (9.5f + .16f * v) * sharp; val wish = ((aim - x) * 7.5f).coerceIn(-side, side); vx += (wish - vx) * min(1f, DT * grip); x += vx * DT; val far = h + 1.2f; if (x < m - far) { x = m - far; vx = max(0f, vx) }; if (x > m + far) { x = m + far; vx = min(0f, vx) }
        val dz = v * DT; z += dz; slid += dz; score10 += dz; while (score10 >= 10f) { score10 -= 10f; score++ }
        if (up > 0f || rise > 0f) { rise -= 15f * DT; up += rise * DT; if (up <= 0f) { up = 0f; rise = 0f; land() } }
        if (slid - track.last()[0] > .12f) { track.addLast(floatArrayOf(slid, x, z, up)); while (track.size > 2 && slid - track[1][0] > 60f) track.removeFirst() }
        // Whoever is behind closes up.
        for ((i, r) in riders.withIndex()) { val b = Rules.APART * (i + 1) + riders.take(i).sumOf { it.size * .7 }.toFloat() + r.size * .5f; r.back += (b - r.back) * min(1f, DT * 5f) }
        meet(dz); if (phase != Phase.SLIDE) return; chase()
    }
    private var score10 = 0f

    private fun meet(dz: Float) {
        val near = reach
        for (t in slope.things) {
            if (t.gone) continue; val dy = t.z - z; if (dy > 14f) break0(t); if (dy > 60f) continue
            if (t.vx != 0f && dy < 34f) t.x += t.vx * DT * (if (dy < 34f) 1f else 0f)
            if (dy < -3f) continue; val dx = t.x - x; val s = t.sort
            when (s) {
                Sort.COIN -> { val d = abs(dx); if (abs(dy) < .8f + near * .6f && d < .55f + near && (abs(up - t.up) < 1.3f + near * .5f)) { t.gone = true; part += 1f + .10f * min(9, power(Pal.GOBLIN)); while (part >= 1f) { part -= 1f; coins += if (twist == Twist.COINS) 2 else 1 }; fill(.011f); events += Event.Coin(t) } }
                Sort.PAL -> if (abs(dy) < .9f && abs(dx) < s.r + .55f + near * .25f && up < s.high) { t.gone = true; join(t.pal!!, 0, t.x, t.z, false); if (this[Trick.TWINS] > 0 && dice.nextFloat() < .22f * this[Trick.TWINS]) join(t.pal, 0, t.x, t.z, true) }
                Sort.SNOWMAN -> if (abs(dy) < .8f && abs(dx) < s.r + .5f && up < s.high) { smash(t); val n = 1 + this[Trick.SHOVEL]; coins += n; score += 3 * n; fill(.055f + .02f * this[Trick.SHOVEL]) }
                Sort.RAMP -> if (abs(dy) < .6f && abs(dx) < s.r + .1f && up <= 0f) { t.gone = true; rise = 6.6f * (1 + .16f * this[Trick.SPRING]); up = .01f; events += Event.Jump(x, z) }
                Sort.ICE -> if (abs(dy) < 1.9f && abs(dx) < s.r && up <= 0f) ice = .12f
                Sort.HUT -> if (dy <= 0f) { hut(t); return }
                else -> { val wide = if (s == Sort.LOG) s.r else s.r * .82f; val deepZ = if (s == Sort.LOG) .45f else s.r * .7f + .25f
                    if (dy in -deepZ..deepZ && abs(dx) < wide + .34f && up < s.high) { if (boost > 0f) { smash(t); score += 5 } else if (muscle <= 0f && power(Pal.WRESTLER) > 0) { smash(t); score += 5; muscle = 16f / (.7f + .3f * min(9, power(Pal.WRESTLER))) } else crash(t) }
                    else if (dy < 0f && !t.brushed) { t.brushed = true; val by = abs(dx) - wide - .34f; if (by < .75f && up < s.high && dazed <= 0f && boost <= 0f && abs(t.x - slope.middle(t.z)) < slope.half(t.z) + 1f) { brushes++; push = min(8f, push + 1.5f + .45f * min(5, brushes) + .9f * this[Trick.WAX]); score += min(20, 2 * brushes); fill(.05f + .02f * min(5, brushes)); events += Event.Brush(t, brushes) } } }
            }
        }
        muscle = max(0f, muscle - DT); slope.drop(z - 34f); slope.upTo(z + 90f)
    }
    private fun break0(t: Thing) { t.brushed = false }
    private fun smash(t: Thing) { t.gone = true; smashed++; events += Event.Smash(t) }
    private fun fill(n: Float) { if (boost > 0f) return; val had = spirit; spirit = min(1f, spirit + n * (if (twist == Twist.PARTY) 2f else 1f) * (1 + .22f * this[Trick.DRUM] + .08f * gear[Gear.HORN.ordinal] + .05f * min(9, power(Pal.PIG)))); if (had < 1f && spirit >= 1f) events += Event.Full }
    private fun crash(t: Thing) {
        t.gone = true; brushes = 0
        if (helmet) { helmet = false; events += Event.Crash(t, true); return }
        if (guard < power(Pal.BEAR)) { guard++; events += Event.Crash(t, true); return }
        v *= .22f; push = 0f; dazed = .8f; vx *= -.3f; events += Event.Crash(t, false)
    }
    private fun land() { val hard = this[Trick.SPRING] > 0; push = min(8f, push + 2.4f); fill(.05f); events += Event.Land(x, z, hard); if (hard) for (t in slope.things) if (!t.gone && (t.sort.solid || t.sort == Sort.SNOWMAN) && t.z - z in -2f..(3f + 2.5f * this[Trick.SPRING]) && abs(t.x - x) < 1.4f + .8f * this[Trick.SPRING]) { smash(t); score += 5 } }

    private fun join(p: Pal, size: Int, px: Float, pz: Float, double: Boolean) {
        val r = Rider(next++, p, size); r.back = Rules.APART * (riders.size + 1.5f); riders += r; picked++; met[p.ordinal]++; score += 5; fill(.08f); events += Event.Joined(r, px, pz, double); merge(); bestTrain = max(bestTrain, people)
    }
    /** Three of a kind and size become one larger: at the place of the first of them. */
    private fun merge() {
        while (true) { val g = riders.filter { it.size < Rules.BIGGEST }.groupBy { it.pal to it.size }.values.firstOrNull { it.size >= Rules.MERGE } ?: return; val three = g.take(Rules.MERGE); val keep = three[0]; keep.size++; riders.removeAll(three.drop(1).toSet()); score += 20 * keep.size * keep.size; fill(.2f); push = min(8f, push + 3f); events += Event.Merged(keep, three.drop(1)) }
    }

    private fun chase() {
        hold = max(0f, hold - DT); val pace = Rules.cruise(at) + Rules.hunger(at) * (if (twist == Twist.ANGRY) Rules.ANGER else 1f) - if (hold > 0f) 7f else 0f; gap = min(Rules.FAR, gap + (v - pace) * DT)
        // It takes the last of the train first; whoever it takes holds it up for a moment.
        val last = riders.lastOrNull(); if (last != null && gap < last.back + .4f) { riders.removeAt(riders.size - 1); hold = .42f + .15f * this[Trick.ROPE] + .35f * last.size; gap += .6f; events += Event.Eaten(last) }
        if (gap <= .2f) { gap = 0f; phase = Phase.LOST; events += Event.Lost }
    }
    private fun hut(t: Thing) { t.gone = true; phase = Phase.HUT; val n = people; val gain = ((20 * at + 4 * n * (n + 1) / 2) * (1 + .10f * min(9, power(Pal.GRANNY))) * if (twist == Twist.ANGRY) 2 else 1).toInt(); score += gain; boost = 0f; events += Event.Hut(at, gain, n) }

    /** The run as it stands, as one line: what is left of it when the system closes the game. The slope is not in it, only what is needed to lay out the very same one: how far it goes, and what is gone from it. */
    val line: String get() = (listOf(1, seed, phase.ordinal, at, coins, score, brushes, bestTrain, smashed, picked, guard, if (helmet) 1 else 0) + listOf(x, z, vx, v, up, rise, gap, spirit, boost, push, dazed, ice, hold, muscle, part, slid, score10) + listOf(gear.joinToString(","), tricks.joinToString(","), met.joinToString(","),
        riders.joinToString("/") { "${it.pal.ordinal},${it.size},${it.back}" }, slope.marks.joinToString("/") { "${it.first},${it.second}" }, slope.things.filter { it.gone && it.z >= z - 34f }.joinToString(",") { "${it.id}" }, slope.things.filter { it.vx != 0f && !it.gone && it.z >= z - 34f }.joinToString("/") { "${it.id},${it.x}" },
        // (The track is only to be seen: one point for every third of a metre will do.)
        track.filterIndexed { i, _ -> i % 3 == 0 || i == track.size - 1 }.joinToString("/") { it.joinToString(",") })).joinToString(";")

    /** Three things that can still be learned. */
    fun offers(): List<Trick> = Trick.entries.filter { this[it] < it.most }.shuffled(dice).take(3)
    fun add(t: Trick) { if (this[t] < t.most) tricks[t.ordinal]++ }
    /** Out of the hut and on. */
    fun next() { if (phase != Phase.HUT) return; at++; phase = Phase.SLIDE; v = cruise * .7f; push = 3f; up = 0f; rise = 0f; dazed = 0f; open() }
    /** Dug out again, with a start and a burst of speed. */
    fun revive() { if (phase != Phase.LOST) return; phase = Phase.SLIDE; gap = Rules.MORE; v = cruise; boost = 1.8f; hold = 1f; events += Event.Boost(1.8f) }
    /** Begins at a later slope with some company (for pictures and tests). */
    fun skip(to: Int, company: Int = 0) { slope.upTo((to - 1) * Rules.LONG + 90f); at = to; z = (to - 1) * Rules.LONG + 6f; x = slope.middle(z); aim = x; track.clear(); track += floatArrayOf(slid - 40f, x, z - 40f, 0f); track += floatArrayOf(slid, x, z, 0f); slope.drop(z - 2f); repeat(company) { join(pals[dice.nextInt(pals.size)], 0, x, z, false) }; riders.forEachIndexed { i, r -> r.back = Rules.APART * (i + 1) }; events.clear(); open() }
    /** Where the train is so far behind the first sled: x, z, height. */
    fun behind(d: Float): Triple<Float, Float, Float> { val s = slid - d; var i = track.size - 1; while (i > 0 && track[i - 1][0] > s) i--; if (i == 0) return track[0].let { Triple(it[1], it[2], it[3]) }; val a = track[i - 1]; val b = track[i]; val t = ((s - a[0]) / max(.0001f, b[0] - a[0])).coerceIn(0f, 1f); return Triple(a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t, a[3] + (b[3] - a[3]) * t) }

    companion object {
        const val DT = 1f / 120
        /** The run that wrote this line; null where the line makes no sense. A train that was sliding stands still for a moment first. */
        fun read(line: String): Run? {
            val p = line.split(";"); if (p.size != 37 || p[0] != "1") return null
            fun numbers(l: List<String>): List<Int>? { return l.map { it.toIntOrNull() ?: return null } }
            fun decimals(l: List<String>): List<Float>? { return l.map { it.toFloatOrNull()?.takeIf { v -> v.isFinite() } ?: return null } }
            fun list(s: String) = numbers(if (s.isEmpty()) emptyList() else s.split(","))
            fun rows(s: String, wide: Int): List<List<Float>>? { return (if (s.isEmpty()) emptyList() else s.split("/")).map { t -> decimals(t.split(","))?.takeIf { it.size == wide } ?: return null } }
            val n = numbers(p.subList(1, 12)) ?: return null; val f = decimals(p.subList(12, 29)) ?: return null; val phase = Phase.entries.getOrNull(n[1]) ?: return null; if (n[2] !in 1..500 || n.drop(1).any { it < 0 } || n[10] > 1 || f.drop(4).any { it < 0f && it != f[5] } || f[7] > 1f || f[1] < 0f || f[1] > n[2] * Rules.LONG + 2f || f[1] < (n[2] - 1) * Rules.LONG - 2f) return null
            val gear = list(p[29]) ?: return null; val tricks = list(p[30]) ?: return null; val met = list(p[31]) ?: return null; if (gear.size != Gear.entries.size || Gear.entries.any { gear[it.ordinal] !in 0..it.most } || tricks.size != Trick.entries.size || Trick.entries.any { tricks[it.ordinal] !in 0..it.most + 1 } || met.size != Pal.entries.size || met.any { it < 0 }) return null
            val riders = rows(p[32], 3) ?: return null; val marks = rows(p[33], 2) ?: return null; val gone = list(p[34]) ?: return null; val balls = rows(p[35], 2) ?: return null; val track = rows(p[36], 4) ?: return null
            if (riders.size > 500 || riders.any { it[0].toInt() !in Pal.entries.indices || it[1].toInt() !in 0..Rules.BIGGEST } || marks.size > 99 || marks.any { it[0] > f[1] + 200f || it[1].toInt() !in 0..9 } || marks.zipWithNext().any { (a, b) -> b[0] < a[0] } || track.size !in 2..999 || track.zipWithNext().any { (a, b) -> b[0] <= a[0] }) return null
            val r = Run(n[0], gear.toIntArray(), Sled.SACK, IntArray(Trick.entries.size)); if (kotlin.math.abs(f[0] - r.slope.middle(f[1])) > r.slope.half(f[1]) + 2f) return null
            r.slope = Slope(n[0], r.pals).also { s -> s.again(marks.map { it[0] to it[1].toInt() }); s.upTo(f[1] + 90f); s.drop(f[1] - 34f); for (t in s.things) if (t.id in gone) t.gone = true; for (b in balls) s.things.find { it.id == b[0].toInt() }?.x = b[1] }
            // (Dice of its own from here on, the same every time this line is read.)
            r.dice = Random(line.hashCode()); tricks.forEachIndexed { i, v -> r.tricks[i] = v }; met.forEachIndexed { i, v -> r.met[i] = v }; r.phase = if (phase == Phase.SLIDE) Phase.READY else phase; r.ready = 1.2f
            r.at = n[2]; r.coins = n[3]; r.score = n[4]; r.brushes = n[5]; r.bestTrain = n[6]; r.smashed = n[7]; r.picked = n[8]; r.guard = n[9]; r.helmet = n[10] == 1
            r.x = f[0]; r.z = f[1]; r.vx = f[2]; r.v = f[3]; r.up = f[4]; r.rise = f[5]; r.gap = f[6]; r.spirit = f[7]; r.boost = f[8]; r.push = f[9]; r.dazed = f[10]; r.ice = f[11]; r.hold = f[12]; r.muscle = f[13]; r.part = f[14]; r.slid = f[15]; r.score10 = f[16]; r.aim = r.x
            r.riders.clear(); for (q in riders) r.riders += Rider(r.next++, Pal.entries[q[0].toInt()], q[1].toInt()).also { it.back = q[2] }; r.track.clear(); for (t in track) r.track += t.toFloatArray(); r.events.clear(); return r
        }
    }
}

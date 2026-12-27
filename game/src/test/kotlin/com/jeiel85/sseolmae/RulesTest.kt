package com.jeiel85.sseolmae

import com.jeiel85.sseolmae.core.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class RulesTest {
    private fun with(vararg t: Trick) = IntArray(Trick.entries.size).also { a -> t.forEach { a[it.ordinal]++ } }
    private fun Run.go(s: Float, steer: Boolean = true) { var t = 0f; while (t < s && phase != Phase.HUT && !lost) { if (steer) aim = slope.middle(z + 4f); step(1f / 60); t += 1f / 60 } }
    /** Takes everything off the slope but what the test puts there. */
    private fun Run.bare(far: Float = 400f) { slope.upTo(z + far); slope.things.removeAll { it.sort != Sort.HUT } }

    @Test fun `there is always a way through`() {
        for (seed in 1..60) { val s = Slope(seed, Pal.entries.take(5)); s.upTo(Rules.LONG * 9); val solid = s.things.filter { it.sort.solid && it.vx == 0f }
            // Row by row: which places across the slope can be reached without touching anything, sliding no faster sideways than a sled can.
            var open = (0..60).map { s.middle(0f) + (it - 30) * .25f }.toSet(); var z = 0f; while (z < Rules.LONG * 9) { z += .5f; val m = s.middle(z); val near = solid.filter { abs(it.z - z) < 1.2f }; open = (0..64).map { ((m + (it - 32) * .25f) * 4).let { q -> Math.round(q) / 4f } }.filter { x -> open.any { abs(it - x) <= .5f } && abs(x - m) < s.half(z) + .6f && near.none { t -> val wide = if (t.sort == Sort.LOG) t.sort.r else t.sort.r * .82f; val deep = if (t.sort == Sort.LOG) .45f else t.sort.r * .7f + .25f; abs(t.z - z) < deep && abs(t.x - x) < wide + .34f } }.toSet(); assertTrue("seed $seed at $z", open.isNotEmpty()) } }
    }
    private fun laid(seed: Int) = Slope(seed, Pal.entries.take(5)).also { it.upTo(900f) }.things.map { listOf(it.sort, it.x, it.z) }
    @Test fun `the same seed lays out the same slope`() { assertEquals(laid(5), laid(5)); assertNotEquals(laid(5), laid(6)) }
    @Test fun `somebody picked up follows in the track`() { val r = Run(3); r.bare(); r.go(2f); r.slope.things += Thing(9001, Sort.PAL, r.x, r.z + 5f, pal = Pal.PIG); r.go(3f); assertEquals(1, r.riders.size); val (x, z, _) = r.behind(r.riders[0].back); assertEquals(Rules.APART, r.riders[0].back, .1f); assertTrue(z < r.z && r.z - z < 1.6f); assertTrue(abs(x - r.x) < 1.5f) }
    @Test fun `three of a kind become one larger, nine one largest`() { val r = Run(3); r.bare(); r.go(2f); repeat(9) { r.slope.things += Thing(9001 + it, Sort.PAL, r.x, r.z + 3f, pal = Pal.DOG); r.go(.6f) }; assertEquals(listOf(2), r.riders.map { it.size }); assertEquals(15, r.people); assertEquals(9, r.power(Pal.DOG)); assertEquals(9, r.met[Pal.DOG.ordinal]) }
    @Test fun `a crash lets the avalanche come nearer, a helmet and a bear take one each`() {
        fun lost(t: IntArray, bear: Boolean): Float { val r = Run(3, tricks = t); r.bare(); if (bear) { r.go(2f); r.slope.things += Thing(8000, Sort.PAL, r.x, r.z + 3f, pal = Pal.BEAR); r.go(1f) } else r.go(3f); val g = r.gap; r.slope.things += Thing(9001, Sort.ROCK, r.x, r.z + 3f); r.aim = r.x; r.go(1.5f, false); assertTrue(r.events.any { it is Event.Crash }); return g - r.gap }
        assertTrue(lost(with(), false) > 4f); assertTrue(lost(with(Trick.HELMET), false) < 2.5f); assertTrue(lost(with(), true) < 2.5f)
    }
    @Test fun `a narrow miss gives speed and spirit`() { val r = Run(3); r.bare(); r.go(3f); val s = r.spirit; r.slope.things += Thing(9001, Sort.ROCK, r.x + Sort.ROCK.r * .82f + .34f + .3f, r.z + 4f); r.aim = r.x; r.go(.7f, false); assertTrue(r.events.any { it is Event.Brush }); assertTrue(r.spirit > s); assertTrue(r.v > r.cruise + .5f) }
    @Test fun `in high spirits everything breaks`() { val r = Run(3); r.bare(); r.go(2f); repeat(40) { r.slope.things += Thing(9001 + it, Sort.SNOWMAN, r.x, r.z + 2f); r.go(.3f) }; assertEquals(1f, r.spirit, 0f); r.spur(); val g = r.gap; r.slope.things += Thing(9900, Sort.TREE, r.x, r.z + 6f); r.aim = r.x; r.go(1f, false); assertTrue(r.events.any { it is Event.Smash && it.t.sort == Sort.TREE }); assertTrue(r.events.none { it is Event.Crash }); assertTrue(r.gap > g || r.gap == Rules.FAR) }
    @Test fun `a ramp carries over a log`() { val r = Run(3); r.bare(); r.go(3f); r.slope.things += Thing(9001, Sort.RAMP, r.x, r.z + 4f); r.slope.things += Thing(9002, Sort.LOG, r.x, r.z + 9f); r.aim = r.x; r.go(1.5f, false); assertTrue(r.events.any { it is Event.Jump }); assertTrue(r.events.any { it is Event.Land }); assertTrue(r.events.none { it is Event.Crash }) }
    @Test fun `the avalanche takes the last first, and at last the first sled`() { val r = Run(3); r.bare(); r.go(2f); for ((i, p) in listOf(Pal.PIG, Pal.DEER).withIndex()) { r.slope.things += Thing(9001 + i, Sort.PAL, r.x, r.z + 3f, pal = p); r.go(.6f) }; var n = 0; while (!r.lost && n++ < 60) { r.slope.things += Thing(9100 + n, Sort.ROCK, r.x, r.z + 1.5f); r.aim = r.x; r.go(.5f, false); if (r.phase == Phase.HUT) r.next() }; assertTrue(r.lost); val eaten = r.events.filterIsInstance<Event.Eaten>().map { it.r.pal }; assertEquals(listOf(Pal.DEER, Pal.PIG), eaten); assertEquals(0f, r.gap, 0f); r.revive(); assertEquals(Phase.SLIDE, r.phase); assertEquals(Rules.MORE, r.gap, 0f) }
    @Test fun `a slope ends at a hut, where something is learned`() { val r = Run(3); r.bare(); r.go(60f); assertEquals(Phase.HUT, r.phase); val o = r.offers(); assertEquals(3, o.toSet().size); r.add(o[0]); r.next(); assertEquals(2, r.at); assertEquals(Phase.SLIDE, r.phase); assertEquals(r.start, r.gap, 0f) }

    @Test fun `better players come farther`() {
        fun median(b: Bot, runs: Int): Int { var time = 0f; val all = (1..runs).map { Player(b, it).play(Run(it * 31), 30) }.sorted(); println("bal $b ${all.first()} ${all[runs / 4]} ${all[runs / 2]} ${all[runs * 3 / 4]} ${all.last()}"); return all[runs / 2] }
        val m = median(Bot.MASH, 40); val c = median(Bot.CASUAL, 40); val s = median(Bot.SKILLED, 24); assertTrue("$m $c $s", m in 0..1 && c in 2..6 && s in 8..20)
    }
}

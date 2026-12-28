package com.jeiel85.sseolmae

import com.jeiel85.sseolmae.core.*
import org.junit.Assert.*
import org.junit.Test

class SaveTest {
    private val full = "3;4870;7;9;314;1,0,2,1,0;1,1,0,0,0,0;1;41,12,8,0,17,3,0,22"
    @Test fun `what is written is read again`() { val s = Save(full); assertEquals(full, s.line); assertEquals(4870, s.best); assertEquals(7, s.slopes); assertEquals(314, s.coins); assertEquals(2, s[Gear.HORN]); assertEquals(Sled.BASIN, s.sled); assertTrue(s.has(Sled.BASIN)); assertEquals(41, s.met[Pal.DOG.ordinal]) }
    @Test fun `nonsense begins anew`() { val new = Save().line; for (l in listOf("", "3", "2;1;1;1;1", full.replace("3;4870", "3;-1"), full.replace("1,0,2,1,0", "9,0,2,1,0"), full.replace(";1;41", ";2;41"), full.replace("1,1,0,0,0,0", "0,1,0,0,0,0"), full.dropLast(3), "$full;1")) assertEquals(l, new, Save(l).line) }
    @Test fun `gear is bought step by step`() { val s = Save(); assertFalse(s.buy(Gear.COCOA)); s.earn(1000); assertTrue(s.buy(Gear.COCOA)); assertEquals(1000 - Gear.COCOA.cost(0), s.coins); assertTrue(s.buy(Gear.COCOA)); assertTrue(s.buy(Gear.COCOA)); assertFalse(s.buy(Gear.COCOA)); assertEquals(3, s[Gear.COCOA]) }
    @Test fun `a sled is bought once and used`() { val s = Save(); s.use(Sled.BATH); assertEquals(Sled.SACK, s.sled); s.earn(600); assertTrue(s.buy(Sled.BATH)); assertEquals(Sled.BATH, s.sled); assertEquals(0, s.coins); assertFalse(s.buy(Sled.BATH)); s.use(Sled.SACK); assertEquals(Sled.SACK, s.sled) }
    @Test fun `only more is a record`() { val s = Save(); assertFalse(s.note(100, 2)); assertFalse(s.note(100, 1)); assertTrue(s.note(101, 1)); assertEquals(101, s.best); assertEquals(2, s.slopes); assertEquals(3, s.runs) }
    @Test fun `wiping forgets all`() { val s = Save(full); s.wipe(); assertEquals(Save().line, s.line) }
    @Test fun `gear and sled count in a run`() { val g = IntArray(Gear.entries.size); g[Gear.FRIEND.ordinal] = 2; g[Gear.COCOA.ordinal] = 2; val r = Run(5, g, Sled.BATH); assertEquals(2, r.riders.size); assertEquals(1, r[Trick.HELMET]); assertEquals(Run(5).gap + 3f, r.gap, 0f); assertTrue(r.events.isEmpty()) }
    @Test fun `ads leave room between them`() { val b = Breaks(2, 1000); assertFalse(b.due(5000)); b.finished(); assertFalse(b.due(5000)); b.finished(); assertTrue(b.due(5000)); b.shown(5000); b.finished(); b.finished(); assertFalse(b.due(5500)); assertTrue(b.due(6001)) }

    /** What lies on the slope around the train and before it. */
    private fun Run.lies() = slope.things.filter { it.z >= z - 34f && it.z < z + 90f }.map { listOf(it.id, it.sort, it.x, it.z, it.look, it.pal, it.up, it.gone) }

    @Test fun `a run goes on just as it stood`() {
        var huts = 0; var lost = 0; var trains = 0
        for (seed in 1..10) {
            val r = Run(seed, IntArray(Gear.entries.size) { minOf(seed % 3, Gear.entries[it].most) }, Sled.entries[seed % Sled.entries.size]); val who = Player(if (seed % 5 == 0) Bot.MASH else if (seed % 3 == 0) Bot.CASUAL else Bot.SKILLED, seed); var n = 0
            fun same(): Run {
                val q = Run.read(r.line)!!; assertEquals(if (r.phase == Phase.SLIDE) Phase.READY else r.phase, q.phase); assertEquals(r.people, q.people); assertEquals(r.gap, q.gap, 0f); assertEquals(r.cruise, q.cruise, 0f); for (t in Trick.entries) assertEquals(r[t], q[t]); for (p in Pal.entries) assertEquals(r.power(p), q.power(p))
                // The very same slope: every tree, coin and snowman that is still there, also what comes after it.
                assertEquals(r.lies(), q.lies())
                assertEquals(r.line.split(";").filterIndexed { i, _ -> i != 2 && i != 36 }, q.line.split(";").filterIndexed { i, _ -> i != 2 && i != 36 }); val (x, z) = r.behind(10f); val (a, b) = q.behind(10f); assertEquals(x, a, .3f); assertEquals(z, b, .3f)
                assertEquals("the same dice every time", q.offers(), Run.read(r.line)!!.offers()); return Run.read(r.line)!!
            }
            while (!r.lost && r.at < 7 && n++ < 60_000) { if (r.phase == Phase.HUT) { huts++; same(); r.offers().firstOrNull()?.let(r::add); val q = same(); r.next(); q.next(); assertEquals(r.at, q.at); assertEquals(r.lies(), q.lies()) }; who.step(r, 1f / 60); r.step(1f / 60); r.events.clear(); if (n % 300 == 0) { if (r.people > 0) trains++; same() } }
            if (r.lost) { lost++; val q = same(); q.revive(); assertEquals(Phase.SLIDE, q.phase); assertEquals(Rules.MORE, q.gap, 0f) }
            // Standing for a moment does not let the avalanche come nearer, nor slow the train down.
            val q = Run.read(r.line)!!; if (q.phase == Phase.READY) { val v = q.v; val gap = q.gap; q.step(.4f); assertEquals(gap, q.gap, 0f); while (q.phase == Phase.READY) q.step(1f / 60); assertTrue(q.v >= v - 1f) }
        }
        assertTrue("huts $huts", huts > 10); assertTrue("lost $lost", lost > 1); assertTrue("trains $trains", trains > 5)
    }
    @Test fun `a line of a run that makes no sense is not believed`() {
        val good = Run(7).also { it.step(.5f); repeat(400) { _ -> it.step(1f / 60) } }.line; assertNotNull(Run.read(good)); val p = good.split(";")
        fun with(i: Int, v: String) = p.toMutableList().also { it[i] = v }.joinToString(";")
        for (bad in listOf("", "x", "$good;1", with(0, "2"), with(2, "9"), with(3, "0"), with(3, "5"), with(4, "-1"), with(11, "2"), with(12, "99"), with(12, "NaN"), with(13, "-3"), with(13, "9999"), with(18, "-1"), with(19, "2"), with(29, "0,0"), with(29, p[29].replaceFirst("0", "99")), with(30, p[30] + ",0"), with(31, "1"), with(32, "99,0,1"), with(32, "1,7,1"), with(33, "50,1/20,2"), with(33, "9999,1"), with(36, ""), with(36, "1,2,3,4"))) assertNull(bad.take(200), Run.read(bad))
    }
}

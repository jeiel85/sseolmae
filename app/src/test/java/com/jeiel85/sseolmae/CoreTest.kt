package com.jeiel85.sseolmae

import com.jeiel85.sseolmae.core.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class CoreTest {
    /** Rides to the finish, steered by `steer` (which sees the ride). Gives the flags of every tick that had any. */
    private fun ride(run: Run, steer: (Run) -> Int): List<Int> {
        run.go(); val did = ArrayList<Int>(); var n = 0
        while (!run.done) { val d = run.tick(steer(run)); if (d != 0) did += d; n++; assertTrue("the ride ends", n < 200 * TICKS) }
        return did
    }
    /** Holds toward a place across the slope, with a little slack so as not to waver. */
    private fun toward(run: Run, x: Float) = if (x - run.x > .15f) RIGHT else if (run.x - x > .15f) LEFT else 0
    /** Keeps to the safe way, looking a little ahead. */
    private val careful = { run: Run -> toward(run, run.course.safe(run.at + run.speed * .15f)) }
    /** Leaves the safe way for a gift that lies just ahead. */
    private val greedy = { run: Run ->
        val gift = run.things.indices.firstOrNull { run.things[it].kind == GIFT && !run.gone[it] && run.things[it].at - run.at in -.3f..run.hill.every * .45f }
        if (gift != null) toward(run, run.things[gift].x) else careful(run)
    }

    @Test fun `a hill is laid the same every time, in order, inside its banks`() {
        for (hill in HILLS) {
            val a = Course(hill); val b = Course(hill)
            assertEquals(a.things.map { Triple(it.kind, it.x, it.at) }, b.things.map { Triple(it.kind, it.x, it.at) })
            assertEquals(a.things.map { it.at }.sorted(), a.things.map { it.at })
            assertEquals(hill.gifts, a.things.count { it.kind == GIFT })
            for (t in a.things) {
                assertTrue("${hill.name}: inside the banks: ${t.x}", t.x >= t.r - 1e-3f && t.x <= WIDE - t.r + 1e-3f)
                assertTrue("${hill.name}: between the bare start and the bare end: ${t.at}", t.at >= FIRST && t.at <= hill.length - BARE)
            }
            // Every row has something in it, and some have two; two in a row do not stand in each other.
            val perRow = a.rows.map { d -> a.things.filter { it.kind != GIFT && it.at == d } }
            assertTrue("${hill.name}: no empty row", perRow.all { it.isNotEmpty() })
            assertTrue("${hill.name}: rows of two", perRow.count { it.size == 2 } >= perRow.size / hill.two / 2)
            for (row in perRow) if (row.size == 2) assertTrue(abs(row[0].x - row[1].x) >= row[0].r + row[1].r + .3f - 1e-3f)
            assertEquals(a.things.count { it.kind != GIFT }, perRow.sumOf { it.size })
        }
        // The hills are not each other.
        assertNotEquals(Course(HILLS[0]).way.take(5), Course(HILLS[1]).way.take(5))
    }

    @Test fun `the safe way keeps clear of everything but gifts, and asks for no more than a sled can slide`() {
        for (hill in HILLS) {
            val c = Course(hill); val reach = SIDE * hill.every / hill.top * REACH
            for (k in c.way.indices) {
                assertTrue(c.way[k] in 2f..WIDE - 2f)
                if (k > 0) assertTrue("${hill.name}: row $k is within reach", abs(c.way[k] - c.way[k - 1]) <= reach + 1e-3f)
                assertEquals(c.way[k], c.safe(c.rows[k]), 1e-3f)
            }
            for (t in c.things) if (t.kind != GIFT) assertTrue("${hill.name}: ${t.at} is clear", abs(t.x - c.safe(t.at)) >= t.r + HALF + CLEAR - 1e-3f)
            // Every gift is a step off the way, and no further than a sled can go for it and come back.
            for (t in c.things) if (t.kind == GIFT) assertTrue("${hill.name}: the gift at ${t.at} is near the way", abs(t.x - c.safe(t.at)) <= 1.8f + 1e-3f)
        }
    }

    @Test fun `nothing moves before the start, and a sled let go runs straight and gets no faster than the hill`() {
        val run = Run(0); repeat(200) { assertEquals(0, run.tick(RIGHT)) }
        assertEquals(0f, run.at, 0f); assertEquals(WIDE / 2, run.x, 0f); assertEquals(0, run.ticks); assertFalse(run.began)
        run.go(); var before = 0f
        // (The first row is 16 m down: until then nothing is in the way.)
        while (run.at < 12f) { run.tick(0); assertTrue(run.speed > before || run.speed == run.hill.top); before = run.speed; assertEquals(WIDE / 2, run.x, 0f) }
        assertEquals(run.hill.top, run.speed, 0f)
        // From standing to full speed takes top / ACC seconds.
        val fresh = Run(2); fresh.go(); var n = 0; while (fresh.speed < fresh.hill.top) { fresh.tick(0); n++ }
        assertEquals(fresh.hill.top / ACC * TICKS, n.toFloat(), 2f)
    }

    @Test fun `holding to a side slides the sled there, the bank stops it, and let go it comes to rest`() {
        val run = Run(0); run.go(); run.tick(LEFT); assertTrue(run.slide < 0f && run.slide > -SIDE * .2f)
        repeat(30) { run.tick(LEFT) }; assertTrue("nearly at full slide: ${run.slide}", run.slide < -SIDE * .95f && run.slide >= -SIDE)
        val there = run.x; assertTrue(there < WIDE / 2 - 1.5f)
        repeat(8) { run.tick(0) }; assertTrue("the slide dies away: ${run.slide}", abs(run.slide) < SIDE * .35f); assertTrue(run.x < there)
        // (Still above the first row.) A second on it has come to rest: it slides no more and stays where it is.
        repeat(60) { run.tick(0) }; assertTrue(abs(run.slide) < .001f); val rest = run.x; repeat(10) { run.tick(0) }; assertEquals(rest, run.x, .0005f); assertTrue(run.at < FIRST - 2f)
        // The other way, as far as it goes: the bank holds the sled, however long it is held.
        val other = Run(0); other.go(); repeat(60) { other.tick(RIGHT) }
        assertEquals(WIDE - HALF, other.x, 0f); assertEquals(0f, other.slide, 0f)
        // More than a side is not more.
        val a = Run(0); val b = Run(0); a.go(); b.go(); repeat(20) { a.tick(RIGHT); b.tick(7) }; assertEquals(a.x, b.x, 0f)
    }

    @Test fun `a sled kept to the safe way never falls and is down in the time full speed allows`() {
        for (i in HILLS.indices) {
            val run = Run(i); val did = ride(run, careful); val hill = run.hill
            assertEquals("${hill.name}: no falls", 0, run.bumps); assertTrue(did.none { it and BUMPED != 0 })
            assertEquals(ARRIVED, did.last() and ARRIVED); assertEquals(1, did.count { it and ARRIVED != 0 })
            // Full speed all the way but for the start, where half of top / ACC seconds is lost.
            val least = hill.length / hill.top * TICKS; assertTrue("${hill.name}: ${run.ticks} ticks", run.ticks >= least && run.ticks <= least + hill.top / ACC * TICKS / 2 + 3)
        }
    }

    @Test fun `a sled left to itself runs into things, loses time on each, and still gets down`() {
        for (i in HILLS.indices) {
            val still = Run(i); val did = ride(still) { 0 }; val kept = Run(i); ride(kept, careful)
            assertTrue("${still.hill.name}: falls", still.bumps >= 3); assertEquals(still.bumps, did.count { it and BUMPED != 0 })
            assertTrue(still.bumps <= still.things.count { it.kind != GIFT })
            // Each fall costs the time lying there and more for getting back to speed.
            assertTrue("${still.hill.name}: ${still.ticks} against ${kept.ticks}", still.ticks >= kept.ticks + still.bumps * TUMBLE)
            assertTrue(still.done)
        }
    }

    @Test fun `running into something stops the sled, sets it down beside the thing, and the thing lets it by`() {
        // The first row of the first hill has a thing; the sled is held toward it from the start.
        val run = Run(0); val first = run.things.indexOfFirst { it.kind != GIFT }; val t = run.things[first]; run.go(); var did = 0
        while (did and BUMPED == 0) { did = run.tick(toward(run, t.x)); assertTrue(run.at < t.at + 1f) }
        assertEquals(first, run.last); assertEquals(1, run.bumps); assertEquals(0f, run.speed, 0f); assertEquals(0f, run.slide, 0f); assertEquals(TUMBLE, run.tumble)
        // It was run into from in front, not from behind, and at its foot.
        assertTrue(run.at < t.at && t.at - run.at < t.r + HALF)
        val where = run.at; val time = run.ticks
        repeat(TUMBLE) { assertEquals(0, run.tick(RIGHT)); assertEquals(where, run.at, 0f) }
        assertEquals(time + TUMBLE, run.ticks); assertEquals(0, run.tumble)
        assertTrue("beside it: ${run.x} by ${t.x}", abs(run.x - t.x) >= t.r + HALF - .05f); assertTrue(run.x in HALF..WIDE - HALF)
        // Held straight at it again, it goes by: the same thing is not run into twice.
        while (run.at < t.at + 3f) assertEquals(0, run.tick(toward(run, t.x)) and BUMPED)
        assertEquals(1, run.bumps); assertTrue(run.gone[first])
    }

    @Test fun `a gift is taken by going over it, once, and a sled that goes for them brings most of them down`() {
        val run = Run(0); val first = run.things.indexOfFirst { it.kind == GIFT }; val g = run.things[first]; run.go(); var got = 0; var falls = 0
        // Kept to the safe way until the row before the gift is passed, then held toward the gift.
        while (run.at < g.at + 2f) { val d = run.tick(if (run.at > g.at - run.hill.every / 2 + 1f) toward(run, g.x) else careful(run)); if (d and GOT != 0) got++; if (d and BUMPED != 0) falls++ }
        assertEquals(0, falls); assertEquals(1, got); assertEquals(1, run.gifts); assertTrue(run.gone[first]); assertEquals(first, run.last)
        for (i in HILLS.indices) {
            val plain = Run(i); ride(plain, careful); val keen = Run(i); val did = ride(keen, greedy)
            assertEquals(keen.gifts, did.count { it and GOT != 0 }); assertEquals(keen.gifts, keen.things.indices.count { keen.things[it].kind == GIFT && keen.gone[it] })
            // Going for them brings more than keeping to the way does, and more than half of all there are.
            assertTrue("${keen.hill.name}: ${keen.gifts} against ${plain.gifts} of ${keen.hill.gifts}", keen.gifts > plain.gifts && keen.gifts * 2 > keen.hill.gifts)
            assertTrue(keen.gifts <= keen.hill.gifts)
        }
    }

    @Test fun `past the finish the clock stands and the sled runs out`() {
        val run = Run(0); ride(run, careful); val time = run.ticks; val line = run.at; val x = run.x
        assertTrue(line >= run.hill.length && line < run.hill.length + 1f); assertTrue(run.speed > 0f)
        var before = run.speed; var n = 0
        while (run.speed > 0f) { assertEquals(0, run.tick(LEFT)); assertTrue(run.speed < before); before = run.speed; n++ }
        assertEquals(time, run.ticks); assertEquals(x, run.x, 0f)
        // It stops after top / BRAKE seconds, top² / 2 BRAKE metres on.
        assertEquals(run.hill.top / BRAKE * TICKS, n.toFloat(), 2f); assertEquals(run.hill.top * run.hill.top / (2 * BRAKE), run.at - line, .3f)
        val stood = run.at; repeat(30) { run.tick(RIGHT) }; assertEquals(stood, run.at, 0f)
    }

    @Test fun `the fastest ride and the most gifts of each hill are kept, and a wrong save is not read`() {
        val best = Best(); assertEquals("1;0;0;0;0;0;0", best.log)
        assertFalse("a first ride beats nothing", best.note(1, 3300, 4)); assertEquals(3300, best.fastest[1]); assertEquals(4, best.most[1])
        assertFalse(best.note(1, 3400, 9)); assertEquals(3300, best.fastest[1]); assertEquals(9, best.most[1])
        assertTrue(best.note(1, 3200, 2)); assertEquals(3200, best.fastest[1]); assertEquals(9, best.most[1])
        assertFalse("as fast is not faster", best.note(1, 3200, 9))
        assertEquals(0, best.fastest[0]); assertEquals(0, best.fastest[2])
        assertEquals("1;0;0;3200;9;0;0", best.log)
        val again = Best(best.log); assertEquals(best.log, again.log)
        // Wrong: another version, too few or too many numbers, a letter, less than nothing, faster than the hill, more gifts than there are, gifts without a ride.
        for (wrong in listOf("", "2;0;0;3200;9;0;0", "1;0;0;3200;9;0", "1;0;0;3200;9;0;0;0", "1;0;0;x;9;0;0", "1;0;0;-3200;9;0;0", "1;0;0;2999;9;0;0", "1;0;0;3200;13;0;0", "1;0;4;3200;9;0;0"))
            assertEquals(wrong, "1;0;0;0;0;0;0", Best(wrong).log)
        // (500 m at 10 m/s is 3000 ticks: exactly that is still read.)
        assertEquals("1;0;0;3000;12;0;0", Best("1;0;0;3000;12;0;0").log)
        assertEquals("0.0", seconds(0)); assertEquals("0.9", seconds(59)); assertEquals("1.0", seconds(60)); assertEquals("53.3", seconds(3200)); assertEquals("100.1", seconds(6006))
    }

    @Test fun `a full-screen ad comes only after two games, and not again for a while`() {
        val b = Breaks(first = 2, apart = 150)
        assertFalse("not when the game is opened", b.due(0)); b.finished(); assertFalse("not after the first game", b.due(60))
        b.finished(); assertTrue("after the second", b.due(120)); assertTrue("asking does not use it up", b.due(121))
        b.shown(121); assertFalse(b.due(122)); b.finished(); assertFalse("not sooner than two and a half minutes after the last", b.due(270)); assertTrue(b.due(271))
        b.shown(271); assertFalse(b.due(300)); assertTrue(b.due(500))
        assertTrue("games count, not asking", Breaks(1, 0).also { it.finished() }.due(0)); assertFalse(Breaks(1, 0).due(999))
    }

    @Test fun `the record can be wiped, and a ride after it beats nothing`() {
        val best = Best("1;2420;6;3312;9;4800;11"); best.wipe(); assertEquals("1;0;0;0;0;0;0", best.log); assertEquals(best.log, Best(best.log).log)
        assertFalse(best.note(0, 2900, 1)); assertEquals("1;2900;1;0;0;0;0", best.log)
    }

    @Test fun `the rider that shows how to play never falls, brings gifts down, and holds a side as a thumb would`() {
        for (i in HILLS.indices) {
            val run = Run(i); var held = 0; var turns = 0; ride(run) { r -> r.steer(held).also { if (it != held) turns++; held = it } }
            assertEquals("${run.hill.name}: no falls", 0, run.bumps); assertTrue("${run.hill.name}: ${run.gifts} of ${run.hill.gifts} gifts", run.gifts * 2 > run.hill.gifts)
            // Slower than at full speed all the way it never is; and the side held changes less than four times a second, on average.
            assertTrue(run.ticks <= run.hill.length / run.hill.top * TICKS + run.hill.top / ACC * TICKS / 2 + 3); assertTrue("${run.hill.name}: $turns turns in ${seconds(run.ticks)} s", turns < 4 * run.ticks / TICKS)
        }
        // From the start it holds toward the safe way, or neither side if it is on it; and taken off to one side, the other.
        val r = Run(0); val to = r.course.safe(0f) - r.x; assertEquals(if (to > .3f) RIGHT else if (to < -.3f) LEFT else 0, r.steer())
        val wrong = if (to > 0) LEFT else RIGHT; r.go(); repeat(40) { r.tick(wrong) }; assertEquals(-wrong, r.steer()); assertEquals(-wrong, r.steer(wrong))
    }
}

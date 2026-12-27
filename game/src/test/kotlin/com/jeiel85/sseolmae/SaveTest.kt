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
}

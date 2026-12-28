package com.jeiel85.sseolmae.core

import kotlin.math.max
import kotlin.math.min

/** How a goal is counted: over all runs, anew in every run, or as the most there was at a time. */
enum class Tally { ALL, RUN, ONCE }

/** Things to try, the easy ones first. Later ones ask for what one would not do by oneself. */
enum class Goal(val sort: Tally, val need: Int, val pay: Int) {
    /** Friends picked up. */ PAL_5(Tally.ALL, 5, 20), COIN_30(Tally.ALL, 30, 20), /** Huts reached. */ HUT_1(Tally.RUN, 1, 20),
    SNOWMAN_10(Tally.ALL, 10, 25), JUMP_3(Tally.ALL, 3, 25), /** Three of a kind made into one. */ MERGE_1(Tally.ALL, 1, 25),
    /** High spirits. */ BOOST_2(Tally.ALL, 2, 30), HUT_2(Tally.RUN, 2, 30), /** Narrow misses in a row. */ BRUSH_3(Tally.ONCE, 3, 30),
    /** People in the train. */ PEOPLE_12(Tally.ONCE, 12, 40), /** Smashed in one burst of high spirits. */ SMASH_4(Tally.ONCE, 4, 40), COIN_200(Tally.RUN, 200, 40),
    HUT_3(Tally.RUN, 3, 50), /** Slopes without a crash and without losing anybody. */ CLEAN_1(Tally.ALL, 1, 50), /** People brought to a hut. */ CARRY_16(Tally.ONCE, 16, 50),
    /** Different friends in the train at once. */ KINDS_4(Tally.ONCE, 4, 60), BRUSH_7(Tally.ONCE, 7, 60), /** Slopes with something special about them. */ TWIST_2(Tally.ALL, 2, 60),
    BOOST_6(Tally.RUN, 6, 70), HUT_5(Tally.RUN, 5, 70), PEOPLE_20(Tally.ONCE, 20, 70), /** Grown twice. */ BIG_1(Tally.ALL, 1, 80),
    SMASH_8(Tally.ONCE, 8, 80), CLEAN_3(Tally.RUN, 3, 90), KINDS_5(Tally.ONCE, 5, 90), HUT_7(Tally.RUN, 7, 100),
    CARRY_30(Tally.ONCE, 30, 100), SCORE_8000(Tally.RUN, 8000, 120), BRUSH_12(Tally.ONCE, 12, 120), HUT_10(Tally.RUN, 10, 180)
}

/** Three goals at a time. What is done stays in its place until the next run begins (or `turn`). It is written as one line: `1;done (0 or 1),…;the open ones (-1: none left);how far each is (-1: no more in this run)`. */
class Goals(line: String = "") {
    private val done = IntArray(Goal.entries.size)
    private val open = IntArray(OPEN) { it }
    private val count = IntArray(OPEN)
    /** Done since this was last looked at. */
    val fresh = ArrayDeque<Goal>()

    init {
        val p = line.split(";")
        fun numbers(s: String, n: Int, within: IntRange) = s.split(",").map { it.toIntOrNull() ?: -9 }.takeIf { it.size == n && it.all { v -> v in within } }
        if (p.size == 4 && p[0] == "1") {
            val d = numbers(p[1], done.size, 0..1); val o = numbers(p[2], OPEN, -1 until done.size); val c = numbers(p[3], OPEN, -1..Int.MAX_VALUE)
            // (All or nothing: a line that makes no sense is not half believed.)
            if (d != null && o != null && c != null && o.filter { it >= 0 }.let { it.toSet().size == it.size }) { d.forEachIndexed { i, v -> done[i] = v }; o.forEachIndexed { i, v -> open[i] = v }; 
                // (What is asked for may have been more when this was written: one that is still open is never further than just before its end.)
                c.forEachIndexed { i, v -> count[i] = if (o[i] >= 0 && d[o[i]] == 0) min(v, Goal.entries[o[i]].need - 1) else v }; if (o.any { it < 0 }) turn() }
        }
    }
    val line get() = "1;${done.joinToString(",")};${open.joinToString(",")};${count.joinToString(",")}"
    operator fun get(slot: Int): Goal? = open[slot].takeIf { it >= 0 }?.let { Goal.entries[it] }
    /** How far the one in this place is; -1: no more in this run. */
    fun far(slot: Int) = count[slot]
    fun has(g: Goal) = done[g.ordinal] == 1
    val finished get() = done.sum()
    val all get() = finished == done.size

    private fun set(g: Goal, to: (Int) -> Int) {
        val i = open.indexOf(g.ordinal); if (i < 0 || has(g) || count[i] < 0) return
        count[i] = to(count[i]).coerceAtMost(g.need); if (count[i] >= g.need) { done[g.ordinal] = 1; fresh += g }
    }
    fun add(g: Goal, n: Int = 1) = set(g) { it + n }
    fun top(g: Goal, n: Int) = set(g) { max(it, n) }
    /** It cannot be done in this run any more. */
    fun fail(g: Goal) { val i = open.indexOf(g.ordinal); if (i >= 0 && !has(g)) count[i] = -1 }
    /** A run begins. */
    fun begin() { turn(); for (i in open.indices) if (this[i]?.sort == Tally.RUN) count[i] = 0 }
    /** The next ones take the place of those that are done. Says which places changed. */
    fun turn(): List<Int> = open.indices.filter { i -> open[i] < 0 || done[open[i]] == 1 }.filter { i -> val was = open[i]; open[i] = done.indices.firstOrNull { done[it] == 0 && it !in open } ?: -1; count[i] = 0; open[i] != was }
    /** Lets one be, without its coins. */
    fun skip(slot: Int) { val g = this[slot] ?: return; done[g.ordinal] = 1; turn() }
    fun wipe() { done.fill(0); count.fill(0); for (i in open.indices) open[i] = i; fresh.clear() }
    companion object { const val OPEN = 3 }
}

/** Looks on while a run goes on, and counts what the goals ask for. */
class Watch(private val goals: Goals, private val run: Run) {
    /** On this slope there was a crash, or somebody was lost. */
    private var spoilt = false
    private var smashed = 0
    fun see(e: Event) {
        when (e) {
            is Event.Coin -> { goals.add(Goal.COIN_30); goals.top(Goal.COIN_200, run.coins) }
            is Event.Joined -> { goals.add(Goal.PAL_5); train() }
            is Event.Merged -> { goals.add(Goal.MERGE_1); if (e.r.size == Rules.BIGGEST) goals.add(Goal.BIG_1); train() }
            is Event.Brush -> for (g in listOf(Goal.BRUSH_3, Goal.BRUSH_7, Goal.BRUSH_12)) goals.top(g, e.row)
            is Event.Smash -> { if (e.t.sort == Sort.SNOWMAN) goals.add(Goal.SNOWMAN_10); if (run.boost > 0f) { smashed++; goals.top(Goal.SMASH_4, smashed); goals.top(Goal.SMASH_8, smashed) } }
            is Event.Crash -> if (!e.held) spoilt = true
            is Event.Jump -> goals.add(Goal.JUMP_3)
            is Event.Eaten -> spoilt = true
            is Event.Boost -> { smashed = 0; goals.add(Goal.BOOST_2); goals.add(Goal.BOOST_6) }
            is Event.Hut -> {
                for (g in listOf(Goal.HUT_1, Goal.HUT_2, Goal.HUT_3, Goal.HUT_5, Goal.HUT_7, Goal.HUT_10)) goals.top(g, e.slope); goals.top(Goal.CARRY_16, e.people); goals.top(Goal.CARRY_30, e.people); goals.top(Goal.SCORE_8000, run.score)
                if (!spoilt) { goals.add(Goal.CLEAN_1); goals.add(Goal.CLEAN_3) }; spoilt = false; if (run.twist != Twist.PLAIN) goals.add(Goal.TWIST_2)
            }
            is Event.Lost -> goals.top(Goal.SCORE_8000, run.score)
            else -> Unit
        }
    }
    private fun train() { goals.top(Goal.PEOPLE_12, run.people); goals.top(Goal.PEOPLE_20, run.people); val kinds = run.riders.distinctBy { it.pal }.size; goals.top(Goal.KINDS_4, kinds); goals.top(Goal.KINDS_5, kinds) }
}

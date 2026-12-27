package com.jeiel85.sseolmae.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

/** Players by whom the game is measured (see RulesTest) and shown (see Desktop.kt). */
enum class Bot { /** Steers somewhere, now and then. */ MASH, /** Looks a little ahead and often misjudges. */ CASUAL, /** Sees far, and goes for what is worth it. */ SKILLED }

class Player(private val bot: Bot, seed: Int) {
    private val dice = Random(seed); private var wait = 0f; private var slip = 0f
    fun step(run: Run, dt: Float) {
        if (run.phase == Phase.SLIDE && run.spirit >= 1f && bot != Bot.MASH && (run.gap < 15f || bot == Bot.SKILLED && run.gap < 24f)) run.spur()
        wait -= dt; if (wait > 0f) return
        when (bot) {
            Bot.MASH -> { wait = .35f + dice.nextFloat() * .8f; run.aim = run.slope.middle(run.z + 6f) + (dice.nextFloat() * 2 - 1) * run.slope.half(run.z) }
            Bot.CASUAL -> { wait = .30f + dice.nextFloat() * .22f; slip = (dice.nextFloat() + dice.nextFloat() - 1) * 1.1f; if (dice.nextFloat() < .07f) { wait = .55f + dice.nextFloat() * .35f; run.aim = run.x + (dice.nextFloat() * 2 - 1) * 2.4f } else run.aim = best(run, 12f, 1.0f, .45f) + slip }
            Bot.SKILLED -> { wait = .07f; run.aim = best(run, 24f, 1.6f, .40f) }
        }
    }
    /** The place across the slope that promises most: no crash, then people, snowmen and coins. */
    private fun best(run: Run, sight: Float, greed: Float, room: Float): Float {
        var top = -1e9f; var where = run.x; val side = 10f; val m = run.slope.middle(run.z + 8f); val h = run.slope.half(run.z + 8f)
        for (k in -10..10) { val goal = run.x + k * .55f; if (abs(goal - m) > h + .3f) continue; var worth = -abs(k) * .05f - max(0f, abs(goal - m) - h + 1f) * 1.2f
            for (t in run.slope.things) { if (t.gone || t.z < run.z - .5f) continue; val d = t.z - run.z; if (d > sight) continue; val time = d / max(6f, run.v); val move = side * time; val at = if (abs(goal - run.x) <= move) goal else run.x + (if (goal > run.x) move else -move); val tx = t.x + t.vx * time; val dx = abs(tx - at); val near = 1 - d / (sight * 1.35f)
                when (t.sort) {
                    Sort.SNOWMAN -> if (dx < 1f) worth += 2.2f * near * greed; Sort.COIN -> if (dx < .8f) worth += .8f * near * greed; Sort.PAL -> if (dx < 1.1f) worth += 7f * near * greed; Sort.RAMP -> if (dx < 1.3f) worth += 2.5f * near * greed; Sort.ICE -> if (dx < 2.6f) worth -= 1.0f * near; Sort.HUT -> Unit
                    else -> { val wide = (if (t.sort == Sort.LOG) t.sort.r else t.sort.r * .82f) + .34f; if (dx < wide + room && run.up < t.sort.high) worth -= (if (dx < wide + .1f) 30f else 9f) * near } } }
            if (worth > top) { top = worth; where = goal } }
        return where
    }
    /** Plays a run to its end, learning whatever is offered first. Says how many slopes were done. */
    fun play(run: Run, most: Int = 40): Int { var n = 0; while (!run.lost && run.at <= most && n++ < 200_000) { if (run.phase == Phase.HUT) { run.offers().firstOrNull()?.let(run::add); run.next() }; step(run, 1f / 60); run.step(1f / 60); run.events.clear() }; return run.at - 1 }
}

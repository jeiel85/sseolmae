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
    fun play(run: Run, most: Int = 40, see: (Event) -> Unit = {}): Int { var n = 0; while (!run.lost && run.at <= most && n++ < 200_000) { if (run.phase == Phase.HUT) { run.offers().firstOrNull()?.let(run::add); run.next() }; step(run, 1f / 60); run.step(1f / 60); run.events.forEach(see); run.events.clear() }; return run.at - 1 }
}

/** One who plays run after run and tries for the goals. `then` is told after each: the run, the goals and the minutes gone by. */
fun career(bot: Bot, seed: Int, runs: Int, then: (Int, Goals, Double) -> Unit) { val goals = Goals(); val save = Save(); var t = 0.0; repeat(runs) { t += one(bot, seed * 1009 + it, goals, save) / 60; goals.fresh.clear(); then(it, goals, t) } }
/** How many are done after each run, the minutes, and for how many runs each goal stood open. */
fun pace(runs: Int, who: Int = 5, bots: List<Pair<Bot, Int>> = listOf(Bot.MASH to runs, Bot.CASUAL to runs, Bot.SKILLED to runs / 4)) {
    for ((bot, many) in bots) {
        val done = Array(many) { IntArray(who) }; val min = DoubleArray(many); val open = IntArray(Goal.entries.size)
        (0 until who).toList().parallelStream().forEach { w -> val seen = IntArray(Goal.entries.size); career(bot, w + 1, many) { n, g, t -> done[n][w] = g.finished; synchronized(min) { min[n] += t / who }; for (i in 0 until Goals.OPEN) g[i]?.let { seen[it.ordinal]++ } }; synchronized(open) { seen.forEachIndexed { i, v -> open[i] += v } } }
        println("$bot, goals done after a run: " + done.indices.filter { it < 5 || it % 5 == 4 }.joinToString("  ") { "${it + 1}: ${done[it].sorted()[who / 2]} (%.0f min)".format(min[it]) }); println("   runs each stood open: " + Goal.entries.joinToString(" ") { "$it %.1f".format(open[it.ordinal].toFloat() / who) })
    }
}
/** One run of a bot that also tries for the goals; about how many seconds a person takes for it. */
private fun one(bot: Bot, seed: Int, goals: Goals, save: Save): Double { goals.begin(); val run = Run(seed); val watch = Watch(goals, run); var t = 12.0; val won = Player(bot, seed).play(run, 14) { if (it is Event.Hut) t += 6; watch.see(it) }; save.note(run.score, won); return t + run.slid / 16 }

/** ./gradlew :game:balance -Pruns=20 */
fun main(args: Array<String>) {
    val runs = args.firstOrNull()?.toInt() ?: 20
    for (b in Bot.entries) { val p = (1..40).toList().parallelStream().map { val r = Run(it * 31); Triple(Player(b, it).play(r, 30), r.score, r.coins) }.toList(); println("$b: slopes ${p.map { it.first }.sorted().let { "${it[10]} ${it[20]} ${it[30]}" }}, score ${p.map { it.second }.sorted()[20]}, coins ${p.map { it.third }.sorted()[20]}") }
    pace(runs, 3, listOf(Bot.MASH to runs, Bot.CASUAL to runs, Bot.SKILLED to runs / 4))
}

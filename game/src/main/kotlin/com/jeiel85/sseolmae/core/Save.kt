package com.jeiel85.sseolmae.core

/** What is bought with coins, for every run to come. */
enum class Gear(val most: Int, private val price: Int, private val dearer: Int) {
    /** A longer start. */ COCOA(3, 80, 80), /** Coins come from farther away. */ BELL(3, 60, 60), /** High spirits come sooner. */ HORN(3, 70, 70), /** Begins with somebody in the train already. */ FRIEND(2, 150, 200), /** More coins. */ PURSE(5, 60, 60);
    fun cost(level: Int) = price + dearer * level
}
/** What the first one sits on; each but the first knows a trick from the beginning. */
enum class Sled(val price: Int, val trick: Trick?) { SACK(0, null), BASIN(200, Trick.EDGE), TUBE(320, Trick.SPRING), WOOD(450, Trick.WAX), BATH(600, Trick.HELMET), DRUM(800, Trick.DRUM) }

/** What is kept between runs. It is written as one line: `3;best score;most slopes;runs;coins;gear,…;sleds (0 or 1),…;the one in use;how often each was picked up,…`. */
class Save(line: String = "") {
    var best = 0; private set
    var slopes = 0; private set
    var runs = 0; private set
    var coins = 0; private set
    val gear = IntArray(Gear.entries.size)
    private val sleds = IntArray(Sled.entries.size) { if (it == 0) 1 else 0 }
    var sled = Sled.SACK; private set
    val met = IntArray(Pal.entries.size)

    init {
        val p = line.split(";")
        fun numbers(s: String, n: Int, most: (Int) -> Int) = s.split(",").map { it.toIntOrNull() ?: -1 }.takeIf { it.size == n && it.withIndex().all { (i, v) -> v in 0..most(i) } }
        if (p.size == 9 && p[0] == "3") {
            val whole = p.subList(1, 5).map { it.toIntOrNull() ?: -1 }; val g = numbers(p[5], gear.size) { Gear.entries[it].most }; val b = numbers(p[6], sleds.size) { 1 }; val u = p[7].toIntOrNull() ?: -1; val m = numbers(p[8], met.size) { Int.MAX_VALUE }
            // (All or nothing: a line that makes no sense is not half believed.)
            if (whole.all { it >= 0 } && g != null && b != null && m != null && b[0] == 1 && u in b.indices && b[u] == 1) { best = whole[0]; slopes = whole[1]; runs = whole[2]; coins = whole[3]; g.forEachIndexed { i, v -> gear[i] = v }; b.forEachIndexed { i, v -> sleds[i] = v }; m.forEachIndexed { i, v -> met[i] = v }; sled = Sled.entries[u] }
        }
    }
    operator fun get(g: Gear) = gear[g.ordinal]
    fun has(s: Sled) = sleds[s.ordinal] == 1
    val line get() = "3;$best;$slopes;$runs;$coins;${gear.joinToString(",")};${sleds.joinToString(",")};${sled.ordinal};${met.joinToString(",")}"

    fun buy(g: Gear): Boolean { val l = this[g]; if (l >= g.most || coins < g.cost(l)) return false; coins -= g.cost(l); gear[g.ordinal]++; return true }
    fun buy(s: Sled): Boolean { if (has(s) || coins < s.price) return false; coins -= s.price; sleds[s.ordinal] = 1; sled = s; return true }
    fun use(s: Sled) { if (has(s)) sled = s }
    fun earn(n: Int) { coins = (coins + n).coerceAtMost(9_999_999) }
    fun met(p: Pal, n: Int) { met[p.ordinal] = (met[p.ordinal].toLong() + n).coerceAtMost(9_999_999).toInt() }
    /** A run is over. Says whether it brought more than any before. */
    fun note(score: Int, done: Int): Boolean { val more = runs > 0 && score > best; runs++; best = maxOf(best, score); slopes = maxOf(slopes, done); return more }
    fun wipe() { best = 0; slopes = 0; runs = 0; coins = 0; gear.fill(0); sleds.fill(0); sleds[0] = 1; sled = Sled.SACK; met.fill(0) }
}

package com.jeiel85.sseolmae.core

/** Where one slides: each lasts two slopes. */
enum class Place { PINES, VILLAGE, ICE, NIGHT }

/** What is special about a slope: nothing, coins count twice, the avalanche is in a hurry but the hut pays twice, high spirits come twice as soon. */
enum class Twist { PLAIN, COINS, ANGRY, PARTY }

/** Who may be picked up on the way. Each helps as long as they are in the train. */
enum class Pal(val from: Int) {
    /** Coins come running. */ DOG(0), /** The hut pays more. */ GRANNY(0), /** Takes a knock for the train. */ BEAR(0), /** Breaks through what stands in the way, now and then. */ WRESTLER(0),
    /** Fast on ice. */ PENGUIN(0), /** The whole train goes faster. */ DEER(0), /** Coins are worth more. */ GOBLIN(0), /** High spirits come sooner. */ PIG(0)
}

/** What is learned in a hut. */
enum class Trick(val most: Int) {
    /** A narrow miss gives more speed. */ WAX(3), /** Turns more sharply, slips less. */ EDGE(2), /** Coins come from farther away. */ BELL(2), /** A longer start on the avalanche. */ COCOA(3), /** The first knock of every slope does not count. */ HELMET(1), /** More people waiting. */ WHISTLE(2),
    /** Flies farther, and lands with a crash. */ SPRING(2), /** High spirits come sooner. */ DRUM(3), /** High spirits last longer. */ ROCKET(2), /** Snowmen give more. */ SHOVEL(2), /** Whom the avalanche takes holds it up longer. */ ROPE(2), /** Whoever is picked up sometimes brings a double. */ TWINS(2), /** More coins. */ PIGGY(2)
}

/** The numbers of the game. */
object Rules {
    /** How long a slope is, in metres; slopes of a place. */
    const val LONG = 330f; const val SLOPES = 2
    /** From one in the train to the next. */
    const val APART = 1.5f
    /** Three of a kind and size become one of the next size; the largest there is. */
    const val MERGE = 3; const val BIGGEST = 2
    /** How far ahead of the avalanche one begins, and can be at most. */
    const val AHEAD = 22f; const val FAR = 38f
    /** From this slope on some have something special about them; how much faster an angry avalanche comes. */
    const val TWISTS = 3; const val ANGER = 1.25f
    /** Metres an ad brings. */
    const val MORE = 26f

    fun place(slope: Int) = Place.entries[(slope - 1) / SLOPES % Place.entries.size]
    fun lap(slope: Int) = (slope - 1) / (SLOPES * Place.entries.size)
    /** How fast one slides without anything happening. */
    fun cruise(slope: Int) = (13.2f + .75f * (slope - 1)).coerceAtMost(25f)
    /** How much faster than that the avalanche comes. */
    fun hunger(slope: Int) = .70f + 1.10f * (slope - 1)
    /** How thickly things stand: metres from row to row. */
    fun rows(slope: Int) = (12.5f - .55f * (slope - 1)).coerceAtLeast(7.2f) * cruise(slope) / 14f
    /** What somebody counts for: 1, then more than the three they were made of. */
    fun worth(size: Int) = when (size) { 0 -> 1; 1 -> 4; else -> 15 }
    fun coins(got: Int, slopes: Int, purse: Int, piggy: Int) = ((got * .5f + slopes * 6) * (1 + .2f * purse) * (1 + .25f * piggy)).toInt()
}

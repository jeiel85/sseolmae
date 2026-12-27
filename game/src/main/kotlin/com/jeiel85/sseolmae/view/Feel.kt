package com.jeiel85.sseolmae.view

/** What is heard and felt. The play field knows only this. */
interface Feel {
    /** A sound by its name (assets/sound), so loud, so high (1 as it was made). */
    fun sound(name: String, volume: Float = 1f, pitch: Float = 1f)
    /** A shake of the hand: so many thousandths of a second, so strong (0 to 1). */
    fun knock(ms: Int, strength: Float)
}
object Still : Feel { override fun sound(name: String, volume: Float, pitch: Float) {}; override fun knock(ms: Int, strength: Float) {} }

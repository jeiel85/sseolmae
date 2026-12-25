package com.jeiel85.sseolmae.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import com.jeiel85.sseolmae.core.*

/** The screens as pictures, for looking at them without a device: `android preview render` draws each of these. Nothing sounds and time stands still in all of them. */
@Composable
private fun Screen(at: () -> Run, best: String = "", open: String = "", record: Boolean = false) {
    val sound = remember { object : Sounds { override fun go() {}; override fun gift() {}; override fun bump() {}; override fun arrive() {} } }
    MaterialTheme(lightColorScheme(primary = BLUE, onPrimary = PANEL, surface = PANEL, onSurface = INK)) {
        Slope(remember { Best(best) }, sound, true, {}, {}, open = open, at = remember { at() }, record = record, frozen = true)
    }
}

/**
 * A ride on a hill, taken this far down (or, with `fall`, until it has run into something and lain there a few ticks; with `out`, to the finish and run out).
 * `keen` goes for the gifts on the way; otherwise it keeps to the safe way, or with `straight` does not steer at all.
 */
private fun ride(hill: Int, down: Float, keen: Boolean = true, straight: Boolean = false, fall: Boolean = false, out: Boolean = false): Run {
    val run = Run(hill); run.go()
    fun toward(x: Float) = if (x - run.x > .15f) RIGHT else if (run.x - x > .15f) LEFT else 0
    fun steer(): Int {
        if (straight) return 0
        val gift = if (keen) run.things.indices.firstOrNull { run.things[it].kind == GIFT && !run.gone[it] && run.things[it].at - run.at in -.3f..run.hill.every * .45f } else null
        return toward(if (gift != null) run.things[gift].x else run.course.safe(run.at + run.speed * .15f))
    }
    var n = 0
    while (n++ < 30000 && !run.done && (out || run.at < down)) if (run.tick(steer()) and BUMPED != 0 && fall) { repeat(8) { run.tick(0) }; return run }
    if (out) while (run.speed > 0f) run.tick(0)
    return run
}

@Preview(widthDp = 411, heightDp = 914) @Composable fun First() = Screen({ Run(0) }, open = "hills")
@Preview(widthDp = 411, heightDp = 914) @Composable fun Hills() = Screen({ ride(1, 120f) }, best = "1;2420;6;3312;9;0;0", open = "hills")
@Preview(widthDp = 411, heightDp = 914) @Composable fun Start() = Screen({ Run(0) })
@Preview(widthDp = 411, heightDp = 914) @Composable fun Riding() = Screen({ ride(1, 214f) }, best = "1;2420;6;3312;9;0;0")
@Preview(widthDp = 411, heightDp = 914) @Composable fun Busy() = Screen({ ride(2, 431f) })
@Preview(widthDp = 411, heightDp = 914) @Composable fun Fall() = Screen({ ride(2, 999f, straight = true, fall = true) })
@Preview(widthDp = 411, heightDp = 914) @Composable fun Gate() = Screen({ ride(0, 293f) })
@Preview(widthDp = 411, heightDp = 914) @Composable fun Record() = Screen({ ride(0, 0f, out = true) }, best = "1;2298;6;0;0;0;0", record = true)
@Preview(widthDp = 411, heightDp = 914) @Composable fun Rules() = Screen({ ride(1, 60f) }, open = "rules")
@Preview(widthDp = 914, heightDp = 411) @Composable fun Wide() = Screen({ ride(1, 300f) })
@Preview(widthDp = 320, heightDp = 480) @Composable fun Small() = Screen({ ride(2, 500f) })

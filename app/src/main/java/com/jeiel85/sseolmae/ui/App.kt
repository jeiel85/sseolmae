package com.jeiel85.sseolmae.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideIn
import androidx.compose.animation.slideOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import com.jeiel85.sseolmae.core.Best
import com.jeiel85.sseolmae.core.Run
import com.jeiel85.sseolmae.shop.Ads
import com.jeiel85.sseolmae.shop.Shop

/** The screens of the game: the studio's mark, the title with its hills and its menu, and the slope. */
enum class Screen { Logo, Title, Play }

/** A little shake in the hand: a tick (a gift taken), a bad one (a fall). */
enum class Shake { Tick, Bad }
private fun View.shake(s: Shake) = performHapticFeedback(when (s) {
    Shake.Tick -> HapticFeedbackConstants.CLOCK_TICK
    Shake.Bad -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
})

/** What the player set: sound, and the shakes in the hand. `keep` writes a setting down under its name. */
class Taste(sound: Boolean, feel: Boolean, private val keep: (String, Boolean) -> Unit) {
    var sound by mutableStateOf(sound); private set
    var feel by mutableStateOf(feel); private set
    fun sound(on: Boolean) { sound = on; keep("sound", on) }
    fun feel(on: Boolean) { feel = on; keep("feel", on) }
}

/**
 * The whole game. Opened, it shows the studio's mark, then the title, a poster on which a hill is chosen; how to play, the settings and the credits are opened from it too.
 * A hill chosen, the poster is pulled away down its own slope, and under it lies the hill's start; left again (a ride that has not come down is kept, and can be gone on with), the poster slides back in from above.
 * `first` is the screen to begin on (the slope, at the start of `hill`, when tools/play.py asks for that). `page` is for drawing the title with a page open ("how", "settings", "credits"), `kept` for drawing it with a ride left on the way.
 * `bars` is told whether the marks of the system's bars lie on something dark. `tell`, if given, is told which screen is up: "screen title -", "screen title settings", "screen play -", and what the slope tells (see Slope).
 */
@Composable
fun App(best: Best, sound: Sounds, taste: Taste, shop: Shop, ads: Ads, save: () -> Unit, buy: () -> Unit, version: String, awake: Boolean = true, first: Screen = Screen.Logo,
        hill: Int = 0, page: String = "", kept: Run? = null, frozen: Boolean = false, bars: (Boolean) -> Unit = {}, tell: ((String) -> Unit)? = null) {
    // (A ride lives as long as the app does. Brought back by the system after it was put out of memory, the game comes up on the title.)
    var greeted by rememberSaveable { mutableStateOf(false) }
    var screen by remember { mutableStateOf(if (first == Screen.Logo && greeted) Screen.Title else first) }
    var open by rememberSaveable { mutableStateOf(page) }
    val ride = remember { Ride(kept ?: Run(hill)).also { if (first == Screen.Play) { it.counting(); tell?.invoke("hill $hill") } } }
    // (Counted up when what the title says of the rides may have changed: neither the record nor the ride is something Compose watches.)
    var news by remember { mutableIntStateOf(0) }
    val marks = remember(news) { Marks(best.fastest.toList(), best.most.toList()) }
    val left = remember(news) { if (ride.under) Left(ride.run.which, ride.run.at.toInt()) else null }
    val view = LocalView.current
    val feel = remember(view) { { s: Shake -> if (taste.feel) view.shake(s) } }

    // Where the poster is: in its place (0), pulled away down the slope (1), or not yet come (-1).
    val away = remember { Animatable(if (screen == Screen.Play) 1f else 0f) }
    val gone by remember { derivedStateOf { away.value == 1f } }; val lies by remember { derivedStateOf { away.value == 0f } }
    LaunchedEffect(screen) {
        val to = if (screen == Screen.Play) 1f else 0f
        if (frozen) away.snapTo(to)
        else if (to == 1f) away.animateTo(1f, tween(430, easing = FastOutLinearInEasing))
        else if (away.value != 0f) { if (away.value == 1f) away.snapTo(-1f); away.animateTo(0f, tween(480, easing = LinearOutSlowInEasing)) }
    }
    LaunchedEffect(screen) { bars(screen == Screen.Logo); if (screen != Screen.Logo) greeted = true }
    if (tell != null) LaunchedEffect(screen, open) { tell("screen ${screen.name.lowercase()} ${if (screen == Screen.Title && open != "") open else "-"}") }

    Box(Modifier.fillMaxSize()) {
        if (screen == Screen.Play || !lies) Slope(
            ride, best, sound, taste.sound, setSound = { taste.sound(!taste.sound) }, save = save, on = screen == Screen.Play, clear = gone, awake = awake, frozen = frozen, ads = ads, feel = feel,
            leave = { news++; screen = Screen.Title }, tell = tell,
        )
        if (screen == Screen.Title || (screen == Screen.Play && !gone)) {
            val here = screen == Screen.Title && open == ""
            Box(
                Modifier.fillMaxSize().graphicsLayer { val a = away.value; translationX = a * size.width * 1.25f; translationY = translationX * LEAN; rotationZ = a * 10f; clip = true }
                    // (Under an open page, and while it goes, the title is not there for a screen reader: only what is over it is read and touched.)
                    .then(if (here) Modifier else Modifier.clearAndSetSemantics { }),
            ) {
                Title(marks, left, here, sound, ads, frozen, start = { ride.set(it); tell?.invoke("hill $it"); screen = Screen.Play }, resume = { ride.counting(); screen = Screen.Play }, show = { open = it })
            }
            // (The page that is going away is still drawn while it goes: down the slope, as everything here does.)
            var last by remember { mutableStateOf(open) }
            if (open != "") last = open
            BackHandler(open != "") { open = "" }
            fun along(w: Int) = IntOffset(w, (w * LEAN).toInt())
            AnimatedVisibility(open != "", enter = slideIn(tween(340, easing = LinearOutSlowInEasing)) { along(-it.width) }, exit = slideOut(tween(260, easing = FastOutLinearInEasing)) { along(it.width) }) {
                when (last) {
                    "how" -> How(frozen) { open = "" }
                    "settings" -> Settings(taste, shop, marks, version, buy, wipe = { best.wipe(); save(); news++ }) { open = "" }
                    else -> Credits(version) { open = "" }
                }
            }
        }
        AnimatedVisibility(screen == Screen.Logo, enter = fadeIn(), exit = fadeOut(tween(360))) { Logo({ if (screen == Screen.Logo) screen = Screen.Title }, frozen) }
    }
}

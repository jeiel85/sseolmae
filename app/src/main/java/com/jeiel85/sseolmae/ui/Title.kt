package com.jeiel85.sseolmae.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.jeiel85.sseolmae.R
import com.jeiel85.sseolmae.core.HILLS
import com.jeiel85.sseolmae.core.seconds
import com.jeiel85.sseolmae.shop.Ads
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/** What the title says of the rides so far: for each hill the fastest, in ticks (0: none yet), and the most gifts. And of a ride that was left on the way: which hill, and how far down. */
data class Marks(val fastest: List<Int>, val most: List<Int>)
data class Left(val hill: Int, val metres: Int)

/** A band on the snow, to be touched: its colours, its words (`small` right after its name, `end` at its right end), and what a screen reader says of it (what it is, and how it stands). */
private class Strip(val hue: Color, val ink: Color, val name: String, val small: String, val end: String, val says: String, val state: String, val go: () -> Unit)
/** Where a band lies: from side to side, and how high its middle is halfway between them. All of it falls to the right by LEAN. */
private class Spot(val left: Float, val right: Float, val y: Float, val high: Float) {
    val mid = (left + right) / 2
    /** Whether a touch is meant for this band: it lies on it, or nearest to it of all the bands above each other. */
    fun has(p: Offset, pitch: Float) = p.x >= left && p.x < right && abs(p.y - (y + LEAN * (p.x - mid))) <= pitch / 2
}

/**
 * Where everything on the title lies, in pixels, in a space `w` by `h` of which `top` to `foot` is free to be written on, `u` of them to a dp, with `n` bands.
 * The bands and the menu are laid first, from the foot up; what is left above them is for the picture, as large as there is room for under the name.
 * On a screen lying on its side the picture is the left half, and the bands and the menu are beside it. Where there is no room for the bands one under the other they lie two and two.
 */
private class Plan(w: Float, h: Float, top: Float, foot: Float, u: Float, n: Int) {
    val wide = w > h
    private val low = !wide && h < 620 * u
    /** The picture's part of the screen, and that of the bands and the menu. */
    val poster = Rect(0f, 0f, if (wide) w * .47f else w, h)
    val menu = Rect(if (wide) poster.right else 0f, 0f, w, h)
    val words = Rect(menu.left, foot - (if (low) 44 else 50) * u, w, foot)
    private val fall = menu.width * LEAN
    private val room = words.top - top - (if (low) 4 else 10) * u
    private val gap = (if (low) 4 else 7) * u
    private val least = (if (low) 44 else 48) * u + gap
    private val two = n * least + fall > room * if (wide) 1f else .55f
    private val rows = if (two) (n + 1) / 2 else n
    val pitch = ((room * (if (wide) .94f else .5f) - fall) / rows).coerceIn(least, (if (n > 3) 70 else 78) * u)
    /** Where the upper edge of the first band is at the left side of the menu. */
    private val first = words.top - (if (low) 2 else 8) * u - (if (wide) ((room - fall - rows * pitch) / 2).coerceAtLeast(0f) else 0f) - rows * pitch - fall
    val spots = List(n) { i ->
        val row = if (two) i / 2 else i; val half = two && !(i == n - 1 && n % 2 == 1); val l = if (half && i % 2 == 1) menu.center.x else menu.left; val r = if (half && i % 2 == 0) menu.center.x else menu.right
        Spot(l, r, first + (row + .5f) * pitch + LEAN * ((l + r) / 2 - menu.left), pitch - gap)
    }
    /** The snow under the bands: from here down, at the left side of the menu. */
    val snow = first - gap

    /** A pixel of the picture on the screen; where its left upper corner is; how large a letter of the name is, and where its first one stands. */
    val s: Float; val x: Float; val y: Float; val letter: Float; val name: Offset
    init {
        val side = 14 * u; val head = top + (if (low) 4 else 10) * u; val air = (if (low) 6 else 20) * u
        // The line the sled runs on, at the left edge: over the bands, or (on its side) over the foot of the screen.
        val line = if (wide) foot - 12 * u - LEAN * poster.width * .8f else snow - air * .6f
        // (Of the picture 945 is the lowest of the sled, at 770 across; the child's hat reaches up to 466, at 290.)
        fun lift(s: Float, x: Float) = line + LEAN * (x + 770 * s) - 945 * s
        val broad = minOf((poster.width - 2 * side) / WORD, (poster.bottom - top) * .3f)
        val most = poster.width / SHEET * (if (wide) 1f else 1.25f); val fits = (line + LEAN * poster.width * .8f - 6 * u - head - TALL * broad - LEAN * poster.width * .25f) / 479f
        s = fits.coerceIn(poster.width / SHEET * .92f, most); x = -(SHEET * s - poster.width).coerceAtLeast(0f) * .55f; y = lift(s, x)
        val hat = y + 466 * s - 8 * u; val at = x + 290 * s - side
        letter = minOf(broad, (hat - head - LEAN * at) / TALL); name = Offset(side, head + ((hat - LEAN * at - TALL * letter - head) * .4f).coerceAtLeast(0f))
    }
}
/** The name as it is written: so many letters' heights wide, and so much of one high (with the hard edge behind it). */
private const val WORD = 2.84f
private const val TALL = 1.07f

/**
 * The title: a poster for a day in the snow, everything on it at the slant of its slope. The game's name stands in the sky, and on the snow lie the three hills as flat bands across the paper: touched, a ride down that hill begins (`start`).
 * A ride that was left on the way (`left`) lies first among them, to be gone on with (`resume`). `show` opens a page. The band of ads, if there are ads, lies at the foot.
 * The bands slide in along the slope; the one that is touched shoots off down it. Flakes fall and the sled throws up snow. `here` is whether the title is up (if not, it is on its way out or in, and takes no touch);
 * `frozen` draws everything where it comes to rest, for a picture.
 */
@Composable
fun Title(marks: Marks, left: Left?, here: Boolean, sound: Sounds, ads: Ads, frozen: Boolean = false, start: (Int) -> Unit, resume: () -> Unit, show: (String) -> Unit) {
    val strips = remember(marks, left) {
        listOfNotNull(left?.let { l -> Strip(AMBER, INK, "이어 하기", "", "${HILLS[l.hill].name} ${l.metres}m", "이어 하기", "${HILLS[l.hill].name}, ${l.metres}미터 내려왔어요") { resume() } }) + HILLS.mapIndexed { i, h ->
            val time = marks.fastest[i].takeIf { it > 0 }?.let { seconds(it) + "초" }
            Strip(HUES[i], Color.White, h.name, "${h.length}m", time?.let { "기록 $it" } ?: "", "${h.name} ${h.length}미터", time?.let { "가장 빠른 기록 $it" } ?: "기록 없음") { start(i) }
        }
    }
    val picture = ImageBitmap.imageResource(R.drawable.title); val density = LocalDensity.current; val scope = rememberCoroutineScope()
    // How far each band has slid in, which one was touched, how far that one is off, and which one is under a finger now.
    val come = remember { List(HILLS.size + 1) { Animatable(if (frozen) 1f else 0f) } }
    var picked by remember { mutableIntStateOf(-1) }; val off = remember { Animatable(0f) }; var under by remember { mutableIntStateOf(-1) }
    if (!frozen) LaunchedEffect(Unit) { for ((k, c) in come.withIndex()) launch { delay(120L + 90L * k); c.animateTo(1f, tween(460, easing = LinearOutSlowInEasing)) } }
    LaunchedEffect(here) { if (here) { off.snapTo(0f); picked = -1 } }
    val pick by rememberUpdatedState { i: Int ->
        if (here && picked == -1 && i in strips.indices) {
            picked = i
            if (frozen) strips[i].go() else { val go = strips[i].go; sound.go(); scope.launch { off.animateTo(1f, tween(330, easing = FastOutLinearInEasing)) }; scope.launch { delay(170); go() } }
        }
    }
    // What falls and flies. Read only where it is drawn.
    var clock by remember { mutableFloatStateOf(4f) }
    if (!frozen && here) LaunchedEffect(Unit) { var last = 0L; while (true) { val now = withFrameNanos { it }; if (last != 0L) clock += ((now - last) / 1e9f).coerceAtMost(.05f); last = now } }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat(); val safe = WindowInsets.safeDrawing
        val top = safe.getTop(density).toFloat(); val foot = h - safe.getBottom(density) - with(density) { (if (ads.on) 62.dp else 6.dp).toPx() }
        val n = strips.size; val plan = remember(w, h, top, foot, density, n) { Plan(w, h, top, foot, density.density, n) }
        val name = named(plan.letter); val written = written(strips, plan, density)

        Canvas(Modifier.fillMaxSize()) {
            clipRect(plan.poster.left, 0f, plan.poster.right, h) { scenery(picture, plan.s, plan.x, plan.y) }
            // The snow the bands lie on: beside the picture all of the paper; under it, all from a little over the first band down.
            if (plan.wide) drawRect(PAPER, plan.menu.topLeft, plan.menu.size)
            else withTransform({ transform(leaning(0f)) }) { drawRect(PAPER, Offset(-w * .1f, plan.snow), Size(w * 1.2f, h * 1.5f)) }
        }
        Canvas(Modifier.fillMaxSize().graphicsLayer()) { clipRect(plan.poster.left, 0f, plan.poster.right, h) { snowing(clock, plan.s, plan.x, plan.y) } }
        Canvas(Modifier.fillMaxSize().graphicsLayer()) { printed(name, plan.name) }
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            clipRect(plan.menu.left, 0f, plan.menu.right, h) {
                for (i in strips.indices) band(plan.spots[i], plan, strips[i], written[i], (come[i].value - 1f) * w * 1.25f + (if (picked == i) off.value * w * 1.3f else if (under == i) 7.dp.toPx() else 0f))
            }
        }

        // What a screen reader is told: the name, and each band as an upright box over its middle, so that none lies on another though the bands reach past each other at their ends.
        val word = plan.letter * WORD
        Box(at(plan.name.x, plan.name.y, word, plan.letter * TALL + word * LEAN, density).clearAndSetSemantics { contentDescription = "눈썰매"; heading() })
        for ((i, s) in strips.withIndex()) { val p = plan.spots[i]; Box(at(p.left, p.y - p.high / 2, p.right - p.left, p.high, density).clickable(remember { MutableInteractionSource() }, null, enabled = here, role = Role.Button) { pick(i) }.semantics { contentDescription = s.says; stateDescription = s.state }) }
        // A finger is taken by the bands as they are seen: this lies over the boxes, and asks which band the finger is on.
        val spots by rememberUpdatedState(plan.spots); val pitch by rememberUpdatedState(plan.pitch); val upper = plan.snow
        Box(
            at(plan.menu.left, upper, plan.menu.width, plan.words.top - upper, density).pointerInput(plan) {
                fun on(p: Offset) = spots.indexOfFirst { it.has(p + Offset(plan.menu.left, upper), pitch) }
                detectTapGestures(onPress = { p -> under = on(p); tryAwaitRelease(); under = -1 }) { p -> pick(on(p)) }
            },
        )

        // The rest of the menu: level, at the foot, parted by thin lines.
        Row(at(plan.words.left, plan.words.top, plan.words.width, plan.words.height, density), verticalAlignment = Alignment.CenterVertically) {
            val size = with(density) { minOf(16.sp.toDp(), (plan.words.width * .058f).toDp()).toSp() }
            for ((k, m) in listOf("놀이 방법" to "how", "설정" to "settings", "만든 이들" to "credits").withIndex()) {
                if (k > 0) Box(Modifier.size(2.dp, 16.dp).drawBehind { drawRect(INK.copy(alpha = .35f)) })
                Box(Modifier.weight(if (k == 1) .8f else 1f).fillMaxHeight().clickable(enabled = here, role = Role.Button) { if (picked == -1) show(m.second) }.semantics { contentDescription = m.first }, contentAlignment = Alignment.Center) {
                    Text(m.first, Modifier.clearAndSetSemantics { }, fontSize = size, fontWeight = FontWeight.Black, color = INK, maxLines = 1, softWrap = false)
                }
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(safe.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))) { ads.Banner(Modifier) }
    }
}

/** A place given in pixels. */
private fun at(x: Float, y: Float, w: Float, h: Float, d: Density) = with(d) { Modifier.absoluteOffset(x.toDp(), y.toDp()).size(w.toDp(), h.toDp()) }

/** The name laid out, its letters so many pixels large. */
@Composable
private fun named(letter: Float): TextLayoutResult {
    val measurer = rememberTextMeasurer(); val density = LocalDensity.current
    return remember(measurer, letter, density) { measurer.measure("눈썰매", TextStyle(fontSize = with(density) { letter.coerceAtLeast(1f).toSp() }, fontWeight = FontWeight.Black, letterSpacing = (-.01).em), softWrap = false, maxLines = 1) }
}
/** The name as the poster has it: white, very heavy, along the slope, with a hard red edge behind it. `to` is where its first letter's upper left corner is. */
private fun DrawScope.printed(words: TextLayoutResult, to: Offset) {
    val e = words.layoutInput.style.fontSize.toPx(); val p = to + Offset(e * .03f, e * .86f - words.firstBaseline)
    withTransform({ transform(leaning(to.x)) }) {
        // (A stroke in the letters' own colour makes them heavier than the phone's letters are.)
        fun lay(hue: Color, d: Float) { drawText(words, hue, p + Offset(d, d), drawStyle = Stroke(e * .018f, join = StrokeJoin.Miter)); drawText(words, hue, p + Offset(d, d), drawStyle = Fill) }
        // (As many steps as keep the edge smooth.)
        val deep = e * .075f; val steps = (deep / 1.5f).roundToInt().coerceIn(6, 24); for (k in steps downTo 1) lay(RED, deep * k / steps); lay(Color.White, 0f)
    }
}
/** The name by itself, its letters so large, for the credits and the store. */
@Composable
fun Name(letter: Dp, modifier: Modifier = Modifier) {
    val words = named(with(LocalDensity.current) { letter.toPx() })
    Canvas(modifier.size(letter * WORD, letter * (TALL + WORD * LEAN)).semantics { contentDescription = "눈썰매" }) { printed(words, Offset.Zero) }
}

/** The words of a band laid out: its name, what stands right after it, and what stands at its end (null where there is no room for them). */
private class Written(val name: TextLayoutResult, val small: TextLayoutResult?, val end: TextLayoutResult?)
@Composable
private fun written(strips: List<Strip>, plan: Plan, density: Density): List<Written> {
    val measurer = rememberTextMeasurer(24)
    return remember(measurer, strips, plan, density) {
        with(density) {
            strips.mapIndexed { i, s ->
                val spot = plan.spots[i]; val large = minOf(29.sp.toPx(), spot.high * .56f)
                fun lay(t: String, size: Float, w: FontWeight) = if (t == "") null else measurer.measure(t, TextStyle(color = s.ink, fontSize = size.toSp(), fontWeight = w), softWrap = false, maxLines = 1)
                val name = lay(s.name, large, FontWeight.Black)!!; val small = lay(s.small, large * .66f, FontWeight.Bold); val end = lay(s.end, large * .66f, FontWeight.Black)
                val room = spot.right - spot.left - 2 * EDGE.toPx() - name.size.width; val gap = large * .3f; val s1 = small?.takeIf { it.size.width + gap < room }
                Written(name, s1, end?.takeIf { it.size.width + gap * 2 + (s1?.let { t -> t.size.width + gap } ?: 0f) < room })
            }
        }
    }
}
/** How far from the side of a band its words keep. */
private val EDGE = 20.dp

/** A band across the paper, cut off by its edges, moved along the slope by `shift`. */
private fun DrawScope.band(spot: Spot, plan: Plan, strip: Strip, words: Written, shift: Float) {
    if (shift < plan.menu.left - spot.right || shift > plan.menu.right - spot.left) return
    withTransform({ translate(shift, shift * LEAN); transform(leaning(spot.mid)) }) {
        // (Where it ends at the side of the paper it goes on past it; where another band lies beside it there is a gap.)
        val cut = 3.dp.toPx(); val l = if (spot.left > plan.menu.left) spot.left + cut else spot.left - cut * 9; val r = if (spot.right < plan.menu.right) spot.right - cut else spot.right + cut * 9
        drawRect(strip.hue, Offset(l, spot.y - spot.high / 2), Size(r - l, spot.high))
        // (All of its words stand on one line.)
        val line = spot.y - words.name.size.height / 2f + words.name.firstBaseline; val gap = words.name.size.height * .22f; var x = spot.left + EDGE.toPx()
        drawText(words.name, topLeft = Offset(x, line - words.name.firstBaseline)); x += words.name.size.width + gap
        words.small?.let { drawText(it, topLeft = Offset(x, line - it.firstBaseline)) }
        words.end?.let { drawText(it, topLeft = Offset(spot.right - EDGE.toPx() - it.size.width, line - it.firstBaseline)) }
    }
}

/** Flakes falling through the sky, blown back past the sled, and the snow it throws up behind it. The picture's left upper corner is at `x`, `y`, and a pixel of it `s`. */
private fun DrawScope.snowing(t: Float, s: Float, x: Float, y: Float) {
    fun part(v: Float) = v - kotlin.math.floor(v)
    val tail = Offset(x + 318 * s, y + 838 * s)
    // (They are far off, so they go no further down than over the child's hat, and beside it down to the mountains.)
    val hat = y + 440 * s; val peaks = y + 690 * s
    for (k in 0 until 30) {
        val r = (1.3f + 2.2f * chance(k, 1)).dp.toPx(); val px = part(chance(k, 4) - t * (.03f + .03f * chance(k, 5)) + .02f * sin(t * 1.4f + k)) * size.width
        val low = hat + (peaks - hat) * (((px - x) / s - 500) / 110).coerceIn(0f, 1f); val py = part(chance(k, 2) + t * (.05f + .05f * chance(k, 3))) * peaks
        drawCircle(Color.White.copy(alpha = .92f * ((low - py) / (60 * s)).coerceIn(0f, 1f)), r, Offset(px, py))
    }
    for (k in 0 until 22) {
        val p = part(chance(k, 6) + t * (.75f + .5f * chance(k, 7))); val far = (70 + 230 * chance(k, 8)) * s; val high = (40 + 130 * chance(k, 9)) * s
        drawCircle(Color.White.copy(alpha = (1 - p) * .95f), (4 + 9 * chance(k, 10)) * s * (1 - p * .4f), tail + Offset(-p * far, -high * (4 * p * (1 - p)) * .8f - p * far * LEAN))
    }
}

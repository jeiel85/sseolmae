package com.jeiel85.sseolmae.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.jeiel85.sseolmae.R
import com.jeiel85.sseolmae.core.*
import com.jeiel85.sseolmae.shop.Ads
import com.jeiel85.sseolmae.shop.NoAds
import kotlin.math.ceil

private const val RULES = "썰매를 타고 언덕을 내려가요. 화면 왼쪽을 누르고 있으면 왼쪽으로, 오른쪽을 누르고 있으면 오른쪽으로 미끄러져요. 떼면 곧게 가요.\n\n" +
    "나무, 눈사람, 바위에 부딪히면 넘어져서 잠깐 멈춰요. 다시 일어나 달리지만 그만큼 늦어져요.\n\n" +
    "선물 위를 지나가면 주워요.\n\n" +
    "아래 빨간 문에 닿을 때까지 걸린 시간이 기록이에요. 언덕마다 가장 빠른 기록과 가장 많이 주운 선물 수를 적어 둬요. 언덕의 길은 탈 때마다 같아요."
private val SIDES = mapOf(LEFT to "왼쪽", RIGHT to "오른쪽")
/** How long each of the three numbers counted before the sled is off stands, in seconds. */
private const val COUNT = .6f

/**
 * A ride as the screens share it: it is chosen on the title and can be gone on with from there, so it, its tracks and the time that goes by are kept outside both.
 * `run` is the ride, `count` the number being counted before it is off (0: none), `ready` how long is left of that. `record` is whether a ride that is over beat a time.
 */
class Ride(run: Run, record: Boolean = false) {
    var run by mutableStateOf(run); private set
    var trail = Trail(run); private set
    var count by mutableIntStateOf(0)
    var ready = 0f
    /** The time in seconds: what moves by itself (a gift bobbing) moves by it. Read only where things are drawn. */
    var clock by mutableFloatStateOf(0f)
    /** Whether the sled has run out after the finish, so that the end panel may come, and whether the ride beat a time. */
    var stood by mutableStateOf(run.done)
    var fresh by mutableStateOf(record)
    /** When and where the last gift was taken. */
    val spark = floatArrayOf(-9f, 0f, 0f)
    /** A new ride, on a hill, at its start: three numbers are counted, and it is off. */
    fun set(which: Int) { run = Run(which); trail = Trail(run); stood = false; fresh = false; spark[0] = -9f; counting() }
    /** Three numbers are to be counted, before a new ride and before one that was stopped goes on. */
    fun counting() { if (!run.done) { ready = 3 * COUNT; count = 3 } }
    /** Whether anything has moved yet: the numbers, or the sled. */
    val moved get() = run.began || ready < 3 * COUNT
    /** Whether a ride is under way that has not come down: such a one can be gone on with. */
    val under get() = run.began && !run.done
}

/** The numbers of the clock, laid out once: the time changes ten times a second, and is only drawn (as words it would be read out, and laid out, as often). */
private class Digits(val ten: List<TextLayoutResult>, val dot: TextLayoutResult, val unit: TextLayoutResult) {
    val cell = ten.maxOf { it.size.width }
    /** The time in tenths of a second, from the left edge on, so high that it stands in the middle. */
    fun DrawScope.time(tenths: Int) {
        var x = 0f; val y = (size.height - ten[0].size.height) / 2; val base = y + ten[0].firstBaseline
        fun put(t: TextLayoutResult, wide: Int = t.size.width) { drawText(t, INK, Offset(x + (wide - t.size.width) / 2f, base - t.firstBaseline)); x += wide }
        for (c in (tenths / 10).toString()) put(ten[c - '0'], cell); put(dot); put(ten[tenths % 10], cell); x += size.height * .05f; put(unit)
    }
}
@Composable
private fun digits(low: Boolean): Digits {
    val measurer = rememberTextMeasurer(); val density = LocalDensity.current
    return remember(measurer, density, low) {
        // (Not larger than the row it stands in, however large the letters of the phone are.)
        val high = with(density) { minOf((if (low) 28 else 34).sp.toDp(), if (low) 32.dp else 40.dp).toSp() }; val small = with(density) { (high.toDp() * .5f).toSp() }
        fun lay(t: String, s: TextStyle) = measurer.measure(t, s, softWrap = false, maxLines = 1)
        val big = TextStyle(fontSize = high, fontWeight = FontWeight.Black)
        Digits((0..9).map { lay("$it", big) }, lay(".", big), lay("초", TextStyle(fontSize = small, fontWeight = FontWeight.Bold)))
    }
}

/**
 * The slope, where the game is played: the time, the gifts and how far down on top, the hill going by, and a side of the screen to hold for each way.
 * `on` is whether it is played on; if not, it is only what is seen while the title comes or goes, and `clear` is whether the title is quite gone: only then the numbers are counted.
 * `ads` is told when a ride is over and asked before the next one; `feel` gives a little shake in the hand; `leave` goes back to the title (a ride that is not over is kept in `ride`). `awake` is whether the game is in front.
 * `open`, `counting` and `frozen` are for drawing it as a picture: a panel that is open ("pause", "rules" or none), the number being counted, and time standing still.
 * `tell`, if given, is told what happens as it happens (see MainActivity.tell): "go" (counted: the sled is off, or goes on), "steer -1" (the side held changes),
 * "pos 123 47 100" once a second of riding (metres down, tenths of a metre across, tenths of a metre a second), "gift 3 140" and "bump 2 151" (how many by now, and how far down),
 * "done 3120 7 2" (ticks, gifts, falls), "stood" (run out, the end panel comes), "held", "resumed", "again", "hill 0" (a ride on that hill is set up), "leave",
 * and where the two side marks are on the screen: "key -1 x0 y0 x1 y1".
 */
@Composable
fun Slope(ride: Ride, best: Best, sound: Sounds, soundOn: Boolean, setSound: () -> Unit, save: () -> Unit, on: Boolean = true, clear: Boolean = true, awake: Boolean = true, open: String = "", counting: Int = 0,
          frozen: Boolean = false, ads: Ads = NoAds, feel: (Shake) -> Unit = {}, leave: () -> Unit, tell: ((String) -> Unit)? = null) {
    val run = ride.run
    var beat by remember { mutableIntStateOf(0) }
    /** The side held, and a push from a screen reader: its side and the time it lasts until. */
    var steer by remember { mutableIntStateOf(0) }
    val nudge = remember { FloatArray(2) }
    /** The time as it is said to a screen reader, in tenths of a second: as it was when the ride last stood still. (Said all the time, it would keep the reader from everything else.) */
    var said by remember(run) { mutableIntStateOf(run.ticks * 10 / TICKS) }
    var sheet by rememberSaveable { mutableStateOf(open) }
    // (On the very first ride it is said, for a moment, how to steer.)
    var hint by remember(run) { mutableStateOf(best.fastest.all { it == 0 } && !run.done) }
    val art = art()

    // (The ride is not something Compose watches: whatever changes what is shown as words counts `beat` up, and it is read here, after it.)
    val r = beat.let { run }; val done = r.done; val hill = r.hill; val gifts = r.gifts; val name = hill.name
    val stood = ride.stood; val count = if (frozen) counting else ride.count
    val still = !on || !clear || !awake || frozen || sheet != "" || (done && stood)

    /** Held: time stands still until the player says to go on. */
    fun hold() { steer = 0; if (on && !run.done && sheet == "") { said = run.ticks * 10 / TICKS; sheet = "pause"; tell?.invoke("held") } }
    fun resume() { sheet = ""; ride.counting(); tell?.invoke("resumed") }
    // (Held the moment the slope leaves the front, not a frame later: the screen may not be drawn again before it is gone.)
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { if (ride.moved) hold() }
    LaunchedEffect(awake) { if (!awake && ride.moved) hold() }

    LaunchedEffect(still, run) {
        if (still) return@LaunchedEffect
        var last = 0L; var owed = 0f
        while (true) {
            val now = withFrameNanos { it }; val passed = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(.1f); last = now
            ride.clock += passed; val clock = ride.clock
            if (ride.ready > 0f) {
                ride.ready -= passed; val n = ceil(ride.ready / COUNT).toInt().coerceAtLeast(0)
                if (n != ride.count) { ride.count = n; if (n > 0) sound.count() else { if (!run.began) run.go(); sound.go(); tell?.invoke("go"); beat++ } }
                continue
            }
            owed += passed * TICKS
            while (owed >= 1f) {
                owed -= 1f
                val did = run.tick(if (clock < nudge[1]) nudge[0].toInt() else steer); ride.trail.note(run)
                if (did and GOT != 0) { val t = run.things[run.last]; ride.spark[0] = clock; ride.spark[1] = t.x; ride.spark[2] = t.at; sound.gift(); feel(Shake.Tick); beat++; tell?.invoke("gift ${run.gifts} ${run.at.toInt()}") }
                if (did and BUMPED != 0) { sound.bump(); feel(Shake.Bad); tell?.invoke("bump ${run.bumps} ${run.at.toInt()}") }
                if (did and ARRIVED != 0) {
                    sound.arrive(); ride.fresh = best.note(run.which, run.ticks, run.gifts); save(); ads.finished(); said = run.ticks * 10 / TICKS; steer = 0; beat++
                    tell?.invoke("done ${run.ticks} ${run.gifts} ${run.bumps}")
                } else if (!run.done && run.ticks % TICKS == 0) tell?.invoke("pos ${run.at.toInt()} ${(run.x * 10).toInt()} ${(run.speed * 10).toInt()}")
            }
            if (hint && run.ticks > 2 * TICKS) hint = false
            if (run.done && !ride.stood && run.speed == 0f) { ride.stood = true; tell?.invoke("stood") }
        }
    }

    // (Nothing is steered while a panel is open or after the finish, however the touch got here. Held while it is being counted, a side counts from the start.)
    val hand by rememberUpdatedState { to: Int -> val side = if (on && sheet == "" && !run.done) to else 0; if (side != steer) { steer = side; tell?.invoke("steer $side") } }
    fun again() { tell?.invoke("again"); ride.set(run.which); tell?.invoke("hill ${run.which}") }
    fun left() { sheet = ""; tell?.invoke("leave"); leave() }
    /** (For `tell` only: where a thing is in the window, which is the whole screen.) */
    fun Modifier.told(what: String) = if (tell == null) this else onGloballyPositioned { c -> c.boundsInWindow().let { tell("$what ${it.left.toInt()} ${it.top.toInt()} ${it.right.toInt()} ${it.bottom.toInt()}") } }

    // (Back stops the ride rather than leaving it. From the end panel it goes to the title.)
    BackHandler(on) { when { sheet == "rules" -> sheet = "pause"; sheet == "pause" -> resume(); done && stood -> left(); else -> hold() } }

    Box(Modifier.fillMaxSize()) {
        // The slope takes the whole screen. A finger held on its left half slides the sled to the left, on its right half to the right; the finger that came down last counts.
        // (The haze reaches from the top of the screen to a little below the time and the line under it.)
        val haze = with(LocalDensity.current) { WindowInsets.safeDrawing.getTop(this) + 120.dp.toPx() }
        Canvas(
            Modifier.fillMaxSize().then(if (on) Modifier.semantics { contentDescription = "눈 언덕, $name" } else Modifier)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        var mine = -1L
                        while (true) {
                            val e = awaitPointerEvent()
                            for (c in e.changes) if (c.changedToDown()) mine = c.id.value
                            val down = e.changes.filter { it.pressed }; val by = down.firstOrNull { it.id.value == mine } ?: down.lastOrNull()
                            hand(if (by == null) 0 else if (by.position.x < size.width / 2f) LEFT else RIGHT)
                        }
                    }
                },
        ) { slope(art, run, ride.trail, Look(ride.clock, ride.spark[0], ride.spark[1], ride.spark[2]), haze) }

        if (on) BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val low = maxHeight < 560.dp; val digits = digits(low)
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().height(if (low) 48.dp else 56.dp).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    val shows = "${said / 10}.${said % 10}"; val all = hill.gifts; val wide = with(LocalDensity.current) { (digits.cell * 4 + digits.dot.size.width + digits.unit.size.width + 6).toDp() }
                    Canvas(Modifier.size(wide, 48.dp).semantics { contentDescription = "시간 ${shows}초" }) { ride.clock.let { with(digits) { time(run.ticks * 10 / TICKS) } } }
                    Row(Modifier.padding(start = 6.dp).clearAndSetSemantics { contentDescription = "선물 ${gifts}개, 모두 ${all}개" }, verticalAlignment = Alignment.CenterVertically) {
                        Image(art.gift, null, Modifier.size(24.dp)); Text("$gifts/$all", Modifier.padding(start = 4.dp), fontSize = 17.sp, fontWeight = FontWeight.Black, color = INK, maxLines = 1, softWrap = false)
                    }
                    Spacer(Modifier.weight(1f))
                    Text(name, Modifier.background(HUES[r.which]).padding(horizontal = 9.dp, vertical = 4.dp), fontSize = 14.sp, fontWeight = FontWeight.Black, color = Color.White, maxLines = 1, softWrap = false)
                    Box(Modifier.size(56.dp, 48.dp).clickable(role = Role.Button) { hold() }.semantics { contentDescription = "잠깐 멈춤" }, contentAlignment = Alignment.Center) { Icon(Icons.Filled.Pause, null, Modifier.size(30.dp), tint = INK) }
                }
                // How far down the hill the sled is. (Drawn from the ride itself with every picture; the clock is read so that it is drawn again.)
                Canvas(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(10.dp).semantics { contentDescription = "언덕을 내려온 만큼" }) { ride.clock.let { progress(run.at / run.hill.length) } }
            }
            if (!done) {
                /**
                 * A mark where a thumb goes for each side. It takes no touch itself: the slope under it does, as everywhere else on that half.
                 * A screen reader cannot hold a finger down, so pressed through one it slides the sled that way for half a second.
                 */
                @Composable fun Key(to: Int, modifier: Modifier) = Canvas(
                    modifier.size(if (low) 60.dp else 76.dp).told("key $to").semantics { contentDescription = "${SIDES.getValue(to)}으로"; role = Role.Button; onClick { nudge[0] = to.toFloat(); nudge[1] = ride.clock + .5f; true } },
                ) {
                    val held = steer == to; drawRect(if (held) INK else INK.copy(alpha = .16f))
                    val s = minOf(size.width, size.height) * .2f; val c = Offset(size.width / 2, size.height / 2)
                    drawPath(
                        Path().apply { moveTo(c.x - to * s * 1.1f, c.y); lineTo(c.x + to * s * 1.1f, c.y); moveTo(c.x + to * s * .25f, c.y - s * .85f); lineTo(c.x + to * s * 1.1f, c.y); lineTo(c.x + to * s * .25f, c.y + s * .85f) },
                        if (held) Color.White else INK, style = Stroke(s * .44f, cap = StrokeCap.Butt, join = StrokeJoin.Miter),
                    )
                }
                val foot = if (low) 10.dp else 20.dp
                Key(LEFT, Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = foot)); Key(RIGHT, Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = foot))
                if (hint && sheet == "") Text(
                    "왼쪽이나 오른쪽을 누르고 있으면\n그쪽으로 가요", Modifier.align(if (low) Alignment.TopCenter else Alignment.Center).padding(top = if (low) 66.dp else 0.dp).offset(y = if (low) 0.dp else (-130).dp).background(INK).padding(horizontal = 16.dp, vertical = 10.dp),
                    fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center,
                )
                if (count > 0 && sheet == "") Box(Modifier.align(Alignment.Center)) {
                    // (Printed as the name on the title is: with a hard edge behind it.)
                    val size = with(LocalDensity.current) { 120.dp.toSp() }
                    for (k in 7 downTo 0) Text("$count", if (k == 0) Modifier else Modifier.offset(k.dp, k.dp).clearAndSetSemantics { }, fontSize = size, fontWeight = FontWeight.Black, color = if (k == 0) RED else INK)
                }
            }
        }

        if (on && done && stood && sheet == "") Panel("${seconds(r.ticks)}초", HUES[r.which], null, Color.White, name) {
            if (ride.fresh) Text("새 기록", Modifier.padding(bottom = 6.dp).background(AMBER).padding(horizontal = 10.dp, vertical = 3.dp), fontSize = 15.sp, fontWeight = FontWeight.Black, color = INK)
            Text("가장 빠른 기록 ${seconds(best.fastest[r.which])}초", fontSize = 17.sp, fontWeight = FontWeight.Black, color = INK)
            Text("선물 ${gifts}개 (모두 ${hill.gifts}개)", Modifier.padding(top = 6.dp), fontSize = 16.sp, fontWeight = FontWeight.Medium, color = INK)
            Text("넘어진 횟수 ${r.bumps}번", Modifier.padding(top = 4.dp), fontSize = 16.sp, fontWeight = FontWeight.Medium, color = INK)
            // (Between two rides is where a full-screen ad may come, now and then.)
            Block("다시 타기", RED, Modifier.padding(top = 18.dp)) { ads.between { again() } }
            Plain("처음 화면으로", Modifier.padding(top = 4.dp).fillMaxWidth()) { ads.between { left() } }
        }
        // (A touch beside this one does nothing: a ride gone on with by accident would run into something.)
        if (on && sheet == "pause") Panel("잠깐 멈춤", TEAL, null) {
            Block("계속하기", RED) { resume() }
            Block("놀이 방법", INK, Modifier.padding(top = 8.dp)) { sheet = "rules" }
            Toggle("소리", soundOn, Modifier.padding(top = 6.dp)) { setSound() }
            Plain("처음 화면으로", Modifier.fillMaxWidth()) { left() }
        }
        if (on && sheet == "rules") Panel("놀이 방법", AMBER, { sheet = "pause" }) {
            Text(RULES, fontSize = 15.sp, lineHeight = 22.sp, color = INK)
            Plain("닫기", Modifier.padding(top = 6.dp).fillMaxWidth()) { sheet = "pause" }
        }
    }
}

/** The game's pictures. */
@Composable
internal fun art() = Art(
    ImageBitmap.imageResource(R.drawable.sled), ImageBitmap.imageResource(R.drawable.tree), ImageBitmap.imageResource(R.drawable.snowman), ImageBitmap.imageResource(R.drawable.rock), ImageBitmap.imageResource(R.drawable.gift),
)

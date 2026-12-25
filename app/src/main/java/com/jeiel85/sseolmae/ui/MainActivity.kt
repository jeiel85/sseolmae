package com.jeiel85.sseolmae.ui

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.jeiel85.sseolmae.R
import com.jeiel85.sseolmae.core.*

class MainActivity : ComponentActivity() {
    private lateinit var sound: Sound
    private lateinit var best: Best
    private val kept by lazy { getSharedPreferences("play", Context.MODE_PRIVATE) }
    /** Whether the slope is in front and has the window's focus: time stands still while it is not. (The notification shade takes the focus without a pause.) */
    private var awake by mutableStateOf(false)
    private var resumed = false
    private var focused = false
    /**
     * In a build that can be debugged, what happens on the slope is also written to the log (tag "sseolmae"), for tools/play.py: while a ride runs
     * the screen changes all the time and a screen-reader dump cannot be taken, so the script reads this instead.
     */
    private val tell: ((String) -> Unit)? by lazy { if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) { words: String -> Log.d("sseolmae", words); Unit } else null }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sound = Sound(this)
        best = Best(kept.getString("best", "").orEmpty())
        enableEdgeToEdge(SystemBarStyle.light(0, 0), SystemBarStyle.light(0, 0))
        setContent {
            var on by remember { mutableStateOf(kept.getBoolean("sound", true)) }
            sound.on = on
            MaterialTheme(lightColorScheme(primary = BLUE, onPrimary = PANEL, surface = PANEL, onSurface = INK)) {
                Slope(best, sound, on, setSound = { on = !on; kept.edit { putBoolean("sound", on) } }, save = { kept.edit { putString("best", best.log) } }, awake = awake, tell = tell)
            }
        }
    }
    override fun onResume() { super.onResume(); resumed = true; awake = focused }
    override fun onPause() { resumed = false; awake = false; super.onPause() }
    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); focused = hasFocus; awake = resumed && focused }
    override fun onDestroy() { sound.release(); super.onDestroy() }
}

private const val RULES = "썰매를 타고 언덕을 내려가요. 화면 왼쪽을 누르고 있으면 왼쪽으로, 오른쪽을 누르고 있으면 오른쪽으로 미끄러져요. 떼면 곧게 가요.\n\n" +
    "나무, 눈사람, 바위에 부딪히면 넘어져서 잠깐 멈춰요. 다시 일어나 달리지만 그만큼 늦어져요.\n\n" +
    "선물 위를 지나가면 주워요.\n\n" +
    "아래 빨간 문에 닿을 때까지 걸린 시간이 기록이에요. 언덕마다 가장 빠른 기록과 가장 많이 주운 선물 수를 적어 둬요.\n\n" +
    "언덕의 길은 탈 때마다 같아요.\n\n" +
    "화면에서 나갔다 오거나 창을 열었다 닫으면 멈춰 있다가, 누르면 이어서 가요."
private val SIDES = mapOf(LEFT to "왼쪽", RIGHT to "오른쪽")
/** A time as the top of the screen shows it, from tenths of a second. */
private fun tenths(t: Int) = "${t / 10}.${t % 10}"

/**
 * The whole slope: the time, the gifts and how far down on top, the hill going by, a side of the screen to hold for each way.
 * `awake` is whether the slope is in front. `open`, `at`, `record` and `frozen` are for drawing it as a picture: the panel that is open ("hills", "rules" or none),
 * a ride already under way or over, whether that ride beat a time, and time standing still.
 * `tell`, if given, is told what happens as it happens (see MainActivity.tell): "hill 1" (a ride on that hill is set up), "go", "steer -1" (the side held changes),
 * "pos 123 47 100" once a second of riding (metres down, tenths of a metre across, tenths of a metre a second), "gift 3 140" and "bump 2 151" (how many by now, and how far down),
 * "done 3120 7 2" (ticks, gifts, falls), "stood" (run out, the end panel comes), "held" and "goes" (time waits to be sent on, and is),
 * and where the two side marks are on the screen: "key -1 x0 y0 x1 y1".
 */
@Composable
fun Slope(best: Best, sound: Sounds, soundOn: Boolean, setSound: () -> Unit, save: () -> Unit, awake: Boolean = true, open: String = "hills", at: Run? = null, record: Boolean = false, frozen: Boolean = false, tell: ((String) -> Unit)? = null) {
    var run by remember { mutableStateOf(at ?: Run(0)) }
    var beat by remember { mutableIntStateOf(0) }
    // What moves, read only where things are drawn: the time in seconds, and when and where the last gift was taken.
    var clock by remember { mutableFloatStateOf(0f) }
    val spark = remember { floatArrayOf(-9f, 0f, 0f) }
    val trail = remember(run) { Trail(run) }
    /** The side held, and a push from a screen reader: its side and the time it lasts until. */
    var steer by remember { mutableIntStateOf(0) }
    val nudge = remember { FloatArray(2) }
    /** What the top of the screen says, kept as values of their own so that it is written again only when they change. */
    var time by remember { mutableIntStateOf(run.ticks * 10 / TICKS) }
    var got by remember { mutableIntStateOf(run.gifts) }
    var sheet by rememberSaveable { mutableStateOf(open) }
    /** Whether the sled has run out after the finish, so that the end panel may come, and whether the ride beat a time. */
    var stood by remember { mutableStateOf(run.done) }
    var fresh by remember { mutableStateOf(record) }
    /** Whether time is waiting to be sent on: after the slope was out of sight and after a panel was open. It goes on with the next press. */
    var held by remember { mutableStateOf(false) }
    val art = Art(
        ImageBitmap.imageResource(R.drawable.sled), ImageBitmap.imageResource(R.drawable.tree), ImageBitmap.imageResource(R.drawable.snowman),
        ImageBitmap.imageResource(R.drawable.rock), ImageBitmap.imageResource(R.drawable.gift),
    )

    // (The ride is not something Compose watches: whatever changes what is shown as words counts `beat` up, and it is read here, after it.)
    val r = beat.let { run }
    val began = r.began; val done = r.done; val hill = r.hill
    val still = sheet != "" || !awake || frozen || (done && stood)

    fun hold() { steer = 0; if (run.began && !run.done && !held) { held = true; tell?.invoke("held") } }
    // (Held the moment the slope leaves the front, not a frame later: the screen may not be drawn again before it is gone.)
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { hold() }

    LaunchedEffect(still, run) {
        if (still) { hold(); return@LaunchedEffect }
        var last = 0L; var owed = 0f
        while (true) {
            val now = withFrameNanos { it }; val passed = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(.1f); last = now
            clock += passed
            if (!run.began || held) continue
            owed += passed * TICKS
            while (owed >= 1f) {
                owed -= 1f
                val did = run.tick(if (clock < nudge[1]) nudge[0].toInt() else steer); trail.note(run)
                if (did and GOT != 0) { val t = run.things[run.last]; spark[0] = clock; spark[1] = t.x; spark[2] = t.at; sound.gift(); got = run.gifts; tell?.invoke("gift ${run.gifts} ${run.at.toInt()}") }
                if (did and BUMPED != 0) { sound.bump(); tell?.invoke("bump ${run.bumps} ${run.at.toInt()}") }
                if (did and ARRIVED != 0) { sound.arrive(); fresh = best.note(run.which, run.ticks, run.gifts); save(); tell?.invoke("done ${run.ticks} ${run.gifts} ${run.bumps}"); beat++ }
                else if (!run.done && run.ticks % TICKS == 0) tell?.invoke("pos ${run.at.toInt()} ${(run.x * 10).toInt()} ${(run.speed * 10).toInt()}")
            }
            if (run.ticks * 10 / TICKS != time) time = run.ticks * 10 / TICKS
            if (run.done && !stood && run.speed == 0f) { stood = true; tell?.invoke("stood") }
        }
    }

    val press by rememberUpdatedState { ->
        // (Nothing is pressed while a panel is open or after the finish, however the touch got here.)
        if (sheet == "" && !run.done) {
            if (!run.began) { run.go(); sound.go(); tell?.invoke("go"); beat++ } else if (held) { held = false; tell?.invoke("goes") }
        }
    }
    val hand by rememberUpdatedState { to: Int -> if (to != steer) { steer = to; tell?.invoke("steer $to") } }
    fun ride(which: Int) { run = Run(which); time = 0; got = 0; stood = false; fresh = false; held = false; steer = 0; spark[0] = -9f; sheet = ""; tell?.invoke("hill $which"); beat++ }
    /** (For `tell` only: where a thing is in the window, which is the whole screen.) */
    fun Modifier.told(what: String) = if (tell == null) this else onGloballyPositioned { c -> c.boundsInWindow().let { tell("$what ${it.left.toInt()} ${it.top.toInt()} ${it.right.toInt()} ${it.bottom.toInt()}") } }

    // Back closes a panel that lies over a ride; from a ride it opens the hills. Only from the hills of a ride not yet begun does it leave the game.
    BackHandler(sheet == "rules" || (sheet == "hills" && began)) { sheet = "" }
    BackHandler(sheet == "" && began) { sheet = "hills" }

    Box(Modifier.fillMaxSize()) {
        // The slope takes the whole screen. A finger held on its left half slides the sled to the left, on its right half to the right; the finger that came down last counts.
        val name = hill.name
        // (The haze reaches from the top of the screen to a little below the time and the line under it.)
        val haze = with(LocalDensity.current) { WindowInsets.safeDrawing.getTop(this) + 120.dp.toPx() }
        Canvas(
            Modifier.fillMaxSize().semantics { contentDescription = "눈 언덕, $name" }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        var mine = -1L
                        while (true) {
                            val e = awaitPointerEvent()
                            for (c in e.changes) if (c.changedToDown()) { mine = c.id.value; press() }
                            val down = e.changes.filter { it.pressed }; val by = down.firstOrNull { it.id.value == mine } ?: down.lastOrNull()
                            hand(if (by == null) 0 else if (by.position.x < size.width / 2f) LEFT else RIGHT)
                        }
                    }
                },
        ) { slope(art, run, trail, Look(clock, spark[0], spark[1], spark[2]), haze) }

        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val low = maxHeight < 560.dp
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                Row(Modifier.fillMaxWidth().height(if (low) 48.dp else 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    val shows = tenths(time); val all = hill.gifts
                    Row(Modifier.semantics(mergeDescendants = true) { contentDescription = "시간 ${shows}초" }, verticalAlignment = Alignment.Bottom) {
                        Text(shows, Modifier.clearAndSetSemantics { }, fontSize = if (low) 26.sp else 32.sp, fontWeight = FontWeight.Bold, color = INK, maxLines = 1)
                        Text("초", Modifier.padding(start = 3.dp, bottom = 5.dp).clearAndSetSemantics { }, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = INK.copy(alpha = .8f), maxLines = 1)
                    }
                    Row(Modifier.padding(start = 12.dp).semantics(mergeDescendants = true) { contentDescription = "선물 ${got}개, 모두 ${all}개" }, verticalAlignment = Alignment.CenterVertically) {
                        Image(art.gift, null, Modifier.size(24.dp)); Text("$got/$all", Modifier.padding(start = 4.dp).clearAndSetSemantics { }, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = INK, maxLines = 1)
                    }
                    Text(name, Modifier.weight(1f).padding(start = 12.dp), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = INK.copy(alpha = .75f), maxLines = 1, softWrap = false)
                    Round(Icons.Outlined.Landscape, "언덕 고르기") { sheet = "hills" }
                    Round(Icons.AutoMirrored.Outlined.HelpOutline, "놀이 방법") { sheet = "rules" }
                    Round(if (soundOn) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff, if (soundOn) "소리 끄기" else "소리 켜기", setSound)
                }
                // How far down the hill the sled is. (Drawn from the ride itself with every picture; `clock` is read so that it is drawn again.)
                Canvas(Modifier.fillMaxWidth().height(10.dp).semantics { contentDescription = "언덕을 내려온 만큼" }) { clock.let { progress(run.at / run.hill.length) } }
            }
            /**
             * A mark where a thumb goes for each side. It takes no touch itself: the slope under it does, as everywhere else on that half.
             * A screen reader cannot hold a finger down, so pressed through one it slides the sled that way for half a second.
             */
            @Composable fun Key(to: Int, modifier: Modifier) = Canvas(
                modifier.size(if (low) 60.dp else 72.dp).told("key $to").clip(RoundedCornerShape(22.dp)).background(if (steer == to) BLUE.copy(alpha = .38f) else BLUE.copy(alpha = .13f))
                    .semantics { contentDescription = "${SIDES.getValue(to)}으로"; role = Role.Button; onClick { press(); nudge[0] = to.toFloat(); nudge[1] = clock + .5f; true } },
            ) {
                val s = minOf(size.width, size.height) * .2f; val c = Offset(size.width / 2, size.height / 2)
                drawPath(Path().apply { moveTo(c.x - to * s * 1.1f, c.y); lineTo(c.x + to * s * 1.1f, c.y); moveTo(c.x + to * s * .25f, c.y - s * .85f); lineTo(c.x + to * s * 1.1f, c.y); lineTo(c.x + to * s * .25f, c.y + s * .85f) }, INK, style = Stroke(s * .4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            if (!done) {
                Key(LEFT, Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = if (low) 10.dp else 20.dp))
                Key(RIGHT, Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = if (low) 10.dp else 20.dp))
                if (!began || (held && !frozen)) Text(
                    if (began) "누르면 이어서 가요" else "왼쪽이나 오른쪽을 누르고 있으면\n그쪽으로 가요. 누르면 출발해요",
                    Modifier.align(Alignment.Center).clip(RoundedCornerShape(14.dp)).background(PANEL.copy(alpha = .94f)).padding(horizontal = 16.dp, vertical = 9.dp),
                    fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = INK, textAlign = TextAlign.Center,
                )
            }
        }

        if (done && stood && sheet == "") Panel("${seconds(r.ticks)}초", null) {
            Text(name, Modifier.padding(bottom = 6.dp), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = INK)
            Text("선물 ${r.gifts}개 (모두 ${hill.gifts}개)", fontSize = 15.sp, color = INK)
            Text("넘어진 횟수 ${r.bumps}번", Modifier.padding(top = 4.dp), fontSize = 15.sp, color = INK)
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("가장 빠른 기록 ${seconds(best.fastest[r.which])}초", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = INK)
                if (fresh) Text("새 기록", Modifier.padding(start = 8.dp).clip(RoundedCornerShape(8.dp)).background(RED).padding(horizontal = 8.dp, vertical = 2.dp), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            Button({ ride(r.which) }, Modifier.padding(top = 16.dp).heightIn(min = 52.dp).widthIn(min = 180.dp)) { Text("다시 타기", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
            TextButton({ sheet = "hills" }, Modifier.padding(top = 4.dp).heightIn(min = 48.dp)) { Text("다른 언덕", fontSize = 15.sp, color = INK) }
        }
        if (sheet == "hills") Panel("눈썰매", { sheet = "" }) {
            for ((i, h) in HILLS.withIndex()) {
                val has = best.fastest[i] != 0
                // (Said as one thing to a screen reader, and found by it in tools/play.py: the hill's name alone is also written at the top of the screen.)
                val says = "${h.name} ${h.length}미터. " + if (has) "가장 빠른 기록 ${seconds(best.fastest[i])}초, 선물 ${best.most[i]}개 (모두 ${h.gifts}개)" else "기록 없음, 선물 ${h.gifts}개"
                Column(Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(16.dp)).background(SKY.copy(alpha = .6f)).clickable(role = Role.Button) { ride(i) }.semantics { contentDescription = says }.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(h.name, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = INK)
                        Text("${h.length}미터", Modifier.padding(start = 8.dp, bottom = 1.dp), fontSize = 14.sp, color = INK.copy(alpha = .8f))
                    }
                    Text(if (has) "가장 빠른 기록 ${seconds(best.fastest[i])}초 · 선물 ${best.most[i]}/${h.gifts}" else "기록 없음 · 선물 ${h.gifts}개", Modifier.padding(top = 3.dp), fontSize = 14.sp, color = INK.copy(alpha = .85f))
                }
            }
            TextButton({ sheet = "" }, Modifier.padding(top = 4.dp).heightIn(min = 48.dp)) { Text("닫기", fontSize = 15.sp, color = INK) }
        }
        if (sheet == "rules") Panel("놀이 방법", { sheet = "" }) {
            Text(RULES, fontSize = 15.sp, lineHeight = 22.sp, color = INK)
            TextButton({ sheet = "" }, Modifier.padding(top = 6.dp).heightIn(min = 48.dp)) { Text("닫기", fontSize = 15.sp, color = INK) }
        }
    }
}

@Composable
private fun Round(icon: ImageVector, says: String, onClick: () -> Unit) = IconButton(onClick, Modifier.size(48.dp)) { Icon(icon, says, tint = INK) }

/** A panel over the slope. A touch beside it closes it, if it can be closed; one that cannot be closed leaves what shows beside it to be touched. */
@Composable
private fun Panel(title: String, close: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) = Box(
    Modifier.fillMaxSize().background(Color(0x7A0F2238)).then(if (close != null) Modifier.pointerInput(close) { detectTapGestures { close() } } else Modifier).safeDrawingPadding().padding(24.dp), contentAlignment = Alignment.Center,
) {
    Column(
        Modifier.widthIn(max = 320.dp).clip(RoundedCornerShape(24.dp)).background(PANEL).pointerInput(Unit) { detectTapGestures { } }.semantics { paneTitle = title }.verticalScroll(rememberScrollState()).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, Modifier.padding(bottom = 12.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = INK, textAlign = TextAlign.Center)
        content()
    }
}

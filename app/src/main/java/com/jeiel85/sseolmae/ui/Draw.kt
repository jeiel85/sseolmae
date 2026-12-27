package com.jeiel85.sseolmae.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.jeiel85.sseolmae.core.*
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

val SNOW = Color(0xFFF4F9FD)
val PISTE = Color(0xFFFFFFFF)
val SHADE = Color(0xFFB7D0E6)
val WOODS = Color(0xFFC6DBEC)
val INK = Color(0xFF14284B)
val RED = Color(0xFFD0271B)
val BLUE = Color(0xFF1B63A8)
val GOLD = Color(0xFFF2B01E)

class Art(val sled: ImageBitmap, val tree: ImageBitmap, val snowman: ImageBitmap, val rock: ImageBitmap, val gift: ImageBitmap) {
    fun of(kind: Int) = when (kind) { TREE -> tree; SNOWMAN -> snowman; ROCK -> rock; else -> gift }
}
/** How wide each kind of thing is drawn, in metres, and the sled. */
private val DRAWN = floatArrayOf(2.5f, 2f, 2.3f, 1.05f)
private const val SLED = 1.6f

/** Where the sled has been: where it was across the slope at every half metre down, for the tracks it leaves. */
class Trail(run: Run) {
    private val xs = FloatArray(32) { run.x }
    private var mark = (run.at * 2).toInt()
    fun note(run: Run) { val k = (run.at * 2).toInt(); while (mark < k) { mark++; xs[mark % xs.size] = run.x } }
    /** Lays a track that was not seen being made: the sled was at `x` at half metre `k`. (A ride shown in the middle of its way has one.) */
    fun lay(k: Int, x: Float) { if (k <= mark && k > mark - xs.size) xs[k % xs.size] = x }
    /** Where it was at half metre `k`, or NaN if that is not remembered. */
    fun x(k: Int) = if (k < 0 || k > mark || k <= mark - xs.size) Float.NaN else xs[k % xs.size]
}

/** What moves on the slope besides the ride itself: the time in seconds, and when and where the last gift was taken. */
class Look(val time: Float, val gotAt: Float = -9f, val gotX: Float = 0f, val gotDown: Float = 0f)

/** A number between 0 and 1 that is always the same for the same two numbers. */
fun chance(a: Int, b: Int): Float { var h = a * 374761393 + b * 668265263; h = (h xor (h ushr 13)) * 1274126177; return ((h xor (h ushr 16)) and 0xFFFF) / 65536f }

/** How the slope lies in a space of some size: how many pixels a metre is (so that `tall` metres of the hill are seen, and all of it across), where the sled is drawn, and from there where anything else is. */
class Lay(val size: Size, val at: Float, tall: Float) {
    val m = min(size.width / (WIDE + 1.6f), size.height / tall)
    val sledY = size.height * .78f
    fun x(across: Float) = size.width / 2 + (across - WIDE / 2) * m
    fun y(down: Float) = sledY - (down - at) * m
    /** How far down the hill the top and the bottom of the screen are (and a little more, for what stands tall). */
    val far = at + sledY / m + 1f
    val near = at - (size.height - sledY) / m - 4f
}

/** The snow, the banks and woods, everything on the hill in sight, the sled and its tracks. The far end is lost in haze down to `haze` pixels from the top, where the time is written. */
fun DrawScope.slope(art: Art, run: Run, trail: Trail, look: Look, haze: Float, tall: Float = 21f) {
    val lay = Lay(size, run.at, tall); val m = lay.m; val hill = run.hill
    drawRect(WOODS)
    drawRect(Brush.verticalGradient(listOf(SNOW, PISTE)), Offset(lay.x(0f), 0f), Size(WIDE * m, size.height))
    // The snow: low humps that go by, each with a little shade under it.
    for (b in floor(lay.near / 2f).toInt()..ceil(lay.far / 2f).toInt()) for (n in 0..1) {
        val wide = (1f + chance(b, n + 3) * 1.1f) * m; val high = wide * .2f
        val x = lay.x(.9f + chance(b, n) * (WIDE - 1.8f)) - wide / 2; val y = lay.y(b * 2f + chance(b, n + 7) * 2f)
        drawOval(SHADE.copy(alpha = .5f), Offset(x, y - high), Size(wide, high)); drawOval(PISTE, Offset(x - wide * .02f, y - high * 1.32f), Size(wide * 1.04f, high))
    }
    // The start and the finish, lying on the snow.
    fun line(down: Float, a: Color, b: Color) { val y = lay.y(down); val n = 20; val w = WIDE * m / n; for (i in 0 until n) for (j in 0..1) drawRect(if ((i + j) % 2 == 0) a else b, Offset(lay.x(0f) + i * w, y - (j + 1) * m * .3f + m * .3f), Size(w + .5f, m * .3f)) }
    if (lay.near < 0f) line(0f, BLUE.copy(alpha = .55f), PISTE)
    if (lay.far > hill.length) line(hill.length.toFloat(), RED, PISTE)
    // The banks, with a marker post every ten metres.
    for (side in 0..1) { val x = lay.x(side * WIDE); drawLine(SHADE, Offset(x, 0f), Offset(x, size.height), m * .1f) }
    // The tracks the sled leaves, back to the bottom of the screen.
    if (run.began) for (rail in listOf(-.36f, .36f)) {
        val path = Path(); var first = true; var k = (run.at * 2).toInt()
        path.moveTo(lay.x(run.x + rail), lay.sledY)
        while (k * .5f > lay.near) { val x = trail.x(k); if (x.isNaN()) break; path.lineTo(lay.x(x + rail), lay.y(k * .5f)); first = false; k-- }
        if (!first) drawPath(path, SHADE.copy(alpha = .8f), style = Stroke(m * .13f, cap = StrokeCap.Round))
    }

    /** A picture standing on the snow at a place, so wide, with its shadow. */
    fun stand(img: ImageBitmap, x: Float, y: Float, wide: Float, turn: Float = 0f, alpha: Float = 1f) {
        val high = wide * img.height / img.width
        drawOval(Color(0x2A14284B), Offset(x - wide * .42f, y - wide * .1f), Size(wide * .84f, wide * .2f))
        rotate(turn, Offset(x, y - high * .3f)) { drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset((x - wide / 2).toInt(), (y - high + wide * .06f).toInt()), IntSize(wide.toInt(), high.toInt()), alpha = alpha) }
    }
    /** A marker post on a bank. */
    fun post(x: Float, y: Float) { drawRoundRect(RED, Offset(x - m * .07f, y - m * .9f), Size(m * .14f, m * .9f), CornerRadius(m * .07f)); drawRect(PISTE, Offset(x - m * .07f, y - m * .62f), Size(m * .14f, m * .18f)) }
    /** The finish: two poles and a banner between them. */
    fun gate(y: Float) {
        val l = lay.x(-.25f); val r = lay.x(WIDE + .25f); val top = y - m * 3.1f
        for (x in listOf(l, r)) drawRoundRect(INK, Offset(x - m * .09f, top), Size(m * .18f, m * 3.1f), CornerRadius(m * .09f))
        drawRoundRect(RED, Offset(l, top), Size(r - l, m * .75f), CornerRadius(m * .12f))
        val n = 14; val w = (r - l) / n; for (i in 0 until n) if (i % 2 == 0) drawRect(PISTE, Offset(l + i * w + w * .2f, top + m * .22f), Size(w * .6f, m * .31f))
    }

    // Everything that stands: the woods beside the slope, the posts, what is on the hill, the gate. Drawn from the far end, the sled in its turn.
    class Seen(val down: Float, val draw: () -> Unit)
    val seen = ArrayList<Seen>()
    val columns = ceil(lay.x(0f) / (2.6f * m)).toInt() + 1
    for (b in floor(lay.near / 3.2f).toInt()..ceil(lay.far / 3.2f).toInt()) for (side in 0..1) for (c in 0 until columns) {
        val down = b * 3.2f + chance(b, side * 50 + c) * 1.8f; val out = 1.2f + c * 2.6f + chance(b, side * 50 + c + 20) * .7f; val wide = (2.3f + chance(b, side * 50 + c + 40) * .9f) * m
        seen += Seen(down) { stand(art.tree, lay.x(if (side == 0) -out else WIDE + out), lay.y(down), wide) }
    }
    for (b in floor(lay.near / 10f).toInt().coerceAtLeast(0)..ceil(lay.far / 10f).toInt()) if (b * 10 < hill.length) for (side in 0..1) seen += Seen(b * 10f - .01f) { post(lay.x(side * WIDE), lay.y(b * 10f)) }
    for ((i, t) in run.things.withIndex()) if (t.at > lay.near && t.at < lay.far && !(t.kind == GIFT && run.gone[i])) seen += Seen(t.at) {
        // A gift bobs a little, so that it is seen to be something to take.
        if (t.kind == GIFT) stand(art.gift, lay.x(t.x), lay.y(t.at) - (sin(look.time * 4f + t.at) * .08f + .1f) * m, DRAWN[GIFT] * m)
        else stand(art.of(t.kind), lay.x(t.x), lay.y(t.at), DRAWN[t.kind] * m)
    }
    if (lay.far > hill.length) seen += Seen(hill.length.toFloat()) { gate(lay.y(hill.length.toFloat())) }
    seen.sortByDescending { it.down }

    fun sled() {
        val x = lay.x(run.x); val y = lay.sledY; val fallen = run.tumble > 0; val part = 1f - run.tumble / TUMBLE.toFloat()
        // Leaning into the slide; after a fall, rocking until it sits up again.
        val turn = if (fallen) sin(part * 14f) * 26f * (1f - part) else run.slide / SIDE * 9f
        stand(art.sled, x, y, SLED * m, turn)
        if (fallen) for (n in 0 until 7) { val a = n * .9f + 1f; val far = (.5f + part * 1.1f) * m; drawCircle(PISTE.copy(alpha = (1f - part) * .95f), (.34f - part * .12f) * m, Offset(x + kotlin.math.cos(a) * far, y - m * .3f - kotlin.math.abs(sin(a)) * far * .7f)) }
    }
    var drawn = false
    for (s in seen) { if (!drawn && s.down <= run.at) { sled(); drawn = true }; s.draw() }
    if (!drawn) sled()

    // A gift just taken: a ring of sparks where it lay.
    val since = look.time - look.gotAt
    if (haze > 0f) drawRect(Brush.verticalGradient(0f to SNOW, .55f to SNOW.copy(alpha = .9f), 1f to SNOW.copy(alpha = 0f), startY = 0f, endY = haze), size = Size(size.width, haze))
    if (since in 0f..(.4f)) { val p = since / .4f; val c = Offset(lay.x(look.gotX), lay.y(look.gotDown) - m * .5f); for (n in 0 until 8) { val a = n * 0.785f; drawCircle(GOLD.copy(alpha = 1f - p), m * .11f * (1f - p * .5f), c + Offset(kotlin.math.cos(a), sin(a)) * (m * (.3f + p * .9f))) } }
}

/** How far down the hill the ride is: a line with the sled's place on it. */
fun DrawScope.progress(part: Float) {
    val y = size.height / 2; val r = size.height / 2
    drawLine(INK.copy(alpha = .18f), Offset(r, y), Offset(size.width - r, y), size.height * .45f, StrokeCap.Round)
    drawLine(BLUE, Offset(r, y), Offset(r + (size.width - 2 * r) * part.coerceIn(0f, 1f), y), size.height * .45f, StrokeCap.Round)
    drawCircle(RED, r * .95f, Offset(r + (size.width - 2 * r) * part.coerceIn(0f, 1f), y))
}

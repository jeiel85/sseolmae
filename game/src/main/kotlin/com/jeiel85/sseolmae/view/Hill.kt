package com.jeiel85.sseolmae.view

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.math.Interpolation
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.utils.Align
import com.jeiel85.sseolmae.core.Event
import com.jeiel85.sseolmae.core.Pal
import com.jeiel85.sseolmae.core.Phase
import com.jeiel85.sseolmae.core.Rider
import com.jeiel85.sseolmae.core.Rules
import com.jeiel85.sseolmae.core.Run
import com.jeiel85.sseolmae.core.Sled
import com.jeiel85.sseolmae.core.Sort
import com.jeiel85.sseolmae.core.Thing
import com.jeiel85.sseolmae.core.Trick
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** The run as it is seen, heard and felt: the slope from behind, the train of sleds, and behind it the avalanche with the yeti on top. What moves by itself moves twelve times a second, as clay figures do on film. */
class Hill(private val kit: Kit, private val ui: Ui, private val feel: Feel, private val ground: Ground, val run: Run, private val sled: Sled) {
    private val bits = Bits(kit); private val dice = Random(4)
    var time = 0f; private set
    /** Since a slope was done or the run lost. */
    var done = 0f; private set
    /** The first run explains itself. */
    var taught = true
    /** Without the score and the like at the top: something is being chosen there. */
    var bare = false
    private var shake = 0f; private var stop = 0f; private var camX = 0f; private var zoom = 0f; private var tilt = 0f; private var ahead = 0f; private var wipe = 1f; private var bump = 9f; private var white = 0f; private var gloat = 0f; private var yetiX = 0f; private var beyond = 0f
    private var sign = ""; private var signFor = 0f; private var signColor = Ink.RED; private var shownScore = 0f; private var scorePop = 0f; private var fullFor = 0f; private var coinRow = 0; private var coinAt = -9f; private var paid = 0; private var gain = 0; private var hutZ = 0f; private var learned = 0; private var hinted = 0f
    private val pops = HashMap<Int, Float>()
    /** Whom the yeti has: they ride with him. */
    private val caught = ArrayList<Pal>()
    /** What was knocked away and flies off. */
    private class Flyer(val p: TextureRegion, var x: Float, var y: Float, var z: Float, var vx: Float, var vy: Float, var vz: Float, val wide: Float, val spin: Float, val life: Float) { var age = 0f }
    private val flyers = ArrayList<Flyer>()
    private class Clump(val look: Int, val u: Float, val row: Int, val size: Float, val seed: Float)
    private val clumps = List(42) { k -> val row = k % 3; Clump(if (k % 11 == 3) 3 else if (k % 13 == 5) 4 else intArrayOf(0, 1, 2, 5)[dice.nextInt(4)], ((k / 3) + dice.nextFloat() * .7f) / 14f * 2 - 1, row, (1.5f + dice.nextFloat() * .9f) * (if (row == 0) .85f else 1.15f), dice.nextFloat() * 9f) }
    private val flakes = FloatArray(90) { dice.nextFloat() }
    private var air = ground.air(run.place); private var place = run.place; private var before = run.place; private var turned = 1f

    // ---- The finger: how far it moved is how far the sled goes. A flick upwards lets high spirits loose.
    private var off = 0f; private var lastX = 0f; private var fromY = 0f; private var fromAt = 0f; private var held = false; var moved = 0f; private set
    fun down(x: Float, y: Float) { held = true; lastX = x; fromY = y; fromAt = time }
    fun drag(x: Float, y: Float) { if (!held) return; val d = (x - lastX) * 1.35f; moved += abs(d); off += d; lastX = x; if (time - fromAt > .18f || y < fromY) { fromAt = time; fromY = y }; if (y - fromY > 1.4f) { fromY = 99f; run.spur() } }
    fun up() { held = false }
    fun cancel() { held = false }
    /** Steers from outside (the player of the pictures and of the check). */
    fun steer(x: Float) { moved += .02f; off = x - run.slope.middle(run.z + run.v * .12f) }

    init { fresh() }
    /** A slope begins. */
    fun fresh() { done = 0f; ahead = 0f; wipe = 1f; paid = 0; beyond = 0f; run.events.clear(); off = 0f; val p = run.place; if (p != place) { before = place; place = p; turned = 0f }; camX = run.x; yetiX = run.x; say(if (run.twist == com.jeiel85.sseolmae.core.Twist.PLAIN) "${run.at}번째 언덕" else Words.name(run.twist), if (run.twist == com.jeiel85.sseolmae.core.Twist.PLAIN) Ink.PAPER else Ink.GOLD, 1.7f); if (run.at > 1) feel.sound("whoosh", .7f) }
    fun again() { done = 0f; beyond = 0f; caught.clear(); say("다시 달려요!", Ink.GOLD, 1.1f); feel.sound("boost", .8f) }
    fun hush() { signFor = 0f }
    /** A run that was gone on with: the sled stays where it was, and nothing is said again. */
    fun back() { off = run.x - run.slope.middle(run.z + run.v * .12f); hush() }
    private fun say(s: String, c: Color, life: Float) { sign = s; signColor = c; signFor = life; signLife = life }
    private var signLife = 1f

    fun step(dt0: Float) {
        time += dt0; bits.step(dt0); val dt = if (stop > 0f) { stop -= dt0; dt0 * .08f } else dt0
        if (run.phase == Phase.SLIDE || run.phase == Phase.READY) { val far = run.slope.half(run.z) + .9f; off = off.coerceIn(-far, far); run.aim = run.slope.middle(run.z + run.v * .12f) + off; run.step(dt) }
        for (e in ArrayList(run.events)) { seen(e); tell(e) }; run.events.clear()
        if (run.phase == Phase.HUT) { done += dt0; ahead += max(13f, run.v) * dt0; pay() } else if (run.lost) { done += dt0; beyond = min(9f, beyond + dt0 * 13f) }
        shake = max(0f, shake - dt0 * 2.2f); wipe = max(0f, wipe - dt0 * 2.1f); white = max(0f, white - dt0 * 4f); bump += dt0; gloat = max(0f, gloat - dt0); signFor = max(0f, signFor - dt0); scorePop = max(0f, scorePop - dt0 * 4f); turned = min(1f, turned + dt0 * .8f); air = ground.air(before).mix(ground.air(place), turned); fullFor = if (run.spirit >= 1f) fullFor + dt0 else 0f; if (gapNear) hinted += dt0
        shownScore += (run.score - shownScore) * min(1f, dt0 * 9f); for (k in pops.keys.toList()) { val v = pops[k]!! - dt0 * 2.6f; if (v <= 0f) pops.remove(k) else pops[k] = v }
        flyers.removeAll { f -> f.age += dt; f.vy -= 19f * dt; f.x += f.vx * dt; f.y += f.vy * dt; f.z += f.vz * dt; f.age > f.life || f.y < -3f }
        camX += (run.x * .72f + run.slope.middle(run.z) * .28f - camX) * min(1f, dt0 * 7f); zoom += ((if (run.boost > 0f) 1f else 0f) - zoom) * min(1f, dt0 * 5f); tilt += (-run.vx * .32f - tilt) * min(1f, dt0 * 5f); yetiX += (run.x - yetiX) * min(1f, dt0 * 1.8f)
        if (run.phase == Phase.SLIDE && dt0 > 0f) spray(dt0)
    }
    private val gapNear get() = run.gap < 12f
    /** The train goes into the hut, one after the other, and each brings something. */
    private fun pay() { while (paid < run.riders.size && ahead > tail(run.riders[paid]) + .4f) { val r = run.riders[paid++]; val s = ground.spot(run.x, ground.high(run.slope, run.x, hutZ) + 2.6f, hutZ); if (s.z > 0f) bits.word("+${Rules.worth(r.size)}명", s.x + (paid % 3 - 1) * .8f, s.y, .5f + .14f * r.size, if (r.size > 0) Ink.GOLD else Ink.PAPER, .8f); feel.sound("got", .6f, 1f + .05f * min(16, paid)); scorePop = 1f } }
    private fun spray(dt: Float) {
        if (run.up <= 0f && dice.nextFloat() < dt * (18f + abs(run.vx) * 7f + zoom * 40f)) { val side = if (dice.nextBoolean()) .95f else -.95f; val s = ground.spot(run.x + side, ground.high(run.slope, run.x, run.z) + .1f, run.z - .3f); if (s.z > 0f) bits.dust(s.x - run.vx * .02f, s.y, 1 + (zoom * 2).toInt(), 1.6f + abs(run.vx) * .2f, SPRAY, s.z * .9f) }
        if (run.gap < 15f && dice.nextFloat() < dt * 30f * (1 - run.gap / 15f)) { val z = run.z - run.gap + .5f; val x = run.slope.middle(z) + (dice.nextFloat() * 2 - 1) * 7f; val s = ground.spot(x, ground.high(run.slope, x, z) + .8f, z); if (s.z > 0f && s.y > -1f) bits.dust(s.x, s.y, 2, 3f, SPRAY, s.z * .9f) else bits.dust(dice.nextFloat() * ui.w, 0f, 1, 4f, SPRAY, 1.4f) }
    }

    private fun name(what: String, p: Pal) = kit.picture("$what${p.ordinal}")
    /** Whoever else wants to know what happens (the goals). */
    var seen: (Event) -> Unit = {}
    private fun tell(e: Event) { when (e) {
        is Event.Coin -> { coinRow = if (time - coinAt < .5f) coinRow + 1 else 0; coinAt = time; feel.sound("coin", .42f, 1f + .035f * min(18, coinRow)); at(e.t) { x, y, _ -> bits.coins(x, y, 1) } }
        is Event.Joined -> { pops[e.r.id] = 1f; feel.sound("got", .8f, if (e.double) 1.25f else 1f); feel.sound("hey", .6f, .8f + .07f * e.r.pal.ordinal); feel.knock(18, .4f); val same = run.riders.count { it.pal == e.r.pal && it.size == e.r.size }; val s = ground.spot(e.x, ground.high(run.slope, e.x, e.z) + 1.8f, e.z); if (s.z > 0f) { bits.word(if (e.double) "하나 더!" else if (same == 2) "하나만 더!" else "탔다!", s.x, s.y, .52f, if (same == 2) Ink.GOLD else Ink.PAPER, .9f); bits.dust(s.x, s.y - .6f, 6, 3f, SPRAY, s.z * .8f) }; if (learned == 1) { learned = 2; learnedAt = time } }
        is Event.Merged -> { pops[e.r.id] = 1.6f; stop = .09f; shake = max(shake, .35f); feel.sound("merge", 1f, if (e.r.size > 1) .8f else 1f); feel.knock(50, .8f); say(if (e.r.size > 1) "엄청나게 커졌다!" else "셋이 뭉쳤다!", Ink.GOLD, 1.0f); val p = back(tail(e.r)); val s = ground.spot(p.first, p.second + 1f, p.third); if (s.z > 0f) { bits.strips(s.x, s.y, 16, .6f, 9f); bits.dust(s.x, s.y, 12, 6f, SPRAY, s.z) } }
        is Event.Brush -> { feel.sound("whiff", .7f, 1f + .07f * min(8, e.row)); feel.knock(12, .3f); at(e.t) { x, y, k -> bits.word(if (e.row > 1) "아슬아슬 ×${e.row}" else "아슬아슬", x.coerceIn(1.8f, ui.w - 1.8f), y + k * 1.2f, .42f + .03f * min(6, e.row), if (e.row > 2) Ink.GOLD else Ink.PAPER, .7f) } }
        is Event.Smash -> { val man = e.t.sort == Sort.SNOWMAN; feel.sound(if (man) "poof" else "crunch", .9f, .9f + dice.nextFloat() * .3f); feel.knock(if (man) 20 else 35, .6f); if (!man) { shake = max(shake, .25f); stop = max(stop, .025f) }; val p = picture(e.t); flyers += Flyer(p.first, e.t.x, high(e.t.x, e.t.z) + .4f, e.t.z, (e.t.x - run.x) * 5f + (dice.nextFloat() - .5f) * 6f, 8f + dice.nextFloat() * 5f, run.v * 1.15f + 3f, p.second, (dice.nextFloat() - .5f) * 1100f, 1.3f); at(e.t) { x, y, k -> bits.dust(x, y + k * .7f, 12, 7f, SPRAY, k * 1.1f); bits.splinters(x, y + k * .7f, 8, 9f, if (man) SPRAY else Ink.CARD, k * .9f); if (man) bits.coins(x, y + k, 1 + run[Trick.SHOVEL]) } }
        is Event.Crash -> { bump = 0f; if (e.held) { feel.sound("boing", .9f); feel.knock(40, .6f); at(e.t) { x, y, _ -> bits.word("버텼다!", x, y + 1f, .6f, Ink.GOLD, 1f) } } else { white = .8f; shake = 1f; stop = .10f; feel.sound("crash", 1f); feel.knock(140, 1f); say("쿵!", Ink.RED, .7f) }; val p = picture(e.t); flyers += Flyer(p.first, e.t.x, high(e.t.x, e.t.z) + .2f, e.t.z, (e.t.x - run.x) * 4f, 6f, 6f, p.second, (dice.nextFloat() - .5f) * 700f, 1.1f); at(e.t) { x, y, k -> bits.dust(x, y + k * .5f, 18, 8f, SPRAY, k * 1.2f) } }
        is Event.Jump -> { feel.sound("hop", .8f); feel.knock(15, .4f) }
        is Event.Land -> { feel.sound("land", if (e.hard) 1f else .7f); feel.knock(if (e.hard) 70 else 30, .7f); shake = max(shake, if (e.hard) .6f else .22f); val s = ground.spot(e.x, high(e.x, e.z), e.z); if (s.z > 0f) bits.dust(s.x, s.y, if (e.hard) 24 else 10, if (e.hard) 9f else 5f, SPRAY, s.z * 1.1f) }
        is Event.Eaten -> { gloat = 1.1f; caught += e.r.pal; if (caught.size > 5) caught.removeAt(0); feel.sound("gulp", .9f); feel.knock(45, .7f); shake = max(shake, .3f); val p = back(e.r.back); flyers += Flyer(name("back", e.r.pal), p.first, p.second + .5f, p.third, (yetiX - p.first) * 1.5f, 7.5f, run.v - 4f, wide(e.r), 540f, .8f); val s = ground.spot(p.first, p.second + 2.2f, p.third); if (s.z > 0f) bits.word("앗!", s.x.coerceIn(1f, ui.w - 1f), max(3.6f, s.y), .6f, Ink.RED, .8f) }
        Event.Full -> { feel.sound("full", .8f); feel.knock(25, .5f) }
        is Event.Boost -> { feel.sound("boost", 1f); feel.knock(60, .8f); shake = max(shake, .4f); say("신난다!", Ink.GOLD, .9f); if (learned == 4) learned = 5 }
        is Event.Hut -> { gain = e.gain; hutZ = run.z; paid = 0; feel.sound("won", .9f); feel.knock(60, .6f); say("도착!", Ink.GOLD, 1.4f); val s = ground.spot(run.x, high(run.x, run.z) + 2f, run.z); if (s.z > 0f) { bits.strips(s.x, s.y, 40, 3f, 12f) } }
        Event.Lost -> { shake = 1f; stop = .15f; feel.sound("lost", .9f); feel.sound("crash", .8f, .7f); feel.knock(260, 1f); flyers += Flyer(kit.picture("hero5"), run.x, high(run.x, run.z) + .5f, run.z, -1f, 9f, 3f, 1.35f, 420f, 1.6f) }
    } }
    private inline fun at(t: Thing, f: (Float, Float, Float) -> Unit) { val s = ground.spot(t.x, high(t.x, t.z) + t.up + .4f, t.z); if (s.z > 0f) f(s.x, s.y, s.z) }
    private fun high(x: Float, z: Float) = ground.high(run.slope, x, z)
    /** Where the train is so far behind the first sled, with the height of its jump. */
    private fun back(d: Float): Triple<Float, Float, Float> { val a = d - ahead; if (a < 0f) return Triple(run.x, high(run.x, run.z - a) + run.up, run.z - a); val (x, z, up) = run.behind(a); return Triple(x, high(x, z) + up, z) }
    /** How tall whoever rides is drawn: one alone is smaller than the hero, three together larger. */
    private fun tall(r: Rider) = floatArrayOf(1.5f, 1.95f, 2.5f)[r.size]
    private fun wide(r: Rider) = kit.picture("ride${r.pal.ordinal}").let { tall(r) * it.regionWidth / it.regionHeight }
    /** Where a rider is drawn: a little further back than the rules have it, so that the hero is always seen. */
    private fun tail(r: Rider) = r.back + .75f

    // ---- Drawing
    private class Item { var p: TextureRegion? = null; var x = 0f; var y = 0f; var z = 0f; var w = 0f; var turn = 0f; var white = 0f; var alpha = 1f; var sx = 1f; var sy = 1f; var foot = true }
    private val pool = ArrayList<Item>(); private val items = ArrayList<Item>()
    private fun put(p: TextureRegion, x: Float, y: Float, z: Float, w: Float, turn: Float = 0f, white: Float = 0f, alpha: Float = 1f, sx: Float = 1f, sy: Float = 1f, foot: Boolean = true) { val i = pool.removeLastOrNull() ?: Item(); i.p = p; i.x = x; i.y = y; i.z = z; i.w = w; i.turn = turn; i.white = white; i.alpha = alpha; i.sx = sx; i.sy = sy; i.foot = foot; items += i }
    private fun picture(t: Thing): Pair<TextureRegion, Float> { val p = Rules.place(((t.z - 1f) / Rules.LONG).toInt() + 1).ordinal; return when (t.sort) {
        Sort.TREE -> kit.picture("tree$p${t.look}").let { it to floatArrayOf(4.9f, 5.3f, 3.9f)[t.look] * it.regionWidth / it.regionHeight }; Sort.ROCK -> kit.picture("rock$p${t.look % 2}") to 1.85f; Sort.LOG -> kit.picture("log$p") to 4.1f; Sort.BALL -> kit.picture("ball") to 2.3f
        Sort.SNOWMAN -> kit.picture("man${t.look}").let { it to 2f * it.regionWidth / it.regionHeight }; Sort.RAMP -> kit.picture("ramp") to 3.4f; Sort.COIN -> kit.picture("coin") to .74f; Sort.PAL -> name("wait", t.pal!!).let { it to 1.8f * it.regionWidth / it.regionHeight }; Sort.HUT -> kit.picture("hut$p") to 9.4f; Sort.ICE -> kit.picture("icy") to 5f } }

    private fun look() {
        val up = if (run.phase == Phase.READY) Interpolation.smoother.apply(min(1f, time / 1.5f)) else 1f; val near = ((13f - run.gap) / 13f).coerceIn(0f, 1f); val z = run.z + min(ahead, 2.5f); val j = shake * shake * .5f; val jx = (dice.nextFloat() - .5f) * j; val jy = (dice.nextFloat() - .5f) * j
        val back = 14.6f + near * 1.4f - zoom * 1.0f + (1 - up) * 4f; val high = (12.9f + near * 1.2f - (1 - up) * 5.2f) + run.slope.lump(camX, z) * .3f; ground.look(camX + jx, high + jy, z - back, camX + (run.x - camX) * .3f + jx, z + 7.4f, 47f + zoom * 9f, tilt * .35f, ui.w, ui.h)
    }
    fun draw() {
        val b = kit.batch; look(); val q = floor(time * 12) / 12; val s = run.slope; val heroZ = run.z + ahead; val front = run.z - run.gap + beyond
        sky(); b.end(); ground.draw(s, air)
        // Tracks, ice, shadows.
        val shade = air.shade.cpy().lerp(Ink.NIGHT, .25f)
        for (t in s.things) if (t.sort == Sort.ICE && !t.gone && t.z < run.z + 100f) ground.lay(s, t.x, t.z, 2.9f, 2.3f, Color.WHITE, 1 - ground.haze(t.z, air), .02f); ground.paint(kit.picture("icy"))
        val k = run.track; var i = k.size - 1; while (i >= 4) { val a = k[i - 4]; val c = k[i]; if (a[3] <= 0f && c[3] <= 0f && a[2] > front - 1f) for (side in floatArrayOf(-.36f, .36f)) ground.strip(s, a[1] + side, a[2], c[1] + side, c[2], .15f, shade, .5f); i -= 4 }; ground.paint(kit.dot)
        for (t in s.things) { if (t.gone || t.z > run.z + 80f) continue; val a = .55f * (1 - ground.haze(t.z, air)); when (t.sort) { Sort.TREE -> ground.lay(s, t.x + .9f, t.z + .7f, 2.1f, 1.3f, shade, a); Sort.ROCK, Sort.SNOWMAN, Sort.PAL -> ground.lay(s, t.x + .35f, t.z + .3f, 1.15f, .7f, shade, a); Sort.BALL -> ground.lay(s, t.x + .4f, t.z + .3f, 1.5f, .9f, shade, a); Sort.LOG -> ground.lay(s, t.x + .3f, t.z + .4f, 2.7f, .8f, shade, a); Sort.HUT -> ground.lay(s, t.x + 1f, t.z + .5f, 6.4f, 2.4f, shade, a); Sort.COIN -> ground.lay(s, t.x, t.z, .4f, .25f, shade, a * .7f); else -> Unit } }
        for (n in -1 until run.riders.size) { val d = if (n < 0) 0f else tail(run.riders[n]); val p = back(d); val w = if (n < 0) 1.35f else wide(run.riders[n]); if (p.third > front - 2f) ground.lay(s, p.first + .2f, p.third + .15f, w * .85f, w * .5f, shade, .6f) }
        ground.lay(s, s.middle(front) + 1f, front + .8f, 15f, 2.6f, shade, .55f); ground.paint(kit.soft)
        // (A ring round whoever waits: gold if one more makes three.)
        for (t in s.things) if (t.sort == Sort.PAL && !t.gone && t.z < run.z + 70f) { val two = run.riders.count { it.pal == t.pal && it.size == 0 } == 2; val r = 1.15f + .12f * sin(q * 9f); ground.lay(s, t.x, t.z, r, r * .8f, if (two) Ink.GOLD else Ink.PAPER, (if (two) .85f else .5f) * (1 - ground.haze(t.z, air))) }; ground.paint(kit.ring)
        b.begin(); things(q, front); riders(q, heroZ, front); avalanche(q, front); fly()
        items.sortByDescending { it.z }; b.shader = ground.stand; ground.stand.setUniformf("u_haze", air.haze.r, air.haze.g, air.haze.b); ground.stand.setUniformf("u_tint", air.tint.r, air.tint.g, air.tint.b)
        for (o in items) { val v = ground.spot(o.x, o.y, o.z); if (v.z <= 0f) continue; val p = o.p!!; val w = o.w * v.z; val h = w * p.regionHeight / p.regionWidth; if (v.x + w < 0f || v.x - w > ui.w || v.y > ui.h || v.y + h < -h) continue; b.setColor(ground.haze(o.z, air), o.white, 1f, o.alpha); if (o.foot) b.draw(p, v.x - w / 2, v.y, w / 2, h * .12f, w, h, o.sx, o.sy, o.turn) else b.draw(p, v.x - w / 2, v.y - h / 2, w / 2, h / 2, w, h, o.sx, o.sy, o.turn) }
        b.shader = null; pool += items; items.clear(); weather(); bits.draw(); bits.words(ui.px); if (!bare) hud(front)
        if (wipe > 0f) { val a = Interpolation.smooth.apply(wipe); kit.box(0f, 0f, ui.w, ui.h, Ink.SNOW, min(1f, a * 1.6f)) }
    }
    private fun sky() {
        val far = ground.spot(camX, 0f, ground.eyeZ + 118f).y; val back = ground.spot(camX, -.0016f * 118f * 118f, ground.eyeZ + 118f).y
        kit.box(0f, 0f, ui.w, back + .5f, air.haze); fun one(p: com.jeiel85.sseolmae.core.Place, a: Float) { val t = kit.picture("far${p.ordinal}"); val h = max((ui.h - back) / .60f, ui.w * 1.25f * t.regionHeight / t.regionWidth); val w = h * t.regionWidth / t.regionHeight; kit.draw(t, ui.w / 2 - camX * .10f - run.slope.middle(run.z + 40f) * .12f, back + .15f - h * .36f + h / 2, w, h, 0f, Color.WHITE, a) }
        if (turned < 1f) one(before, 1f); one(place, turned); if (far < 0f) return
    }
    private fun things(q: Float, front: Float) {
        for (t in run.slope.things) { if (t.gone && !(t.sort == Sort.HUT && run.phase == Phase.HUT) || t.sort == Sort.ICE || t.z > run.z + 96f || t.z < front - 1f) continue; if (t.sort == Sort.HUT && run.phase != Phase.HUT && t.z < run.z) continue; val (p, w) = picture(t); val y = high(t.x, t.z); val near = ((t.z - ground.eyeZ - 5f) / 4f).coerceIn(0f, 1f); if (near <= 0f) continue; val m = if (t.id % 2 == 0) 1f else -1f
            when (t.sort) {
                Sort.COIN -> put(p, t.x, y + .45f + t.up + .06f * sin(q * 7f + t.z), t.z, w, white = if (place == com.jeiel85.sseolmae.core.Place.NIGHT) .14f else 0f, sx = MathUtils.cos(q * 5f + t.z * .3f).let { if (abs(it) < .12f) .12f else it }, foot = false)
                Sort.BALL -> put(p, t.x, y + 1.0f, t.z, w, turn = -t.x * 50f * if (t.vx > 0f) 1f else 1f, foot = false)
                Sort.PAL -> put(p, t.x, y - .08f + abs(sin(q * 8f + t.id)) * .16f, t.z, w, turn = sin(q * 8f + t.id) * 6f)
                Sort.TREE -> put(p, t.x, y - .15f, t.z, w, turn = sin(q * 1.5f + t.id) * .8f, sx = m, alpha = if (t.z < run.z - 2f) near * .55f else 1f)
                Sort.HUT -> put(p, t.x, y - .3f, t.z + if (ahead > 0f) -.3f else 0f, w, alpha = near)
                else -> put(p, t.x, y - .12f, t.z, w, sx = if (t.sort == Sort.RAMP) 1f else m, alpha = near) } }
        // Flags at the hut.
        for (t in run.slope.things) if (t.sort == Sort.HUT && t.z < run.z + 96f && t.z >= run.z - 1f) for (n in intArrayOf(-1, 1)) put(kit.picture("flag"), t.x + n * 5.3f, high(t.x + n * 5.3f, t.z) - .1f, t.z - .6f, 1f, turn = sin(q * 5f + n) * 3f)
    }
    private fun riders(q: Float, heroZ: Float, front: Float) {
        val scared = run.gap < 9f; val v = (run.v / 14f).coerceAtMost(1.6f)
        if (!run.lost && !(ahead > .6f)) { val x = run.x; val y = high(x, heroZ) + run.up; val lean = run.vx / 8f; val hop = if (bump < .5f) sin(bump * 6.28f) * .7f else 0f; val h = max(0f, hop) + abs(sin(q * 8f)) * .05f * v; val turn = -lean * 13f + sin(q * 9f) * 1.6f * v + if (run.up > 0f) sin(q * 6f) * 6f else 0f
            val pose = when { run.up > .25f || run.boost > 0f && run.boost > run.long - .9f -> 3; scared && run.riders.isEmpty() && sin(q * 2.2f) > .1f -> 4; lean < -.38f -> 1; lean > .38f -> 2; else -> 0 }; val sq = if (run.up <= 0f && run.rise == 0f) 1f else 1.06f
            put(kit.picture("hero${if (pose == 3) 3 else pose}"), x, y + (if (sled in DEEP) .66f else .34f) + h, heroZ + if (sled in DEEP) .02f else -.02f, 1.5f, turn, white, sy = sq); put(kit.picture("sled${sled.ordinal}"), x, y - .04f + h * .6f, heroZ, 1.55f, turn * .8f, white) }
        for ((n, r) in run.riders.withIndex()) { val p = back(tail(r)); if (ahead > 0f && p.third > hutZ - .2f || p.third < front - 1f) continue; val nx = back(max(0f, tail(r) - .7f)); val lean = ((nx.first - p.first) / .7f).coerceIn(-1f, 1f); val pop = pops[r.id] ?: 0f; val hop = (bump - .06f * (n + 1)).let { if (it in 0f..0.5f) sin(it * 6.28f) * .6f else 0f }
            val afraid = run.gap - r.back < 7.5f || sin(q * 1.1f + r.id * 1.7f) > .93f || bump < .9f; val face = name(if (afraid) "back" else "ride", r.pal); val w = tall(r) * face.regionWidth / face.regionHeight * (1 + pop * .42f * abs(sin(pop * 6f))); put(face, p.first, p.second - .04f + max(0f, hop) + abs(sin(q * 8f + r.id * 2f)) * .06f * v, p.third, w, -lean * 17f + sin(q * 9f + r.id) * 2f * v, max(white * .6f, (pop - .6f).coerceIn(0f, .8f))) }
        // The string from sled to sled.
        var a = if (ahead > .6f) null else ground.spot(run.x, high(run.x, heroZ) + run.up + .28f, heroZ - .2f).cpy(); ropes.clear(); for (r in run.riders) { val p = back(tail(r)); val c = if (ahead > 0f && p.third > hutZ - .2f || p.third < front) null else ground.spot(p.first, p.second + .28f, p.third).cpy(); if (a != null && c != null && a.z > 0f && c.z > 0f) ropes += floatArrayOf(a.x, a.y, c.x, c.y, c.z * .05f); a = c }; for (o in ropes) kit.line(o[0], o[1], o[2], o[3], o[4], ROPE, .9f)
    }
    private val ropes = ArrayList<FloatArray>()
    private fun avalanche(q: Float, front: Float) {
        for (c in clumps) { val z = front - c.row * 1.35f - .3f * sin(c.seed); val x = run.slope.middle(z) + c.u * 13.5f; put(kit.picture("puff${c.look}"), x, high(x, z) + floatArrayOf(.45f, 1.0f, 1.6f)[c.row] + abs(sin(q * 5.2f + c.seed)) * .55f, z, c.size * 1.15f, q * (70f + c.seed * 9f) * if (c.seed > 4.5f) 1 else -1, foot = false) }
        val z = front - .9f; val y = high(yetiX, z) + .55f + abs(sin(q * 4.4f)) * .3f; put(kit.picture(if (gloat > 0f) "yeti1" else "yeti0"), yetiX, y, z, 3.5f, sin(q * 4.4f) * 5f); for ((n, p) in caught.withIndex()) { val x = yetiX + floatArrayOf(-2.5f, 2.5f, -3.8f, 3.8f, -5f)[n]; put(name("back", p), x, high(x, z) + 1.1f + abs(sin(q * 5f + n)) * .5f, z - .1f, 1.25f, sin(q * 6f + n * 2) * 12f) }
    }
    private fun fly() { for (f in flyers) put(f.p, f.x, f.y, f.z, f.wide, f.spin * f.age, alpha = min(1f, (f.life - f.age) * 4f), foot = false) }
    private fun weather() {
        // Snow in the air, and lines of speed in high spirits.
        val n = flakes.size / 3; for (i in 0 until n) { val s = .5f + flakes[i * 3 + 2]; val x = ((flakes[i * 3] + time * .05f * s - camX * .02f * s) % 1f + 1f) % 1f * ui.w; val y = ((flakes[i * 3 + 1] - time * (.10f + run.v * .012f) * s) % 1f + 1f) % 1f * ui.h; kit.draw(kit.disc, x, y, .07f * s, .07f * s, 0f, Ink.SNOW, .7f) }
        if (zoom > .05f) { val cx = ui.w / 2; val cy = ui.h * .66f; for (i in 0 until 22) { val a = i * 16.4f + flakes[i] * 9f; val t = (time * 2.2f + flakes[i + 30]) % 1f; val r = 3f + t * 11f; kit.draw(kit.streak, cx + MathUtils.cosDeg(a) * r, cy + MathUtils.sinDeg(a) * r * 1.4f, 2.6f + t * 2f, .10f + t * .12f, a, Ink.SNOW, zoom * .7f * t) } }
        val near = ((12f - run.gap) / 12f).coerceIn(0f, 1f); if (near > 0f && run.phase == Phase.SLIDE) { kit.batch.setColor(1f, 1f, 1f, near * .55f); kit.batch.draw(kit.fade, 0f, 4.5f + near * 2f, ui.w, -(4.5f + near * 2f)) }
    }

    // ---- What is written over it
    private fun hud(front: Float) {
        val top = ui.high; val c = ui.w / 2
        ui.title(commas((shownScore + .5f).toInt()), c, top - .72f, .98f + scorePop * .12f, Ink.PAPER, shade = Ink.NIGHT)
        // How far to the hut.
        val w = min(5.2f, ui.w - 5f); val y = top - 1.62f; kit.plate(c - w / 2, y - .1f, w, .2f, .1f, Ink.NIGHT, .55f); val t = 1 - run.left; kit.plate(c - w / 2, y - .1f, max(.2f, w * t), .2f, .1f, Ink.GOLD); ui.fit("hut${place.ordinal}", c + w / 2 + .1f, y + .06f, .85f, .85f); kit.draw(kit.disc, c - w / 2 + w * t, y, .38f, .38f, 0f, Ink.PAPER); kit.draw(kit.disc, c - w / 2 + w * t, y, .26f, .26f, 0f, Ink.RED)
        ui.fit("coin", .75f, top - .66f, .62f, .62f); ui.title("${run.coins}", 1.18f, top - .66f, .5f, Ink.PAPER, Align.left, shade = Ink.NIGHT); if (run.people > 0) { ui.words("${run.people}명", .48f, top - 1.42f, .42f, Ink.PAPER, Align.left) }
        var x = ui.w - .62f; for (k in Trick.entries) if (run[k] > 0) { ui.fit("trick${k.ordinal}", x, top - 2.3f, .72f, .72f); if (run[k] > 1) ui.title("${run[k]}", x + .26f, top - 2.58f, .28f, Ink.PAPER, shade = Ink.NIGHT); x -= .78f }
        if (run.phase == Phase.SLIDE) { spirits(); val s = ground.spot(yetiX, high(yetiX, front) + 1.6f, front); val seen = s.z > 0f && s.y > .4f
            if (!seen) { val g = run.gap; val a = if (g < 11f) sin(time * 26f) * .05f else 0f; val col = if (g < 11f) Ink.RED else if (g < 18f) Ink.GOLD else Ink.BLUE; val cx = 1.75f; val cy = ui.low + 1.0f; kit.draw(kit.picture("chip"), cx + a, cy, 2.9f, 1.1f, 0f, col); ui.fit("face", cx - .95f + a, cy + .1f, 1.15f, 1.15f); ui.title("${g.toInt()}m", cx + .42f + a, cy, .52f, if (col === Ink.GOLD) Ink.DARK else Ink.PAPER) } }
        if (signFor > 0f && wipe < .5f) { val t0 = signLife - signFor; val pop = Interpolation.swingOut.apply(min(1f, max(.001f, t0 / .22f))); val a = min(1f, signFor / .2f); ui.title(sign, c, ui.h * .74f, 1.25f * pop, signColor, alpha = a, within = ui.w - 1f, shade = Ink.NIGHT); if (sign.endsWith("언덕")) ui.title(Words.name(place), c, ui.h * .74f - 1.15f, .58f * pop, Ink.GOLD, alpha = a, shade = Ink.NIGHT) }
        if (run.phase == Phase.HUT && done > .5f) { val p = Interpolation.swingOut.apply(min(1f, max(.001f, (done - .5f) / .25f))); ui.title("+" + commas(gain), c, ui.h * .74f - 1.3f, .9f * p, Ink.PAPER, shade = Ink.NIGHT) }
        if (!taught) teach()
    }
    /** The gauge of high spirits, which is a button once it is full. */
    private fun spirits() {
        val cx = ui.w - 1.35f; val cy = ui.low + 1.3f; val on = run.spirit >= 1f; val r = 1.02f + if (on) .08f * abs(sin(time * 6f)) else 0f; val p = if (on) ui.spot("신나게", cx - 1.2f, cy - 1.2f, 2.4f, 2.4f) { run.spur() } else 0f; val lump = kit.picture("lump"); val k = 2 * r * (1 - p * .08f)
        if (on) kit.draw(kit.soft, cx, cy, 4.4f, 4.4f, 0f, Ink.GOLD, .7f); kit.draw(lump, cx, cy, k, k, 0f, Ink.NIGHT, .75f); val f = if (run.boost > 0f) run.boost / run.long else run.spirit; if (f > .01f) { val part = TextureRegion(lump, 0, ((1 - f) * lump.regionHeight).toInt(), lump.regionWidth, (f * lump.regionHeight).toInt().coerceAtLeast(1)); kit.batch.setColor(if (on || run.boost > 0f) Ink.GOLD else Ink.RED); kit.batch.draw(part, cx - k / 2, cy - k / 2, k, k * f) }
        ui.fit("trick8", cx, cy + .08f, 1.25f, 1.25f, turn = if (on) sin(time * 14f) * 7f else 0f); if (on) ui.title("신나게!", cx, cy - .92f, .42f, Ink.PAPER, shade = Ink.NIGHT)
    }
    /** What the first run explains, one thing after another, when it matters. */
    private var learnedAt = 0f
    private fun teach() {
        if (learned == 0 && moved > 3f) { learned = 1; learnedAt = time }; if (learned == 2 && (time - learnedAt > 4.5f)) { learned = 3 }; if (learned == 3 && run.spirit >= 1f) { learned = 4 }
        val s = when { run.phase == Phase.READY || learned == 0 && run.phase == Phase.SLIDE -> "손가락을 옆으로 끌면 그만큼 움직여요"; run.phase != Phase.SLIDE || wipe > 0f -> ""; learned == 1 -> "손 흔드는 친구를 스치면 태워요"; learned == 2 -> "같은 친구 셋이 모이면 하나로 커져요"; learned == 4 -> "손가락을 위로 튕기면 신나게! 뭐든 부숴요"; gapNear && hinted < 5f -> "눈사태에 닿으면 맨 뒤 친구부터 놓쳐요"; else -> "" }
        if (s.isNotEmpty() && signFor <= 0.2f) { val w = min(9f, ui.w - .8f); val y = ui.high - 3.7f; ui.panel(ui.w / 2, y, w, 1.25f); ui.words(s, ui.w / 2, y, .44f, Ink.DARK, within = w - .9f); if (learned == 0) ui.fit("hand", ui.w / 2 + sin(time * 3f) * 2.2f, ui.h * .2f, 1.5f, 1.5f) }
    }
    private companion object { /** One sits in these, on the others. */ val DEEP = setOf(Sled.BASIN, Sled.BATH); val SPRAY: Color = Color.valueOf("FFFFFF"); val ROPE: Color = Color.valueOf("8A5A34") }
}

package com.jeiel85.sseolmae.view

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.math.Interpolation
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.Align
import com.jeiel85.sseolmae.core.Bot
import com.jeiel85.sseolmae.core.Gear
import com.jeiel85.sseolmae.core.Goal
import com.jeiel85.sseolmae.core.Goals
import com.jeiel85.sseolmae.core.Pal
import com.jeiel85.sseolmae.core.Phase
import com.jeiel85.sseolmae.core.Player
import com.jeiel85.sseolmae.core.Rules
import com.jeiel85.sseolmae.core.Run
import com.jeiel85.sseolmae.core.Save
import com.jeiel85.sseolmae.core.Sled
import com.jeiel85.sseolmae.core.Trick
import com.jeiel85.sseolmae.core.Twist
import com.jeiel85.sseolmae.core.Watch
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

enum class Place { LOGO, TITLE, PLAY }
/** What lies over the place. */
enum class Over { NONE, PAUSE, LEARN, LOST, RESULT, GOALS, SHOP, BOOK, SETTINGS, HOW, CREDITS, WIPE }

/** The whole game: which screen is up, what its buttons do, and what is remembered. The same on a phone and in the window that its pictures are taken from. */
class Game(private val host: Host) : ApplicationAdapter() {
    lateinit var kit: Kit; private set
    lateinit var ui: Ui; private set
    private lateinit var ears: Ears
    private lateinit var save: Save
    private lateinit var goals: Goals
    private lateinit var tasks: Tasks
    private lateinit var ground: Ground
    var hill: Hill? = null; private set
    var place = Place.LOGO; private set
    var over = Over.NONE; private set
    private var since = 0f
    private var opened = 0f
    /** Set where time is given by hand (pictures): the length of a frame, and a size of its own. */
    var tick = 0f
    var wide = 0
    var tall = 0
    /** A seed for the next run (0: any). */
    var seed = 0
    /** Whether the skilled bot steers (a debug build may ask for it: tools/play.py cannot see what comes). */
    var auto = false
    private var driver: Player? = null
    private var revived = false
    /** The slope whose tricks are on offer, whether others were asked for already, and what they are. */
    private var counted = 0; private var fresh = false; private var offers = emptyList<Trick>()
    /** Who was picked up for the first time in this run. */
    private val news = ArrayList<Pal>()
    private var page = 0
    private var beat = false
    private var earned = 0
    private var doubled = false
    private var shownCoins = 0f
    private var said = ""
    private var asked = 0
    private var still = 0f
    /** For so long a screen that came up by itself takes no touches: a finger still busy with the game would press what it never saw. */
    private var calm = 0f
    private var placed = ""
    /** Which moment of the run was last written down. */
    private var put = -1
    private var told = ""
    /** Pictures still to be got ready while the studio's mark is up, so that nothing stutters later. */
    internal val waiting = ArrayDeque(listOf("title", "logo", "bar", "slab", "chip", "tape", "note", "lump", "icy", "coin", "hug", "face", "flag", "ramp", "ball", "hand", "yeti0", "yeti1") + List(4) { p -> listOf("far$p", "hut$p", "log$p", "rock${p}0", "rock${p}1", "tree${p}0", "tree${p}1", "tree${p}2") }.flatten() + List(8) { listOf("ride$it", "back$it", "wait$it") }.flatten() + List(6) { listOf("hero$it", "sled$it", "puff$it") }.flatten() + List(3) { "man$it" } + List(Trick.entries.size) { "trick$it" } + List(Gear.entries.size) { "gear$it" })

    override fun create() {
        kit = Kit(); ears = Ears(host); ui = Ui(kit, ears); ground = Ground(); save = Save(host.read("save")); goals = Goals(host.read("goals")); tasks = Tasks(ui, goals)
        ears.sounds = host.read("sound") != "off"; ears.music = host.read("music") != "off"; ears.shakes = host.read("feel") != "off"
        fit(); recall(); Gdx.input.setCatchKey(Input.Keys.BACK, true)
        Gdx.input.inputProcessor = object : InputAdapter() {
            private val v = Vector3(); private var playing = false
            private fun at(x: Int, y: Int): Vector3 { v.set(x.toFloat(), y.toFloat(), 0f); return ui.cam.unproject(v) }
            override fun touchDown(x: Int, y: Int, pointer: Int, button: Int): Boolean {
                host.tell("touch $x,$y"); if (still > 0f || calm > 0f) return true
                // (While one finger steers, another may press the button of high spirits.)
                if (pointer != 0) { if (playing) at(x, y).let { if (ui.at(it.x, it.y) == "신나게") hill?.run?.spur() }; return true }; if (place == Place.LOGO) { if (waiting.isEmpty()) go(Place.TITLE); return true }
                val p = at(x, y); playing = false; if (ui.down(p.x, p.y)) return true; if (place == Place.PLAY && over == Over.NONE) { playing = true; hill?.down(p.x, p.y) }; return true
            }
            override fun touchDragged(x: Int, y: Int, pointer: Int): Boolean { if (pointer == 0 && playing) at(x, y).let { hill?.drag(it.x, it.y) }; return true }
            override fun touchUp(x: Int, y: Int, pointer: Int, button: Int): Boolean { if (pointer != 0) return true; if (playing) hill?.up() else at(x, y).let { ui.up(it.x, it.y) }; playing = false; return true }
            override fun touchCancelled(x: Int, y: Int, pointer: Int, button: Int): Boolean { hill?.cancel(); playing = false; return true }
            override fun keyDown(key: Int): Boolean { if (key == Input.Keys.BACK || key == Input.Keys.ESCAPE) { if (still <= 0f) back(); return true }; return false }
        }
    }
    private fun fit() { val w = if (wide > 0) wide else Gdx.graphics.width; val h = if (tall > 0) tall else Gdx.graphics.height; if (w == 0 || h == 0) return; ui.resize(w, h, if (wide > 0) h / 20 else Gdx.graphics.safeInsetTop, if (wide > 0) h / 40 else Gdx.graphics.safeInsetBottom) }
    override fun resize(width: Int, height: Int) = fit()
    override fun pause() { hill?.cancel(); if (place == Place.PLAY && (over == Over.NONE || over == Over.LEARN)) show(Over.PAUSE); keep(); jot() }
    private fun keep() { host.write("save", save.line); host.write("goals", goals.line) }
    private fun open(run: Run) = Hill(kit, ui, ears, ground, run, save.sled).also { h -> h.taught = save.runs > 1; h.seen = Watch(goals, run)::see }
    /** Writes down the run as it stands (now and then, at the end of a slope, and when the game is left): when the system closes the game, it goes on from there. (Nothing once its result has been shown.) */
    private fun jot() { val r = hill?.run; host.write("run", if (r == null || over == Over.RESULT) "" else listOf(r.line, if (revived) 1 else 0, counted, if (fresh) 1 else 0, offers.joinToString(",") { "${it.ordinal}" }).joinToString("|")) }
    private fun recall() {
        val p = host.read("run").split("|"); if (p.size != 5) return; val run = Run.read(p[0]) ?: return; val n = p.subList(1, 4).map { it.toIntOrNull()?.takeIf { v -> v >= 0 } ?: return }
        val some = if (p[4].isEmpty()) emptyList() else p[4].split(",").map { it.toIntOrNull()?.let { i -> Trick.entries.getOrNull(i) } ?: return }
        hill = open(run).also { it.back() }; revived = n[0] == 1; counted = n[1]; fresh = n[2] == 1; offers = some
    }
    private fun go(to: Place) { place = to; since = 0f; show(Over.NONE) }
    fun show(o: Over) { calm = if (place == Place.PLAY && over == Over.NONE && o != Over.NONE && o != Over.PAUSE) .45f else 0f; over = o; opened = 0f }
    /** Back to playing: to learning, if that is what comes. */
    private fun onward() = show(if (hill?.run?.phase == Phase.HUT && counted == hill?.run?.at) Over.LEARN else Over.NONE)
    /** The back key: closes what is open, stops the game, and from the title leaves. */
    fun back() { when {
        place == Place.LOGO -> go(Place.TITLE)
        over == Over.HOW && place == Place.PLAY -> show(Over.PAUSE)
        over == Over.WIPE -> show(Over.SETTINGS)
        over == Over.PAUSE -> onward()
        over == Over.LOST -> Unit
        over == Over.LEARN -> show(Over.PAUSE)
        over == Over.RESULT -> home()
        over != Over.NONE -> show(Over.NONE)
        place == Place.PLAY -> { hill?.cancel(); show(Over.PAUSE) }
        else -> host.leave()
    } }

    /** A new run, perhaps with something learned at once. */
    fun start(gift: Boolean = false) {
        val s = if (seed != 0) seed else Random.nextInt(1, 1 shl 30); val tricks = IntArray(Trick.entries.size); if (gift) tricks[Trick.entries.filter { it != Trick.PIGGY && it != save.sled.trick }.random(Random(s)).ordinal]++
        val run = Run(s, save.gear.copyOf(), save.sled, tricks); goals.begin(); tasks.hush(); hill = open(run); driver = if (auto) Player(Bot.SKILLED, s) else null; revived = false; doubled = false; beat = false; news.clear(); counted = 0; fresh = false; put = -1; go(Place.PLAY)
    }
    /** The bot lets go. */
    fun idle() { driver = null }
    private fun home() { between { if (over == Over.RESULT) hill = null; go(Place.TITLE) } }

    override fun render() {
        val dt = if (tick > 0f) tick else Gdx.graphics.deltaTime.coerceAtMost(1f / 20)
        since += dt; opened += dt; if (still > 0f) still -= dt; if (calm > 0f) calm -= if (tick > 0f) tick else Gdx.graphics.deltaTime; if (place != Place.PLAY) kit.ahead(if (place == Place.LOGO) 20 else 6)
        val b = hill
        ears.play(when { place == Place.LOGO -> ""; place == Place.PLAY && over != Over.RESULT -> "play"; else -> "room" }, dt, over == Over.PAUSE || over == Over.LOST)
        Gdx.gl.glClearColor(Ink.NIGHT.r, Ink.NIGHT.g, Ink.NIGHT.b, 1f); Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)
        ui.begin(dt); kit.batch.begin()
        if (place == Place.PLAY && b != null) {
            if (over == Over.NONE) driver?.let { d -> d.step(b.run, dt); b.steer(b.run.aim) }
            if (over == Over.NONE || over == Over.LOST || over == Over.LEARN) b.step(dt)
            while (goals.fresh.isNotEmpty()) { val g = goals.fresh.removeFirst(); save.earn(g.pay); tasks.tell(g); ears.sound("part"); ears.knock(40, .6f); keep(); host.tell("goal $g") }
            b.bare = over == Over.LEARN; b.draw(); val now = b.run.let { it.at * 40 + it.phase.ordinal * 10 + (it.left * 5).toInt() }; if (now != put) { put = now; jot() }
            if (over == Over.NONE && b.done > if (b.run.lost) 1.9f else 1.6f + min(1.2f, b.run.riders.size * .08f)) { if (!b.run.lost) { if (counted != b.run.at) { counted = b.run.at; fresh = false; offers = b.run.offers(); jot() }; b.hush(); show(Over.LEARN) } else { b.hush(); if (revived) finish() else show(Over.LOST) } }
        }
        when (place) { Place.LOGO -> logo(); Place.TITLE -> title(); Place.PLAY -> controls() }
        when (over) {
            Over.NONE -> Unit; Over.PAUSE -> paused(dt); Over.LEARN -> learn(); Over.LOST -> lost(); Over.RESULT -> result(dt); Over.SHOP -> shop(); Over.GOALS -> trying(); Over.BOOK -> book()
            Over.SETTINGS -> settings(); Over.HOW -> how(); Over.CREDITS -> credits(); Over.WIPE -> wipe()
        }
        if (place == Place.PLAY && (over == Over.NONE || over == Over.LEARN)) tasks.note(dt)
        kit.batch.end()
        val now = "screen $place $over"; if (now != said) { said = now; host.tell(now) }
        if (host.heard) b?.let { q -> val r = q.run; val how = "run ${r.at} ${r.phase} people ${r.people} coins ${r.coins / 5 * 5} moved ${q.moved.toInt().coerceAtMost(3)}"; if (how != told) { told = how; host.tell("$how score ${r.score}") } }
        if (host.heard) { val spots = ui.places; if (spots != placed) { placed = spots; host.tell("places $spots") } }
    }
    private fun finish() { val r = hill!!.run; val won = r.at - 1; for (k in Pal.entries) if (r.met[k.ordinal] > 0) { if (save.met[k.ordinal] == 0) news += k; save.met(k, r.met[k.ordinal]) }; earned = Rules.coins(r.coins, won, save[Gear.PURSE], r[Trick.PIGGY]); save.earn(earned); beat = save.note(r.score, won); shownCoins = 0f; host.trade.finished(); keep(); show(Over.RESULT); jot(); ears.sound("over") }
    /** What an ad gives; whoever bought the ads off gets it at once. */
    /** An ad was asked for: until the answer comes nothing can be pressed (for some seconds at most), and it counts once, on the screen that asked. */
    private fun answer(then: (Boolean) -> Unit): (Boolean) -> Unit { val mine = ++asked; val from = place to over; still = 6f; return { if (mine == asked) { asked++; still = 0f; if (from == place to over) then(it) } } }
    private fun between(then: () -> Unit) { val done = answer { then() }; host.trade.between { done(true) } }
    private fun reward(give: () -> Unit) { if (host.trade.free) give() else host.trade.watch(answer { if (it) give() }) }
    private fun gift(free: String, ad: String) = if (host.trade.free) free else if (host.trade.ready) ad else "지금은 광고가 없어요"
    private val gifts get() = host.trade.free || host.trade.ready

    private fun controls() {
        ui.round("멈춤", ui.w - .85f, ui.high - .66f, .46f, { hill?.cancel(); show(Over.PAUSE) }) { x, y, r -> for (s in intArrayOf(-1, 1)) kit.box(x + s * r * .3f - r * .13f, y - r * .42f, r * .26f, r * .84f, Ink.PAPER) }
    }

    private fun logo() {
        val a = min(1f, since * 2.4f) * min(1f, max(0f, (1.9f - since) * 3f)); val y = ui.h * .54f
        kit.draw(kit.picture("bar"), ui.w / 2, y, 6.2f, 1.75f, 0f, Ink.RED, a); ui.title("EL STUDIO", ui.w / 2, y, .8f, Ink.PAPER, alpha = a)
        repeat(3) { waiting.removeFirstOrNull()?.let(kit::picture) }
        if (since > 1.95f && waiting.isEmpty()) go(Place.TITLE)
    }
    private fun cover(name: String, alpha: Float) { val p = kit.picture(name); val k = max(ui.w / p.regionWidth, ui.h / p.regionHeight); kit.draw(p, ui.w / 2, ui.h / 2, p.regionWidth * k, p.regionHeight * k, 0f, Color.WHITE, alpha) }
    private val sky = com.badlogic.gdx.graphics.g2d.TextureRegion()
    private fun title() {
        val p = kit.picture("title"); val broad = ui.w > ui.h * .72f; val air = if (broad) 0f else 2.7f; val k = max(ui.w / p.regionWidth, (ui.h - air) / p.regionHeight) * 1.02f; val pw = p.regionWidth * k; val ph = p.regionHeight * k; val px = ui.w / 2 + sin(since * .5f) * (pw - ui.w) * .3f
        // (On a phone the picture begins lower and its sky goes on above it, so that the name does not cover the yeti.)
        kit.draw(p, px, ui.h - air - ph / 2 + if (broad) (ph - ui.h) * .4f else 0f, pw, ph)
        if (!broad) { if (sky.texture == null) sky.setRegion(p, 0, 1, p.regionWidth, 2); kit.draw(sky, px, ui.h - air / 2 + .02f, pw, air + .06f) }
        kit.batch.setColor(Ink.NIGHT.r, Ink.NIGHT.g, Ink.NIGHT.b, .9f); kit.batch.draw(kit.fade, 0f, 7.4f, ui.w, -7.4f)
        val c = if (broad) ui.w * .72f else ui.w / 2; val drop = Interpolation.bounceOut.apply(min(1f, since / .7f)); val y = ui.high - 2.3f
        ui.fit("logo", ui.w / 2, y + (1 - drop) * 6f, 9f, 4.3f)
        val b = ui.low + .3f; val going = hill != null
        if (going) { val q = hill!!.run; ui.button("이어 하기", "이어 하기", c, b + 3.75f, 6.4f, 1.55f, small = "${q.at}번째 언덕") { go(Place.PLAY); onward() }; ui.button("새로 하기", "새로 하기", c, b + 5.35f, 4.4f, 1.05f, Ink.BLUE) { start() } }
        else ui.button("게임 시작", "게임 시작", c, b + 3.75f, 6.4f, 1.65f, small = if (save.runs > 0) "최고 %,d점 · 언덕 ${save.slopes}개".format(save.best) else "") { start() }
        ui.button("창고", "창고", c - 2.62f, b + 2.1f, 2.5f, 1.2f, Ink.GREEN, icon = "coin") { page = 0; show(Over.SHOP) }
        ui.button("과제", "과제", c, b + 2.1f, 2.5f, 1.2f, Ink.GREEN, icon = "flag") { tasks.turn(); show(Over.GOALS) }
        ui.button("친구들", "친구들", c + 2.62f, b + 2.1f, 2.5f, 1.2f, Ink.BLUE) { page = 0; show(Over.BOOK) }
        if (Gear.entries.any { save[it] < it.most && save.coins >= it.cost(save[it]) } || Sled.entries.any { !save.has(it) && save.coins >= it.price }) kit.draw(kit.disc, c - 1.5f, b + 2.6f, .34f, .34f, 0f, Ink.GOLD)
        for ((n, o) in listOf("놀이 방법" to Over.HOW, "설정" to Over.SETTINGS, "만든 이들" to Over.CREDITS).withIndex()) ui.link(o.first, o.first, c + (n - 1) * 2.7f, b + .75f, .4f, Ink.PAPER) { show(o.second) }
    }

    private fun paused(dt: Float) {
        ui.cover(); val c = ui.w / 2; val m = ui.h / 2; ui.panel(c, m, 8.2f, 12.2f); ui.title("잠깐 멈춤", c, m + 5f, .85f, Ink.DARK)
        ui.button("계속하기", "계속하기", c, m + 3.45f, 5.8f, 1.5f) { onward() }
        tasks.rows(c, m + 1.95f, 6.9f, .84f, dt)
        toggles(c, m - 1.2f)
        ui.button("놀이 방법", "놀이 방법", c, m - 2.95f, 5.8f, 1.15f, Ink.BLUE) { show(Over.HOW) }
        ui.button("처음 화면으로", "처음 화면으로", c, m - 4.4f, 5.8f, 1.15f, Ink.DARK) { go(Place.TITLE) }
    }
    private fun toggles(c: Float, y: Float) {
        fun one(n: Int, label: String, on: Boolean, flip: () -> Unit) = ui.button(label, label, c + (n - 1) * 1.98f, y, 1.85f, 1.15f, if (on) Ink.GREEN else Ink.ASH, Ink.PAPER, small = if (on) "켜짐" else "꺼짐", act = flip)
        one(0, "소리", ears.sounds) { ears.sounds = !ears.sounds; host.write("sound", if (ears.sounds) "on" else "off") }
        one(1, "음악", ears.music) { ears.music = !ears.music; host.write("music", if (ears.music) "on" else "off") }
        one(2, "진동", ears.shakes) { ears.shakes = !ears.shakes; host.write("feel", if (ears.shakes) "on" else "off") }
    }

    // ---- In a hut
    /** One of three tricks to learn. An ad brings three others. */
    private fun learn() {
        ui.cover(min(.66f, opened * 4f)); val b = hill!!; val r = b.run; val c = ui.w / 2; val w = min(9f, ui.w - .8f); val m = ui.h / 2
        ui.title("${r.at}번째 산장", c, m + 6.7f, .9f, Ink.GOLD, within = 9f); ui.words("${r.people}명이 함께 왔어요 · %,d점".format(r.score), c, m + 5.75f, .42f, Ink.PAPER, within = 9f); ui.title("하나 배우고 떠나요", c, m + 4.8f, .56f, Ink.CREAM)
        val h = 2.75f
        for ((i, o) in offers.withIndex()) { val cy = m + 2.95f - h * i; val slide = Interpolation.swingOut.apply(min(1f, max(.001f, opened * 3f - i * .35f))); val x = c + (1 - slide) * 11f; val p = ui.spot("재주 ${Words.name(o)}", x - w / 2, cy - h / 2 + .08f, w, h - .16f) { r.add(o); ears.sound("part"); onto() }; val k = 1 - p * .03f
            kit.draw(kit.picture("note"), x + .08f, cy - .18f, w * k, (h - .26f) * k, 0f, Ink.NIGHT, .6f); kit.draw(kit.picture("note"), x, cy, w * k, (h - .26f) * k, 0f, NOTES[i]); ui.fit("trick${o.ordinal}", x - w / 2 + 1.5f, cy + .02f, 2f, 2f, turn = sin(opened * 4f + i) * 3f); ui.title(Words.name(o), x - w / 2 + 2.8f, cy + .45f, .66f, Ink.DARK, Align.left, within = 4f); ui.words(Words.effect(o), x - w / 2 + 2.8f, cy - .38f, .38f, Ink.CARD, Align.left, within = w - 3.4f)
            if (o.most > 1) for (n in 0 until o.most) kit.draw(kit.disc, x + w / 2 - .8f - (o.most - 1 - n) * .34f, cy + .68f, .24f, .24f, 0f, if (n < r[o]) Ink.RED else Ink.ASH, if (n < r[o]) 1f else .6f) }
        if (!fresh && offers.isNotEmpty()) ui.button("다른 것", "다른 재주 보기", c, m - 5.1f, 5.8f, 1.25f, Ink.GREEN, small = gift("광고 없이", "광고 보기"), on = gifts) { reward { fresh = true; opened = 0f; offers = r.offers(); jot() } }
        if (offers.isEmpty()) ui.button("다음 언덕", "다음 언덕", c, m, 6.6f, 1.6f) { onto() }
        val next = Rules.place(r.at + 1); val odd = r.twist(r.at + 1); ui.words(if (next != r.place) "다음은 ${Words.name(next)}" else "다음은 ${r.at + 1}번째 언덕", c, m - 6.4f, .4f, Ink.CREAM); if (odd != Twist.PLAIN) ui.title("${Words.name(odd)}, ${Words.effect(odd)}", c, m - 7.05f, .42f, Ink.GOLD, within = 9f)
    }
    private fun onto() { keep(); hill!!.run.next(); hill!!.fresh(); show(Over.NONE) }

    private fun lost() {
        ui.cover(min(.6f, opened * 3f)); val r = hill!!.run; val c = ui.w / 2; val m = ui.h / 2; ui.panel(c, m - .6f, 8.2f, 11.4f); val p = Interpolation.swingOut.apply(min(1f, max(.001f, opened * 2.4f))); ui.fit("hug", c, m + 3.1f + sin(opened * 5f) * .06f, 6.4f * p, 5.6f * p, turn = sin(opened * 2.5f) * 2f); ui.title("설인에게 잡혔어요", c, m - .55f, .74f, Ink.DARK, within = 7f)
        ui.words("${r.at}번째 언덕 · 산장까지 ${(r.left * Rules.LONG).toInt()}미터", c, m - 1.4f, .42f, Ink.CARD, within = 7f)
        ui.button("도망", "빠져나와 더 달리기", c, m - 2.95f, 6.9f, 1.6f, small = gift("광고 없이", "광고 보기"), on = gifts) { reward { revived = true; r.revive(); hill!!.again(); show(Over.NONE); jot() } }
        ui.link("끝내기", "끝내기", c, m - 4.85f, .46f, Ink.DARK) { finish() }
    }

    private fun result(dt: Float) {
        ui.cover(.6f); val r = hill!!.run; val c = ui.w / 2; val m = ui.h / 2; ui.panel(c, m, 8.6f, 14.7f); if (opened > 1.9f) tasks.turn()
        ui.title("점수", c, m + 6.3f, .5f, Ink.BLUE); val t = Interpolation.pow3Out.apply(min(1f, opened / .9f)); ui.title(commas((r.score * t + .01f).toInt()), c, m + 5.2f, 1.3f, Ink.DARK, within = 7.4f)
        if (beat) { kit.draw(kit.picture("tape"), c, m + 4.15f, 4.2f, .85f, 0f, Ink.RED); ui.title("새 기록", c, m + 4.15f, .44f) } else ui.words("최고 %,d".format(save.best), c, m + 4.15f, .38f, Ink.BLUE)
        ui.words("넘은 언덕 ${r.at - 1}  ·  가장 길었을 때 ${r.bestTrain}명", c, m + 3.4f, .36f, Ink.BLUE, within = 7f)
        if (news.isNotEmpty()) { val w = 2.3f + min(5, news.size) * .85f; ui.words("처음 만난 친구", c - w / 2, m + 2.5f, .32f, Ink.RED, Align.left); for ((n, k) in news.take(5).withIndex()) ui.fit("wait${k.ordinal}", c - w / 2 + 2.7f + n * .85f, m + 2.55f, .85f, .9f) }
        else { val had = Trick.entries.filter { r[it] > 0 }; for ((n, k) in had.take(8).withIndex()) ui.fit("trick${k.ordinal}", c + (n - (min(8, had.size) - 1) / 2f) * .95f, m + 2.55f, .8f, .8f) }
        tasks.rows(c, m + 1.6f, 6.9f, .82f, dt)
        val all = earned * (if (doubled) 2 else 1); shownCoins += (all - shownCoins) * min(1f, dt * 6f); ui.fit("coin", c - 1f, m - 1.1f, .72f, .72f); ui.title("+${(shownCoins + .5f).toInt()}", c - .35f, m - 1.1f, .64f, Ink.RED, Align.left)
        if (!doubled) ui.button("두 배로 받기", "두 배로 받기", c, m - 2.25f, 5.6f, 1.15f, Ink.GREEN, small = gift("광고 없이", "광고 보기"), on = gifts) { reward { doubled = true; save.earn(earned); keep(); ears.sound("coin", 1f, 1.2f) } }
        ui.button("다시 하기", "다시 하기", c, m - 3.7f, 6.6f, 1.4f) { between { start() } }
        ui.button("재주 가지고 시작", "재주 하나 가지고 시작", c, m - 5.05f, 6.6f, 1.1f, Ink.BLUE, small = gift("광고 없이", "광고 보기"), on = gifts) { reward { start(true) } }
        ui.link("창고", "창고", c - 1.7f, m - 6.2f, .42f, Ink.DARK) { between { hill = null; page = 0; go(Place.TITLE); show(Over.SHOP) } }
        ui.link("처음으로", "처음으로", c + 1.7f, m - 6.2f, .42f, Ink.DARK) { home() }
    }

    // ---- Pages over the title
    private fun page(name: String): Float { ui.cover(1f); cover("far0", .55f); val y = ui.high - .95f; ui.title(name, ui.w / 2, y, .8f); ui.round("돌아가기", .95f, y, .55f, { back() }) { x, y0, r -> kit.line(x + r * .22f, y0 + r * .42f, x - r * .24f, y0, r * .2f, Ink.PAPER); kit.line(x - r * .24f, y0, x + r * .22f, y0 - r * .42f, r * .2f, Ink.PAPER) }; return y }
    /** What there is to try, and how much of it is done. */
    private fun trying() {
        val top = page("과제"); ui.fit("coin", ui.w - 2.3f, top, .8f, .8f); ui.title(commas(save.coins), ui.w - 1.8f, top, .5f, Ink.GOLD, Align.left, within = 1.6f); val c = ui.w / 2; val w = min(9.4f, ui.w - .5f); val tall = min(3.2f, (top - ui.low - 4.6f) / Goals.OPEN)
        if (goals.all) { ui.panel(c, top - 3.4f, w, 3.4f); ui.title("과제를 모두 끝냈어요", c, top - 3.4f, .62f, Ink.DARK, within = w - 1f) }
        for (i in 0 until Goals.OPEN) {
            val g = goals[i] ?: continue; val y = top - 1.2f - tall * (i + .5f); val x = c - w / 2 + .75f; val far = max(0, goals.far(i)); val long = w - 4.2f; ui.panel(c, y, w, tall - .22f)
            ui.title(Words.goal(g), x, y + tall * .2f, .45f, Ink.DARK, Align.left, within = long); kit.box(x, y - tall * .06f, long, .16f, Ink.ASH, .45f); if (far > 0) kit.box(x, y - tall * .06f, long * far / g.need, .16f, Ink.GREEN)
            if (g.need > 1) ui.words("${commas(far)} / ${commas(g.need)}", x, y - tall * .22f, .33f, Ink.BLUE, Align.left)
            ui.fit("coin", c + w / 2 - 2.35f, y + tall * .2f, .62f, .62f); ui.title("+${g.pay}", c + w / 2 - 1.95f, y + tall * .2f, .44f, Ink.RED, Align.left)
            ui.button("넘기기 ${i + 1}", "넘기기", c + w / 2 - 1.75f, y - tall * .17f, 2.4f, .95f, Ink.GREEN, small = gift("보상 없이", "광고 보기"), on = gifts) { reward { goals.skip(i); keep(); ears.sound("part") } }
        }
        val y = top - 1.2f - tall * Goals.OPEN - .9f; val each = Goal.entries.size; val cols = 10; ui.words("끝낸 과제 ${goals.finished} / $each", c, y, .42f, Ink.PAPER)
        for (i in 0 until each) kit.draw(kit.disc, c + (i % cols - (cols - 1) / 2f) * .74f, y - .95f - (i / cols) * .74f, .5f, .5f, 0f, if (i < goals.finished) Ink.GOLD else Ink.ASH, if (i < goals.finished) 1f else .4f)
    }
    private fun shop() {
        val top = page("창고"); ui.fit("coin", ui.w - 2.3f, top, .8f, .8f); ui.title(commas(save.coins), ui.w - 1.8f, top, .5f, Ink.GOLD, Align.left, within = 1.6f); val c = ui.w / 2; val w = min(9.4f, ui.w - .5f)
        for ((n, s) in listOf("준비물", "썰매").withIndex()) ui.button(s, s, c + (n - .5f) * w / 2, top - 1.45f, w / 2 - .15f, 1f, if (page == n) Ink.RED else Ink.DARK) { page = n }
        val high = top - 2.15f
        if (page == 1) {
            val h = min(5.2f, (high - ui.low - .2f) / 3)
            for (o in Sled.entries) { val x = c + (o.ordinal % 2 - .5f) * w / 2; val y = high - h * (o.ordinal / 2 + .5f); val own = save.has(o); val used = save.sled == o; ui.panel(x, y, w / 2 - .14f, h - .2f, if (used) Ink.PAPER else if (own) Ink.CREAM else Ink.ASH); ui.fit("sled${o.ordinal}", x, y + h * .2f + if (used) kotlin.math.abs(sin(since * 4f)) * .12f else 0f, w / 2 - 1.8f, h * .4f)
                ui.title(Words.name(o), x, y - h * .085f, .48f, Ink.DARK, within = w / 2 - .7f); ui.words(Words.effect(o), x, y - h * .18f, .29f, Ink.CARD, within = w / 2 - .6f)
                if (used) ui.title("타는 중", x, y - h * .345f, .44f, Ink.RED) else if (own) ui.button("타기 ${Words.name(o)}", "타기", x, y - h * .345f, 2.6f, min(.95f, h * .19f), Ink.GREEN) { save.use(o); ears.sound("pop", .8f); keep() } else ui.button("사기 ${Words.name(o)}", "${o.price}", x, y - h * .345f, 2.6f, min(.95f, h * .19f), if (save.coins >= o.price) Ink.RED else Ink.DARK, icon = "coin") { if (save.buy(o)) { ears.sound("won"); keep() } else ears.sound("wrong", .5f) } }
        } else { val tall = min(3.1f, (high - ui.low - .2f) / Gear.entries.size)
            for ((n, g) in Gear.entries.withIndex()) { val l = save[g]; val y = high - tall * (n + .5f); ui.panel(c, y, w, tall - .2f); ui.fit("gear$n", c - w / 2 + 1.25f, y, 1.7f, tall - .7f); val x = c - w / 2 + 2.3f; ui.title(Words.name(g), x, y + tall * .22f, .56f, Ink.DARK, Align.left); ui.words(Words.effect(g, max(1, l)), x, y - .06f, .38f, Ink.CARD, Align.left, within = w - 5.3f)
                for (i in 0 until g.most) kit.draw(kit.disc, x + .1f + i * .32f, y - tall * .26f, .22f, .22f, 0f, if (i < l) Ink.RED else Ink.ASH, if (i < l) 1f else .6f)
                if (l < g.most) ui.button("사기 ${Words.name(g)}", "${g.cost(l)}", c + w / 2 - 1.4f, y, 2.15f, 1.15f, if (save.coins >= g.cost(l)) Ink.RED else Ink.DARK, icon = "coin") { if (save.buy(g)) { ears.sound("part"); keep() } else ears.sound("wrong", .5f) } else ui.title("다 갖춤", c + w / 2 - 1.35f, y, .4f, Ink.BLUE) } }
    }
    /** Whom one can meet, how often each was picked up, and what each is good for. */
    private fun book() {
        val top = page("친구들"); val c = ui.w / 2; val w = min(9.6f, ui.w - .3f); val h = min(4.1f, (top - ui.low - 1f) / 4); val had = Pal.entries.count { save.met[it.ordinal] > 0 }; ui.words("$had / ${Pal.entries.size}", ui.w - .6f, top, .42f, Ink.GOLD, Align.right)
        for (k in Pal.entries) { val x = c + (k.ordinal % 2 - .5f) * w / 2; val y = top - .9f - h * (k.ordinal / 2 + .5f); val m = save.met[k.ordinal]; val known = m > 0; ui.panel(x, y, w / 2 - .14f, h - .18f, if (known) Ink.CREAM else Ink.ASH); ui.fit("wait${k.ordinal}", x, y + h * .13f, w / 2 - 1.4f, h * .50f, if (known) Color.WHITE else Ink.NIGHT, if (known) 1f else .55f, if (known) sin(since * 3f + k.ordinal) * 2.5f else 0f)
            ui.title(if (known) Words.name(k) else "?", x, y - h * .21f, .46f, Ink.DARK, within = w / 2 - .7f); ui.words(if (known) Words.effect(k) else "아직 못 만났어요", x, y - h * .315f, .30f, Ink.CARD, within = w / 2 - .6f); if (known) ui.words("${m}번 태움", x, y - h * .40f, .27f, Ink.RED, within = w / 2 - .6f) }
    }
    private fun settings() {
        val top = page("설정"); val c = ui.w / 2; ui.panel(c, top - 6.8f, min(8.8f, ui.w - .5f), 11.6f); toggles(c, top - 2.4f)
        ui.title("광고 영구 제거", c, top - 4.35f, .62f, Ink.DARK); ui.words("판 사이 광고가 사라지고, 빠져나와 더 달리기와", c, top - 5.1f, .37f, Ink.BLUE, within = 7.8f); ui.words("다른 재주 보기를 광고 없이 바로 쓸 수 있어요", c, top - 5.6f, .37f, Ink.BLUE, within = 7.8f)
        if (host.trade.free) ui.title("광고가 없는 상태예요", c, top - 6.75f, .5f, Ink.RED) else ui.button("광고 없애기", host.trade.offer, c, top - 6.75f, 6.4f, 1.2f, if (host.trade.open) Ink.RED else Ink.ASH, on = host.trade.open) { host.trade.buy() }
        ui.link("구매 복원", "구매 복원", c, top - 7.8f, .38f, Ink.BLUE) { host.trade.restore() }
        ui.button("개인정보처리방침", "개인정보처리방침", c, top - 9.4f, 6.4f, 1.15f, Ink.BLUE) { host.open("https://jeiel85.github.io/sseolmae/privacy.html") }
        ui.button("기록 지우기", "기록 지우기", c, top - 10.8f, 6.4f, 1.15f, Ink.DARK) { show(Over.WIPE) }
        ui.words("눈썰매 ${host.version}", c, top - 12f, .34f, Ink.ASH)
    }
    private fun wipe() {
        ui.cover(1f); cover("far0", .55f); val c = ui.w / 2; val m = ui.h / 2; ui.panel(c, m, 8f, 6.4f); ui.title("기록을 지울까요?", c, m + 2f, .66f, Ink.DARK); ui.words("기록, 동전, 과제, 창고에서 산 것이 모두 처음으로 돌아가요", c, m + 1.15f, .36f, Ink.BLUE, within = 7f)
        ui.button("지우기", "지우기", c, m - .1f, 5.6f, 1.25f) { save.wipe(); goals.wipe(); tasks.hush(); hill = null; keep(); jot(); show(Over.SETTINGS) }; ui.button("그만두기", "그만두기", c, m - 1.7f, 5.6f, 1.25f, Ink.BLUE) { show(Over.SETTINGS) }
    }
    private fun how() {
        val top = page("놀이 방법"); val c = ui.w / 2; val rows = listOf(
            Triple("hero0", "달리기", listOf("손가락을 옆으로 끌면 그만큼 움직여요.", "부딪히면 느려지고 눈사태가 다가와요")),
            Triple("wait0", "친구 태우기", listOf("손 흔드는 친구를 스치면 뒤에 붙어요.", "같은 친구 셋이 모이면 하나로 커져요")),
            Triple("tree00", "아슬아슬", listOf("나무와 바위를 살짝 비껴가면 빨라져요.", "잇달아 비껴갈수록 더 빨라져요")),
            Triple("trick8", "신나게", listOf("가득 차면 손가락을 위로 튕기거나 단추를", "눌러요. 뭐든 부수며 달려 나가요")),
            Triple("yeti1", "눈사태와 설인", listOf("따라잡히면 맨 뒤 친구부터 놓쳐요. 혼자", "남아 잡히면 끝. 산장까지 달아나요")))
        val h = min(3.3f, (top - ui.low - 1.3f) / rows.size); val w = min(9.4f, ui.w - .5f)
        for ((n, r) in rows.withIndex()) { val y = top - 1.1f - h * (n + .5f); ui.panel(c, y, w, h - .24f); val x = c - w / 2; ui.fit(r.first, x + 1.45f, y, 1.9f, h - .9f); ui.title(r.second, x + 2.75f, y + h * .2f, .52f, Ink.DARK, Align.left, within = 5.9f); r.third.forEachIndexed { k, s -> ui.words(s, x + 2.75f, y - h * (if (rows.size > 5) .01f else .05f) - k * min(.54f, h * .24f), .36f, Ink.BLUE, Align.left, within = 5.9f) } }
    }
    private fun credits() {
        val top = page("만든 이들"); val c = ui.w / 2; ui.panel(c, top - 6.1f, min(9.2f, ui.w - .5f), 9.8f); var y = top - 2f
        for ((a, b) in listOf("만든 곳" to listOf("EL Studio"), "그림" to listOf("이미지 생성 도구로 그리고 손질함"), "소리와 음악" to listOf("게임을 위해 직접 합성함"), "글꼴" to listOf("Black Han Sans, Pretendard (SIL OFL 1.1)"), "만드는 데 쓴 것" to listOf("libGDX (Apache 2.0)", "Google Mobile Ads, Google Play Billing"))) { ui.title(a, c, y, .46f, Ink.DARK); y -= .62f; for (s in b) { ui.words(s, c, y, .34f, Ink.BLUE, within = 8.2f); y -= .52f }; y -= .5f }
    }
    override fun dispose() { ears.dispose(); ground.dispose(); kit.dispose() }
    private companion object { val NOTES = listOf(Color.valueOf("FFD98A"), Color.valueOf("FFF6E2"), Color.valueOf("BFE0E6")) }
}

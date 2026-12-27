package com.jeiel85.sseolmae.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.jeiel85.sseolmae.R
import com.jeiel85.sseolmae.core.*
import com.jeiel85.sseolmae.shop.Offer
import com.jeiel85.sseolmae.shop.Shop
import com.jeiel85.sseolmae.shop.Why

private const val POLICY = "https://jeiel85.github.io/sseolmae/privacy.html"

/** A page: a poster of its own over the title's, its name large on a block of flat colour. What it holds scrolls under that. */
@Composable
private fun Page(name: String, hue: Color, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Column(
    // (It takes every touch: the title under it is not to be reached.)
    Modifier.fillMaxSize().background(PAPER).pointerInput(Unit) { detectTapGestures { } }.semantics { paneTitle = name }, horizontalAlignment = Alignment.CenterHorizontally,
) {
    val low = LocalConfiguration.current.screenHeightDp < 520
    Box(Modifier.fillMaxWidth().slab(hue, if (low) 14.dp else 34.dp).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)), contentAlignment = Alignment.Center) {
        Box(Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(start = 20.dp, end = 6.dp, top = if (low) 4.dp else 18.dp, bottom = if (low) 18.dp else 46.dp)) {
            Text(name, Modifier.align(Alignment.CenterStart).padding(end = 54.dp).semantics { heading() }, fontSize = if (low) 24.sp else 36.sp, lineHeight = if (low) 30.sp else 44.sp, fontWeight = FontWeight.Black, color = INK)
            Box(Modifier.align(Alignment.CenterEnd).size(52.dp).clickable(role = Role.Button, onClick = close), contentAlignment = Alignment.Center) { Icon(Icons.Filled.Close, "닫기", Modifier.size(32.dp), tint = INK) }
        }
    }
    Column(
        Modifier.widthIn(max = 600.dp).fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
        content = content,
    )
}

/** The name of a part of a page, under a heavy bar. */
@Composable
private fun Head(text: String) = Column(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 4.dp)) {
    Box(Modifier.fillMaxWidth().height(5.dp).background(INK)); Text(text, Modifier.padding(top = 8.dp).semantics { heading() }, fontSize = 20.sp, fontWeight = FontWeight.Black, color = INK)
}

// ---------------------------------------------------------------- how to play

/** How to play: a small slope down which a sled steers itself, with a ring wherever a thumb would be held; and under it what there is on the hill. */
@Composable
fun How(frozen: Boolean = false, close: () -> Unit) = Page("놀이 방법", AMBER, close) {
    val art = art()
    Shown(art, frozen)
    Told(PALE, { Arrows() }, "누르고 있는 쪽으로 가요", "손을 떼면 곧게 가요.")
    Told(PEAKS, { Image(art.tree, null, Modifier.size(38.dp, 58.dp)); Image(art.rock, null, Modifier.size(34.dp, 40.dp)) }, "부딪히면 넘어져요", "잠깐 멈췄다가 다시 달려요.")
    Told(TEAL, { Image(art.gift, null, Modifier.size(46.dp)) }, "선물은 지나가면 주워요", "주운 수도 기록에 남아요.")
    Told(AMBER, { Door() }, "빨간 문까지 걸린 시간이 기록이에요", "언덕의 길은 탈 때마다 같아요.")
}

/** One thing to know: a picture of it on a square of flat colour, and beside it what it is about. */
@Composable
private fun Told(hue: Color, sign: @Composable RowScope.() -> Unit, name: String, text: String) = Row(Modifier.fillMaxWidth().padding(top = 12.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
    Row(Modifier.size(if (LocalConfiguration.current.screenHeightDp in 520..759) 74.dp else 82.dp).background(hue), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically, content = sign)
    Column(Modifier.padding(start = 14.dp)) { Text(name, fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.Black, color = INK); Text(text, Modifier.padding(top = 2.dp), fontSize = 15.sp, lineHeight = 21.sp, color = DIM) }
}
/** The two ways to go: an arrow to each side. */
@Composable
private fun Arrows() = Canvas(Modifier.size(62.dp, 34.dp)) {
    val s = size.height * .3f
    for (to in listOf(LEFT, RIGHT)) { val c = Offset(size.width / 2 + to * size.width * .27f, size.height / 2); drawPath(Path().apply { moveTo(c.x - to * s, c.y); lineTo(c.x + to * s, c.y); moveTo(c.x, c.y - s); lineTo(c.x + to * s, c.y); lineTo(c.x, c.y + s) }, INK, style = Stroke(s * .55f, join = StrokeJoin.Miter)) }
}
/** The gate at the foot of a hill. */
@Composable
private fun Door() = Canvas(Modifier.size(58.dp, 46.dp)) {
    val w = size.width; val h = size.height
    for (x in listOf(.06f, .88f)) drawRect(INK, Offset(w * x, 0f), Size(w * .06f, h)); drawRect(RED, Offset(w * .04f, 0f), Size(w * .92f, h * .36f))
    for (k in 0..4) drawRect(Color.White, Offset(w * (.12f + k * .165f), h * .11f), Size(w * .1f, h * .14f))
}

/** The small slope: a ride that steers itself (see Run.steer), one hill after another. The half of it where a thumb would be held is tinted, with a ring in it. */
@Composable
private fun Shown(art: Art, frozen: Boolean) {
    val held = remember { mutableIntStateOf(0) }
    val ride = remember {
        val run = Run(0); run.go(); val tracks = Trail(run); var h = 0
        // (For a picture: well on its way, and steering.)
        if (frozen) while (run.at < 57f || h == 0) { h = run.steer(h); run.tick(h); tracks.note(run) }
        held.intValue = h; Ride(run).also { r -> for (k in 0..(run.at * 2).toInt()) tracks.x(k).let { x -> if (!x.isNaN()) r.trail.lay(k, x) } }
    }
    if (!frozen) LaunchedEffect(Unit) {
        var last = 0L; var owed = 0f; var which = 0
        while (true) {
            val now = withFrameNanos { it }; val passed = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(.05f); last = now
            ride.clock += passed; owed += passed * TICKS
            while (owed >= 1f) {
                owed -= 1f; val run = ride.run; val h = if (run.done) 0 else run.steer(held.intValue); if (h != held.intValue) held.intValue = h
                if (run.tick(h) and GOT != 0) { val t = run.things[run.last]; ride.spark[0] = ride.clock; ride.spark[1] = t.x; ride.spark[2] = t.at }
                ride.trail.note(run)
                if (run.done && run.speed == 0f) { which = (which + 1) % HILLS.size; ride.set(which); ride.run.go() }
            }
        }
    }
    // (On a low screen it is a lower strip, so that the words under it are seen too.)
    Canvas(Modifier.padding(top = 6.dp).fillMaxWidth().aspectRatio(LocalConfiguration.current.screenHeightDp.let { if (it < 520) 2.6f else if (it < 700) 2.1f else if (it < 760) 1.7f else 1.42f }).clipToBounds().semantics { contentDescription = "썰매가 나무와 바위를 비켜 언덕을 내려오는 모습" }) {
        slope(art, ride.run, ride.trail, Look(ride.clock, ride.spark[0], ride.spark[1], ride.spark[2]), 0f, 12.5f)
        val h = held.intValue; val u = size.height * .075f
        if (h != 0) drawRect(BLUE.copy(alpha = .16f), Offset(if (h == LEFT) 0f else size.width / 2, 0f), Size(size.width / 2, size.height))
        for (side in listOf(LEFT, RIGHT)) {
            val at = Offset(size.width * (.5f + side * .37f), size.height * .76f)
            if (h == side) { drawCircle(Color.White, u * 1.75f, at); drawCircle(RED, u, at); drawCircle(RED, u * 1.6f, at, style = Stroke(u * .28f)) } else drawCircle(Color.White.copy(alpha = .8f), u * .8f, at)
        }
    }
}

// ---------------------------------------------------------------- settings

/**
 * The settings: sound and the shakes in the hand, taking the ads away for good (`buy` opens Play's sheet), and the record of each hill, which can be wiped (`wipe`).
 * What is shown about the ads is what the shop knows: a price to buy at only when Play named one.
 */
@Composable
fun Settings(taste: Taste, shop: Shop, marks: Marks, version: String, buy: () -> Unit, wipe: () -> Unit, close: () -> Unit) = Page("설정", TEAL, close) {
    var asking by remember { mutableStateOf(false) }; val any = marks.fastest.any { it > 0 }
    Toggle("소리", taste.sound) { taste.sound(it) }; Toggle("진동", taste.feel) { taste.feel(it) }

    Head("기록")
    if (any) for ((i, h) in HILLS.withIndex()) {
        val time = marks.fastest[i]
        Row(Modifier.fillMaxWidth().padding(top = 6.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
            Text(h.name, Modifier.width(74.dp).background(HUES[i]).padding(vertical = 8.dp), fontSize = 17.sp, fontWeight = FontWeight.Black, color = Color.White, textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
            Text(if (time > 0) "${seconds(time)}초" else "기록 없음", Modifier.weight(1f).padding(start = 14.dp), fontSize = if (time > 0) 20.sp else 16.sp, fontWeight = if (time > 0) FontWeight.Black else FontWeight.Medium, color = if (time > 0) INK else DIM, maxLines = 1)
            if (time > 0) Text("선물 ${marks.most[i]}개", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = INK, maxLines = 1)
        }
    } else Text("아직 기록이 없어요", Modifier.padding(top = 6.dp), fontSize = 16.sp, color = INK)
    Plain("기록 지우기", hue = RED, enabled = any) { asking = true }

    Head("광고")
    val offer = shop.offer
    Text("광고 영구 제거", Modifier.padding(top = 4.dp), fontSize = 17.sp, fontWeight = FontWeight.Black, color = INK)
    Text("한 번 사면 이 게임의 광고가 모두 사라져요.", Modifier.padding(top = 3.dp), fontSize = 15.sp, lineHeight = 21.sp, color = DIM)
    when (offer) {
        Offer.Owned -> Row(Modifier.padding(top = 12.dp).fillMaxWidth().background(PALE).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Check, null, Modifier.size(24.dp), tint = INK); Text("광고를 지웠어요", Modifier.padding(start = 8.dp), fontSize = 16.sp, fontWeight = FontWeight.Black, color = INK)
        }
        is Offer.Open -> Block("${offer.price}에 사기", RED, Modifier.padding(top = 12.dp), onClick = buy)
        else -> Text(
            when (offer) {
                Offer.Waiting -> "결제가 끝나기를 기다리고 있어요."
                is Offer.Closed -> when (offer.why) { Why.NoPlay -> "이 기기에서는 Play 결제를 쓸 수 없어요."; Why.NotOnSale -> "아직 판매를 시작하지 않았어요."; Why.NoAnswer -> "Play 스토어에 닿지 못했어요." }
                else -> "Play 스토어에 물어보는 중이에요."
            },
            Modifier.padding(top = 12.dp).fillMaxWidth().background(PALE).padding(horizontal = 14.dp, vertical = 12.dp), fontSize = 15.sp, color = INK,
        )
    }
    // (Asked again, Play also finds a purchase that was made on another device.)
    if (offer != Offer.Owned) Plain("구매 복원") { shop.ask() }

    Spacer(Modifier.height(16.dp)); Box(Modifier.fillMaxWidth().height(5.dp).background(INK))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)) { Policy() }; Text("버전 $version", fontSize = 14.sp, color = DIM) }

    if (asking) AlertDialog(
        onDismissRequest = { asking = false }, title = { Text("기록을 지울까요?", fontWeight = FontWeight.Black) }, text = { Text("언덕마다 적어 둔 가장 빠른 기록과 선물 수가 모두 지워져요.") },
        confirmButton = { TextButton({ asking = false; wipe() }) { Text("지우기", fontWeight = FontWeight.Black, color = RED) } }, dismissButton = { TextButton({ asking = false }) { Text("닫기", fontWeight = FontWeight.Bold, color = INK) } },
        shape = RectangleShape, containerColor = PAPER, titleContentColor = INK, textContentColor = INK,
    )
}

/** The way to the privacy policy, which is a page on the web. Where nothing can open it, its address is written out to be read. */
@Composable
private fun Policy() = Column {
    val context = LocalContext.current; var bare by remember { mutableStateOf(false) }
    Plain("개인정보처리방침") { try { context.startActivity(Intent(Intent.ACTION_VIEW, POLICY.toUri())) } catch (_: ActivityNotFoundException) { bare = true } }
    if (bare) Text(POLICY, Modifier.padding(bottom = 10.dp), fontSize = 14.sp, color = INK)
}

// ---------------------------------------------------------------- credits

/** Who made the game, and what it is made with: under a piece of the title's own poster. */
@Composable
fun Credits(version: String, close: () -> Unit) = Page("만든 이들", TEAL, close) {
    val picture = ImageBitmap.imageResource(R.drawable.title)
    Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(170.dp).clipToBounds()) {
        Canvas(Modifier.fillMaxSize()) { val s = size.height / 560f; scenery(picture, s, -30 * s, -440 * s) }
        Name(54.dp, Modifier.align(Alignment.TopEnd).padding(end = 14.dp, top = 8.dp))
    }
    Head("만든 곳")
    Line("기획 · 개발", "EL Studio"); Line("그림", "이미지 생성 AI로 그렸어요"); Line("소리", "게임 안에서 만들어 내는 소리예요")
    Head("쓰인 것들")
    Line("Jetpack Compose · AndroidX", "Apache License 2.0"); Line("Kotlin · kotlinx.coroutines", "Apache License 2.0"); Line("Google Mobile Ads SDK", "Google"); Line("Google Play Billing Library", "Google")
    Text("버전 $version", Modifier.padding(top = 18.dp), fontSize = 14.sp, color = DIM); Text("© 2026 EL Studio", Modifier.padding(top = 2.dp), fontSize = 14.sp, color = DIM)
}

@Composable
private fun Line(what: String, who: String) = Column(Modifier.fillMaxWidth().padding(top = 8.dp).semantics(mergeDescendants = true) {}) {
    Text(what, fontSize = 14.sp, color = DIM); Text(who, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = INK)
}

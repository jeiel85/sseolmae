package com.jeiel85.sseolmae.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jeiel85.sseolmae.R
import com.jeiel85.sseolmae.core.*
import com.jeiel85.sseolmae.shop.*

/** The screens as pictures, for looking at them without a device: `android preview render` draws each of these. Nothing sounds and time stands still in all of them. */
private object Mute : Sounds { override fun count() {}; override fun go() {}; override fun gift() {}; override fun bump() {}; override fun arrive() {} }

@Composable
private fun Dressed(content: @Composable () -> Unit) = MaterialTheme(lightColorScheme(primary = BLUE, onPrimary = Color.White, surface = PAPER, onSurface = INK), content = content)

/** The slope, with a ride on it. */
@Composable
private fun Down(at: () -> Ride, best: String = SOME, open: String = "", counting: Int = 0) = Dressed {
    Slope(remember { at() }, remember { Best(best) }, Mute, true, {}, {}, open = open, counting = counting, leave = {}, frozen = true)
}
/** A record as it may be after a few days: two hills ridden, the third not yet. */
private const val SOME = "1;2420;6;3312;9;0;0"

/**
 * A ride on a hill, taken this far down (or, with `fall`, until it has run into something and lain there a few ticks; with `out`, to the finish and run out).
 * It rides as the page that shows how to play does, or with `straight` does not steer at all.
 */
private fun ride(hill: Int, down: Float, straight: Boolean = false, fall: Boolean = false, out: Boolean = false, record: Boolean = false): Ride {
    val run = Run(hill); run.go(); val tracks = Trail(run); var held = 0; var n = 0
    while (n++ < 30000 && !run.done && (out || run.at < down)) { held = if (straight) 0 else run.steer(held); val did = run.tick(held); tracks.note(run); if (did and BUMPED != 0 && fall) { repeat(8) { run.tick(0) }; break } }
    if (out) while (run.speed > 0f) { run.tick(0); tracks.note(run) }
    // (The tracks are those of the ride as it went.)
    return Ride(run, record).also { r -> for (k in 0..(run.at * 2).toInt()) tracks.x(k).let { x -> if (!x.isNaN()) r.trail.lay(k, x) } }
}

@Preview(widthDp = 411, heightDp = 914) @Composable fun Start() = Down({ Ride(Run(0)) }, best = "", counting = 3)
@Preview(widthDp = 411, heightDp = 914) @Composable fun Riding() = Down({ ride(1, 214f) })
@Preview(widthDp = 411, heightDp = 914) @Composable fun Busy() = Down({ ride(2, 431f) })
@Preview(widthDp = 411, heightDp = 914) @Composable fun Fall() = Down({ ride(2, 999f, straight = true, fall = true) })
@Preview(widthDp = 411, heightDp = 914) @Composable fun Gate() = Down({ ride(0, 293f) })
@Preview(widthDp = 411, heightDp = 914) @Composable fun Over() = Down({ ride(0, 0f, out = true, record = true) }, best = "1;2298;6;0;0;0;0")
@Preview(widthDp = 411, heightDp = 914) @Composable fun Paused() = Down({ ride(1, 214f) }, open = "pause")
@Preview(widthDp = 411, heightDp = 914) @Composable fun Rules() = Down({ ride(1, 60f) }, open = "rules")
@Preview(widthDp = 914, heightDp = 411) @Composable fun Wide() = Down({ ride(1, 300f) })
@Preview(widthDp = 914, heightDp = 411) @Composable fun PausedWide() = Down({ ride(1, 300f) }, open = "pause")
@Preview(widthDp = 320, heightDp = 480) @Composable fun Small() = Down({ ride(2, 500f) })
@Preview(widthDp = 320, heightDp = 480) @Composable fun OverSmall() = Down({ ride(0, 0f, out = true, record = true) }, best = "1;2298;6;0;0;0;0")

/** The screens around the slope. A shop that says what it is told to, and no ads: neither can be had where the pictures are drawn. */
@Composable
private fun Shell(page: String = "", best: String = SOME, kept: Run? = null, offer: Offer = Offer.Closed(Why.NotOnSale), ads: Ads = NoAds, first: Screen = Screen.Title) {
    val shop = remember { object : Shop { override val offer = offer; override fun buy(activity: android.app.Activity) {}; override fun ask() {} } }
    Dressed { App(remember { Best(best) }, Mute, Taste(true, true) { _, _ -> }, shop, ads, {}, {}, "0.2.1", first = first, page = page, kept = kept, frozen = true) }
}
/** Where the band of ads lies. */
private object Band : Ads {
    override val on = true
    @Composable override fun Banner(modifier: Modifier) = Box(modifier.fillMaxWidth().height(58.dp).background(Color(0x66000000)), contentAlignment = Alignment.Center) { Text("광고 자리", color = Color.White, fontSize = 13.sp) }
    override fun finished() {}
    override fun between(then: () -> Unit) = then()
}
private fun halfway() = ride(1, 214f).run

@Preview(widthDp = 411, heightDp = 914) @Composable fun Mark() = Shell(first = Screen.Logo)
@Preview(widthDp = 411, heightDp = 914) @Composable fun Menu() = Shell(ads = Band)
@Preview(widthDp = 411, heightDp = 914) @Composable fun MenuGoing() = Shell(kept = halfway(), ads = Band)
@Preview(widthDp = 411, heightDp = 914) @Composable fun HowTo() = Shell("how")
@Preview(widthDp = 411, heightDp = 914) @Composable fun Setting() = Shell("settings")
@Preview(widthDp = 411, heightDp = 914) @Composable fun SettingSale() = Shell("settings", best = "", offer = Offer.Open("₩2,500"))
@Preview(widthDp = 411, heightDp = 914) @Composable fun SettingOwned() = Shell("settings", offer = Offer.Owned)
@Preview(widthDp = 411, heightDp = 914) @Composable fun Credit() = Shell("credits")
@Preview(widthDp = 914, heightDp = 411) @Composable fun MenuWide() = Shell(kept = halfway(), ads = Band)
@Preview(widthDp = 914, heightDp = 411) @Composable fun MenuWideFirst() = Shell(best = "")
@Preview(widthDp = 914, heightDp = 411) @Composable fun HowToWide() = Shell("how")
@Preview(widthDp = 320, heightDp = 480) @Composable fun MenuSmall() = Shell(kept = halfway(), ads = Band)
@Preview(widthDp = 320, heightDp = 480) @Composable fun MenuSmallFirst() = Shell(best = "", ads = Band)
@Preview(widthDp = 320, heightDp = 480) @Composable fun HowToSmall() = Shell("how")
@Preview(widthDp = 411, heightDp = 914, fontScale = 1.6f) @Composable fun MenuLarge() = Shell(kept = halfway(), ads = Band)
@Preview(widthDp = 411, heightDp = 914, fontScale = 1.6f) @Composable fun HowToLarge() = Shell("how")
@Preview(widthDp = 411, heightDp = 914, fontScale = 1.6f) @Composable fun SettingLarge() = Shell("settings")
@Preview(widthDp = 411, heightDp = 914, fontScale = 1.6f) @Composable fun PausedLarge() = Down({ ride(1, 214f) }, open = "pause")
@Preview(widthDp = 600, heightDp = 960) @Composable fun MenuTablet() = Shell(kept = halfway(), ads = Band)
@Preview(widthDp = 600, heightDp = 960) @Composable fun MenuTabletFirst() = Shell(ads = Band)

// ---------------------------------------------------------------- the store's pictures (tools/store.sh)
private const val PHONE = "spec:width=1080px,height=1920px,dpi=420"
private const val COVER = "spec:width=1024px,height=500px,dpi=160"
/** The wide picture at the head of the store page: the title's poster, with the mountains going on beside it and the name over them. */
@Preview(device = COVER) @Composable fun StoreCover() = Box(Modifier.fillMaxSize()) {
    val picture = ImageBitmap.imageResource(R.drawable.title)
    Canvas(Modifier.fillMaxSize()) { val s = .72f * density; scenery(picture, s, -20f * density, -222f * density) }
    Name(170.dp, Modifier.offset(505.dp, 12.dp))
}
@Preview(device = PHONE) @Composable fun Store1() = Shell()
@Preview(device = PHONE) @Composable fun Store2() = Down({ ride(1, 214f) })
@Preview(device = PHONE) @Composable fun Store3() = Down({ ride(2, 431f) })
@Preview(device = PHONE) @Composable fun Store4() = Shell("how")
@Preview(device = PHONE) @Composable fun Store5() = Down({ ride(0, 0f, out = true, record = true) }, best = "1;2298;6;0;0;0;0")

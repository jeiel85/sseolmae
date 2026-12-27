package com.jeiel85.sseolmae.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

// What the title, the pages and the panels have in common: all of them are printed like posters for a day in the snow, in a few flat colours, with hard edges.

/** The flat colours of the poster: its sky, its sun, the snow (which is the paper), the mountains, the snow on their tops, and the pale blue on the snow. (With INK, RED and BLUE, which the slope has too.) */
val TEAL = Color(0xFF29C2C7)
val AMBER = Color(0xFFFDAD5D)
val PAPER = Color(0xFFFBF9F7)
val PEAKS = Color(0xFF3597C0)
val CREAM = Color(0xFFFBEEDC)
val PALE = Color(0xFFC2E7F3)
val DIM = Color(0xFF55617A)
/** Each hill has its colour, as the runs on a ski map have: blue the easy one, then red, and the darkest the hard one. */
val HUES = listOf(BLUE, RED, INK)

/** How far everything on the poster falls for each step to the right: as the slope in its picture does. */
const val LEAN = .218f

/** What makes level things lean along the slope: they stay where they are at `x`, and fall away to the right of it. (Upright lines stay upright, so that letters are still easily read.) `slant` tips them forward a little besides. */
fun leaning(x: Float, slant: Float = 0f) = Matrix().apply { values[Matrix.SkewY] = LEAN; values[Matrix.TranslateY] = -LEAN * x; values[Matrix.SkewX] = -slant }

/** The picture of the title is this large as it was drawn: where things are in it is said in these pixels. */
const val SHEET = 1024f

/**
 * The picture of the title: the child on the sled, drawn so that its left upper corner is at `x`, `y`, and a pixel of it `s` on the screen.
 * Where it ends the sky goes on above it, the snow below, and to its right the mountains with the slope before them.
 */
fun DrawScope.scenery(picture: ImageBitmap, s: Float, x: Float, y: Float) {
    fun at(px: Float, py: Float) = Offset(x + px * s, y + py * s)
    drawRect(TEAL); drawRect(PAPER, Offset(0f, at(0f, 1500f).y), Size(size.width, size.height))
    val k = s * SHEET / picture.width
    drawImage(picture, IntOffset.Zero, IntSize(picture.width, picture.height), IntOffset(x.roundToInt(), y.roundToInt()), IntSize((picture.width * k).roundToInt(), (picture.height * k).roundToInt()))
    if (at(SHEET, 0f).x >= size.width) return
    // (What goes on beside the picture begins a little inside it and comes in softly, so that the grain of its paper does not end at a line.)
    fun shape(hue: Color, vararg p: Float) = drawPath(
        Path().apply { for (i in p.indices step 2) at(p[i], p[i + 1]).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) }; close() },
        Brush.horizontalGradient(listOf(hue.copy(alpha = 0f), hue), at(960f, 0f).x, at(1020f, 0f).x),
    )
    shape(
        PEAKS, 960f, 740f, 1024f, 744f, 1024f, 706f, 1150f, 794f, 1262f, 716f, 1330f, 764f, 1366f, 744f, 1500f, 838f, 1640f, 730f, 1740f, 800f, 1790f, 770f, 1960f, 880f, 2150f, 740f, 2400f, 900f, 2700f, 760f, 3000f, 900f,
        3400f, 800f, 3400f, 979f + 2400f * LEAN, 960f, 979f - 40f * LEAN,
    )
    shape(CREAM, 1012f, 713f, 1024f, 721f, 1062f, 750f, 1024f, 736f, 1012f, 730f)
    shape(CREAM, 1262f, 716f, 1330f, 764f, 1303f, 768f, 1284f, 752f, 1264f, 784f, 1246f, 754f, 1200f, 759f); shape(CREAM, 1640f, 730f, 1697f, 770f, 1672f, 772f, 1655f, 756f, 1640f, 800f, 1618f, 764f, 1574f, 781f)
    shape(PAPER, 960f, 977.5f - 40f * LEAN, 3400f, 977.5f + 2400f * LEAN, 3400f, 6000f, 960f, 6000f)
}

/** A block of flat colour behind something; its lower edge falls to the right as the slope does, `fall` from one side to the other. */
fun Modifier.slab(hue: Color, fall: Dp) = drawBehind { drawPath(Path().apply { lineTo(size.width, 0f); lineTo(size.width, size.height); lineTo(0f, size.height - fall.toPx()); close() }, hue) }

/** A button: a flat block with a few heavy letters on it. */
@Composable
fun Block(text: String, hue: Color, modifier: Modifier = Modifier, on: Color = Color.White, onClick: () -> Unit) = Box(
    modifier.fillMaxWidth().heightIn(min = 54.dp).background(hue).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.Center,
) { Text(text, fontSize = 18.sp, fontWeight = FontWeight.Black, color = on, textAlign = TextAlign.Center) }

/** A button of less weight: nothing but its words. */
@Composable
fun Plain(text: String, modifier: Modifier = Modifier, hue: Color = INK, enabled: Boolean = true, onClick: () -> Unit) = Box(
    modifier.heightIn(min = 48.dp).clickable(enabled, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center,
) { Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = if (enabled) hue else DIM.copy(alpha = .55f)) }

/** Something that is on or off. */
@Composable
fun Toggle(name: String, on: Boolean, modifier: Modifier = Modifier, set: (Boolean) -> Unit) = Row(
    modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(on, role = Role.Switch, onValueChange = set), verticalAlignment = Alignment.CenterVertically,
) {
    Text(name, Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = INK)
    Switch(on, null, colors = SwitchDefaults.colors(checkedTrackColor = BLUE, checkedThumbColor = Color.White, uncheckedTrackColor = PAPER, uncheckedThumbColor = DIM, uncheckedBorderColor = DIM))
}

/** A panel over the slope: a small poster, its name on a block of colour. A touch beside it closes it, if it can be closed; one that cannot be closed leaves what shows beside it alone. */
@Composable
fun Panel(title: String, hue: Color, close: (() -> Unit)?, on: Color = INK, over: String = "", content: @Composable ColumnScope.() -> Unit) = Box(
    Modifier.fillMaxSize().background(Color(0x8F0C1A33)).pointerInput(close) { detectTapGestures { close?.invoke() } }.safeDrawingPadding().padding(horizontal = 24.dp, vertical = 12.dp), contentAlignment = Alignment.Center,
) {
    Column(Modifier.widthIn(max = 330.dp).background(PAPER).border(5.dp, PAPER).padding(5.dp).pointerInput(Unit) { detectTapGestures { } }.semantics { paneTitle = title }.verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth().slab(hue, 30.dp).padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 40.dp)) {
            if (over != "") Text(over, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = on)
            Text(title, Modifier.semantics { heading() }, fontSize = if (over != "") 40.sp else 28.sp, lineHeight = if (over != "") 48.sp else 36.sp, fontWeight = FontWeight.Black, color = on, maxLines = 1, softWrap = false)
        }
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 16.dp), content = content)
    }
}

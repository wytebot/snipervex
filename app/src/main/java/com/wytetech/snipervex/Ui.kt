package com.wytetech.snipervex

import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

val Night = Color(0xFF090D10)
val Panel = Color(0xE6151C20)
val Olive = Color(0xFF68754B)
val Sand = Color(0xFFC5A66B)
val Ink = Color(0xFFE9EDF0)
val Chamfer = CutCornerShape(topStart = 10.dp, bottomEnd = 10.dp)
private val Condensed = FontFamily(Typeface.create("sans-serif-condensed", Typeface.BOLD))

@Composable
fun Btn(text: String, enabled: Boolean = true, modifier: Modifier = Modifier, tone: Color = Panel, onClick: () -> Unit) {
    val view = LocalView.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, label = "press")
    val fire = text == "FIRE"
    Button(
        { view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); onClick() },
        modifier.graphicsLayer { scaleX = scale; scaleY = scale }.heightIn(min = if (fire) 64.dp else 44.dp).widthIn(min = if (fire) 120.dp else 48.dp),
        enabled = enabled, shape = Chamfer, interactionSource = source,
        colors = ButtonDefaults.buttonColors(containerColor = tone, contentColor = Ink, disabledContainerColor = Color(0x99151C20), disabledContentColor = Color(0xFF87939B)),
        border = BorderStroke(if (pressed) 2.dp else 1.dp, if (enabled) Sand else Color(0xFF3B4246))
    ) { Text(text.uppercase(), fontFamily = Condensed, fontSize = if (fire) 22.sp else 14.sp, letterSpacing = 1.sp) }
}

@Composable
private fun Backdrop(dim: Float) {
    Image(painterResource(R.drawable.hero), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    Box(Modifier.fillMaxSize().background(Night.copy(alpha = dim)))
}

@Composable
private fun Title(text: String) = Text(text.uppercase(), color = Ink, fontSize = 34.sp, fontWeight = FontWeight.Black, fontFamily = Condensed, letterSpacing = 3.sp)

@Composable
fun Page(title: String, art: Boolean = false, body: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxSize().background(Night)) {
    if (art) Backdrop(0.7f)
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp), Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
        Title(title)
        Box(Modifier.width(64.dp).height(3.dp).background(Sand))
        body()
    }
}

@Composable
fun Splash(onDone: () -> Unit) {
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) { reveal.animateTo(1f, tween(1400)) }
    val scan by rememberInfiniteTransition(label = "scan").animateFloat(0f, 1f, infiniteRepeatable(tween(3500, easing = LinearEasing)), label = "line")
    Box(Modifier.fillMaxSize().background(Night).clickable(onClick = onDone)) {
        Backdrop(0.55f)
        Box(Modifier.fillMaxSize().drawBehind { drawLine(Sand.copy(alpha = 0.35f), Offset(0f, size.height * scan), Offset(size.width, size.height * scan), 2.dp.toPx()) })
        Column(Modifier.align(Alignment.CenterStart).safeDrawingPadding().padding(32.dp).graphicsLayer { alpha = reveal.value }) {
            Title("SniperVex")
            Text("Someone knows who was there that night.", color = Ink)
            Spacer(Modifier.height(24.dp))
            Text("Tap to continue", color = Sand, fontFamily = Condensed)
        }
        Text("WyteTech", Modifier.align(Alignment.BottomEnd).safeDrawingPadding().padding(16.dp), color = Color(0xFF87939B), fontSize = 12.sp)
    }
}

@Composable
fun Menu(s: Store, onPlay: () -> Unit, go: (String) -> Unit) = Box(Modifier.fillMaxSize()) {
    Backdrop(0.5f)
    Row(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Column(Modifier.width(240.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            Title("SniperVex")
            val wide = Modifier.fillMaxWidth()
            Btn("Play case ${minOf(s.reached, TOTAL - 1) + 1}", modifier = wide, tone = Olive, onClick = onPlay)
            Btn("Missions", modifier = wide) { go("cases") }
            Btn("Armory", modifier = wide) { go("shop") }
            Btn("Settings", modifier = wide) { go("settings") }
        }
        Column(Modifier.width(230.dp).background(Panel, Chamfer).border(1.dp, Olive, Chamfer).padding(16.dp), Arrangement.spacedBy(8.dp)) {
            Text("${s.coins} coins", color = Sand, fontSize = 22.sp, fontFamily = Condensed)
            Image(painterResource(s.equipped.res), s.equipped.name, Modifier.fillMaxWidth().height(80.dp))
            Text(s.equipped.name + " equipped", color = Ink)
            Text("${s.reached} of $TOTAL cases closed", color = Ink, fontSize = 13.sp)
            LinearProgressIndicator(progress = { s.reached.toFloat() / TOTAL }, modifier = Modifier.fillMaxWidth(), color = Sand, trackColor = Night)
        }
    }
}

@Composable
fun Toggle(name: String, on: Boolean, set: (Boolean) -> Unit) = Row(Modifier.width(320.dp).background(Panel, Chamfer).padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(name, color = Ink, modifier = Modifier.weight(1f))
    Switch(on, set, colors = SwitchDefaults.colors(checkedThumbColor = Night, checkedTrackColor = Sand))
}

@Composable
fun Briefing(index: Int, level: Level, rifle: Rifle, onDeploy: () -> Unit) = Box(Modifier.fillMaxSize().background(Night)) {
    Image(painterResource(level.art), level.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    Column(Modifier.align(Alignment.CenterStart).fillMaxHeight().width(340.dp).background(Panel).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(8.dp)) {
        Text("Case ${index + 1}", color = Sand)
        Title(level.title)
        Text("Target: ${level.activity}", color = Ink)
        Text("Range ${level.range} m. Wind ${kotlin.math.abs(level.wind)} m/s ${if (level.wind < 0) "left" else "right"}.", color = Ink)
        if (level.limit > 0) Text("Time limit ${level.limit} seconds", color = Sand)
        Image(painterResource(rifle.res), rifle.name, Modifier.fillMaxWidth().height(70.dp))
        Text(rifle.name, color = Ink)
        Btn("Start mission", modifier = Modifier.fillMaxWidth(), tone = Olive, onClick = onDeploy)
    }
}

@Composable
fun Debrief(won: Boolean, title: String, text: String) {
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 200f)) }
    val color = if (won) Color(0xFF8DAE65) else if (title == "Target escaped") Sand else Color(0xFFD84A42)
    val grade = if (won) Regex("Grade ([SAB])").find(text)?.groupValues?.get(1) else null
    Text(grade?.let { "Grade $it" } ?: if (won) "Success" else "Failed", color = color, fontSize = 30.sp, fontFamily = Condensed,
        modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }.border(2.dp, color, Chamfer).padding(horizontal = 20.dp, vertical = 8.dp))
    Text(text, color = Ink, modifier = Modifier.fillMaxWidth(0.6f))
}

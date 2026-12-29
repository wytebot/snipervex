package com.wytetech.unknownsender

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay

class Store(context: Context) {
    private val p = context.getSharedPreferences("save", Context.MODE_PRIVATE)
    var coins by mutableStateOf(p.getInt("coins", 0))
    var sound by mutableStateOf(p.getBoolean("sound", true))
    var speed by mutableStateOf(p.getInt("speed", 1))
    var reached by mutableStateOf(p.getInt("reached", 0))
    var owned by mutableStateOf(p.getStringSet("owned", emptySet())!!.toSet())
    var grades by mutableStateOf(p.getString("grades", "")!!) // one char per case
    fun grade(n: Int) = grades.getOrNull(n)?.takeIf { it != '-' }
    fun setGrade(n: Int, g: Char) { grades = StringBuilder(grades.padEnd(n + 1, '-')).also { it.setCharAt(n, g) }.toString() }
    var gyro by mutableStateOf(p.getBoolean("gyro", false))
    var rifle by mutableStateOf(p.getInt("rifle", 0))
    // No billing yet: only a debug build can switch this on, to preview the premium rifles.
    var premium by mutableStateOf(false)
    val equipped get() = rifles.getOrNull(rifle)?.takeIf { it.free || premium } ?: rifles[0]
    fun save() = p.edit().putInt("rifle", rifle).putBoolean("gyro", gyro).putString("grades", grades).putInt("coins", coins).putBoolean("sound", sound).putInt("speed", speed)
        .putInt("reached", reached).putStringSet("owned", owned).apply()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).hide(WindowInsetsCompat.Type.systemBars())
        val store = Store(this)
        setContent { MaterialTheme(darkColorScheme(primary = Color(0xFFFFB45C))) { App(store) } }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) WindowInsetsControllerCompat(window, window.decorView).run {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}

@Composable
fun Btn(text: String, enabled: Boolean = true, modifier: Modifier = Modifier, tone: Color = Color(0xFF111B2E), onClick: () -> Unit) = Button(
    onClick, modifier, enabled = enabled, shape = RoundedCornerShape(8.dp),
    colors = ButtonDefaults.buttonColors(tone, Color.White),
    border = BorderStroke(1.dp, if (enabled) Color(0xFFFFB45C) else Color(0xFF3A4A6B))
) { Text(text) }

@Composable
fun Page(title: String, art: Boolean = false, body: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxSize().background(Color(0xFF080E1A))) {
    if (art) {
        Image(painterResource(R.drawable.hero), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Color(0xB3080E1A)))
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp), Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
        Text(title, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace, letterSpacing = 2.sp)
        body()
    }
}

@Composable
fun App(s: Store) {
    var screen by remember { mutableStateOf("splash") }
    var result by remember { mutableStateOf("" to "") }
    var won by remember { mutableStateOf(false) }
    var index by remember { mutableStateOf(0) }
    BackHandler(screen != "splash" && screen != "menu") { screen = "menu" }
    AnimatedContent(screen, label = "screen") { now ->
        when (now) {
            "splash" -> Page("UNKNOWN SENDER", true) {
                Text("Someone knows who was there that night.", color = Color.White)
                Btn("Tap to start") { screen = "menu" }
            }
            "menu" -> Page("Unknown Sender", true) {
                Btn("Play story", modifier = Modifier.width(220.dp)) { screen = "cases" }
                Btn("Shop", modifier = Modifier.width(220.dp)) { screen = "shop" }
                Btn("Settings", modifier = Modifier.width(220.dp)) { screen = "settings" }
            }
            "settings" -> Page("Settings") {
                Btn("Sound: " + if (s.sound) "on" else "off") { s.sound = !s.sound; s.save() }
                Btn("Aim speed: " + listOf("slow", "normal", "fast")[s.speed]) { s.speed = (s.speed + 1) % 3; s.save() }
                Btn("Gyro fine aim: " + if (s.gyro) "on" else "off") { s.gyro = !s.gyro; s.save() }
                Btn("Back") { screen = "menu" }
            }
            "shop" -> Page("Shop") {
                Text("Coins: ${s.coins}", color = Color.White)
                Text("RIFLES", color = Color(0xFFFFB45C), fontFamily = FontFamily.Monospace)
                val debug = LocalContext.current.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
                if (debug) Btn("Test build: preview premium " + if (s.premium) "on" else "off") { s.premium = !s.premium }
                rifles.withIndex().chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (i, gun) ->
                            val open = gun.free || s.premium
                            val on = s.equipped === gun
                            Column(Modifier.weight(1f).background(Color.White, RoundedCornerShape(8.dp))
                                .border(3.dp, if (on) gun.dot else Color(0xFF3A4A6B), RoundedCornerShape(8.dp))
                                .clickable(enabled = open) { s.rifle = i; s.save() }.padding(8.dp)) {
                                Image(painterResource(gun.res), gun.name, Modifier.fillMaxWidth().height(70.dp))
                                Text(gun.name + if (on) " · equipped" else if (open) "" else " · Premium 🔒", color = Color.Black, fontSize = 13.sp)
                            }
                        }
                    }
                }
                Text("UPGRADES", color = Color(0xFFFFB45C), fontFamily = FontFamily.Monospace)
                listOf(
                    Triple("mag", "5-round magazine", 40), Triple("scope", "6x scope", 60), Triple("calm", "Steady grip: half sway", 80),
                    Triple("quick", "Quick-mag: faster reload", 120), Triple("lungs", "Lung training: 9s breath", 150),
                    Triple("barrel", "Match barrel: faster bullet", 200), Triple("scope8", "8x scope: more zoom, more sway", 250),
                    Triple("supp", "Suppressor: misses don’t alert, slower bullet", 300), Triple("computer", "Ballistic computer: impact dot", 800)
                ).forEach { (id, name, price) ->
                    val have = id in s.owned
                    Btn(if (have) "$name (owned)" else "$name: $price coins", !have && s.coins >= price) { s.coins -= price; s.owned = s.owned + id; s.save() }
                }
                Btn("Back") { screen = "menu" }
            }
            "cases" -> Page("Evidence board") {
                var chapter by remember { mutableStateOf(minOf(s.reached, TOTAL - 1) / 100) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Btn("Back") { screen = "menu" }
                    Btn("<", chapter > 0) { chapter-- }
                    Text("Chapter ${chapter + 1} of ${TOTAL / 100}", color = Color.White)
                    Btn(">", chapter < TOTAL / 100 - 1) { chapter++ }
                }
                val places = remember(chapter) { List(100) { level(chapter * 100 + it).title } }
                (chapter * 100 until chapter * 100 + 100).chunked(5).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { i ->
                            val open = i <= s.reached
                            Column(Modifier.weight(1f).background(Color(0xFF111B2E), RoundedCornerShape(6.dp))
                                .border(1.dp, if (i < s.reached) Color(0xFFFFB45C) else Color(0xFF3A4A6B), RoundedCornerShape(6.dp))
                                .clickable(enabled = open) { index = i; screen = "chat" }.padding(8.dp)) {
                                Text("CASE ${i + 1}" + (s.grade(i)?.let { "  [$it]" } ?: ""), color = if (open) Color.White else Color.Gray, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                                Text(if (open) places[i % 100] else "Sealed", color = Color.Gray, fontSize = 11.sp, maxLines = 1)
                            }
                        }
                    }
                }
                if (chapter == 0 && s.reached > 0) {
                    Text("PINNED EVIDENCE", color = Color(0xFFFFB45C), fontFamily = FontFamily.Monospace)
                    for (i in 0 until minOf(s.reached, 17)) Text("Case ${i + 1}: ${level(i).clue}", color = Color.White, fontSize = 13.sp)
                }
            }
            "chat" -> Chat(level(index)) { screen = "play" }
            "play" -> Play(s, index, remember(index) { level(index) }, { screen = "cases" }) { w, title, text -> won = w; result = title to text; screen = "end" }
            else -> Page(result.first, true) {
                Text(result.second, color = Color.White, modifier = Modifier.fillMaxWidth(0.6f))
                if (won && index < TOTAL - 1) Btn("Next case") { index++; screen = "chat" }
                Btn("Replay case") { screen = "chat" }
                Btn("Evidence board") { screen = "cases" }
            }
        }
    }
}

@Composable
fun Chat(level: Level, onDone: () -> Unit) {
    var reply by remember { mutableStateOf(-1) }
    var shown by remember { mutableStateOf(0) }
    val asks = listOf("What should I look for?", "Why should I trust you?")
    val lines = mutableListOf(false to level.message)
    if (reply >= 0) {
        lines.add(true to asks[reply])
        lines.add(false to if (reply == 0) "${level.title}. The one ${level.activity}. Check what’s beside them." else "Don’t. Just look through your scope.")
    }
    val typing = shown < lines.size
    val list = rememberLazyListState()
    LaunchedEffect(shown, reply) {
        if (shown < lines.size) { delay(if (lines[shown].first) 200L else 1200L); shown++ }
        if (shown > 0) list.animateScrollToItem(shown - 1)
    }
    Box(Modifier.fillMaxSize()) {
        Image(painterResource(R.drawable.hero), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Column(Modifier.align(Alignment.CenterEnd).safeDrawingPadding().fillMaxHeight().fillMaxWidth(0.5f).padding(10.dp)
            .background(Color(0xF2080E1A), RoundedCornerShape(10.dp)).border(1.dp, Color(0xFF3A4A6B), RoundedCornerShape(10.dp))
            .clickable { shown = lines.size }.padding(12.dp)) {
            Text(if (typing) "UNKNOWN · typing…" else "UNKNOWN · encrypted", color = Color(0xFFFFB45C), fontFamily = FontFamily.Monospace)
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom)) {
                items(minOf(shown, lines.size)) { i ->
                    val (me, text) = lines[i]
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (me) Alignment.End else Alignment.Start) {
                        Text(text, color = Color.White, modifier = Modifier.background(if (me) Color(0xFF6B4A22) else Color(0xFF111B2E), RoundedCornerShape(10.dp)).padding(10.dp))
                        Text("02:1${4 + i}", color = Color.Gray, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
            if (reply < 0 && !typing) asks.forEachIndexed { i, ask -> Btn(ask, modifier = Modifier.fillMaxWidth()) { reply = i } }
            Btn("Look through the scope", modifier = Modifier.fillMaxWidth(), tone = Color(0xFF6B4A22), onClick = onDone)
        }
    }
}

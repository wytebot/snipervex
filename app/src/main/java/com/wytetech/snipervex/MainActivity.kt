package com.wytetech.snipervex

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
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
    private var music: android.media.MediaPlayer? = null
    private var store: Store? = null
    private var active = false

    // plays only while the app is in front and Sound is on; pausing keeps the position
    private fun syncMusic() {
        val m = music ?: return
        if (active && store?.sound == true) { if (!m.isPlaying) m.start() }
        else if (m.isPlaying) m.pause()
    }

    override fun onResume() { super.onResume(); active = true; syncMusic() }
    override fun onPause() { active = false; syncMusic(); super.onPause() }
    override fun onDestroy() { music?.release(); music = null; super.onDestroy() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).hide(WindowInsetsCompat.Type.systemBars())
        val store = Store(this)
        this.store = store
        music = android.media.MediaPlayer.create(this, R.raw.bg_music)?.apply { isLooping = true; setVolume(0.35f, 0.35f) }
        volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        setContent { MaterialTheme(darkColorScheme(primary = Color(0xFFC5A66B))) { LaunchedEffect(store.sound) { syncMusic() }; App(store) } }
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
fun App(s: Store) {
    var screen by remember { mutableStateOf("splash") }
    var result by remember { mutableStateOf("" to "") }
    var won by remember { mutableStateOf(false) }
    var index by remember { mutableStateOf(0) }
    BackHandler(screen != "splash" && screen != "menu") { screen = "menu" }
    AnimatedContent(screen, transitionSpec = { fadeIn(tween(350)) togetherWith fadeOut(tween(200)) }, label = "screen") { now ->
        when (now) {
            "splash" -> Splash { screen = "menu" }
            "menu" -> Menu(s, { index = minOf(s.reached, TOTAL - 1); screen = "chat" }) { screen = it }
            "settings" -> Page("Settings") {
                Toggle("Sound", s.sound) { s.sound = it; s.save() }
                Toggle("Gyro fine aim", s.gyro) { s.gyro = it; s.save() }
                Text("Aim speed", color = Ink)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Slow", "Normal", "Fast").forEachIndexed { i, name -> Btn(name, tone = if (s.speed == i) Olive else Panel) { s.speed = i; s.save() } }
                }
                Btn("Back") { screen = "menu" }
            }
            "shop" -> Page("Shop") {
                Text("Coins: ${s.coins}", color = Color.White)
                Column(Modifier.fillMaxWidth().background(Panel, Chamfer).border(1.dp, Sand, Chamfer).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Crossfade(s.equipped, label = "rifle") { gun -> Image(painterResource(gun.res), gun.name, Modifier.fillMaxWidth().height(150.dp)) }
                    Text(s.equipped.name + ", equipped", color = Ink, fontSize = 20.sp)
                }
                Text("RIFLES", color = Color(0xFFC5A66B), fontFamily = FontFamily.Monospace)
                val debug = LocalContext.current.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
                if (debug) Btn("Test build: preview premium " + if (s.premium) "on" else "off") { s.premium = !s.premium }
                rifles.withIndex().chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (i, gun) ->
                            val open = gun.free || s.premium
                            val on = s.equipped === gun
                            Column(Modifier.weight(1f).background(Panel, Chamfer)
                                .border(3.dp, if (on) gun.dot else Olive, Chamfer)
                                .clickable(enabled = open) { s.rifle = i; s.save() }.padding(8.dp)) {
                                Image(painterResource(gun.res), gun.name, Modifier.fillMaxWidth().height(70.dp))
                                Text(gun.name + if (on) " · equipped" else if (open) "" else " · Premium 🔒", color = Ink, fontSize = 13.sp)
                            }
                        }
                    }
                }
                Text("UPGRADES", color = Color(0xFFC5A66B), fontFamily = FontFamily.Monospace)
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
                LinearProgressIndicator(progress = { (s.reached - chapter * 100).coerceIn(0, 100) / 100f }, modifier = Modifier.fillMaxWidth(), color = Sand, trackColor = Panel)
                val places = remember(chapter) { List(100) { level(chapter * 100 + it).title } }
                (chapter * 100 until chapter * 100 + 100).chunked(5).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { i ->
                            val open = i <= s.reached
                            Column(Modifier.weight(1f).background(if (i < s.reached) Color(0xFF2A3322) else if (open) Color(0xFF151C20) else Color(0xFF0E1215), RoundedCornerShape(6.dp))
                                .border(if (i == s.reached) 3.dp else 1.dp, if (i == s.reached) Sand else if (open) Olive else Color(0xFF3B4246), RoundedCornerShape(6.dp))
                                .clickable(enabled = open) { index = i; screen = "chat" }.padding(8.dp)) {
                                Text("CASE ${i + 1}" + (s.grade(i)?.let { "  [$it]" } ?: ""), color = if (open) Color.White else Color.Gray, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                                Text(if (open) places[i % 100] else "Sealed", color = Color.Gray, fontSize = 11.sp, maxLines = 1)
                            }
                        }
                    }
                }
                if (chapter == 0 && s.reached > 0) {
                    Text("PINNED EVIDENCE", color = Color(0xFFC5A66B), fontFamily = FontFamily.Monospace)
                    for (i in 0 until minOf(s.reached, 17)) Text("Case ${i + 1}: ${level(i).clue}", color = Color.White, fontSize = 13.sp)
                }
            }
            "chat" -> Chat(level(index)) { screen = "brief" }
            "brief" -> Briefing(index, level(index), s.equipped) { screen = "play" }
            "play" -> Play(s, index, remember(index) { level(index) }, { screen = "cases" }) { w, title, text -> won = w; result = title to text; screen = "end" }
            else -> Page(result.first, true) {
                Debrief(won, result.first, result.second)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (won && index < TOTAL - 1) Btn("Next case", tone = Olive) { index++; screen = "chat" }
                    Btn("Replay case") { screen = "chat" }
                    Btn("Evidence board") { screen = "cases" }
                }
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
            .background(Color(0xF2090D10), RoundedCornerShape(10.dp)).border(1.dp, Color(0xFF68754B), RoundedCornerShape(10.dp))
            .clickable { shown = lines.size }.padding(12.dp)) {
            Text(if (typing) "UNKNOWN · typing…" else "UNKNOWN · encrypted", color = Color(0xFFC5A66B), fontFamily = FontFamily.Monospace)
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom)) {
                items(minOf(shown, lines.size)) { i ->
                    val (me, text) = lines[i]
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (me) Alignment.End else Alignment.Start) {
                        Text(text, color = Color.White, modifier = Modifier.background(if (me) Color(0xFF4A5236) else Color(0xFF151C20), RoundedCornerShape(10.dp)).padding(10.dp))
                        Text("02:1${4 + i}", color = Color.Gray, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
            if (reply < 0 && !typing) asks.forEachIndexed { i, ask -> Btn(ask, modifier = Modifier.fillMaxWidth()) { reply = i } }
            Btn("Look through the scope", modifier = Modifier.fillMaxWidth(), tone = Color(0xFF4A5236), onClick = onDone)
        }
    }
}

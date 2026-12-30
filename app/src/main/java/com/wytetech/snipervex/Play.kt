package com.wytetech.snipervex

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalWindowInfo
import android.media.ToneGenerator
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.*

@Composable
fun Play(s: Store, number: Int, level: Level, onLeave: () -> Unit, onEnd: (Boolean, String, String) -> Unit) {
    val art = ImageBitmap.imageResource(level.art)
    val sprites = level.actors.map { it to ImageBitmap.imageResource(it.who.res) }
    // tint characters towards the scene's average colour
    val light = remember(art) {
        val tiny = android.graphics.Bitmap.createScaledBitmap(art.asAndroidBitmap(), 8, 8, true)
        var r = 0f; var g = 0f; var b = 0f
        for (x in 0 until 8) for (y in 0 until 8) {
            val c = Color(tiny.getPixel(x, y)); r += c.red; g += c.green; b += c.blue
        }
        val top = maxOf(r, g, b, 1f)
        ColorFilter.tint(lerp(Color.White, Color(r / top, g / top, b / top), .35f), BlendMode.Modulate)
    }
    val mag = if ("mag" in s.owned) 5 else 3
    val zooms = listOfNotNull(1.5f, 2.5f, 3.5f.takeIf { "scope" in s.owned }, 4.5f.takeIf { "scope8" in s.owned })
    val lungs = if ("lungs" in s.owned) 9000L else 6000L
    var aim by remember { mutableStateOf(Offset(1024f, 576f)) }
    var clock by remember { mutableStateOf(0L) }
    var zoom by remember { mutableStateOf(0) }
    var ammo by remember { mutableStateOf(mag) }
    var seen by remember { mutableStateOf(0L) }
    var focus by remember { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    var over by remember { mutableStateOf(false) }
    var shotAt by remember { mutableStateOf(-1L) }
    var shotPoint by remember { mutableStateOf(Offset.Zero) }
    var downed by remember { mutableStateOf(false) }
    var impactAt by remember { mutableStateOf(0L) }
    var pending by remember { mutableStateOf(false) }
    var breath by remember { mutableStateOf(lungs) }
    var winded by remember { mutableStateOf(false) }
    var sway by remember { mutableStateOf(14f) }
    val flight = (150f + level.range * 1.2f) * (if ("barrel" in s.owned) .7f else 1f) * (if ("supp" in s.owned) 1.25f else 1f)
    var fired by remember { mutableStateOf(0) }
    val drop = level.range / 100f            // in reticle dots
    val drift = level.wind * level.range / 500f
    val haptic = LocalHapticFeedback.current
    val order = remember { level.actors.indices.sortedBy { level.actors[it].spot.y } } // back to front
    var alertedAt by remember { mutableStateOf(-1L) }
    var fledAtShot by remember { mutableStateOf(0f) }
    var reloadAt by remember { mutableStateOf(-1L) }
    val loading = reloadAt >= 0
    var hint by remember { mutableStateOf(when (level.tier) {
        1 -> "They use cover. Time your shot."
        2 -> "Several people. Check the activity and the clue."
        3 -> "High alert: miss once and they run."
        else -> "Zoom to 2.5x to read the clue. Hold your breath to confirm."
    }) }
    val scope = rememberCoroutineScope()
    val tone = remember { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 70) }.getOrNull() }
    val view = LocalView.current
    val pool = remember { android.media.SoundPool.Builder().setMaxStreams(4).setAudioAttributes(AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build() }
    // one recording per rifle, in the same order as the rifles list
    val shotId = remember { pool.load(view.context, listOf(R.raw.shot_0, R.raw.shot_1, R.raw.shot_2, R.raw.shot_3, R.raw.shot_4, R.raw.shot_5,
        R.raw.shot_6, R.raw.shot_7, R.raw.shot_8, R.raw.shot_9, R.raw.shot_10, R.raw.shot_11)[rifles.indexOf(s.equipped)], 1) }
    val missedId = remember { pool.load(view.context, R.raw.voice_missed, 1) }
    val gotchaId = remember { pool.load(view.context, R.raw.voice_gotcha, 1) }
    var missSaid by remember { mutableStateOf(false) } // "I missed" plays once per case attempt
    val reloadId = remember { pool.load(view.context, R.raw.reload, 1) }
    LaunchedEffect(paused) { if (paused) pool.autoPause() else pool.autoResume() }
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false; tone?.release(); pool.release() } }
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(focused) { if (!focused) { paused = true; focus = false } }
    BackHandler { paused = !paused }
    fun beep(type: Int) { if (s.sound) tone?.startTone(type, 120) }
    var missAt by remember { mutableStateOf(-1L) }
    val zoomNow by animateFloatAsState(zooms[zoom], label = "zoom")
    val click = remember { runCatching { sound(.05f) { sin(t2pi * 1800f * it) * exp(-it * 90f) } }.getOrNull() }
    val chime = remember { runCatching { sound(.4f) { sin(t2pi * (if (it < .15f) 880f else 1320f) * it) * exp(-it * 6f) * .6f } }.getOrNull() }
    val thud = remember { runCatching { sound(.25f) { sin(t2pi * 85f * it) * exp(-it * 18f) } }.getOrNull() }
    fun sfx(track: AudioTrack?) { if (s.sound) track?.run { stop(); reloadStaticData(); play() } }
    DisposableEffect(Unit) { onDispose { click?.release(); chime?.release(); thud?.release() } }
    LaunchedEffect(zoom) { if (clock > 0) { sfx(click); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
    val context = LocalContext.current
    DisposableEffect(s.gyro) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        var last = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val dt = if (last == 0L) 0f else ((e.timestamp - last) / 1e9f).coerceAtMost(.05f)
                last = e.timestamp
                if (paused || over) return
                val side = if (view.display?.rotation == Surface.ROTATION_270) -1f else 1f
                val n = aim + Offset(-e.values[0], e.values[1]) * (side * dt * 500f)
                aim = Offset(n.x.coerceIn(0f, 2048f), n.y.coerceIn(0f, 1152f))
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (s.gyro && sensor != null) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { manager.unregisterListener(listener) }
    }
    var glide by remember { mutableStateOf(Offset.Zero) }
    var panAt by remember { mutableStateOf(0L) }
    // recorded breathing: loops while on the scope, goes quiet while the breath is held
    val breathing = remember { android.media.MediaPlayer.create(view.context, R.raw.breathing)?.apply { isLooping = true } }
    DisposableEffect(Unit) { onDispose { breathing?.release() } }
    LaunchedEffect(focus, winded, paused, over, s.sound) {
        breathing?.run {
            val volume = if (winded) 1f else .45f
            setVolume(volume, volume)
            if (s.sound && !paused && !over && !(focus && !winded)) start() else if (isPlaying) pause()
        }
    }
    fun fleeing() = if (downed) fledAtShot else if (alertedAt >= 0) ((clock - alertedAt) / 6000f).coerceIn(0f, 1f) else if (level.limit > 0) ((clock / 1000f - (level.limit - ESCAPE_SECONDS)) / ESCAPE_SECONDS).coerceIn(0f, 1f) else 0f
    fun DrawScope.world(detail: Boolean) {
        drawImage(art, dstSize = IntSize(2048, 1152))
        order.forEach { i ->
            val (a, img) = sprites[i]
            val e = if (i == 0) fleeing() else 0f // only the target runs
            val fall = if (i == 0 && downed) ((clock - impactAt) / 1100f).coerceIn(0f, 1f) else 0f
            val time = if (i == 0 && downed) impactAt else clock
            actor(a, img, time, escape(a, level.title, e), if (i == 0) gone(a, level.title, e) else 1f, fall,
                if (missAt >= 0 && fall == 0f && "supp" !in s.owned) (1f - (clock - missAt) / 900f).coerceIn(0f, 1f) else 0f, light)
            if (i == 0) {
                val h = a.spot.h
                val at = Offset(a.spot.x, a.spot.y) + motion(a, time) + escape(a, level.title, e)
                if (e < .9f) prop(level.prop, at + Offset(h * .3f, -h * a.who.aimY * .6f), h * .16f, detail, clock)
                if (covered(level, time)) drawRect(Color(0xFF232833), at + Offset(-h * .45f, -h * .95f), Size(h * .9f, h))
            }
        }
        if (sprites.isEmpty()) prop(level.prop, level.target + Offset(45f, 20f), 24f, detail, clock)
        ambience(level.title, clock)
        if (shotAt >= 0) bullet(shotPoint, clock - shotAt, downed, flight)
        drawRect(Color(level.tint), size = Size(2048f, 1152f))
    }
    fun swayed(): Offset {
        val a = sway * (if ("calm" in s.owned) .5f else 1f) * (if ("scope8" in s.owned) 1.2f else 1f)
        return aim + Offset(sin(clock / 700f) * a, sin(clock / 430f) * a * .7f)
    }
    fun onTarget(p: Offset, radius: Float) = !covered(level, clock) && (p - level.target - (level.actors.firstOrNull()?.let { motion(it, clock) + escape(it, level.title, fleeing()) } ?: Offset.Zero)).getDistance() < radius
    fun finish(won: Boolean, title: String, text: String) {
        over = true
        var reward = ""
        if (won) {
            fun pay(g: Char) = when (g) { 'S' -> 150; 'A' -> 120; else -> 90 }
            val g = if (fired <= 1 && clock <= 40_000) 'S' else if (fired <= 2 && clock <= 70_000) 'A' else 'B'
            // cases cleared before grading existed count as already paid at B
            val paid = s.grade(number)?.let { pay(it) } ?: if (number < s.reached) pay('B') else 0
            val earned = maxOf(0, pay(g) - paid)
            if (earned > 0 || s.grade(number) == null) s.setGrade(number, g)
            s.coins += earned
            if (number == s.reached) s.reached++
            s.save()
            reward = " Grade $g." + if (earned > 0) " Reward: $earned coins." else ""
        }
        scope.launch { delay(1600); onEnd(won, title, text + reward) }
    }

    fun impact() {
        pending = false
        val hit = onTarget(shotPoint, level.radius)
        fledAtShot = fleeing(); impactAt = clock; downed = hit
        if (hit) sfx(thud) else missAt = clock
        val success = hit && seen >= 2000 && level.guilty
        if (s.sound && (success || (!hit && !missSaid))) pool.play(if (hit) gotchaId else missedId, 1f, 1f, 2, 0, 1f)
        if (!hit) missSaid = true
        if (!hit && level.tier == 3 && "supp" !in s.owned && alertedAt < 0) alertedAt = clock
        if (!hit) hint = if (alertedAt >= 0) "Missed. They are running!" else if (ammo == 0) "Missed. Magazine empty. Tap Reload." else "Missed. Check drop and wind."
        else if (seen < 2000) finish(false, "Case failed", "You fired without knowing who you were looking at.")
        else if (level.guilty) finish(true, "Threat stopped", level.clue)
        else finish(false, "Case failed", "The sender lied. ${level.clue}")
    }

    LaunchedEffect(Unit) {
        var last = 0L
        while (true) withFrameMillis { now ->
            val dt = if (last == 0L || paused) 0L else min(50L, now - last)
            last = now; clock += if (downed && clock - impactAt < 150) dt / 3 else dt // slow-motion beat on a hit
            if (reloadAt >= 0 && clock >= reloadAt) { ammo = mag; reloadAt = -1L }
            if (clock - panAt > 50 && !focus && !over && glide != Offset.Zero) {
                val n = aim + glide * (dt / 16f)
                aim = Offset(n.x.coerceIn(0f, 2048f), n.y.coerceIn(0f, 1152f))
                glide = if (glide.getDistance() < .3f) Offset.Zero else glide * exp(-dt / 70f)
            }
            if (pending && clock >= shotAt + flight) impact()
            val holding = focus && !winded
            breath = (breath + if (holding) -dt else dt / 2).coerceIn(0L, lungs)
            if (breath == 0L) winded = true else if (breath >= 2500L) winded = false
            sway += ((if (winded) 24f else if (holding) 3f else 14f) - sway) * (dt / 250f)
            if (alertedAt >= 0 && !over && !pending && clock - alertedAt >= 6000) finish(false, "Target escaped", "Your shot warned them.")
            if (level.limit > 0 && !over && !pending && clock > level.limit * 1000L) finish(false, "Target escaped", "Time ran out. They are out of sight.")
            if (focus && !winded && !over && !paused && seen < 2000 && onTarget(swayed(), level.radius * 1.5f)) {
                seen += dt
                if (seen >= 2000) { hint = level.clue; sfx(chime); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Canvas(Modifier.fillMaxSize().pointerInput(Unit) {
            var pinch = 1f
            detectTransformGestures { _, pan, scaleBy, _ ->
                if (paused || over) return@detectTransformGestures
                pinch *= scaleBy
                if (pinch > 1.25f) { zoom = minOf(zoom + 1, zooms.lastIndex); pinch = 1f }
                if (pinch < .8f) { zoom = maxOf(zoom - 1, 0); pinch = 1f }
                val k = max(size.width / 2048f, size.height / 1152f)
                val n = aim + pan * (listOf(.7f, 1f, 1.5f)[s.speed] * 2 / zooms[zoom] / k)
                glide = (n - aim) * .5f; panAt = clock
                aim = Offset(n.x.coerceIn(0f, 2048f), n.y.coerceIn(0f, 1152f))
            }
        }) {
            val age = if (shotAt < 0) 10000L else clock - shotAt
            val kick = if (age < 600) exp(-age / 110f) * cos(age / 70f) else 0f // recoil and spring back
            val p = swayed() - Offset(0f, kick * 45f)
            val k = max(size.width / 2048, size.height / 1152)
            val r = min(size.height * .43f, size.width * .27f); val c = center + Offset(sin(age / 18f) * kick * 9f, 0f)
            withTransform({ translate((size.width - 2048 * k) / 2, (size.height - 1152 * k) / 2); scale(k, k, Offset.Zero) }) { world(seen >= 2000) }
            drawRect(Color(0xBB000000))
            clipPath(Path().apply { addOval(Rect(c, r)) }) {
                drawRect(Color.Black)
                withTransform({ translate(c.x, c.y); scale(zoomNow * k, zoomNow * k, Offset.Zero); translate(-p.x, -p.y) }) { world(zooms[zoom] >= 2.5f || seen >= 2000) }
            }
            if (age < 700) {
                val q = age / 700f
                val at = c + Offset(r * (.55f + q * .6f), r * (.35f - 1.2f * q + 1.8f * q * q))
                rotate(age * 1.4f, at) { drawRect(Color(0xFFD9A441), at - Offset(14f, 5f), Size(28f, 10f)) }
            }
            drawCircle(Brush.radialGradient(.65f to Color.Transparent, 1f to Color(0xCC000000), center = c, radius = r), r, c)
            val dot = MIL * zoomNow * k
            val rifle = s.equipped
            drawCircle(rifle.accent.copy(alpha = .07f), r, c) // lens coating
            drawCircle(rifle.accent, r * .98f, c, style = Stroke(5f))
            drawCircle(lerp(Color.Black, rifle.accent, .25f), r * 1.06f, c, style = Stroke(r * .14f))
            reticle(rifle, c, r)
            if ("computer" in s.owned) drawCircle(Color(0xFF4CFF8A), 10f, c + Offset(drift * dot, drop * dot), style = Stroke(3f))
            for (n in 1..5) {
                drawCircle(Color.Black, 5f, c + Offset(0f, n * dot))
                drawCircle(Color.Black, 5f, c + Offset(n * dot, 0f))
                drawCircle(Color.Black, 5f, c - Offset(n * dot, 0f))
            }
            drawArc(Color.White.copy(alpha = .12f), 200f, 70f, false, c - Offset(r * .85f, r * .85f), Size(r * 1.7f, r * 1.7f), style = Stroke(r * .03f))
            if (age < 90) drawRect(Color(0x66FFE2A6)) // muzzle flash
            if (seen in 1L..1999L) drawArc(Color(0xFFFFB45C), -90f, seen * .18f, false, c - Offset(r, r), Size(r * 2, r * 2), style = Stroke(8f))
        }
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(10.dp)) {
            Text("${level.title}\nTarget: ${level.activity}", color = Color.White, modifier = Modifier.align(Alignment.TopStart).hud())
            Text("Wind ${abs(level.wind)} m/s ${if (level.wind < 0) "←" else "→"}   Range ${level.range} m\nBullet lands %.1f dots low, %.1f %s\n".format(drop, abs(drift), if (drift < 0) "left" else "right") + (if (onTarget(swayed(), level.radius * 1.5f)) "Target in view" else "Searching…") + if (fleeing() > 0f) if (sprites.isEmpty()) "\n⚠ TIME IS RUNNING OUT!" else "\n⚠ TARGET IS LEAVING!" else "", color = Color.White, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.align(Alignment.TopCenter).hud())
            Text((if (level.limit > 0) maxOf(0L, level.limit - clock / 1000) else clock / 1000).let { "Time %d:%02d".format(it / 60, it % 60) }, color = Color.White, modifier = Modifier.align(Alignment.TopEnd).hud())
            Column(Modifier.align(Alignment.BottomStart), Arrangement.spacedBy(6.dp)) {
                Btn(if (paused) "Resume" else "Pause") { paused = !paused }
                LinearProgressIndicator(progress = { breath.toFloat() / lungs }, modifier = Modifier.width(150.dp), color = if (winded) Color(0xFFD84A42) else Color(0xFF8DAE65), trackColor = Night)
                Text(if (winded) "Catch your breath" else "Hold breath ${(breath + 999) / 1000}s", color = Color.White, modifier = Modifier.background(if (focus) Color(0xFFB07A2E) else Color(0xFF6B4A22), RoundedCornerShape(32.dp)).pointerInput(Unit) {
                    detectTapGestures(onPress = { focus = true; tryAwaitRelease(); focus = false })
                }.padding(horizontal = 24.dp, vertical = 18.dp))
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(.4f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(hint, color = Color.White, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.hud())
                Btn("Zoom ${zooms[zoom]}x") { zoom = (zoom + 1) % zooms.size }
            }
            Column(Modifier.align(Alignment.BottomEnd), Arrangement.spacedBy(6.dp), Alignment.End) {
                Btn("Hold fire", !over && !paused && !pending) {
                    if (seen < 2000) hint = "Not sure yet. Watch the target while holding your breath."
                    else if (level.guilty) finish(false, "Case failed", "You waited. ${level.clue}")
                    else finish(true, "You held your fire", level.clue)
                }
                Btn("FIRE", tone = Color(0xFF9E2B30), enabled = !over && !paused && !pending && !loading) {
                    if (ammo == 0) { sfx(click); hint = "Magazine empty. Tap Reload."; return@Btn }
                    ammo--; fired++; if (s.sound) { val v = if ("supp" in s.owned) .3f else 1f; pool.play(shotId, v, v, 1, 0, 1f) }
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    shotPoint = swayed() + Offset(drift * MIL, drop * MIL)
                    shotAt = clock; downed = false; pending = true
                }
                Row(Modifier.hud(), Arrangement.spacedBy(5.dp)) {
                    repeat(mag) { Box(Modifier.size(7.dp, 22.dp).background(if (it < ammo) Sand else Color(0xFF3B4246), RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))) }
                }
                if (loading) LinearProgressIndicator(progress = { (1f - (reloadAt - clock) / if ("quick" in s.owned) 700f else 1400f).coerceIn(0f, 1f) }, modifier = Modifier.width(120.dp), color = Sand, trackColor = Night)
                else if (ammo == 0) Text("Magazine empty", color = Color(0xFFD84A42), modifier = Modifier.hud())
                Btn(if (loading) "Reloading…" else "Reload", !loading && !over && !paused && ammo < mag) {
                    if (s.sound) pool.play(reloadId, 1f, 1f, 1, 0, if ("quick" in s.owned) 1.4f else 1f)
                    reloadAt = clock + if ("quick" in s.owned) 700 else 1400 // game clock, so pausing also pauses the reload
                }
            }
            if (paused) Column(Modifier.fillMaxSize().background(Color(0xE6080E1A)).pointerInput(Unit) { detectTapGestures { } },
                Arrangement.spacedBy(10.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                Text("PAUSED", color = Color(0xFFFFB45C), fontSize = 32.sp)
                Btn("Resume") { paused = false }
                Btn("Sound: " + if (s.sound) "on" else "off") { s.sound = !s.sound; s.save() }
                Btn("Leave case", onClick = onLeave)
            }
        }
    }
}

private fun Modifier.hud() = background(Color(0xB30C1424), RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 6.dp)

/** A short synthesized rifle shot: a noise crack over a low thump, both fading out. */
private fun sound(seconds: Float, wave: (Float) -> Float): AudioTrack {
    val rate = 22050
    val data = ShortArray((rate * seconds).toInt()) { (wave(it / rate.toFloat()).coerceIn(-1f, 1f) * 24000).toInt().toShort() }
    return AudioTrack.Builder()
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build())
        .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
        .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(data.size * 2).build()
        .apply { write(data, 0, data.size) }
}

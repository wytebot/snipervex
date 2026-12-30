package com.wytetech.snipervex

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.*
import kotlin.math.*

const val ESCAPE_SECONDS = 20f
private val indoors = setOf("Suite 2407", "Desert villa", "Beach house", "Snow chalet", "Canopy outpost", "Marina Bay", "Castle keep", "Control tower")

/** e runs from 0 (still there) to 1 (gone). Outdoors they leave the screen, indoors they step out of the room. */
fun escape(a: Actor, place: String, e: Float): Offset {
    val dir = if (a.spot.x < 1024f) -1f else 1f
    if (a.spot.type == 's' || place in indoors) return Offset(dir * a.spot.h * .9f * e, 0f)
    val x = dir * ((if (dir < 0) a.spot.x else 2048f - a.spot.x) + a.spot.h * 2) * e
    val y = when (a.spot.type) {
        'c', 'a' -> -(a.spot.y + a.spot.h) * e
        'w' -> -abs(sin(e * 120f)) * a.spot.h * .04f
        else -> 0f
    }
    return Offset(x, y)
}

fun gone(a: Actor, place: String, e: Float) = if (a.spot.type == 's' || place in indoors) 1f - e else 1f

private fun wave(t: Long, period: Float, phase: Float = 0f) = sin(t / period * 2 * PI.toFloat() + phase)

/** How far a character has moved from its spot at time t. The hit area follows this too. */
fun motion(a: Actor, t: Long): Offset {
    val h = a.spot.h
    val s = a.spot.x // gives each spot its own timing
    return when (a.spot.type) {
        'w' -> if (a.who.activity == "walking with a bag") Offset(wave(t, 9000f, s) * h * .45f, -abs(wave(t, 800f)) * h * .025f)
               else Offset(wave(t, 7000f, s) * h * .08f, 0f)
        'k' -> Offset(wave(t, 5200f, s) * h * .9f, -abs(wave(t, 2600f, s)) * h * .3f)
        'u' -> Offset(wave(t, 6500f, s) * h * .8f, wave(t, 2100f, s) * h * .2f)
        'a' -> Offset(wave(t, 14000f, s) * h * .7f, wave(t, 3800f, s) * h * .12f)
        'c' -> Offset(wave(t, 8000f, s) * h * .06f, -wave(t, 8000f, s) * h * .14f)
        else -> Offset.Zero
    }
}

fun DrawScope.actor(a: Actor, img: ImageBitmap, t: Long, flee: Offset = Offset.Zero, alpha: Float = 1f, fall: Float = 0f, duck: Float = 0f, light: androidx.compose.ui.graphics.ColorFilter? = null) {
    val h = a.spot.h
    val w = h * img.width / img.height
    val seated = a.spot.type == 's'
    val down = ((fall - .2f) / .8f).coerceIn(0f, 1f)
    val drop = down * down // speeds up like a real fall
    // once hit, the character stops moving where the bullet found them
    val move = motion(a, t) + flee + Offset(0f, drop * h * if (seated) .2f else .05f)
    val foot = Offset(a.spot.x, a.spot.y)
    // whole-sprite gait: a step bob and sway, only while the figure is travelling
    val running = fall == 0f && flee != Offset.Zero
    val going = running || (fall == 0f && !seated && kotlin.math.abs(motion(a, t + 60).x - motion(a, t).x) > .5f)
    val step = if (going) kotlin.math.sin(t / if (running) 80f else 140f) else 0f
    val jolt = kotlin.math.sin((fall / .2f).coerceIn(0f, 1f) * PI.toFloat()) * -7f
    val lean = when {
        a.who.activity == "dancing" -> wave(t, 1500f) * 7f
        a.spot.type == 'k' -> wave(t, 5200f, a.spot.x + PI.toFloat() / 2) * 12f
        a.spot.type == 'u' -> wave(t, 2100f, a.spot.x) * 8f
        a.spot.type == 'a' -> wave(t, 3800f) * 4f
        a.who.activity == "playing guitar" || a.who.activity == "lifting weights" -> wave(t, 1200f) * 1.5f
        else -> 0f
    }
    val breathe = 1f + wave(t, 3200f, a.spot.x) * .012f
    if (a.spot.type == 'w' || a.spot.type == 'k')
        drawOval(Color.Black.copy(alpha = .3f * alpha), foot + Offset(move.x - w * .45f, -h * .03f), androidx.compose.ui.geometry.Size(w * .9f, h * .07f))
    val turned = fall == 0f && a.who.activity == "walking with a bag" && motion(a, t + 50).x > motion(a, t).x
    withTransform({
        translate(move.x, move.y - kotlin.math.abs(step) * h * if (running) .05f else .025f)
        rotate(if (fall > 0f) drop * (if (seated) 55f else 88f) else lean + jolt + step * if (running) 4f else 2f, foot)
        scale(if (turned) -1f else 1f, breathe * (1f - .18f * duck), foot)
    }) {
        drawImage(img, dstOffset = IntOffset((foot.x - w / 2).toInt(), (foot.y - h).toInt()), dstSize = IntSize(w.toInt(), h.toInt()), colorFilter = light, alpha = alpha * (1f - ((fall - .7f) / .3f).coerceIn(0f, 1f) * .6f))
    }
    val puff = ((fall - .8f) / .2f).coerceIn(0f, 1f)
    if (puff > 0f && puff < 1f) for (i in -2..2) drawCircle(Color(0xFFB8A88A).copy(alpha = .35f * (1f - puff)),
        h * (.05f + .1f * puff), foot + Offset(move.x + h * (.45f + i * .2f * (1f + puff)), move.y - h * .08f * puff))
}

private fun DrawScope.falling(t: Long, count: Int, speed: Float, drift: Float, draw: DrawScope.(Offset, Int) -> Unit) {
    for (i in 0 until count) {
        val y = (i * 89.7f + t * speed * (1f + i % 3 * .25f)) % 1152f
        val x = (i * 137.3f + wave(t, 4000f, i.toFloat()) * drift + 2048f) % 2048f
        draw(Offset(x, y), i)
    }
}

private fun DrawScope.glow(x: Float, y: Float, radius: Float, c: Color) =
    drawCircle(Brush.radialGradient(listOf(c, Color.Transparent), Offset(x, y), radius), radius, Offset(x, y))

private fun DrawScope.shimmer(t: Long, left: Float, top: Float, width: Float, height: Float) {
    for (i in 0..60) {
        val x = left + (i * 211.7f) % width
        val y = top + (i * 67.3f) % height
        val on = max(0f, wave(t, 2400f, i.toFloat()))
        drawLine(Color.White.copy(alpha = on * .45f), Offset(x - 14 * on, y), Offset(x + 14 * on, y), 3f, StrokeCap.Round)
    }
}

private fun DrawScope.clouds(t: Long, y: Float, alpha: Float) {
    for (i in 0..4) {
        val x = (i * 530f + t * .012f) % 2600f - 280f
        glow(x, y + i % 3 * 45f, 260f, Color.White.copy(alpha = alpha))
    }
}

private fun DrawScope.birds(t: Long) {
    for (i in 0..4) {
        val x = (t * .07f + i * 55f) % 2600f - 200f
        val y = 170f + i % 3 * 30f + wave(t, 3000f, i.toFloat()) * 14f
        val flap = wave(t, 450f, i * 1.3f) * 8f
        drawLine(Color(0xCC1B1B22), Offset(x - 12, y - flap), Offset(x, y), 3f, StrokeCap.Round)
        drawLine(Color(0xCC1B1B22), Offset(x, y), Offset(x + 12, y - flap), 3f, StrokeCap.Round)
    }
}

const val MIL = 12f // world pixels per reticle dot

/** Tracer from below the scope to the point of impact, then a flash, sparks and dust. */
fun DrawScope.bullet(end: Offset, age: Long, hit: Boolean, flight: Float) {
    val start = end + Offset(160f, 520f)
    val f = age / flight
    if (f < 1f) {
        val head = start + (end - start) * f
        val tail = start + (end - start) * max(0f, f - .25f)
        drawLine(Color(0x88FFB45C), tail, head, 7f, StrokeCap.Round)
        drawLine(Color.White, tail + (head - tail) * .6f, head, 3f, StrokeCap.Round)
        return
    }
    val g = (age - flight) / 500f
    if (g > 1f) return
    val fade = 1f - g
    drawCircle(Color(0xFFFFE2A6).copy(alpha = fade), 6f + 10f * fade, end)
    drawCircle((if (hit) Color.White else Color(0xFFC8B08A)).copy(alpha = fade * .6f), 10f + 46f * g, end, style = Stroke(5f * fade + 1f))
    for (i in 0..8) {
        val dir = Offset(cos(i * .7f), sin(i * .7f))
        drawLine(Color(0xFFFFD27A).copy(alpha = fade), end + dir * (10f + 30f * g), end + dir * (20f + 48f * g), 3f, StrokeCap.Round)
    }
}

/** Weather, water and light for each location, drawn over the scene. */
fun DrawScope.ambience(place: String, t: Long) {
    val flicker = .16f + wave(t, 230f) * .03f + wave(t, 610f) * .03f
    val lamp = Color(0xFFFFB45C).copy(alpha = flicker)
    fun rain() = falling(t, 220, .9f, 0f) { p, _ -> drawLine(Color(0x66CFE4FF), p, p + Offset(-6f, 30f), 2f) }
    fun snow() = falling(t, 160, .09f, 45f) { p, i -> drawCircle(Color.White.copy(alpha = .8f), 2f + i % 3, p) }
    fun leaves() = falling(t, 18, .07f, 90f) { p, i -> drawOval(Color(0xFF7FA34A), p, androidx.compose.ui.geometry.Size(14f, 7f + i % 3)) }
    when (place) {
        "Night market" -> { rain(); glow(375f, 340f, 130f, Color(0xFFFF4FD8).copy(alpha = flicker)); glow(800f, 380f, 80f, Color(0xFFFF4FD8).copy(alpha = flicker)) }
        "Snow chalet" -> { snow(); glow(1205f, 470f, 190f, lamp) }
        "North Peak" -> { snow(); clouds(t, 480f, .2f) }
        "Canopy outpost" -> { leaves(); clouds(t, 700f, .08f); glow(1200f, 450f, 190f, lamp) }
        "Lake shore" -> { leaves(); clouds(t, 480f, .14f); shimmer(t, 750f, 560f, 1100f, 160f) }
        "North Shore" -> { clouds(t, 90f, .2f); shimmer(t, 0f, 500f, 2048f, 450f); falling(t, 50, .08f, 60f) { p, _ -> drawCircle(Color(0x88FFFFFF), 3f, Offset(1000f + p.x % 650f, 250f + p.y % 250f)) } }
        "Marina Bay" -> { clouds(t, 160f, .14f); shimmer(t, 0f, 600f, 600f, 420f); glow(1310f, 500f, 260f, lamp) }
        "Beach house" -> { clouds(t, 150f, .14f); birds(t); shimmer(t, 0f, 400f, 700f, 200f); glow(1200f, 440f, 160f, lamp) }
        "Northbound line" -> for (i in 0..30) {
            val x = 2048f - (i * 307f + t * 1.6f) % 2300f
            val y = if (i % 2 == 0) 40f + i * 7f else 1000f + i * 5f
            drawLine(Color(0x33FFFFFF), Offset(x, y), Offset(x + 180f, y), 3f)
        }
        "Castle keep" -> { clouds(t, 120f, .12f); birds(t); glow(1175f, 600f, 170f, lamp) }
        "Control tower" -> { clouds(t, 140f, .16f); if (t / 700 % 2 == 0L) glow(1160f, 100f, 26f, Color.Red) }
        "Suite 2407" -> {
            for (i in 0..16) drawCircle(if (i % 3 == 0) Color(0xFFFF4040) else Color(0xFFFFE9B0), 4f, Offset(440f + i * 17f + wave(t, 5000f, i.toFloat()) * 9f, 660f + (i * 41f + t * .05f) % 330f))
            glow(1195f, 450f, 170f, lamp)
        }
        "Desert villa" -> { clouds(t, 170f, .1f); birds(t); glow(1200f, 450f, 180f, lamp) }
        else -> { clouds(t, 190f, .14f); birds(t) }
    }
}

/** The clue object. Without enough zoom (or a finished scan) it is only a dark shape. */
fun DrawScope.prop(kind: Int, at: Offset, s: Float, detail: Boolean, t: Long) {
    fun box(x: Float, y: Float, w: Float, h: Float, c: Color) = drawRect(c, at + Offset(x * s, y * s), androidx.compose.ui.geometry.Size(w * s, h * s))
    if (!detail) { box(-.4f, -.3f, .8f, .6f, Color(0xFF1A1A1F)); return }
    val paper = Color(0xFFF2EBD9); val red = Color(0xFFE5484D); val black = Color(0xFF15161A); val metal = Color(0xFF9AA4B2)
    when (kind) {
        0 -> { box(-.8f, -.25f, 1.6f, .5f, black); box(-.6f, -.06f, 1.3f, .12f, metal); box(-.1f, -.18f, .4f, .12f, metal) } // rifle case
        1 -> { box(-.25f, -.45f, .5f, .9f, black); box(-.12f, -.65f, .24f, .22f, red); box(.2f, .3f, .7f, .07f, red) } // detonator
        2 -> { box(-.4f, -.5f, .8f, 1f, paper); drawLine(red, at + Offset(-.4f * s, -.5f * s), at + Offset(.4f * s, .5f * s), s * .12f); drawLine(red, at + Offset(.4f * s, -.5f * s), at + Offset(-.4f * s, .5f * s), s * .12f) } // crossed photo
        3 -> { box(-.5f, -.18f, .7f, .36f, metal); if (t % 900 < 450) drawCircle(Color(0xFFFFF3A0), s * .35f, at + Offset(.45f * s, 0f)) } // signal lamp
        4 -> { box(-.28f, -.5f, .56f, 1f, black); if (t % 1000 < 500) box(-.18f, -.38f, .36f, .5f, red) } // burner phone
        5 -> { box(-.4f, -.5f, .8f, 1f, paper); for (i in 0..3) box(-.28f, -.34f + i * .2f, .56f, .07f, black) } // summons
        6 -> { box(-.5f, -.4f, 1f, .8f, paper); drawCircle(Color(0xFFFFB45C), s * .16f, at + Offset(.22f * s, -.14f * s)); box(-.34f, 0f, .3f, .28f, Color(0xFF3E7BD6)) } // child's drawing
        7 -> { drawCircle(Color(0xFF2E8B57), s * .45f, at); box(-.08f, -.28f, .16f, .56f, paper); box(-.28f, -.08f, .56f, .16f, paper) } // rescue badge
        8 -> { box(-.5f, -.3f, 1f, .6f, metal); drawCircle(black, s * .22f, at); box(.25f, -.42f, .2f, .12f, black) } // camera
        else -> { box(-.6f, -.18f, 1.2f, .36f, paper); box(-.15f, -.18f, .3f, .36f, Color(0xFF3E7BD6)) } // hospital band
    }
}

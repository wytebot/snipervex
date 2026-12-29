package com.wytetech.unknownsender

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

class Rifle(val name: String, val res: Int, val accent: Color, val dot: Color, val style: Int, val free: Boolean = false)

val rifles = listOf(
    Rifle("Ranger", R.drawable.rifle_0, Color(0xFF6B7A3A), Color(0xFFE5484D), 0, true),
    Rifle("Lattice", R.drawable.rifle_1, Color(0xFF3B4252), Color(0xFF4CC9F0), 3),
    Rifle("Dune", R.drawable.rifle_2, Color(0xFFB89B6E), Color(0xFFFF8C42), 1, true),
    Rifle("Heritage", R.drawable.rifle_3, Color(0xFFA0501E), Color(0xFFFFB45C), 2),
    Rifle("Nightfall", R.drawable.rifle_4, Color(0xFF5A2A35), Color(0xFFFF4D6D), 1),
    Rifle("Whisper", R.drawable.rifle_5, Color(0xFF1F5C44), Color(0xFF4CFF8A), 4),
    Rifle("Graphite", R.drawable.rifle_6, Color(0xFF6E737B), Color(0xFFF2F2F2), 3),
    Rifle("Vanguard", R.drawable.rifle_7, Color(0xFF2B2E33), Color(0xFFFFD23F), 2),
    Rifle("Silverline", R.drawable.rifle_8, Color(0xFFB8C2CC), Color(0xFF7DF9FF), 4),
    Rifle("Outback", R.drawable.rifle_9, Color(0xFFC19A5B), Color(0xFF9EFF57), 0),
    Rifle("Forester", R.drawable.rifle_10, Color(0xFF4F6B35), Color(0xFFFFE08A), 1),
    Rifle("Ironclad", R.drawable.rifle_11, Color(0xFF424B57), Color(0xFFFF5C5C), 3),
)

/** The centre of the scope picture. The range dots are drawn separately, so every style aims the same. */
fun DrawScope.reticle(rifle: Rifle, c: Offset, r: Float) {
    val sides = listOf(Offset(1f, 0f), Offset(-1f, 0f), Offset(0f, 1f), Offset(0f, -1f))
    for (d in sides) {
        drawLine(Color.Black, c + d * r, c + d * (r / 2), if (rifle.style == 4) 4f else 8f)
        drawLine(Color.Black, c + d * (r / 2), c + d * (if (rifle.style == 4) 24f else 0f), 2f)
    }
    when (rifle.style) {
        1 -> drawCircle(rifle.dot, r * .5f, c, alpha = .35f, style = Stroke(2f))
        2 -> { // chevron, its tip is the aim point
            drawLine(rifle.dot, c, c + Offset(-18f, 22f), 4f)
            drawLine(rifle.dot, c, c + Offset(18f, 22f), 4f)
        }
        3 -> drawCircle(rifle.dot, 26f, c, style = Stroke(3f))
    }
    if (rifle.style != 2) drawCircle(rifle.dot, 4f, c)
}

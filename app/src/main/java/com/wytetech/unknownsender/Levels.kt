package com.wytetech.unknownsender

import androidx.compose.ui.geometry.Offset
import kotlin.random.Random

const val TOTAL = 3000

class Spot(val x: Float, val y: Float, val h: Float, val type: Char)
class Scene(val title: String, val art: Int, val spots: List<Spot>)
class Who(val res: Int, val activity: String, val aimY: Float = .5f)
class Actor(val who: Who, val spot: Spot)
class Story(val message: String, val clue: String, val guilty: Boolean)

// props 0-4 match guiltyClues, 5-9 match cleanClues
private val storyProps = listOf(9, 9, 6, 6, 5, 5, 9, 8, 1, 6, 5, 1, 8, 0, 7, 0, 4)

/** Patrol and High Alert targets drop behind cover for the last 2 s of every 6 s. */
fun covered(level: Level, t: Long) = (level.tier == 1 || level.tier == 3) &&
    level.actors.firstOrNull()?.spot?.type.let { it == 'w' || it == 's' } && t % 6000 >= 4000
class Level(val title: String, val art: Int, val actors: List<Actor>, val target: Offset, val radius: Float,
    val activity: String, val wind: Float, val range: Int, val limit: Int, val tint: Long,
    val message: String, val clue: String, val guilty: Boolean,
    val prop: Int, val tier: Int)

private val scenes = listOf(
    Scene("Night market", R.drawable.loc_market, listOf(Spot(985f, 870f, 215f, 'w'), Spot(900f, 700f, 130f, 'w'), Spot(1100f, 800f, 170f, 'w'))),
    Scene("Suite 2407", R.drawable.loc_suite, listOf(Spot(1150f, 585f, 150f, 's'), Spot(1150f, 825f, 130f, 'w'), Spot(1150f, 1055f, 130f, 's'))),
    Scene("Desert villa", R.drawable.loc_villa, listOf(Spot(1130f, 620f, 150f, 's'), Spot(1150f, 900f, 170f, 'w'), Spot(560f, 860f, 110f, 'w'))),
    Scene("Beach house", R.drawable.loc_beach, listOf(Spot(1150f, 575f, 150f, 's'), Spot(1180f, 840f, 140f, 'w'), Spot(680f, 790f, 90f, 'w'))),
    Scene("Lake shore", R.drawable.loc_lake, listOf(Spot(980f, 775f, 140f, 's'), Spot(620f, 780f, 140f, 'w'))),
    Scene("Skate park", R.drawable.loc_park, listOf(Spot(1060f, 720f, 160f, 'k'), Spot(800f, 780f, 170f, 'k'), Spot(1350f, 640f, 100f, 'k'))),
    Scene("Snow chalet", R.drawable.loc_chalet, listOf(Spot(1150f, 578f, 150f, 's'), Spot(1150f, 845f, 130f, 'w'), Spot(1090f, 1060f, 130f, 'w'))),
    Scene("Canopy outpost", R.drawable.loc_treehouse, listOf(Spot(1130f, 590f, 150f, 's'), Spot(1180f, 920f, 140f, 'w'))),
    Scene("Castle keep", R.drawable.loc_castle, listOf(Spot(1130f, 725f, 150f, 's'))),
    Scene("Marina Bay", R.drawable.loc_yacht, listOf(Spot(1130f, 760f, 220f, 'w'), Spot(1350f, 765f, 200f, 'w'))),
    Scene("Northbound line", R.drawable.loc_train, listOf(Spot(1200f, 690f, 240f, 'f'))),
    Scene("Canyon ridge", R.drawable.loc_cliff, listOf(Spot(1150f, 500f, 180f, 'w'), Spot(1450f, 600f, 190f, 'w'), Spot(600f, 780f, 90f, 'w'))),
    Scene("Savanna plains", R.drawable.loc_plains, listOf(Spot(1050f, 668f, 145f, 'f'))),
    Scene("Green Valley", R.drawable.loc_valley, listOf(Spot(1100f, 430f, 170f, 'a'), Spot(700f, 380f, 130f, 'a'))),
    Scene("North Shore", R.drawable.loc_shore, listOf(Spot(1100f, 600f, 90f, 'u'), Spot(700f, 700f, 90f, 'u'), Spot(1500f, 750f, 100f, 'u'))),
    Scene("North Peak", R.drawable.loc_peak, listOf(Spot(1300f, 600f, 130f, 'c'), Spot(1550f, 450f, 110f, 'c'), Spot(1100f, 800f, 140f, 'c'))),
    Scene("Control tower", R.drawable.loc_tower, listOf(Spot(1180f, 575f, 150f, 's')))
)
private val people = mapOf(
    'w' to listOf(Who(R.drawable.who_2673, "drinking"), Who(R.drawable.who_8971, "walking with a bag"), Who(R.drawable.who_2292, "dancing")),
    's' to listOf(Who(R.drawable.who_5864, "fishing"), Who(R.drawable.who_9359, "lifting weights"), Who(R.drawable.who_9383, "playing guitar"), Who(R.drawable.who_2667, "eating"), Who(R.drawable.who_4861, "reading")),
    'k' to listOf(Who(R.drawable.who_3312, "skateboarding")),
    'a' to listOf(Who(R.drawable.who_4787, "paragliding", .2f)),
    'u' to listOf(Who(R.drawable.who_4719, "surfing")),
    'c' to listOf(Who(R.drawable.who_4115, "climbing")),
)
private val stories = listOf(
    Story("South alley. The man with the shoulder bag. He drove the car.", "His bag holds a child’s medicine. He limps: he could not have worked those pedals.", false),
    Story("Suite 2407. The one lifting weights. He paid the driver.", "A hospital band and a rehab chart. He was in a ward that night.", false),
    Story("The upper terrace. He is celebrating what he did.", "One plate, one old photo. He is mourning someone from that night.", false),
    Story("The guitarist in Palm Cove. He sold your family’s address.", "The song is one your sister wrote. He knew her. He is not hiding.", false),
    Story("Lakeside point. The mechanic who cleaned the car.", "His tackle box is full of dated garage receipts. He kept proof.", false),
    Story("The skater. He carries messages for the driver.", "The envelope in his pocket has your name on it. He was bringing it to you.", false),
    Story("The man at the window. He drank before he drove.", "Only water, beside a sobriety medal dated before that night.", false),
    Story("The treehouse. He forged the police report.", "He is reading the real report, marking every changed line.", false),
    Story("The tower. He is only an old clerk. Leave him.", "The candle is under a fuse. The fuse runs to the archive where the witnesses sleep.", true),
    Story("The dancer on the yacht. She owned the car.", "The portrait behind her shows the true owner. She is only a guest.", false),
    Story("Carriage 4, seat 12. He will never wake to testify.", "His ticket goes to the courthouse. He is the key witness.", false),
    Story("Just a hiker on a cliff. Ignore him.", "The crates are wired. A detonator hangs from his belt, facing the road below.", true),
    Story("The rider. He is fleeing with the evidence.", "He is riding toward the police post, holding the evidence high.", false),
    Story("A tourist in the sky. Let him enjoy the view.", "No camera. A rifle case is unzipped, and he is lining up on the farmhouse.", true),
    Story("The surfer. He threw the car keys into the sea.", "A lifeguard patch. He pulled your brother from the water that night.", false),
    Story("A rescue climber. Do not touch him.", "No rescue gear. A scoped rifle, and the witness cabin right above him.", true),
    Story("You have come far. The man in the tower is innocent.", "His voice is in your ear. He types as your phone buzzes. He is the driver and the sender.", true)
)
private val storyArt = listOf(R.drawable.who_8971, R.drawable.who_9359, R.drawable.who_2667, R.drawable.who_9383, R.drawable.who_5864, R.drawable.who_3312, R.drawable.who_2673, R.drawable.who_4861, R.drawable.who_4861, R.drawable.who_2292, 0, R.drawable.who_2673, 0, R.drawable.who_4787, R.drawable.who_4719, R.drawable.who_4115, R.drawable.who_4861)
private val guiltyClues = listOf("A rifle case lies open beside them.", "A detonator switch is taped under one hand.", "Your family photo, crossed out, sits in their pocket.", "They are signalling a gunman across the way.", "A burner phone shows the order they just sent.")
private val cleanClues = listOf("They carry a court summons as a witness.", "A child’s drawing is all they are holding close.", "Their badge says they are with the rescue team.", "They are recording evidence against the sender.", "A hospital band: they were nowhere near that night.")
private val orders = listOf("This one helped the driver. End it.", "No witnesses. You know what to do.", "That is the one who sold you out.", "Do not think. Shoot.", "Harmless. Leave them alone.")
private val tints = listOf(0x00000000L, 0x55081030L, 0x30FF8A30L, 0x40B0BCC8L)

/** n is 0-based. The same n always builds the same level. */
fun level(n: Int): Level {
    val r = Random(n * 7919 + 17)
    val story = stories.getOrNull(n)
    val chapter = n / 100
    // each block of 17 visits every scene once, in a shuffled order
    val scene = scenes[if (story != null) n else scenes.indices.shuffled(Random(n / 17)).get(n % 17)]
    val spots = if (story != null) scene.spots.take(1) else scene.spots.shuffled(r)
    val spot = spots[0]
    val used = mutableSetOf<Int>()
    val actors = spots.take(if (chapter >= 2) 3 else 1).mapNotNull { s ->
        (if (story != null) people.values.flatten().firstOrNull { it.res == storyArt[n] }
            else people[s.type]?.filter { it.res !in used }?.randomOrNull(r))?.let { used += it.res; Actor(it, s) }
    }
    val guilty = story?.guilty ?: (r.nextInt(100) < 45)
    val fixed = if (scene.spots[0].type == 'f') (if (scene.title == "Savanna plains") "riding" else "sleeping") else null
    val tier = minOf(3, chapter)
    val pick = r.nextInt(5)
    val wind = if (story != null) 2.4f else (if (r.nextBoolean()) 1 else -1) * ((if (tier == 3) 25 else 5) + r.nextInt(if (tier == 0) 16 else 26)) / 10f
    val range = if (tier == 3) 250 + r.nextInt(101) else 80 + r.nextInt(150) + chapter * 40
    return Level(scene.title, scene.art, actors, Offset(spot.x, spot.y - spot.h * (actors.firstOrNull()?.who?.aimY ?: .5f)), maxOf(40f, spot.h * .4f),
        fixed ?: actors[0].who.activity,
        wind,
        range,
        if (story != null) 120 else (if (tier == 3) 60 else 100),
        if (story != null) 0L else tints[r.nextInt(tints.size)],
        story?.message ?: orders.random(r),
        story?.clue ?: (if (guilty) guiltyClues else cleanClues)[pick],
        guilty,
        if (story != null) storyProps[n] else pick + (if (guilty) 0 else 5), tier)
}

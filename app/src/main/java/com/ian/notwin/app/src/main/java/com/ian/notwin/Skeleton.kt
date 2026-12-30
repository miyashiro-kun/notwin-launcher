package com.ian.notwin

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*

/** Balok pratinjau. [tone]: 0 kartu, 1 isi samar, 2 aksen. [r] sebesar separuh sisi membuat lingkaran. */
class Bone(val x: Float, val y: Float, val w: Float, val h: Float, val r: Float = 6f, val tone: Int = 1)

/** Pratinjau ringan: hanya kotak-kotak di satu Canvas, tanpa widget sungguhan. */
@Composable
fun Skeleton(width: Float, height: Float, bones: List<Bone>, modifier: Modifier = Modifier, background: Color = PageBg) {
    val card = Tile
    val soft = MaterialTheme.colorScheme.onSurface.copy(alpha = .16f)
    val accent = Theme.accent
    Canvas(modifier.fillMaxWidth().aspectRatio(width / height)) {
        val k = size.width / width
        drawRoundRect(background, cornerRadius = CornerRadius(14f * k))
        bones.forEach {
            drawRoundRect(
                when (it.tone) { 0 -> card; 2 -> accent; else -> soft },
                Offset(it.x * k, it.y * k), Size(it.w * k, it.h * k), CornerRadius(it.r * k),
            )
        }
    }
}

/** Kerangka widget musik pada bidang 300 x 198, urutannya sama dengan [MusicStyles]. */
fun musicBones(style: Int): List<Bone> {
    fun art(x: Float, y: Float, s: Float) = Bone(x, y, s, s, 12f, 1)
    fun titles(x: Float, y: Float, w: Float = 110f) = listOf(Bone(x, y, w, 12f), Bone(x, y + 19f, w * .7f, 9f))
    fun dot(cx: Float, cy: Float, r: Float = 8f, tone: Int = 1) = Bone(cx - r, cy - r, r * 2, r * 2, r, tone)
    fun five(cy: Float) = listOf(dot(30f, cy), dot(88f, cy), dot(150f, cy, 22f, 2), dot(212f, cy), dot(270f, cy))
    fun three(x: Float, cy: Float, gap: Float = 38f) = listOf(dot(x, cy), dot(x + gap, cy, 14f, 2), dot(x + gap * 2, cy))
    fun seek(x: Float, y: Float, w: Float) = listOf(Bone(x, y, w, 5f, 3f), Bone(x, y, w * .45f, 5f, 3f, 2), dot(x + w * .45f, y + 2.5f, 7f, 2))
    return when (style) {
        0 -> listOf(art(16f, 44f, 110f)) + titles(145f, 50f, 125f) + seek(145f, 105f, 135f) + three(164f, 145f, 48f)
        1 -> listOf(art(16f, 14f, 52f), Bone(0f, 152f, 300f, 46f, 0f, 0), Bone(16f, 170f, 120f, 9f)) + titles(82f, 24f) + five(108f)
        2 -> listOf(Bone(14f, 14f, 130f, 170f, 14f)) + titles(158f, 20f) + seek(158f, 80f, 128f) + three(176f, 125f, 46f) + dot(270f, 168f)
        3 -> listOf(art(14f, 12f, 44f), dot(270f, 34f, 9f, 2), Bone(105f, 168f, 90f, 20f, 10f)) + titles(70f, 18f) + seek(14f, 76f, 272f) + five(132f)
        4 -> listOf(art(14f, 14f, 124f), Bone(0f, 152f, 300f, 46f, 0f, 0), Bone(16f, 170f, 130f, 9f)) + titles(152f, 40f) + dot(168f, 112f, 14f, 2) + dot(208f, 112f)
        5 -> listOf(Bone(160f, 0f, 140f, 198f, 0f, 0), art(40f, 14f, 80f), art(172f, 48f, 40f), art(172f, 120f, 40f), Bone(172f, 18f, 60f, 10f),
            Bone(220f, 54f, 66f, 9f), Bone(220f, 126f, 66f, 9f)) + titles(30f, 108f, 100f) + three(42f, 170f)
        6 -> listOf(art(14f, 14f, 50f)) + titles(78f, 24f) + seek(14f, 98f, 272f) + five(160f)
        7 -> listOf(Bone(0f, 0f, 300f, 198f, 14f, 1), art(14f, 14f, 52f), Bone(14f, 164f, 120f, 20f, 10f, 0)) + titles(80f, 24f) + three(30f, 110f) +
            List(14) { val h = 10f + (it * 17 % 31); Bone(150f + it * 10f, 110f - h / 2, 5f, h, 3f, 2) }
        8 -> listOf(Bone(0f, 0f, 300f, 198f, 14f, 1), art(14f, 14f, 118f)) + titles(146f, 36f) + three(164f, 108f) + seek(14f, 170f, 240f)
        9 -> listOf(art(14f, 12f, 44f), dot(240f, 34f, 9f, 2), dot(274f, 34f, 9f, 2), Bone(14f, 168f, 70f, 20f, 10f)) + titles(70f, 18f, 100f) +
            seek(14f, 76f, 272f) + five(130f) + seek(200f, 176f, 80f)
        11 -> listOf(art(14f, 14f, 44f)) + titles(70f, 20f) + three(112f, 170f) +
            List(24) { val h = 12f + (it * 23 % 55); Bone(14f + it * 11.5f, 138f - h, 7f, h, 3f, 2) }
        12 -> listOf(Bone(12f, 12f, 174f, 174f, 87f), Bone(62f, 62f, 74f, 74f, 37f, 0), Bone(182f, 22f, 5f, 92f, 3f, 2),
            dot(244f, 88f, 25f, 2), dot(222f, 134f), dot(266f, 134f), dot(222f, 172f), dot(266f, 172f)) + titles(204f, 20f, 80f)
        13 -> listOf(Bone(14f, 10f, 272f, 138f, 14f), Bone(28f, 18f, 244f, 48f, 8f, 0), Bone(52f, 72f, 196f, 56f, 28f, 0),
            dot(92f, 100f, 20f, 2), dot(208f, 100f, 20f, 2)) + List(5) { Bone(14f + it * 55f, 156f, 51f, 32f, 6f, if (it == 2) 2 else 1) }
        14 -> listOf(Bone(14f, 14f, 272f, 66f, 12f), Bone(120f, 24f, 4f, 44f, 2f, 2), dot(58f, 140f, 44f), dot(258f, 136f, 26f),
            dot(132f, 162f), dot(169f, 162f, 20f, 2), dot(206f, 162f)) + titles(118f, 108f, 90f)
        15 -> listOf(dot(95f, 99f, 76f), dot(95f, 99f, 57f, 0), dot(171f, 99f, 7f, 2), dot(236f, 122f, 22f, 2),
            dot(204f, 122f), dot(270f, 122f), dot(212f, 168f), dot(240f, 168f), dot(268f, 168f)) + titles(190f, 30f, 90f)
        16 -> listOf(dot(0f, 136f, 11f, 0), dot(300f, 136f, 11f, 0), art(18f, 32f, 62f), dot(150f, 112f, 18f, 2), dot(92f, 112f), dot(208f, 112f)) +
            titles(94f, 44f) + List(30) { Bone(24f + it * 8.6f, 147f, 2f + it % 3 * 1.5f, 30f, 0f, if (it < 13) 2 else 1) }
        17 -> listOf(art(14f, 10f, 40f), dot(266f, 30f, 20f, 2), dot(112f, 180f), dot(188f, 180f)) + titles(64f, 16f) +
            List(6) { Bone(40f - it * 7f, 74f + it * 16f, 220f + it * 14f, 2.5f, 1f, if (it == 5) 2 else 1) }
        18 -> listOf(Bone(40f, 30f, 136f, 136f, 22f), Bone(22f, 24f, 136f, 136f, 22f, 0), art(30f, 32f, 120f), Bone(188f, 118f, 96f, 46f, 16f, 2),
            dot(214f, 180f), dot(260f, 180f)) + titles(190f, 24f, 90f)
        19 -> listOf(dot(150f, 100f, 58f), dot(150f, 100f, 46f, 2), dot(150f, 100f, 32f, 0), dot(30f, 100f, 18f), dot(270f, 100f, 18f),
            dot(274f, 26f, 9f, 2)) + titles(16f, 12f) + seek(16f, 182f, 268f)
        20 -> listOf(art(14f, 12f, 44f), dot(262f, 40f, 16f, 2), Bone(0f, 112f, 300f, 86f, 0f, 2), Bone(118f, 100f, 36f, 12f, 4f, 0),
            Bone(134f, 76f, 4f, 24f, 1f), Bone(60f, 160f, 180f, 30f, 15f, 0)) + titles(68f, 18f)
        21 -> listOf(art(14f, 14f, 40f), dot(272f, 34f, 9f, 2), Bone(14f, 62f, 272f, 84f, 14f, 0),
            Bone(22f, 103f, 256f, 3f, 1.5f), Bone(22f, 103f, 120f, 3f, 1.5f, 2), dot(142f, 104f, 5f, 2)) +
            titles(64f, 18f, 120f) + five(170f)
        22 -> listOf(art(14f, 14f, 46f), dot(272f, 36f, 9f, 2),
            Bone(144f, 64f, 12f, 90f, 6f, 2), Bone(98f, 68f, 10f, 86f, 5f), Bone(192f, 68f, 10f, 86f, 5f),
            Bone(60f, 126f, 180f, 36f, 18f, 0)) + titles(70f, 20f, 130f) + seek(14f, 174f, 272f)
        23 -> listOf(art(14f, 14f, 46f), dot(272f, 36f, 9f, 2), Bone(0f, 108f, 300f, 90f, 0f, 2),
            Bone(0f, 134f, 300f, 64f, 0f, 0), dot(150f, 168f, 20f, 2), dot(108f, 168f), dot(192f, 168f)) + titles(70f, 20f, 130f)
        24 -> listOf(art(14f, 14f, 44f), dot(272f, 36f, 9f, 2),
            Bone(14f, 84f, 272f, 10f, 5f, 2), Bone(14f, 102f, 272f, 8f, 4f, 1),
            Bone(112f, 150f, 76f, 40f, 14f, 2), dot(76f, 170f), dot(224f, 170f)) + titles(68f, 18f, 120f)
        25 -> listOf(art(14f, 14f, 48f), Bone(0f, 102f, 300f, 96f, 0f, 2),
            Bone(84f, 118f, 132f, 48f, 24f, 0), dot(150f, 142f, 18f, 2)) + titles(72f, 20f, 120f)
        26 -> listOf(art(14f, 14f, 40f), dot(272f, 34f, 9f, 2), Bone(14f, 64f, 272f, 84f, 14f, 0)) +
            List(6) { Bone(24f, 76f + it * 11.5f, 252f, 2f, 1f, if (it < 3) 2 else 1) } +
            titles(64f, 18f, 120f) + three(112f, 170f)
        else -> listOf(art(14f, 12f, 44f), Bone(0f, 66f, 300f, 1.5f, 0f), Bone(0f, 136f, 300f, 1.5f, 0f), Bone(14f, 152f, 110f, 9f), Bone(14f, 170f, 70f, 9f)) +
            titles(70f, 18f, 90f) + three(202f, 34f) + seek(14f, 98f, 272f) + seek(190f, 164f, 80f)
    }
}

/** Kerangka layout start menu pada bidang 200 x 300, urutannya sama dengan [StartLayoutNames]. */
fun layoutBones(style: Int): List<Bone> {
    fun card(x: Float, y: Float, w: Float, h: Float) = Bone(x, y, w, h, 12f, 0)
    fun icons(y: Float, n: Int, x: Float = 18f, step: Float = 45f, s: Float = 28f) = List(n) { Bone(x + it * step, y, s, s, 9f) }
    fun bottom(wide: Boolean = true) = listOf(Bone(10f, 270f, 22f, 22f, 11f), Bone(168f, 270f, 22f, 22f, 11f),
        if (wide) Bone(48f, 270f, 104f, 22f, 11f, 2) else Bone(70f, 272f, 60f, 18f, 9f))
    return when (style) {
        0 -> listOf(card(10f, 10f, 180f, 22f), card(10f, 40f, 86f, 70f), card(104f, 40f, 86f, 70f), card(10f, 118f, 180f, 40f),
            card(10f, 166f, 180f, 36f), Bone(10f, 210f, 180f, 18f, 9f, 2), card(10f, 236f, 180f, 54f)) + icons(172f, 4) + icons(250f, 4)
        1 -> listOf(card(10f, 10f, 86f, 40f), card(104f, 10f, 86f, 40f), card(10f, 56f, 180f, 108f), card(10f, 170f, 180f, 60f),
            card(10f, 236f, 180f, 34f), Bone(60f, 276f, 80f, 16f, 8f)) + icons(84f, 4) + icons(124f, 4) +
            Bone(18f, 245f, 16f, 16f, 8f) + Bone(18f, 200f, 110f, 16f, 8f)
        2 -> listOf(card(10f, 10f, 116f, 80f), card(134f, 10f, 56f, 80f), Bone(28f, 30f, 80f, 30f, 6f, 2), card(10f, 98f, 180f, 72f),
            Bone(20f, 110f, 46f, 46f, 10f), card(10f, 178f, 180f, 82f), Bone(92f, 140f, 26f, 18f, 9f, 2), Bone(122f, 140f, 26f, 18f, 9f, 2),
            Bone(152f, 140f, 26f, 18f, 9f, 2), Bone(80f, 120f, 100f, 6f, 3f)) + icons(212f, 4) + bottom()
        3 -> listOf(Bone(10f, 10f, 20f, 20f, 10f), Bone(110f, 10f, 80f, 20f, 10f, 0), card(10f, 38f, 180f, 24f), card(10f, 70f, 180f, 68f),
            Bone(20f, 80f, 46f, 46f, 10f), Bone(80f, 92f, 100f, 6f, 3f), card(10f, 238f, 180f, 22f)) +
            List(6) { card(10f + it % 3 * 62f, 148f + it / 3 * 42f, 56f, 36f) } + bottom()
        4 -> listOf(card(10f, 10f, 80f, 20f), card(110f, 10f, 80f, 20f), card(10f, 38f, 180f, 62f), Bone(20f, 48f, 42f, 42f, 10f),
            card(10f, 106f, 180f, 130f), Bone(18f, 126f, 30f, 14f, 7f, 2), Bone(54f, 126f, 30f, 14f, 7f), Bone(90f, 126f, 30f, 14f, 7f),
            card(10f, 242f, 180f, 22f)) + icons(150f, 3, 30f, 56f) + icons(192f, 3, 30f, 56f) + bottom(false)
        6 -> List(8) { val a = it * 0.785f; Bone(87f + 72f * kotlin.math.cos(a), 112f + 72f * kotlin.math.sin(a), 26f, 26f, 9f) } +
            Bone(62f, 87f, 76f, 76f, 38f, 2) + bottom()
        7 -> listOf(Bone(10f, 10f, 108f, 90f, 16f, 2), card(124f, 10f, 66f, 90f), card(10f, 108f, 87f, 104f), card(103f, 108f, 87f, 48f),
            card(103f, 164f, 87f, 48f)) + icons(119f, 3, 108f, 27f, 24f) + icons(176f, 3, 108f, 27f, 24f) + bottom()
        8 -> listOf(card(10f, 10f, 180f, 250f), Bone(20f, 24f, 110f, 9f, 3f, 2)) + List(7) { Bone(20f, 48f + it * 24f, 90f + it * 17 % 50, 10f, 3f) } +
            List(20) { Bone(20f + it * 8f, 240f - it * 13 % 22, 4f, 6f + it * 13 % 22, 2f, 2) } + bottom()
        9 -> listOf(card(10f, 10f, 70f, 26f), card(12f, 58f, 30f, 120f), card(158f, 58f, 30f, 120f), card(52f, 46f, 96f, 144f),
            Bone(76f, 84f, 48f, 48f, 14f, 2), card(10f, 200f, 180f, 60f)) + bottom()
        10 -> listOf(Bone(40f, 10f, 120f, 120f, 60f), Bone(72f, 42f, 56f, 56f, 28f, 2), Bone(60f, 144f, 80f, 10f), card(10f, 210f, 180f, 46f)) +
            icons(219f, 4) + bottom()
        11 -> List(5) { val a = 3.14159f * (1f + (it + .5f) / 5); Bone(88f + 76f * kotlin.math.cos(a), 130f + 76f * kotlin.math.sin(a), 24f, 24f, 8f) } +
            Bone(76f, 108f, 48f, 24f, 8f, 2) + card(10f, 160f, 180f, 90f) + bottom()
        12 -> List(9) { val d = 30f + it * 17 % 24; Bone(20f + it % 3 * 62f, 30f + it / 3 * 72f, d, d, d / 2) } + bottom()
        13 -> listOf(Bone(10f, 14f, 100f, 34f, 8f, 2), card(10f, 70f, 180f, 120f), card(10f, 198f, 180f, 60f)) +
            List(5) { Bone(20f + it * 34f, 110f + it % 2 * 30f, 26f, 26f, 9f) } + bottom()
        14 -> List(4) { Bone(20f + it * 42f, 10f, 34f, 46f, 8f, 2) } + List(6) { card(10f, 66f + it * 33f, 180f, 27f) } + bottom()
        15 -> listOf(Bone(60f, 14f, 80f, 80f, 30f, 2)) + List(8) { Bone(12f + it % 4 * 46f, 112f + it / 4 * 50f, 40f, 40f, if (it % 2 == 0) 20f else 10f) } + bottom()
        16 -> listOf(Bone(10f, 10f, 132f, 70f, 16f, 2), card(10f, 88f, 132f, 40f), card(10f, 134f, 132f, 40f), card(10f, 180f, 132f, 90f)) + List(7) { Bone(156f, 14f + it * 36f, 30f, 30f, 15f) }
        17 -> listOf(Bone(10f, 10f, 70f, 60f, 8f, 2), Bone(90f, 30f, 70f, 14f), Bone(10f, 80f, 180f, 4f, 2f, 2)) + List(10) { card(10f + it % 2 * 94f, 94f + it / 2 * 30f, 86f, 22f) } + Bone(10f, 260f, 180f, 26f, 13f)
        18 -> listOf(Bone(10f, 10f, 70f, 70f, 35f, 2), card(88f, 10f, 70f, 70f), card(166f, 10f, 24f, 70f), card(10f, 92f, 180f, 130f), Bone(130f, 240f, 60f, 30f, 15f, 2)) + List(8) { Bone(22f + it % 4 * 44f, 108f + it / 4 * 54f, 28f, 28f, 9f) }
        19 -> listOf(Bone(10f, 10f, 34f, 34f, 17f), Bone(54f, 20f, 90f, 12f), Bone(20f, 54f, 3f, 200f, 1f)) + List(5) { card(36f, 56f + it * 41f, 154f, 34f) } + Bone(10f, 268f, 180f, 22f, 11f)
        20 -> List(4) { Bone(10f + it * 46f, 10f, 40f, 40f, 16f, 2) } + card(10f, 62f, 180f, 130f) + card(10f, 200f, 180f, 36f) + card(10f, 244f, 180f, 44f)
        21 -> listOf(Bone(10f, 10f, 90f, 14f, 6f, 2), Bone(10f, 32f, 112f, 112f, 34f, 0), card(130f, 32f, 60f, 60f), Bone(130f, 100f, 60f, 44f, 20f, 2),
            card(10f, 152f, 180f, 84f), Bone(10f, 244f, 180f, 30f, 15f), Bone(10f, 280f, 180f, 14f, 7f, 0))
        22 -> listOf(Bone(10f, 10f, 86f, 26f, 13f, 2), card(100f, 10f, 43f, 26f), card(147f, 10f, 43f, 26f), Bone(2f, 58f, 16f, 130f, 8f),
            card(28f, 44f, 144f, 160f), Bone(182f, 58f, 16f, 130f, 8f), Bone(10f, 222f, 180f, 34f, 17f), Bone(10f, 264f, 180f, 30f, 15f, 2))
        23 -> listOf(card(12f, 14f, 108f, 108f), Bone(84f, 74f, 106f, 106f, 24f, 2), card(10f, 192f, 180f, 62f)) +
            List(5) { Bone(14f + it * 36f, 262f + it % 2 * 5f, 27f, 27f, 9f) }
        24 -> listOf(Bone(10f, 10f, 180f, 156f, 30f, 0), Bone(20f, 20f, 30f, 30f, 10f, 2), Bone(40f, 62f, 120f, 94f, 20f),
            card(10f, 174f, 180f, 34f), card(10f, 214f, 180f, 34f), Bone(10f, 260f, 180f, 30f, 15f, 2))
        25 -> listOf(Bone(10f, 10f, 34f, 280f, 17f), Bone(14f, 16f, 26f, 26f, 13f, 2), Bone(52f, 14f, 90f, 36f, 8f, 2),
            card(52f, 66f, 66f, 66f), card(124f, 66f, 66f, 66f), card(52f, 140f, 138f, 100f)) + List(6) { Bone(16f, 54f + it * 36f, 22f, 22f, 8f, 0) }
        26 -> listOf(card(10f, 10f, 180f, 30f), Bone(68f, 116f, 64f, 64f, 32f, 2), Bone(10f, 270f, 180f, 22f, 11f)) +
            List(8) { val a = it * .785f; Bone(86f + 72f * kotlin.math.cos(a), 134f + 72f * kotlin.math.sin(a), 28f, 28f, 14f) }
        27 -> listOf(card(10f, 10f, 180f, 30f), Bone(44f, 56f, 112f, 20f, 10f), card(30f, 70f, 140f, 170f), Bone(72f, 110f, 56f, 56f, 28f, 2)) + bottom()
        28 -> listOf(card(10f, 10f, 180f, 30f), Bone(70f, 110f, 60f, 60f, 20f, 2)) + List(12) { Bone(18f + it % 4 * 46f, 56f + it / 4 * 70f, 24f, 24f, 9f) } + bottom()
        29 -> listOf(card(10f, 10f, 180f, 30f), Bone(78f, 130f, 44f, 44f, 22f, 2)) +
            List(6) { val a = it * 1.047f; Bone(85f + 70f * kotlin.math.cos(a), 137f + 70f * kotlin.math.sin(a), 30f, 30f, 15f) } + bottom()
        30 -> listOf(card(10f, 10f, 112f, 50f), card(128f, 10f, 62f, 50f), Bone(30f, 72f, 140f, 140f, 70f),
            Bone(88f, 130f, 24f, 24f, 12f, 2), card(50f, 236f, 100f, 28f))
        31 -> listOf(card(10f, 10f, 180f, 50f)) + List(3) { card(14f + it * 60f, 70f, 52f, 150f) } +
            Bone(14f, 122f, 172f, 46f, 14f, 2) + card(16f, 236f, 40f, 40f) + Bone(66f, 232f, 68f, 48f, 24f, 2) + card(144f, 236f, 40f, 40f)
        32 -> listOf(card(10f, 10f, 180f, 50f), Bone(25f, 74f, 150f, 150f, 75f), Bone(76f, 125f, 48f, 48f, 24f, 2),
            card(10f, 242f, 86f, 32f), card(104f, 242f, 86f, 32f))
        33 -> listOf(card(10f, 10f, 180f, 50f), card(10f, 68f, 180f, 36f)) + List(5) { card(16f + it * 34f, 114f, 32f, 166f) } +
            listOf(1, 2, 4).map { Bone(5f + it * 34f, 114f, 22f, 96f, 8f, 2) }
        34 -> listOf(card(10f, 66f, 180f, 224f), Bone(12f, 10f, 100f, 100f, 50f, 2), card(116f, 34f, 74f, 74f),
            Bone(22f, 122f, 90f, 14f), Bone(20f, 144f, 160f, 66f, 16f), Bone(20f, 220f, 160f, 30f, 15f), Bone(20f, 258f, 160f, 22f, 11f, 2))
        35 -> listOf(Bone(10f, 14f, 108f, 120f, 40f, 2), card(126f, 14f, 64f, 64f), card(126f, 86f, 64f, 48f),
            card(30f, 156f, 160f, 50f), Bone(10f, 148f, 66f, 66f, 33f, 2)) + icons(228f, 4, 16f, 46f, 30f) + card(30f, 270f, 140f, 24f)
        36 -> listOf(Bone(10f, 14f, 90f, 30f, 12f, 2), card(10f, 36f, 180f, 130f), card(18f, 48f, 164f, 34f), card(18f, 88f, 164f, 34f),
            card(10f, 176f, 60f, 44f), card(76f, 176f, 114f, 44f)) + icons(232f, 4) + bottom()
        37 -> listOf(card(10f, 20f, 180f, 90f), Bone(24f, 40f, 60f, 26f, 8f, 2), Bone(136f, 40f, 40f, 26f, 8f, 2),
            card(10f, 118f, 180f, 162f), Bone(22f, 130f, 156f, 60f, 16f)) + icons(202f, 4, 24f, 42f) + Bone(30f, 246f, 140f, 22f, 4f, 2)
        38 -> listOf(Bone(10f, 40f, 180f, 250f, 60f, 0), Bone(68f, 10f, 64f, 64f, 32f, 2), card(20f, 190f, 160f, 34f)) + icons(130f, 4, 24f, 42f) + bottom()
        39 -> listOf(card(10f, 40f, 180f, 74f), Bone(126f, 12f, 62f, 62f, 16f, 2), card(10f, 240f, 180f, 24f)) +
            List(4) { Bone(20f + it * 45f, 140f + it % 2 * 40f, 28f, 28f, 14f) } + bottom()
        40 -> listOf(Bone(35f, 45f, 130f, 130f, 65f, 0), Bone(70f, 80f, 60f, 60f, 30f, 2), card(10f, 220f, 180f, 36f)) + bottom()
        41 -> listOf(card(14f, 20f, 80f, 80f), card(108f, 26f, 72f, 72f), card(10f, 130f, 180f, 50f),
            Bone(70f, 124f, 62f, 62f, 31f, 2), card(10f, 220f, 180f, 36f)) + bottom()
        42 -> listOf(Bone(36f, 10f, 128f, 128f, 64f, 0), card(10f, 120f, 180f, 96f), Bone(78f, 108f, 44f, 44f, 22f, 2),
            card(10f, 226f, 180f, 36f)) + bottom()
        43 -> {
            fun tile(x: Float, y: Float, w: Float, h: Float, tone: Int = 2) = Bone(x, y, w, h, 0f, tone)
            fun quad(x: Float, y: Float) = List(4) { tile(x + it % 2 * 46f, y + it / 2 * 33f, 43f, 30f) }
            listOf(tile(10f, 26f, 180f, 62f), tile(10f, 91f, 180f, 62f), tile(10f, 156f, 89f, 63f),
                tile(10f, 222f, 180f, 62f), Bone(10f, 8f, 50f, 12f, 2f, 0)) + quad(101f, 156f)
        }
        else -> listOf(card(8f, 10f, 46f, 80f), card(8f, 96f, 46f, 66f), Bone(18f, 22f, 26f, 22f, 5f, 2), Bone(18f, 50f, 26f, 22f, 5f, 2),
            Bone(20f, 212f, 22f, 22f, 11f), Bone(20f, 240f, 22f, 22f, 11f), Bone(20f, 268f, 22f, 22f, 11f),
            card(62f, 10f, 130f, 26f), card(62f, 42f, 130f, 60f), Bone(70f, 52f, 40f, 40f, 9f), card(62f, 108f, 130f, 184f)) +
            List(5) { Bone(70f, 134f + it * 31f, 114f, 24f, 9f) }
    }
}

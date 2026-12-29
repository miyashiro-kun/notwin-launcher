package com.ian.notwin

import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import kotlin.math.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

val StartIcons = listOf(
    "Grid", "Portal", "Spark", "Chevron", "Target", "Loop", "Stack",
    "Segitiga", "Clover", "Diamond", "Hexagon", "Atom", "Denyut",
    "Equalizer", "Jelly", "Ubin hidup", "Komet", "Riak titik", "Bunga",
    "Radar", "Nova", "Gelombang", "Giroskop", "Heliks", "Pusaran"
)

object StartStyle {
    var selected by mutableIntStateOf(0)
    fun load(p: SharedPreferences) { selected = p.getInt("startIcon", 0) }
}

private fun path(d: String) = PathParser().parsePathString(d).toPath()

/** Semua konsep digambar pada bidang 100 x 100. */
@Composable
fun StartGlyph(style: Int, color: Color, modifier: Modifier) {
    // hanya ikon bergerak (11 ke atas) yang menjalankan animasi
    val phase = if (style > 10) rememberInfiniteTransition(label = "start")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "fase") else null
    Canvas(modifier) {
    scale(size.width / 100f, Offset.Zero) {
        fun line(d: String, w: Float) = drawPath(path(d), color, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
        fun dot(x: Float, y: Float, r: Float) = drawCircle(color, r, Offset(x, y))
        fun holed(d: String, x: Float, y: Float) {
            val p = path(d)
            p.addOval(androidx.compose.ui.geometry.Rect(Offset(x, y), 12f))
            p.fillType = PathFillType.EvenOdd
            drawPath(p, color)
            line(d, 8f)
        }
        val t = phase?.value ?: 0f
        val turn = t * 2f * PI.toFloat()
        val mid = Offset(50f, 50f)
        when (style) {
            11 -> { // Atom: tiga elektron mengelilingi inti
                dot(50f, 50f, 11f + sin(turn * 2) * 2f)
                repeat(3) { i ->
                    rotate(i * 60f, mid) {
                        drawOval(color, Offset(8f, 33f), Size(84f, 34f), style = Stroke(5f))
                        val a = turn * (if (i == 1) -1 else 1) + i * 2.1f
                        dot(50f + 42f * cos(a), 50f + 17f * sin(a), 7f)
                    }
                }
            }
            12 -> { // Denyut: cincin memancar dari pusat
                repeat(3) { i ->
                    val p = (t + i / 3f) % 1f
                    drawCircle(color.copy(alpha = 1f - p), 14f + p * 32f, mid, style = Stroke(8f * (1f - p) + 2f))
                }
                dot(50f, 50f, 13f + sin(turn * 2) * 3f)
            }
            13 -> repeat(4) { i -> // Equalizer
                val h = 24f + 52f * abs(sin(turn + i * .9f))
                drawRoundRect(color, Offset(14f + i * 20f, 50f - h / 2), Size(12f, h), CornerRadius(6f))
            }
            14 -> { // Jelly: gumpalan yang bergoyang
                val blob = Path()
                for (k in 0..60) {
                    val a = k / 60f * 2f * PI.toFloat()
                    val r = 34f + 6f * sin(3 * a + turn * 2) + 3f * cos(5 * a - turn)
                    val x = 50f + r * cos(a)
                    val y = 50f + r * sin(a)
                    if (k == 0) blob.moveTo(x, y) else blob.lineTo(x, y)
                }
                blob.close()
                drawPath(blob, color)
            }
            15 -> repeat(4) { i -> // Ubin hidup: empat kotak berputar bergantian
                val p = ((t * 2f - i * .12f) % 1f + 1f) % 1f
                val e = if (p < .6f) FastOutSlowInEasing.transform(p / .6f) else 1f
                val x = if (i == 1 || i == 2) 56f else 18f
                val y = if (i >= 2) 56f else 18f
                val k = 1f - .35f * sin(e * PI.toFloat())
                rotate(e * 90f, Offset(x + 13f, y + 13f)) {
                    drawRoundRect(color, Offset(x + 13f - 13f * k, y + 13f - 13f * k), Size(26f * k, 26f * k), CornerRadius(7f * k))
                }
            }
            16 -> { // Komet: kepala berputar mengelilingi inti, diikuti ekor yang mengecil
                repeat(10) { i ->
                    val a = turn - i * .34f
                    drawCircle(color.copy(alpha = 1f - i * .09f), 11f - i * .8f, Offset(50f + 34f * cos(a), 50f + 34f * sin(a)))
                }
                dot(50f, 50f, 12f + sin(turn * 2) * 2f)
            }
            17 -> repeat(9) { i -> // Riak titik: 3 x 3 titik berdenyut menyerong
                val col = i % 3
                val row = i / 3
                val w = (sin(turn - (col + row) * .9f) + 1f) / 2f
                drawCircle(color.copy(alpha = .45f + .55f * w), 6f + 7f * w, Offset(20f + col * 30f, 20f + row * 30f))
            }
            18 -> { // Bunga: enam kelopak mekar, menguncup, sambil berputar
                val open = (sin(turn) + 1f) / 2f
                rotate(t * 60f, mid) {
                    repeat(6) { i ->
                        rotate(i * 60f, mid) {
                            drawCircle(color.copy(alpha = .75f), 12f + 3f * open, Offset(50f, 34f - 8f * open))
                        }
                    }
                }
                dot(50f, 50f, 13f - 3f * open)
            }
            19 -> { // Radar: sapuan melingkar dengan jejak transparan
                drawCircle(color.copy(alpha = .3f), 38f, mid, style = Stroke(5f))
                drawCircle(color.copy(alpha = .18f), 22f, mid, style = Stroke(4f))
                drawArc(
                    color.copy(alpha = .32f),
                    startAngle = t * 360f - 85f,
                    sweepAngle = 85f,
                    useCenter = true,
                    topLeft = Offset(12f, 12f),
                    size = Size(76f, 76f)
                )
                drawLine(
                    color,
                    mid,
                    Offset(50f + 38f * cos(turn), 50f + 38f * sin(turn)),
                    strokeWidth = 6f,
                    cap = StrokeCap.Round
                )
                dot(50f, 50f, 7f)
            }
            20 -> { // Nova: bintang empat sudut berputar & berdenyut
                val s = .82f + .18f * sin(turn)
                rotate(t * 90f, mid) {
                    scale(s, mid) {
                        line("M50 10L61 39L90 50L61 61L50 90L39 61L10 50L39 39Z", 9f)
                    }
                }
                dot(50f, 50f, 10f + 3.5f * cos(turn * 2))
            }
            21 -> { // Gelombang: tiga garis sinus mengalir
                repeat(3) { row ->
                    val baseY = 30f + row * 20f
                    val wave = Path()
                    for (step in 0..24) {
                        val u = step / 24f
                        val x = 14f + u * 72f
                        val y = baseY + sin(u * 2f * PI.toFloat() + turn + row * 1.1f) * 6.5f
                        if (step == 0) wave.moveTo(x, y) else wave.lineTo(x, y)
                    }
                    drawPath(
                        wave,
                        color.copy(alpha = if (row == 1) 1f else .6f),
                        style = Stroke(7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
            22 -> { // Giroskop: bola 3D dengan dua cincin elips berputar
                drawCircle(color, 36f, mid, style = Stroke(6f))
                val rx = max(5f, abs(cos(turn)) * 36f)
                val ry = max(5f, abs(sin(turn)) * 36f)
                drawOval(color, Offset(50f - rx, 14f), Size(rx * 2f, 72f), style = Stroke(5f))
                drawOval(color, Offset(14f, 50f - ry), Size(72f, ry * 2f), style = Stroke(5f))
                dot(50f, 50f, 7f)
            }
            23 -> repeat(5) { i -> // Heliks: dua untai titik berosilasi berlawanan
                val x = 18f + i * 16f
                val dy = sin(turn + i * .75f) * 24f
                drawLine(
                    color.copy(alpha = .35f),
                    Offset(x, 50f - dy),
                    Offset(x, 50f + dy),
                    strokeWidth = 4f,
                    cap = StrokeCap.Round
                )
                dot(x, 50f + dy, 6.5f)
                drawCircle(color.copy(alpha = .65f), 6.5f, Offset(x, 50f - dy))
            }
            24 -> { // Pusaran: tiga busur berputar sambil membesar-mengecil
                val r = 28f + 6f * sin(turn)
                rotate(t * 360f, mid) {
                    repeat(3) { i ->
                        rotate(i * 120f, mid) {
                            drawArc(
                                color,
                                startAngle = 0f,
                                sweepAngle = 78f,
                                useCenter = false,
                                topLeft = Offset(50f - r, 50f - r),
                                size = Size(r * 2f, r * 2f),
                                style = Stroke(9f, cap = StrokeCap.Round)
                            )
                        }
                    }
                }
                dot(50f, 50f, 9f + 2.5f * cos(turn * 2))
            }
            1 -> { line("M20 88V46A30 30 0 0 1 80 46V88", 14f); dot(50f, 49f, 11f) }
            2 -> line("M50 10L61 39L90 50L61 61L50 90L39 61L10 50L39 39Z", 11f)
            3 -> { line("M15 55L50 20L85 55", 15f); dot(50f, 79f, 13f) }
            4 -> {
                drawArc(color, -68f, 316f, false, Offset(13f, 13f), Size(74f, 74f),
                    style = Stroke(13f, cap = StrokeCap.Round))
                dot(50f, 50f, 14f)
            }
            5 -> line("M30 52H66A18 18 0 1 0 48 34V70A18 18 0 1 1 30 52Z", 13f)
            6 -> { line("M46 22H84", 15f); line("M31 50H66", 15f); line("M16 78H51", 15f) }
            7 -> holed("M50 14L87 82H13Z", 50f, 60f)
            8 -> repeat(4) { rotate(it * 90f, Offset(50f, 50f)) { line("M50 50L29 46A17 17 0 1 1 46 29Z", 10f) } }
            9 -> holed("M50 13L87 50L50 87L13 50Z", 50f, 50f)
            10 -> { line("M50 10L85 30V70L50 90L15 70V30Z", 12f); dot(50f, 50f, 13f) }
            else -> listOf(18f to 18f, 57f to 18f, 18f to 57f, 57f to 57f).forEach { (x, y) ->
                drawRoundRect(color, Offset(x, y), Size(25f, 25f),
                    CornerRadius(7f))
            }
        }
    }
    }
}

@Composable
fun StartIconScreen(prefs: SharedPreferences, close: () -> Unit) {
    BackHandler(onBack = close)
    Surface(Modifier.fillMaxSize().themeBg(PageBg), color = if (Theme.gradient) Color.Transparent else PageBg,
        contentColor = MaterialTheme.colorScheme.onSurface) {
        Column(Modifier.safeDrawingPadding().padding(16.dp), Arrangement.spacedBy(12.dp)) {
            TopBar(close)
            PageTitle("Ikon Start", "Ikon tombol start menu di taskbar")
            // pratinjau taskbar
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Tile).padding(8.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(Purple), Alignment.Center) {
                    StartGlyph(StartStyle.selected, OnAccent, Modifier.size(30.dp))
                }
                Box(Modifier.width(108.dp).height(48.dp).clip(Round).background(Picked))
                repeat(3) { Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(Picked)) }
            }
            LazyVerticalGrid(GridCells.Adaptive(96.dp), Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(StartIcons.size) { i ->
                    PickCard(StartIcons[i], StartStyle.selected == i, Modifier, {
                        StartStyle.selected = i
                        prefs.edit().putInt("startIcon", i).apply()
                    }) { StartGlyph(i, Purple, Modifier.fillMaxSize(.62f).aspectRatio(1f)) }
                }
            }
        }
    }
}

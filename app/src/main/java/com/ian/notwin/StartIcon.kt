package com.ian.notwin

import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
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

val StartIcons = listOf("Grid", "Portal", "Spark", "Chevron", "Target", "Loop", "Stack", "Segitiga", "Clover", "Diamond", "Hexagon")

object StartStyle {
    var selected by mutableIntStateOf(0)
    fun load(p: SharedPreferences) { selected = p.getInt("startIcon", 0) }
}

private fun path(d: String) = PathParser().parsePathString(d).toPath()

/** Semua konsep digambar pada bidang 100 x 100. */
@Composable
fun StartGlyph(style: Int, color: Color, modifier: Modifier) = Canvas(modifier) {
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
        when (style) {
            1 -> { line("M20 88V46A30 30 0 0 1 80 46V88", 14f); dot(50f, 49f, 11f) }
            2 -> line("M50 10L61 39L90 50L61 61L50 90L39 61L10 50L39 39Z", 11f)
            3 -> { line("M15 55L50 20L85 55", 15f); dot(50f, 79f, 13f) }
            4 -> {
                drawArc(color, -68f, 316f, false, Offset(13f, 13f), androidx.compose.ui.geometry.Size(74f, 74f),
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
                drawRoundRect(color, Offset(x, y), androidx.compose.ui.geometry.Size(25f, 25f),
                    androidx.compose.ui.geometry.CornerRadius(7f))
            }
        }
    }
}

@Composable
fun StartIconScreen(prefs: SharedPreferences, close: () -> Unit) {
    BackHandler(onBack = close)
    Surface(Modifier.fillMaxSize(), color = PageBg) {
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

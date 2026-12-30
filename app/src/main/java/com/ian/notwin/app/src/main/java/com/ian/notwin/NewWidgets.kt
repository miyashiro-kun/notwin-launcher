package com.ian.notwin

import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import java.util.Calendar
import kotlin.math.*

private val Paper = Color.White
private val Night = Color(0xFF15131C)
private val Left = Paint.Align.LEFT
private val Right = Paint.Align.RIGHT

private fun DrawScope.ring(center: Float, r: Float, part: Float, color: Color, width: Float = 11f) {
    val at = Offset(center - r, center - r)
    val box = Size(r * 2, r * 2)
    drawArc(color.copy(alpha = .18f), 0f, 360f, false, at, box, style = Stroke(width))
    drawArc(color, -90f, 360f * part.coerceIn(0f, 1f), false, at, box, style = Stroke(width, cap = StrokeCap.Round))
}

/** Cuaca pada bidang 200 x 200: 0 tile Metro, 1 kompas, 2 cincin, 3 ramalan baris. */
fun DrawScope.newWeather(index: Int, w: Wx, accent: Color) {
    val soft = lerp(Paper, accent, .45f)
    when (index) {
        0 -> {
            val on = if (accent.luminance() > .45f) Night else Paper
            drawRect(Paper, size = Size(200f, 200f))
            block(0f, 0f, 200f, 118f, accent)
            block(0f, 122f, 98f, 78f, lerp(accent, Color.Black, .2f))
            block(102f, 122f, 98f, 78f, lerp(accent, Color.Black, .4f))
            say("${w.temp}°", 14f, 62f, 68f, on, Left, true)
            say(w.desc, 14f, 104f, 14f, on, Left, max = 172f)
            say("${w.rain}%", 12f, 152f, 28f, Paper, Left, true, 80f)
            say("hujan", 12f, 184f, 12f, Paper, Left)
            say(w.wind, 114f, 152f, 28f, Paper, Left, true, 80f)
            say("km/j angin", 114f, 184f, 12f, Paper, Left, max = 80f)
        }
        1 -> {
            drawRect(Night, size = Size(200f, 200f))
            val c = Offset(100f, 100f)
            drawCircle(soft.copy(alpha = .25f), 82f, c, style = Stroke(3f))
            val compass = listOf("U", "TL", "T", "TG", "S", "BD", "B", "BL")
            val from = compass.indexOf(w.dir)
            listOf("U", "T", "S", "B").forEachIndexed { i, n ->
                val a = (i * 90f - 90f) * PI.toFloat() / 180f
                say(n, 100f + 68f * cos(a), 100f + 68f * sin(a), 12f, soft, bold = true)
            }
            if (from >= 0) {
                val a = (from * 45f - 90f) * PI.toFloat() / 180f
                drawCircle(accent, 9f, c + Offset(cos(a), sin(a)) * 82f)
            }
            say(w.wind, 100f, 92f, 40f, Paper, bold = true, max = 90f)
            say("km/j", 100f, 122f, 12f, soft)
            say(w.city, 100f, 193f, 10f, Paper.copy(alpha = .7f))
        }
        2 -> {
            drawRect(Night, size = Size(200f, 200f))
            ring(100f, 86f, (w.humidity.toFloatOrNull() ?: 0f) / 100f, Color(0xFF4FB6F0))
            ring(100f, 70f, (w.rain.toFloatOrNull() ?: 0f) / 100f, soft)
            ring(100f, 54f, (w.uv.toFloatOrNull() ?: 0f) / 11f, Color(0xFFFFB020))
            say("${w.temp}°", 100f, 94f, 36f, Paper, bold = true, max = 86f)
            say("lembap · hujan · UV", 100f, 122f, 8f, Paper.copy(alpha = .65f), max = 86f)
        }
        else -> {
            drawRect(lerp(Paper, accent, .12f), size = Size(200f, 200f))
            say(w.city, 14f, 22f, 13f, Night, Left, true, 110f)
            say("${w.temp}°", 186f, 24f, 22f, Night, Right, true)
            if (w.temps.isEmpty()) say("Memuat data…", 100f, 110f, 13f, Night)
            val hour = Calendar.getInstance()[Calendar.HOUR_OF_DAY]
            val min = w.temps.minOrNull() ?: 0f
            val span = ((w.temps.maxOrNull() ?: 1f) - min).coerceAtLeast(1f)
            w.temps.take(5).forEachIndexed { i, t ->
                val y = 58f + i * 30f
                say(if (i == 0) "Kini" else "%02d".format((hour + i) % 24), 14f, y, 13f, Night.copy(alpha = .7f), Left)
                block(52f, y - 5, 40f + 70f * (t - min) / span, 10f, accent, 5f)
                say("${t.roundToInt()}°", 186f, y, 14f, Night, Right, true)
            }
        }
    }
}

/** Jam pada bidang 224 x 224: 0 Metro, 1 cincin, 2 biner, 3 angka raksasa. */
fun DrawScope.newClock(style: Int, now: Calendar, accent: Color) {
    val hour = now[Calendar.HOUR_OF_DAY]
    val minute = now[Calendar.MINUTE]
    val second = now[Calendar.SECOND]
    val soft = lerp(Paper, accent, .45f)
    val time = "%02d:%02d".format(hour, minute)
    when (style) {
        0 -> {
            val on = if (accent.luminance() > .45f) Night else Paper
            block(0f, 0f, 224f, 224f, Night)
            block(0f, 0f, 224f, 110f, accent)
            block(0f, 114f, 110f, 110f, lerp(accent, Color.Black, .2f))
            block(114f, 114f, 110f, 110f, lerp(accent, Color.Black, .4f))
            say(time, 112f, 55f, 62f, on, bold = true, max = 200f, clock = true)
            say(now.time.fmt("d"), 55f, 160f, 52f, Paper, bold = true)
            say(now.time.fmt("MMMM"), 55f, 202f, 14f, Paper, max = 96f)
            say(now.time.fmt("EEEE"), 169f, 160f, 24f, Paper, bold = true, max = 96f)
            say(now.time.fmt("yyyy"), 169f, 202f, 14f, Paper)
        }
        1 -> {
            block(0f, 0f, 224f, 224f, Night)
            ring(112f, 98f, (hour % 12 + minute / 60f) / 12f, accent)
            ring(112f, 80f, minute / 60f, soft)
            ring(112f, 62f, second / 60f, Color(0xFFFF7A66))
            say(time, 112f, 104f, 32f, Paper, bold = true, max = 96f, clock = true)
            say(now.time.fmt("EEE d"), 112f, 134f, 12f, soft)
        }
        2 -> {
            block(0f, 0f, 224f, 224f, Night)
            "%02d%02d%02d".format(hour, minute, second).forEachIndexed { col, ch ->
                val x = 32f + col * 30f + (col / 2) * 5f
                for (bit in 0..3) {
                    val lit = (ch.digitToInt() shr bit) and 1 == 1
                    drawCircle(if (lit) soft else Paper.copy(alpha = .1f), 11f, Offset(x, 138f - bit * 31f))
                }
                say(ch.toString(), x, 170f, 16f, Paper.copy(alpha = .7f), bold = true)
            }
            say(now.time.fmt("EEEE, d MMMM"), 112f, 202f, 14f, Paper, max = 196f)
        }
        else -> {
            block(0f, 0f, 224f, 224f, lerp(Paper, accent, .14f))
            say("%02d".format(hour), 14f, 62f, 112f, Night, Left, true, clock = true)
            say("%02d".format(minute), 14f, 162f, 112f, lerp(accent, Night, .25f), Left, true, clock = true)
            say(now.time.fmt("EEE"), 210f, 40f, 22f, Night, Right, true, 60f)
            say(now.time.fmt("d MMM"), 210f, 68f, 16f, Night, Right, max = 60f)
        }
    }
}

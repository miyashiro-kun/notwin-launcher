package com.ian.notwin

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.*

val ExtraWeatherNames = listOf("Langit hidup", "Termometer", "Grafik jam", "Saran hari ini", "Poster suhu", "Tile Metro", "Kompas angin", "Cincin cuaca", "Ramalan baris")
val ExtraClockStyles = listOf("Kalender sobek", "Jam kata", "Papan flip", "Busur hari", "Sebulan", "Metro tanggal", "Cincin waktu", "Jam biner", "Angka raksasa")

private val White = Color.White
private val Ink = Color(0xFF26232B)
private val Red = Color(0xFFD64B45)

/** Teks dengan titik tengah vertikal di [y]; diperkecil kalau lebih lebar dari [max]. */
fun DrawScope.say(
    value: String, x: Float, y: Float, size: Float, color: Color,
    align: Paint.Align = Paint.Align.CENTER, bold: Boolean = false, max: Float = 180f, clock: Boolean = false,
) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color.toArgb()
        textAlign = align
        typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        if (clock) ClockFont.applyTo(this, value)
        val wide = measureText(tr(value))
        if (wide > max) textSize = size * max / wide
    }
    drawContext.canvas.nativeCanvas.drawText(tr(value), x, y - (paint.ascent() + paint.descent()) / 2, paint)
}

fun DrawScope.block(x: Float, y: Float, w: Float, h: Float, color: Color, r: Float = 0f) =
    drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(r))

// ---------- cuaca, bidang 200 x 200 ----------

@androidx.compose.runtime.Composable
fun ExtraWeather(index: Int, w: Wx, modifier: Modifier) {
    val accent = Theme.accent
    Canvas(modifier.aspectRatio(1f).clip(RoundedCornerShape(22.dp))) {
        scale(size.width / 200f, Offset.Zero) {
            when (index) {
                0 -> sky(w)
                1 -> thermometer(w)
                2 -> hourChart(w, accent)
                3 -> advice(w)
                4 -> poster(w, accent)
                else -> newWeather(index - 5, w, accent)
            }
        }
    }
}

private fun DrawScope.sky(w: Wx) {
    val wet = w.code >= 51
    val colors = when {
        !w.day -> listOf(Color(0xFF101838), Color(0xFF35457A))
        wet -> listOf(Color(0xFF4A5A70), Color(0xFF8595A8))
        else -> listOf(Color(0xFF3D8FE0), Color(0xFFA8DCF5))
    }
    drawRect(Brush.verticalGradient(colors, 0f, 200f), size = Size(200f, 200f))
    if (!w.day) repeat(25) { drawCircle(White.copy(alpha = .7f), 1.2f, Offset(it * 67f % 200, it * 31f % 100)) }
    drawCircle(if (w.day) Color(0xFFFFD45C) else Color(0xFFE8ECFF), 27f, Offset(150f, 52f))
    if (!w.day) drawCircle(colors[0], 23f, Offset(161f, 44f))
    if (w.code >= 2) listOf(Offset(128f, 72f), Offset(150f, 62f), Offset(172f, 74f)).forEach {
        drawCircle(White.copy(alpha = .92f), 19f, it)
    }
    if (wet) repeat(7) {
        val x = 114f + it * 11f
        drawLine(White.copy(alpha = .8f), Offset(x, 98f + it % 2 * 9), Offset(x - 5, 112f + it % 2 * 9), 2.5f, StrokeCap.Round)
    }
    say(w.city, 16f, 24f, 14f, White, Paint.Align.LEFT, true, 90f)
    say("${w.temp}°", 14f, 130f, 62f, White, Paint.Align.LEFT, true)
    say(w.desc, 16f, 168f, 15f, White, Paint.Align.LEFT, true)
    say("↑${w.high}°  ↓${w.low}°", 16f, 186f, 12f, White.copy(alpha = .85f), Paint.Align.LEFT)
}

private fun DrawScope.thermometer(w: Wx) {
    drawRect(Color(0xFFFFF4EA), size = Size(200f, 200f))
    val now = w.temp.toFloatOrNull()
    val low = w.low.toFloatOrNull()
    val high = w.high.toFloatOrNull()
    val level = if (now != null && low != null && high != null && high > low) ((now - low) / (high - low)).coerceIn(0f, 1f) else .5f
    val hot = androidx.compose.ui.graphics.lerp(Color(0xFF3F8EE0), Color(0xFFE4572E), level)
    block(30f, 20f, 26f, 142f, Color(0xFFEEDFD2), 13f)
    drawCircle(Color(0xFFEEDFD2), 24f, Offset(43f, 165f))
    val top = 140f - 108f * level
    block(36f, top, 14f, 165f - top, hot, 7f)
    drawCircle(hot, 18f, Offset(43f, 165f))
    repeat(8) { drawLine(Ink.copy(alpha = .3f), Offset(61f, 32f + it * 15.4f), Offset(if (it % 7 == 0) 73f else 68f, 32f + it * 15.4f), 1.5f) }
    say("${w.high}°", 78f, 32f, 12f, Color(0xFFE4572E), Paint.Align.LEFT, true)
    say("${w.low}°", 78f, 140f, 12f, Color(0xFF3F8EE0), Paint.Align.LEFT, true)
    say("${w.temp}°", 186f, 72f, 52f, Ink, Paint.Align.RIGHT, true, 90f)
    say("terasa ${w.feels}°", 186f, 108f, 13f, Ink.copy(alpha = .7f), Paint.Align.RIGHT)
    say(w.desc, 186f, 164f, 13f, Ink, Paint.Align.RIGHT, true, 100f)
    say(w.city, 186f, 182f, 11f, Ink.copy(alpha = .6f), Paint.Align.RIGHT, max = 100f)
}

private fun DrawScope.hourChart(w: Wx, accent: Color) {
    val bg = lerp(Color(0xFF15131C), accent, .18f)
    val line = lerp(White, accent, .4f)
    drawRect(bg, size = Size(200f, 200f))
    say(w.city, 16f, 22f, 12f, White.copy(alpha = .7f), Paint.Align.LEFT, max = 100f)
    say("${w.temp}°", 16f, 52f, 36f, White, Paint.Align.LEFT, true)
    say("hujan ${w.rain}%", 184f, 52f, 13f, line, Paint.Align.RIGHT)
    if (w.temps.size < 2) { say("Memuat data…", 100f, 135f, 13f, White); return }
    val min = w.temps.min()
    val span = (w.temps.max() - min).coerceAtLeast(1f)
    val points = w.temps.mapIndexed { i, t -> Offset(18f + 164f * i / (w.temps.size - 1), 154f - 58f * (t - min) / span) }
    val path = Path().apply {
        moveTo(points[0].x, points[0].y)
        points.drop(1).forEach { lineTo(it.x, it.y) }
    }
    val area = Path().apply { addPath(path); lineTo(182f, 170f); lineTo(18f, 170f); close() }
    drawPath(area, Brush.verticalGradient(listOf(line.copy(alpha = .4f), Color.Transparent), 90f, 170f))
    drawPath(path, line, style = Stroke(3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    val now = Calendar.getInstance()[Calendar.HOUR_OF_DAY]
    for (i in points.indices step 4) {
        drawCircle(White, 4f, points[i])
        say("${w.temps[i].roundToInt()}°", points[i].x, points[i].y - 13, 11f, White, bold = true)
        say(if (i == 0) "Kini" else "%02d".format((now + i) % 24), points[i].x, 184f, 11f, White.copy(alpha = .65f))
    }
}

private fun DrawScope.advice(w: Wx) {
    val rain = w.rain.toIntOrNull() ?: 0
    val uv = w.uv.toIntOrNull() ?: 0
    val temp = w.temp.toIntOrNull()
    val kind = when {
        temp == null -> 3
        rain >= 50 || w.code >= 51 -> 0
        uv >= 6 && w.day -> 1
        temp >= 30 -> 2
        else -> 3
    }
    val bg = listOf(0xFFD8E6FF, 0xFFFFE7B8, 0xFFFFD9CC, 0xFFD9F0DC)[kind]
    drawRect(Color(bg), size = Size(200f, 200f))
    drawCircle(White.copy(alpha = .7f), 52f, Offset(100f, 70f))
    when (kind) {
        0 -> { // payung
            drawArc(Color(0xFF3563B8), 180f, 180f, true, Offset(62f, 34f), Size(76f, 70f))
            drawLine(Ink, Offset(100f, 69f), Offset(100f, 102f), 4f, StrokeCap.Round)
            drawArc(Ink, 0f, 180f, false, Offset(88f, 96f), Size(12f, 12f), style = Stroke(4f, cap = StrokeCap.Round))
        }
        1 -> { // kacamata hitam
            block(62f, 58f, 33f, 24f, Ink, 11f)
            block(105f, 58f, 33f, 24f, Ink, 11f)
            drawLine(Ink, Offset(92f, 63f), Offset(108f, 63f), 4f)
        }
        2 -> { // botol minum
            block(90f, 34f, 20f, 12f, Ink, 3f)
            block(82f, 46f, 36f, 62f, Color(0xFF4AA8E0), 12f)
            block(82f, 66f, 36f, 16f, White.copy(alpha = .6f))
        }
        else -> { // wajah senang
            drawCircle(Color(0xFFFFC93C), 34f, Offset(100f, 70f))
            drawCircle(Ink, 4f, Offset(88f, 62f))
            drawCircle(Ink, 4f, Offset(112f, 62f))
            drawArc(Ink, 20f, 140f, false, Offset(84f, 62f), Size(32f, 26f), style = Stroke(4f, cap = StrokeCap.Round))
        }
    }
    val title = if (temp == null) "Memuat cuaca" else listOf("Bawa payung", "Pakai pelindung", "Minum yang cukup", "Enak buat keluar")[kind]
    val note = listOf("Peluang hujan $rain%", "Indeks UV $uv", "Suhu ${w.temp}°", "${w.desc}, ${w.temp}°")[kind]
    say(title, 100f, 144f, 19f, Ink, bold = true)
    say(note, 100f, 167f, 13f, Ink.copy(alpha = .75f))
    say(w.city, 100f, 185f, 11f, Ink.copy(alpha = .55f))
}

private fun DrawScope.poster(w: Wx, accent: Color) {
    val paper = Color(0xFFF4EFE4)
    drawRect(paper, size = Size(200f, 200f))
    drawCircle(accent, 70f, Offset(158f, 46f))
    say(w.temp, 12f, 92f, 118f, Ink, Paint.Align.LEFT, true, 160f)
    say("°C", 186f, 46f, 30f, if (accent.luminance() > .45f) Ink else White, Paint.Align.RIGHT, true)
    block(14f, 148f, 172f, 3f, Ink)
    say(w.desc.uppercase(), 14f, 167f, 17f, Ink, Paint.Align.LEFT, true, 172f)
    say("${w.city} · angin ${w.wind} km/j · lembap ${w.humidity}%", 14f, 186f, 10f, Ink.copy(alpha = .7f), Paint.Align.LEFT, max = 172f)
}

// ---------- jam & tanggal, bidang 224 x 224 ----------

private val units = listOf("nol", "satu", "dua", "tiga", "empat", "lima", "enam", "tujuh", "delapan", "sembilan", "sepuluh", "sebelas")

private fun spell(n: Int): String = when {
    n < 12 -> units[n]
    n < 20 -> "${units[n - 10]} belas"
    else -> "${units[n / 10]} puluh" + if (n % 10 == 0) "" else " ${units[n % 10]}"
}

/** [style] mengikuti urutan [ExtraClockStyles]. */
fun DrawScope.extraClock(style: Int, now: Calendar, accent: Color) {
    fun fmt(pattern: String) = now.time.fmt(pattern)
    val hour = now[Calendar.HOUR_OF_DAY]
    val minute = now[Calendar.MINUTE]
    val onAccent = if (accent.luminance() > .45f) Ink else White
    fun all(color: Color) = block(0f, 0f, 224f, 224f, color)
    if (style >= 5) return newClock(style - 5, now, accent)
    when (style) {
        0 -> { // kalender sobek
            all(Color(0xFFFFFCF5))
            block(0f, 0f, 224f, 56f, Red)
            listOf(52f, 172f).forEach { block(it - 5, 8f, 10f, 22f, White, 5f) }
            say(fmt("MMMM yyyy").uppercase(), 112f, 41f, 17f, White, bold = true)
            say(fmt("d"), 112f, 111f, 94f, Ink, bold = true)
            say(fmt("EEEE"), 112f, 171f, 21f, Red, bold = true)
            say(fmt("HH:mm"), 112f, 200f, 17f, Ink.copy(alpha = .7f), clock = true)
        }
        1 -> { // jam ditulis dengan kata
            all(lerp(Color(0xFF17151D), accent, .15f))
            val h = spell(if (hour % 12 == 0) 12 else hour % 12)
            say("pukul", 20f, 36f, 18f, White.copy(alpha = .6f), Paint.Align.LEFT)
            say(h, 20f, 73f, 42f, White, Paint.Align.LEFT, true, 184f)
            say(if (minute == 0) "tepat" else "lewat", 20f, 110f, 18f, White.copy(alpha = .6f), Paint.Align.LEFT)
            if (minute != 0) say(spell(minute), 20f, 144f, 34f, lerp(White, accent, .5f), Paint.Align.LEFT, true, 184f)
            say(fmt("EEEE, d MMMM"), 20f, 197f, 14f, White.copy(alpha = .75f), Paint.Align.LEFT, max = 184f)
        }
        2 -> { // papan flip
            all(Color(0xFFDAD7D0))
            listOf(fmt("HH") to 14f, fmt("mm") to 116f).forEach { (digits, x) ->
                block(x, 40f, 94f, 112f, Color(0xFF232227), 14f)
                say(digits, x + 47, 96f, 66f, White, bold = true, max = 84f, clock = true)
                drawLine(Color(0xFFDAD7D0), Offset(x, 96f), Offset(x + 94, 96f), 2f)
                drawCircle(Color(0xFFDAD7D0), 4f, Offset(x, 96f))
                drawCircle(Color(0xFFDAD7D0), 4f, Offset(x + 94, 96f))
            }
            block(26f, 171f, 172f, 34f, accent, 17f)
            say(fmt("EEE, d MMM yyyy"), 112f, 188f, 15f, onAccent, bold = true, max = 154f)
        }
        3 -> { // posisi hari pada busur 24 jam
            val day = hour in 6..17
            all(if (day) Color(0xFFFFEBC4) else Color(0xFF1B2147))
            val ink = if (day) Ink else White
            val passed = (hour * 60 + minute) / 1440f
            val topLeft = Offset(24f, 30f)
            val box = Size(176f, 176f)
            drawArc(ink.copy(alpha = .15f), 180f, 180f, false, topLeft, box, style = Stroke(10f, cap = StrokeCap.Round))
            drawArc(accent, 180f, 180f * passed, false, topLeft, box, style = Stroke(10f, cap = StrokeCap.Round))
            val a = PI.toFloat() * (1f + passed)
            val at = Offset(112f + 88f * cos(a), 118f + 88f * sin(a))
            drawCircle(if (day) Color(0xFFF59E20) else Color(0xFFE8ECFF), 14f, at)
            say(fmt("HH:mm"), 112f, 108f, 44f, ink, bold = true, max = 140f, clock = true)
            say("${(passed * 100).toInt()}% hari berlalu", 112f, 143f, 12f, ink.copy(alpha = .7f))
            say(fmt("EEEE"), 112f, 176f, 22f, ink, bold = true)
            say(fmt("d MMMM yyyy"), 112f, 201f, 13f, ink.copy(alpha = .75f))
        }
        else -> { // satu bulan penuh, minggu dimulai Senin
            val bg = Tile
            val ink = if (Theme.dark) Color(0xFFE9E6EF) else Ink
            all(bg)
            say(fmt("MMMM"), 16f, 24f, 19f, accent, Paint.Align.LEFT, true, 110f)
            say(fmt("HH:mm"), 208f, 24f, 19f, ink, Paint.Align.RIGHT, true, clock = true)
            "SSRKJSM".forEachIndexed { i, c -> say(c.toString(), 22f + i * 30, 52f, 11f, ink.copy(alpha = .55f), bold = true) }
            val first = (now.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
            val lead = (first[Calendar.DAY_OF_WEEK] + 5) % 7
            val days = now.getActualMaximum(Calendar.DAY_OF_MONTH)
            val rows = (lead + days + 6) / 7
            val step = 148f / rows
            for (d in 1..days) {
                val cell = lead + d - 1
                val at = Offset(22f + cell % 7 * 30f, 66f + step * (cell / 7) + step / 2)
                val today = d == now[Calendar.DAY_OF_MONTH]
                if (today) drawCircle(accent, 12.5f, at)
                say(d.toString(), at.x, at.y, 12f, if (today) onAccent else if (cell % 7 == 6) Red else ink, bold = today)
            }
        }
    }
}

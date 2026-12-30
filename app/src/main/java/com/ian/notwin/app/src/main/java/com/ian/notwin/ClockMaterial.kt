package com.ian.notwin

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.*

/** Enam widget jam & tanggal Material 3; warnanya mengikuti aksen dan tema. */
val MaterialClockStyles = listOf("Kukis", "Tumpuk", "Orbit", "Kalender", "Gelombang", "Bento")

private fun DrawScope.text(
    value: String, x: Float, middle: Float, size: Float, color: Color,
    align: Paint.Align = Paint.Align.CENTER, family: String = "sans-serif-medium", clock: Boolean = false,
) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color.toArgb()
        textAlign = align
        typeface = Typeface.create(family, Typeface.NORMAL)
    }
    if (clock) ClockFont.applyTo(paint, value)
    drawContext.canvas.nativeCanvas.drawText(value, x, middle - (paint.ascent() + paint.descent()) / 2, paint)
}

private fun flower(c: Offset, r: Float, bumps: Int, depth: Float) = Path().apply {
    for (i in 0..240) {
        val a = i / 240f * 2 * PI.toFloat()
        val d = r * (1 - depth + depth * cos(bumps * a))
        val x = c.x + d * sin(a)
        val y = c.y - d * cos(a)
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private fun DrawScope.pill(x: Float, y: Float, w: Float, h: Float, r: Float, color: Color) =
    drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(r))

/** [style] 0..5 mengikuti urutan [MaterialClockStyles]; digambar pada bidang 224 x 224. */
fun DrawScope.materialClock(style: Int, now: Calendar) {
    val accent = Theme.accent
    val bg = TileBg
    val soft = TileFill
    val on = if (Theme.dark) Color(0xFFE9E6EF) else Color(0xFF1C1B20)
    val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(accent.toArgb(), it) }
    val third = Color.hsv((hsv[0] + 70f) % 360f, .55f, if (Theme.dark) .95f else .7f)
    fun fmt(pattern: String) = SimpleDateFormat(pattern, Locale("id")).format(now.time)
    val c = Offset(112f, 112f)
    val second = now[Calendar.SECOND]
    val minute = now[Calendar.MINUTE]
    val hourTurn = (now[Calendar.HOUR] + minute / 60f) / 12f
    fun at(turn: Float, r: Float) = c + Offset(sin(turn * 2 * PI.toFloat()), -cos(turn * 2 * PI.toFloat())) * r

    when (style) {
        0 -> { // Kukis: dial bergerigi dengan jarum tebal
            drawPath(flower(c, 111f, 12, .055f), soft)
            pill(78f, 150f, 68f, 30f, 15f, bg)
            text(fmt("EEE d"), 112f, 165f, 15f, on)
            drawLine(on, c, at(hourTurn, 48f), 20f, StrokeCap.Round)
            drawLine(accent, c, at(minute / 60f, 76f), 13f, StrokeCap.Round)
            drawCircle(third, 9f, at(second / 60f, 88f))
            drawCircle(bg, 5f, c)
        }
        1 -> { // Tumpuk: angka raksasa bertumpuk, tanggal di pil samping
            val ink = if (accent.luminance() > .45f) Color.Black else Color.White
            drawRect(accent, Offset.Zero, Size(224f, 224f))
            text(fmt("HH"), 82f, 64f, 112f, ink, family = "sans-serif-black", clock = true)
            text(fmt("mm"), 82f, 162f, 112f, lerp(ink, accent, .35f), family = "sans-serif-black", clock = true)
            pill(158f, 16f, 52f, 192f, 26f, soft)
            text(fmt("EEE").uppercase(), 184f, 52f, 16f, on)
            text(fmt("d"), 184f, 112f, 34f, on, family = "sans-serif-black")
            text(fmt("MMM").uppercase(), 184f, 172f, 16f, on)
        }
        2 -> { // Orbit: cincin jam, menit, detik
            drawRect(bg, Offset.Zero, Size(224f, 224f))
            listOf(
                Triple(96f, hourTurn, accent), Triple(75f, minute / 60f, third), Triple(58f, second / 60f, on),
            ).forEachIndexed { i, (r, turn, color) ->
                val w = listOf(15f, 13f, 5f)[i]
                val stroke = Stroke(w, cap = StrokeCap.Round)
                val corner = Offset(c.x - r, c.y - r)
                drawArc(soft, 0f, 360f, false, corner, Size(r * 2, r * 2), style = stroke)
                drawArc(color, -90f, 360f * turn, false, corner, Size(r * 2, r * 2), style = stroke)
            }
            text(fmt("HH:mm"), 112f, 104f, 33f, on, clock = true)
            text(fmt("EEE, d MMM"), 112f, 133f, 13f, accent)
        }
        3 -> { // Kalender: jam dan kalender satu bulan
            drawRect(bg, Offset.Zero, Size(224f, 224f))
            text(fmt("HH:mm"), 16f, 28f, 36f, accent, Paint.Align.LEFT, "sans-serif-black", clock = true)
            text(fmt("MMMM"), 208f, 28f, 17f, on, Paint.Align.RIGHT)
            fun column(i: Int) = 26f + i * 28.6f
            listOf("S", "S", "R", "K", "J", "S", "M").forEachIndexed { i, d -> text(d, column(i), 57f, 12f, accent) }
            val first = (now.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
            val offset = (first[Calendar.DAY_OF_WEEK] + 5) % 7 // Senin di kolom pertama
            val days = now.getActualMaximum(Calendar.DAY_OF_MONTH)
            val rowHeight = if (offset + days > 35) 24f else 28f
            for (day in 1..days) {
                val cell = offset + day - 1
                val x = column(cell % 7)
                val y = 80f + cell / 7 * rowHeight
                val today = day == now[Calendar.DAY_OF_MONTH]
                if (today) drawPath(flower(Offset(x, y), 14f, 8, .08f), accent)
                val ink = if (!today) on else if (accent.luminance() > .45f) Color.Black else Color.White
                text("$day", x, y, 13f, ink)
            }
        }
        4 -> { // Gelombang: progres hari berupa garis bergelombang
            drawRect(soft, Offset.Zero, Size(224f, 224f))
            text(fmt("EEEE"), 20f, 33f, 22f, accent, Paint.Align.LEFT, "sans-serif-black")
            text(fmt("HH:mm"), 112f, 91f, 72f, on, family = "sans-serif-light", clock = true)
            text(fmt("d MMMM yyyy"), 112f, 141f, 16f, on)
            val part = (now[Calendar.HOUR_OF_DAY] * 60 + minute) / 1440f
            val end = 20f + 184f * part
            val y = 176f
            val path = Path().apply {
                var x = 20f
                moveTo(x, y)
                while (x < end - 9f) {
                    x = minOf(x + 2f, end - 9f)
                    lineTo(x, y + 5f * sin((x / 26f + second / 8f) * 2 * PI.toFloat()))
                }
            }
            drawPath(path, accent, style = Stroke(7f, cap = StrokeCap.Round))
            if (end + 10f < 204f) drawLine(on.copy(alpha = .22f), Offset(end + 10f, y), Offset(204f, y), 7f, StrokeCap.Round)
            pill(end - 3.5f, y - 15f, 7f, 30f, 3.5f, accent)
            text("${(part * 100).toInt()}% hari ini", 112f, 204f, 12f, on.copy(alpha = .75f))
        }
        else -> { // Bento: jam, menit, dan tanggal dalam bentuk ekspresif
            val ink = if (accent.luminance() > .45f) Color.Black else Color.White
            drawRect(bg, Offset.Zero, Size(224f, 224f))
            drawPath(flower(Offset(62f, 66f), 56f, 8, .07f), accent)
            text(fmt("HH"), 62f, 66f, 48f, ink, family = "sans-serif-black", clock = true)
            pill(122f, 14f, 90f, 104f, 45f, third)
            text(fmt("mm"), 167f, 66f, 48f, if (Theme.dark) Color.Black else Color.White, family = "sans-serif-black", clock = true)
            pill(12f, 130f, 200f, 82f, 41f, soft)
            drawCircle(on, 31f, Offset(53f, 171f))
            text(fmt("d"), 53f, 171f, 30f, bg, family = "sans-serif-black")
            text(fmt("EEEE"), 95f, 160f, 23f, on, Paint.Align.LEFT)
            text(fmt("MMMM yyyy"), 95f, 186f, 13f, on, Paint.Align.LEFT)
        }
    }
}

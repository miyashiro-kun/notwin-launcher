package com.ian.notwin

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.util.Calendar
import kotlin.math.*

/** Delapan widget cuaca. Urutannya dipakai halaman detail dan pemilih widget. */
val WeatherTileNames = listOf("Curah hujan", "Angin", "Matahari", "Indeks UV", "Kualitas udara", "Jarak pandang", "Kelembapan", "Tekanan")

val TileBg get() = if (Theme.clay) lerp(Tile, Theme.accent, .14f) else if (Theme.neo) lerp(Tile, Theme.accent, .12f) else if (Theme.gradient) lerp(gradientMid(), Color.White, .14f) else if (Theme.glass) glassTint(.25f, .55f) else if (Theme.dark) lerp(Color(0xFF2A2833), Theme.accent, .1f) else lerp(Color.White, Theme.accent, .09f)
val TileFill get() = lerp(TileBg, Theme.accent, if (Theme.dark) .3f else .2f)

private val Squircle = androidx.compose.foundation.shape.RoundedCornerShape(28.dp)

/** Lingkaran bergerigi. */
private fun scallop(bumps: Int, depth: Float) = GenericShape { size, _ ->
    val r = size.minDimension / 2
    for (i in 0..360) {
        val a = i / 360f * 2 * PI.toFloat() - PI.toFloat() / 2
        val d = r * (1 - depth + depth * cos(bumps * (a + PI.toFloat() / 2)))
        val x = size.width / 2 + d * cos(a)
        val y = size.height / 2 + d * sin(a)
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private val UvShape = scallop(12, .045f)
private val VisibilityShape = scallop(16, .03f)

@Composable
fun WeatherTile(index: Int, w: Wx, modifier: Modifier) = when (index) {
    0 -> RainTile(w, modifier)
    1 -> WindTile(w, modifier)
    2 -> SunTile(w, modifier)
    3 -> UvTile(w, modifier)
    4 -> AirTile(w, modifier)
    5 -> VisibilityTile(w, modifier)
    6 -> HumidityTile(w, modifier)
    else -> PressureTile(w, modifier)
}

@Composable
private fun Frame(shape: Shape, modifier: Modifier, content: @Composable BoxScope.() -> Unit) =
    Square(170f, modifier) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Box(Modifier.fillMaxSize().slab(shape, TileBg), content = content)
        }
    }

@Composable
private fun Label(text: String, size: Int = 13, modifier: Modifier = Modifier) =
    Text(text, modifier, fontSize = size.sp, lineHeight = (size + 4).sp, maxLines = 2)

@Composable
private fun Head(icon: ImageVector, title: String, modifier: Modifier = Modifier) =
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(18.dp))
        Text(title, Modifier.padding(start = 5.dp), fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }

@Composable
private fun Value(text: String, unit: String = "", size: Int = 46) = Row {
    Text(text, Modifier.alignByBaseline(), fontSize = size.sp, lineHeight = (size + 6).sp)
    if (unit.isNotEmpty()) Text(unit, Modifier.alignByBaseline().padding(start = 4.dp), fontSize = 19.sp)
}

/** Judul dan angka di tengah, untuk widget bulat. */
@Composable
private fun BoxScope.Middle(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, content = content)

@Composable
private fun RainTile(w: Wx, modifier: Modifier) = Frame(Squircle, modifier) {
    Head(Ic.Rain, "Curah hujan", Modifier.padding(16.dp))
    Column(Modifier.align(Alignment.CenterStart).padding(start = 16.dp)) { Value(w.rainSum, "mm") }
    Label("Total hujan\nhari ini", 13, Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 14.dp))
    Sprite(6, w.copy(code = 61), Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 10.dp).size(46.dp))
}

@Composable
private fun WindTile(w: Wx, modifier: Modifier) = Frame(CircleShape, modifier) {
    val fill = TileFill
    // ujung segitiga menunjuk ke arah angin bertiup
    val from = listOf("U", "TL", "T", "TG", "S", "BD", "B", "BL").indexOf(w.dir).coerceAtLeast(0) * 45f
    Canvas(Modifier.matchParentSize()) {
        val r = size.width * .34f
        val p = Path().apply {
            moveTo(center.x, center.y - r * 1.05f)
            lineTo(center.x + r * .87f, center.y + r * .5f)
            lineTo(center.x - r * .87f, center.y + r * .5f)
            close()
        }
        rotate(from + 180f) {
            drawPath(p, fill)
            drawPath(p, fill, style = Stroke(size.width * .17f, join = StrokeJoin.Round))
        }
    }
    Middle {
        Head(Ic.Wind, "Angin")
        Value(w.wind, "km/j")
        Label(if (w.dir.isEmpty()) "Arah belum ada" else "Dari ${w.dir}", 14)
    }
}

@Composable
private fun SunTile(w: Wx, modifier: Modifier) = Frame(Squircle, modifier) {
    fun minutes(t: String) = t.split(":").let { (it[0].toIntOrNull() ?: 0) * 60 + (it.getOrNull(1)?.toIntOrNull() ?: 0) }
    val now = Calendar.getInstance().let { it[Calendar.HOUR_OF_DAY] * 60 + it[Calendar.MINUTE] }
    val rise = minutes(w.sunrise)
    val t = ((now - rise) / (minutes(w.sunset) - rise).coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val fill = TileFill
    val accent = Theme.accent
    val hillColor = lerp(TileBg, MaterialTheme.colorScheme.onSurface, .75f)
    Canvas(Modifier.matchParentSize()) {
        val base = size.height * .57f
        val top = size.height * .36f
        fun x(k: Float) = size.width * (.12f + .76f * k)
        val hill = Path().apply {
            moveTo(x(0f), base)
            cubicTo(x(.25f), base, x(.3f), top, x(.5f), top)
            cubicTo(x(.7f), top, x(.75f), base, x(1f), base)
            close()
        }
        drawRect(fill, Offset(0f, base), Size(size.width, size.height - base))
        drawPath(hill, hillColor)
        drawLine(accent, Offset(0f, base), Offset(size.width, base), 2.dp.toPx())
        // posisi matahari mengikuti kurva bukit
        val sun = Offset(x(t), base - (base - top) * (1 - cos(t * 2 * PI.toFloat())) / 2)
        drawCircle(TileBg.copy(alpha = 1f), 10.dp.toPx(), sun)
        drawCircle(Color(0xFFFFB020), 8.dp.toPx(), sun)
    }
    Head(Ic.Sunset, "Matahari", Modifier.padding(16.dp))
    Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp), Arrangement.spacedBy(3.dp)) {
        listOf(Ic.Sun to w.sunrise, Ic.Sunset to w.sunset).forEach { (icon, time) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, Modifier.size(18.dp))
                Label(time, 17, Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun UvTile(w: Wx, modifier: Modifier) = Frame(UvShape, modifier) {
    val uv = w.uv.toIntOrNull()
    val level = when { uv == null -> -1; uv <= 2 -> 0; uv <= 5 -> 1; uv <= 7 -> 2; uv <= 10 -> 3; else -> 4 }
    Canvas(Modifier.matchParentSize()) {
        listOf(0xFF6DD58C, 0xFFE5C100, 0xFFF2892E, 0xFFE5484D, 0xFF9B5DE5).forEachIndexed { i, c ->
            val a = (150f - i * 30f) * PI.toFloat() / 180
            drawCircle(Color(c).copy(alpha = if (i == level) 1f else .25f), (if (i == level) 9 else 6).dp.toPx(),
                center + Offset(cos(a), sin(a)) * (size.width * .36f))
        }
    }
    Column(Modifier.align(Alignment.TopCenter).padding(top = 29.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Head(Ic.Sun, "Indeks UV")
        Value(w.uv)
        Label(listOf("Rendah", "Sedang", "Tinggi", "Sangat tinggi", "Ekstrem").getOrElse(level) { "--" })
    }
}

@Composable
private fun AirTile(w: Wx, modifier: Modifier) = Frame(Squircle, modifier) {
    val q = w.aqi
    val bg = TileBg
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Head(Ic.Air, "Kualitas udara")
        Spacer(Modifier.weight(1f))
        Box(Modifier.align(Alignment.End)) { Value(q?.toString() ?: "--") }
        Canvas(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(18.dp)) {
            val colors = listOf(0xFF00E400, 0xFFFFE600, 0xFFFF7E00, 0xFFFF0000, 0xFF8F3F97, 0xFF7E0023).map { Color(it) }
            val part = size.width / colors.size
            val h = 6.dp.toPx()
            val y = size.height / 2
            drawCircle(colors.first(), h / 2, Offset(h / 2, y))
            drawCircle(colors.last(), h / 2, Offset(size.width - h / 2, y))
            colors.forEachIndexed { i, c ->
                val from = if (i == 0) h / 2 else i * part
                val to = if (i == colors.lastIndex) size.width - h / 2 else (i + 1) * part
                drawRect(c, Offset(from, y - h / 2), Size(to - from, h))
            }
            if (q != null) {
                val band = if (q <= 200) q / 50f else if (q <= 300) 4 + (q - 200) / 100f else 5 + (q - 300) / 200f
                val at = Offset((band * part).coerceIn(9.dp.toPx(), size.width - 9.dp.toPx()), y)
                drawCircle(bg, 9.dp.toPx(), at)
                drawCircle(colors[band.toInt().coerceIn(0, colors.lastIndex)], 7.dp.toPx(), at)
            }
        }
        Label(
            if (q == null) "Belum ada data" else if (q <= 50) "Udara baik" else if (q <= 100) "Udara sedang" else "Udara tidak sehat",
            14, Modifier.align(Alignment.End),
        )
    }
}

@Composable
private fun VisibilityTile(w: Wx, modifier: Modifier) = Frame(CircleShape, modifier) {
    Box(Modifier.align(Alignment.Center).fillMaxSize(.86f).clip(VisibilityShape).background(TileFill))
    Middle {
        Head(Ic.Eye, "Jarak pandang")
        Value(w.visibility, "km")
    }
}

@Composable
private fun HumidityTile(w: Wx, modifier: Modifier) = Frame(Squircle, modifier) {
    val fill = TileFill
    Canvas(Modifier.matchParentSize()) {
        val top = size.height * (1 - (w.humidity.toIntOrNull() ?: 0) / 100f).coerceIn(.24f, .8f)
        val water = Path().apply {
            moveTo(0f, size.height)
            for (i in 0..60) lineTo(size.width * i / 60, top + sin(i / 60f * 8 * PI.toFloat()) * 3.dp.toPx())
            lineTo(size.width, size.height)
            close()
        }
        drawPath(water, fill)
    }
    Head(Ic.Humidity, "Kelembapan", Modifier.padding(16.dp))
    Column(Modifier.align(Alignment.CenterStart).padding(start = 16.dp, top = 12.dp)) { Value("${w.humidity}%") }
    Row(Modifier.align(Alignment.BottomStart).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        val on = MaterialTheme.colorScheme.onSurface
        Box(Modifier.size(34.dp).slab(CircleShape, lerp(TileBg, on, .8f)), Alignment.Center) {
            Text("${w.dew}°", color = TileBg.copy(alpha = 1f), fontSize = 14.sp, lineHeight = 18.sp)
        }
        Label("Titik embun", 13, Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun PressureTile(w: Wx, modifier: Modifier) = Frame(CircleShape, modifier) {
    val track = TileFill
    val accent = Theme.accent
    Canvas(Modifier.matchParentSize().padding(11.dp)) {
        val s = Stroke(9.dp.toPx(), cap = StrokeCap.Round)
        val part = (((w.pressure.toIntOrNull() ?: 970) - 970) / 80f).coerceIn(0f, 1f)
        drawArc(track, 135f, 270f, false, style = s)
        drawArc(accent, 135f, 270f * part, false, style = s)
    }
    Middle {
        Head(Ic.Pressure, "Tekanan")
        Value(w.pressure, size = 40)
        Label("hPa", 15)
    }
}

package com.ian.notwin

import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.util.Calendar
import kotlin.math.*

/** Bentuk bergerigi ala Material 3 Expressive. */
private fun scallop(bumps: Int, depth: Float) = GenericShape { size, _ ->
    val r = size.minDimension / 2
    for (i in 0..180) {
        val a = i / 180f * 2 * PI.toFloat() - PI.toFloat() / 2
        val d = r * (1 - depth + depth * cos(bumps * (a + PI.toFloat() / 2)))
        val x = size.width / 2 + d * cos(a)
        val y = size.height / 2 + d * sin(a)
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

@Composable
private fun BigValue(text: String, unit: String = "", size: Int = 46) = Row(verticalAlignment = Alignment.Bottom) {
    Text(text, fontSize = size.sp, lineHeight = (size + 4).sp)
    if (unit.isNotEmpty()) Text(unit, Modifier.padding(start = 3.dp, bottom = 6.dp), fontSize = 17.sp)
}

@Composable
private fun Head(title: String, modifier: Modifier = Modifier) =
    Text(title, modifier, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)

@Composable
private fun Card3(shape: Shape, modifier: Modifier, content: @Composable BoxScope.() -> Unit) =
    Square(170f, modifier) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Box(Modifier.fillMaxSize().clip(shape).background(Tile), content = content)
        }
    }

/** Widget gaya Material 3 untuk start menu. */
@Composable
fun MaterialWeather(w: Wx, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    CompositionLocalProvider(LocalContentColor provides c.onPrimaryContainer) {
        Box(modifier.clip(scallop(12, .045f)).background(c.primaryContainer), Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(w.city, fontSize = 13.sp, maxLines = 1)
                Sprite(6, w, Modifier.size(56.dp))
                Text("${w.temp}°", fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.Medium)
                Text(w.desc, fontSize = 12.sp, maxLines = 1)
                Text("T ${w.high}°  R ${w.low}°", fontSize = 11.sp)
            }
        }
    }
}

@Composable
fun WeatherDetailScreen(prefs: SharedPreferences, close: () -> Unit) {
    val w = rememberWx(prefs, 0)
    val fill = MaterialTheme.colorScheme.primaryContainer
    val accent = Theme.accent
    val round = Big
    BackHandler(onBack = close)
    Surface(Modifier.fillMaxSize(), color = PageBg) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
            TopBar(close)
            PageTitle(w.city, "${w.temp}°, ${w.desc.lowercase()}")
            @Composable
            fun Pair2(a: @Composable (Modifier) -> Unit, b: @Composable (Modifier) -> Unit) =
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { a(Modifier.weight(1f)); b(Modifier.weight(1f)) }

            Pair2({ m ->
                Card3(round, m) {
                    Column(Modifier.fillMaxSize().padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Head("Curah hujan", Modifier.weight(1f))
                            Sprite(6, w.copy(code = 61), Modifier.size(36.dp))
                        }
                        Spacer(Modifier.weight(1f))
                        BigValue(w.rainSum, "mm")
                        Text("Total hari ini\nPeluang ${w.rain}%", fontSize = 12.sp)
                    }
                }
            }, { m ->
                Card3(CircleShape, m) {
                    Canvas(Modifier.matchParentSize()) {
                        val s = size.width
                        val p = Path().apply { moveTo(s * .72f, s * .25f); lineTo(s * .22f, s * .43f); lineTo(s * .54f, s * .76f); close() }
                        drawPath(p, fill)
                        drawPath(p, fill, style = Stroke(s * .18f, join = StrokeJoin.Round))
                    }
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Head("Angin")
                        BigValue(w.wind, "km/j", 42)
                        Text("Dari ${w.dir}", fontSize = 13.sp)
                    }
                }
            })
            Pair2({ m ->
                Card3(round, m) {
                    fun minutes(t: String) = t.split(":").let { (it[0].toIntOrNull() ?: 0) * 60 + (it.getOrNull(1)?.toIntOrNull() ?: 0) }
                    val now = Calendar.getInstance().let { it[Calendar.HOUR_OF_DAY] * 60 + it[Calendar.MINUTE] }
                    val rise = minutes(w.sunrise)
                    val t = ((now - rise) / (minutes(w.sunset) - rise).coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                    Canvas(Modifier.matchParentSize()) {
                        val base = size.height * .6f
                        val top = size.height * .28f
                        val hill = Path().apply {
                            moveTo(0f, base)
                            cubicTo(size.width * .3f, base, size.width * .3f, top, size.width / 2, top)
                            cubicTo(size.width * .7f, top, size.width * .7f, base, size.width, base)
                            close()
                        }
                        drawPath(hill, fill)
                        drawLine(accent, Offset(0f, base), Offset(size.width, base), 2.dp.toPx())
                        drawCircle(Color(0xFFFFB020), 8.dp.toPx(), Offset(size.width * t, base - (base - top) * sin(t * PI.toFloat())))
                    }
                    Head("Matahari", Modifier.padding(16.dp))
                    Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp)) {
                        Text("☀ Terbit ${w.sunrise}", fontSize = 14.sp)
                        Text("☾ Terbenam ${w.sunset}", fontSize = 14.sp)
                    }
                }
            }, { m ->
                Card3(scallop(12, .05f), m) {
                    val uv = w.uv.toIntOrNull() ?: 0
                    val level = if (uv <= 2) 0 else if (uv <= 5) 1 else if (uv <= 7) 2 else if (uv <= 10) 3 else 4
                    Canvas(Modifier.matchParentSize()) {
                        listOf(0xFF6DD58C, 0xFFE5C100, 0xFFF2892E, 0xFFE5484D, 0xFF9B5DE5).forEachIndexed { i, c ->
                            val a = (150f - i * 30f) * PI.toFloat() / 180
                            drawCircle(Color(c).copy(alpha = if (i == level) 1f else .25f), (if (i == level) 8 else 6).dp.toPx(),
                                center + Offset(cos(a), sin(a)) * (size.width * .34f))
                        }
                    }
                    Column(Modifier.align(Alignment.Center).padding(bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Head("Indeks UV")
                        BigValue(w.uv)
                        Text(listOf("Rendah", "Sedang", "Tinggi", "Sangat tinggi", "Ekstrem")[level], fontSize = 13.sp)
                    }
                }
            })
            Pair2({ m ->
                Card3(round, m) {
                    val q = w.aqi
                    Column(Modifier.fillMaxSize().padding(16.dp)) {
                        Head("Kualitas udara")
                        Spacer(Modifier.weight(1f))
                        Box(Modifier.align(Alignment.End)) { BigValue(q?.toString() ?: "--") }
                        Canvas(Modifier.fillMaxWidth().height(20.dp)) {
                            val colors = listOf(0xFF00E400, 0xFFFFFF00, 0xFFFF7E00, 0xFFFF0000, 0xFF8F3F97, 0xFF7E0023)
                            val part = size.width / colors.size
                            colors.forEachIndexed { i, c -> drawRect(Color(c), Offset(i * part, size.height / 2 - 3.dp.toPx()), Size(part, 6.dp.toPx())) }
                            if (q != null) {
                                val band = if (q <= 200) q / 50f else if (q <= 300) 4 + (q - 200) / 100f else 5 + (q - 300) / 200f
                                drawCircle(Color.White, 7.dp.toPx(), Offset((band * part).coerceIn(0f, size.width), size.height / 2), style = Stroke(3.dp.toPx()))
                            }
                        }
                        Text(if (q == null) "Belum ada data" else if (q <= 50) "Udara baik" else if (q <= 100) "Udara sedang" else "Udara tidak sehat", fontSize = 12.sp)
                    }
                }
            }, { m ->
                Card3(CircleShape, m) {
                    Box(Modifier.align(Alignment.Center).fillMaxSize(.82f).clip(scallop(18, .03f)).background(fill))
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Head("Jarak pandang")
                        BigValue(w.visibility, "km")
                    }
                }
            })
            Pair2({ m ->
                Card3(round, m) {
                    Canvas(Modifier.matchParentSize()) {
                        val top = size.height * (1 - (w.humidity.toIntOrNull() ?: 0) / 100f).coerceIn(.2f, .9f)
                        val water = Path().apply {
                            moveTo(0f, size.height)
                            for (i in 0..60) lineTo(size.width * i / 60, top + sin(i / 60f * 8 * PI.toFloat()) * 4.dp.toPx())
                            lineTo(size.width, size.height)
                            close()
                        }
                        drawPath(water, fill)
                    }
                    Column(Modifier.fillMaxSize().padding(16.dp)) {
                        Head("Kelembapan")
                        Spacer(Modifier.weight(1f))
                        BigValue("${w.humidity}%")
                        Text("Titik embun ${w.dew}°", fontSize = 13.sp)
                    }
                }
            }, { m ->
                Card3(CircleShape, m) {
                    val track = MaterialTheme.colorScheme.surfaceVariant
                    Canvas(Modifier.matchParentSize().padding(10.dp)) {
                        val s = Stroke(9.dp.toPx(), cap = StrokeCap.Round)
                        val part = (((w.pressure.toIntOrNull() ?: 970) - 970) / 80f).coerceIn(0f, 1f)
                        drawArc(track, 135f, 270f, false, style = s)
                        drawArc(accent, 135f, 270f * part, false, style = s)
                    }
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Head("Tekanan")
                        BigValue(w.pressure, size = 38)
                        Text("hPa", fontSize = 13.sp)
                    }
                }
            })
        }
    }
}

package com.ian.notwin

import android.content.Context
import android.content.SharedPreferences
import android.location.Geocoder
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import org.json.JSONObject
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.*

private val CardStyles = listOf("Klasik", "Peach", "Aurora", "Krem", "Radar", "Pelangi")
val WeatherStyles = CardStyles + WeatherTileNames + ExtraWeatherNames

/** Set ikon cuaca: spritesheet 4 x 2. Set baru cukup ditambahkan di akhir daftar ini. */
private val WeatherIconSets = listOf(
    "Datar" to R.drawable.wx_0, "Polos" to R.drawable.wx_1, "Angin" to R.drawable.wx_2,
    "Kartun" to R.drawable.wx_3, "Krayon" to R.drawable.wx_4, "Glitch" to R.drawable.wx_5,
    "Bulat" to R.drawable.wx_6, "Neon" to R.drawable.wx_7, "3D" to R.drawable.wx_8,
)

object WeatherStyle {
    var selected by mutableIntStateOf(0)
    /** -1 = bawaan, tiap widget memakai set ikonnya sendiri. */
    var icons by mutableIntStateOf(-1)
    fun load(p: SharedPreferences) {
        selected = p.getInt("weatherStyle", 0).coerceIn(WeatherStyles.indices)
        icons = p.getInt("weatherIcons", -1).coerceIn(-1, WeatherIconSets.lastIndex)
    }
}

/** null / "--" berarti data belum ada. */
data class Wx(
    val city: String = "Lokasi", val temp: String = "--", val feels: String = "--", val code: Int = 2, val day: Boolean = true,
    val wind: String = "--", val dir: String = "", val humidity: String = "--", val pressure: String = "--",
    val high: String = "--", val low: String = "--", val uv: String = "--", val rain: String = "--",
    val aqi: Int? = null, val hours: List<String> = emptyList(), val temps: List<Float> = emptyList(),
    val rainSum: String = "--", val sunrise: String = "--:--", val sunset: String = "--:--",
    val visibility: String = "--", val dew: String = "--",
    /** Kode cuaca dan siang/malam per jam, sejajar dengan [temps]. */
    val codes: List<Int> = emptyList(), val days: List<Boolean> = emptyList(),
) {
    val desc get() = when (code) {
        0 -> "Cerah"; 1, 2 -> "Cerah berawan"; 3 -> "Mendung"; 45, 48 -> "Berkabut"
        in 51..57 -> "Gerimis"; in 61..67 -> "Hujan"; in 80..82 -> "Hujan lokal"
        in 95..99 -> "Badai petir"; in 71..77, 85, 86 -> "Salju"; else -> "Hujan"
    }
    /** Urutan sel di spritesheet wx_*.png (4 x 2). */
    val sprite get() = when {
        code in 95..99 -> 4
        code in 71..77 || code == 85 || code == 86 -> 5
        code >= 51 -> 3
        !day -> if (code <= 1) 6 else 7
        code == 0 -> 0
        code <= 2 -> 1
        else -> 2
    }
}

private fun fetchWx(c: Context, lat: String, lon: String): Wx? = runCatching {
    val at = "latitude=$lat&longitude=$lon"
    val j = JSONObject(URL("https://api.open-meteo.com/v1/forecast?$at&timezone=auto&forecast_days=2" +
        "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,is_day,wind_speed_10m,wind_direction_10m,pressure_msl,visibility,dew_point_2m" +
        "&hourly=temperature_2m,precipitation_probability,weather_code,is_day" +
        "&daily=temperature_2m_max,temperature_2m_min,uv_index_max,sunrise,sunset,precipitation_sum").readText())
    val cur = j.getJSONObject("current")
    val hourly = j.getJSONObject("hourly")
    val daily = j.getJSONObject("daily")
    val now = cur.getString("time").substring(11, 13).toInt()
    fun n(o: JSONObject, k: String) = o.getDouble(k).roundToInt().toString()
    fun day(k: String) = daily.getJSONArray(k).getDouble(0).roundToInt().toString()
    @Suppress("DEPRECATION")
    val city = runCatching {
        Geocoder(c).getFromLocation(lat.toDouble(), lon.toDouble(), 1)?.firstOrNull()?.let { it.locality ?: it.subAdminArea }
    }.getOrNull() ?: "Lokasi"
    val aqi = runCatching {
        JSONObject(URL("https://air-quality-api.open-meteo.com/v1/air-quality?$at&current=us_aqi").readText())
            .getJSONObject("current").getInt("us_aqi")
    }.getOrNull()
    Wx(
        city, n(cur, "temperature_2m"), n(cur, "apparent_temperature"), cur.getInt("weather_code"), cur.getInt("is_day") == 1,
        n(cur, "wind_speed_10m"), listOf("U", "TL", "T", "TG", "S", "BD", "B", "BL")[(cur.getDouble("wind_direction_10m") / 45).roundToInt() % 8],
        n(cur, "relative_humidity_2m"), n(cur, "pressure_msl"),
        day("temperature_2m_max"), day("temperature_2m_min"), day("uv_index_max"),
        hourly.getJSONArray("precipitation_probability").optInt(now).toString(), aqi,
        List(3) { "%02d:00".format((now + it * 3) % 24) },
        List(9) { hourly.getJSONArray("temperature_2m").getDouble(now + it).toFloat() },
        rainSum = "%.1f".format(daily.getJSONArray("precipitation_sum").optDouble(0, 0.0)),
        sunrise = daily.getJSONArray("sunrise").getString(0).substring(11, 16),
        sunset = daily.getJSONArray("sunset").getString(0).substring(11, 16),
        visibility = (cur.optDouble("visibility", 0.0) / 1000).roundToInt().toString(),
        dew = n(cur, "dew_point_2m"),
        codes = List(9) { hourly.getJSONArray("weather_code").optInt(now + it) },
        days = List(9) { hourly.getJSONArray("is_day").optInt(now + it, 1) == 1 },
    )
}.getOrNull()

@Composable
fun rememberWx(prefs: SharedPreferences, version: Int): Wx {
    val ctx = LocalContext.current
    val data by produceState(Wx(), version) {
        io { fetchWx(ctx, prefs.getString("lat", "-7.09")!!, prefs.getString("lon", "110.92")!!) }?.let { value = it }
    }
    return data
}

@Composable
private fun T(text: String, size: Int, color: Color, modifier: Modifier = Modifier, bold: Boolean = false, font: FontFamily? = null) =
    Text(text, modifier, color, size.sp, fontWeight = if (bold) FontWeight.Bold else null, fontFamily = font,
        lineHeight = (size * 1.2f).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)

private val spriteSheets = HashMap<Int, ImageBitmap>()

/** [style] adalah set bawaan widget pemanggil; diganti oleh [set] kalau pengguna memilih satu set. */
@Composable
fun Sprite(style: Int, w: Wx, modifier: Modifier, set: Int = WeatherStyle.icons) {
    val res = LocalContext.current.resources
    val id = WeatherIconSets[if (set >= 0) set else style].second
    // PNG cukup didekode sekali selama proses hidup
    val sheet = spriteSheets.getOrPut(id) { ImageBitmap.imageResource(res, id) }
    val cell = IntSize(sheet.width / 4, sheet.height / 2)
    val at = IntOffset(w.sprite % 4 * cell.width, w.sprite / 4 * cell.height)
    Image(remember(sheet, at) { BitmapPainter(sheet, at, cell) }, w.desc, modifier.aspectRatio(1f))
}

@Composable
private fun Chip(text: String, ink: Color, modifier: Modifier = Modifier) =
    Box(modifier.clip(Round).background(Color.White.copy(alpha = .55f)).border(1.dp, ink.copy(alpha = .1f), Round).padding(horizontal = 6.dp, vertical = 2.dp)) {
        T(text, 9, ink)
    }

@Composable
fun WeatherCard(style: Int, w: Wx, modifier: Modifier) {
    val extra = style - CardStyles.size - WeatherTileNames.size
    if (extra >= 0) return ExtraWeather(extra, w, modifier)
    if (style >= CardStyles.size) return WeatherTile(style - CardStyles.size, w, modifier)
    val date = SimpleDateFormat("EEE d", Locale("id")).format(Date())
    val bg = listOf(
        listOf(0xFFFFE9D2, 0xFFFFC9A0), listOf(0xFF251B45, 0xFF0E2A3F), listOf(0xFFFBF3E1, 0xFFF3E4C6),
        listOf(0xFF17343F, 0xFF0B1B24), listOf(0xFFE4E6FF, 0xFFC9CFF7),
    )[style - 1].map { Color(it) }
    val ink = when (style) { 1 -> Color(0xFF7A4326); 3 -> Color(0xFF3D3128); 5 -> Color(0xFF4E4A8C); else -> Color.White }
    val cyan = Color(0xFF5FE3F5)
    val font = if (style == 3) FontFamily.Serif else null
    val density = LocalDensity.current.density
    // ukuran huruf tetap supaya isi kartu tidak meluber saat font sistem besar
    CompositionLocalProvider(LocalDensity provides Density(density, 1f)) {
        Box(modifier.clip(RoundedCornerShape(if (style == 4) 14.dp else 22.dp)).background(Brush.linearGradient(bg))) {
            if (style == 2) Canvas(Modifier.matchParentSize()) {
                drawCircle(Brush.radialGradient(listOf(Color(0x8838E0A0), Color.Transparent), Offset(size.width * .7f, 0f), size.width * .7f),
                    size.width * .7f, Offset(size.width * .7f, 0f))
            }
            Column(Modifier.fillMaxSize().padding(10.dp)) {
                T("📍 ${w.city} • $date", 10, ink, font = font)
                when (style) {
                    1 -> {
                        Sprite(1, w, Modifier.height(52.dp).align(Alignment.CenterHorizontally))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            T("${w.temp}°", 34, Color(0xFFE4632B), bold = true)
                            Column(Modifier.padding(start = 6.dp)) {
                                T("terasa ${w.feels}°", 9, ink)
                                T(w.desc, 12, ink, bold = true)
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(38.dp), Alignment.Center) {
                                Canvas(Modifier.matchParentSize()) {
                                    val s = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
                                    drawArc(ink.copy(alpha = .15f), 150f, 240f, false, style = s)
                                    drawArc(Color(0xFFF28C28), 150f, 240f * ((w.uv.toIntOrNull() ?: 0) / 11f).coerceAtMost(1f), false, style = s)
                                }
                                T("UV ${w.uv}", 9, ink)
                            }
                            Column(Modifier.padding(start = 8.dp)) {
                                T("Angin: ${w.wind} km/j", 9, ink)
                                T("Lembap: ${w.humidity}%", 9, ink)
                            }
                        }
                    }
                    2 -> {
                        Row {
                            Column(Modifier.weight(1f)) {
                                T("${w.temp}°", 34, ink, bold = true)
                                T(w.desc, 11, ink)
                            }
                            Sprite(2, w, Modifier.size(60.dp))
                        }
                        Canvas(Modifier.fillMaxWidth().weight(1f).padding(vertical = 4.dp)) {
                            if (w.temps.isEmpty()) return@Canvas
                            val min = w.temps.min()
                            val range = (w.temps.max() - min).coerceAtLeast(1f)
                            val pts = w.temps.mapIndexed { i, t ->
                                Offset(size.width * (.04f + .92f * i / 8), size.height * (.85f - .7f * (t - min) / range))
                            }
                            val line = Path().apply {
                                moveTo(pts[0].x, pts[0].y)
                                pts.zipWithNext { a, b ->
                                    val mid = (a.x + b.x) / 2
                                    cubicTo(mid, a.y, mid, b.y, b.x, b.y)
                                }
                            }
                            drawPath(line, cyan, style = Stroke(2.dp.toPx()))
                            listOf(0, 3, 6).forEach { drawCircle(Color.White, 2.5.dp.toPx(), pts[it]) }
                        }
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { w.hours.forEach { T(it, 9, ink.copy(alpha = .7f)) } }
                        Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.SpaceBetween) {
                            T("T: ${w.high}°  R: ${w.low}°", 9, ink)
                            T("💧 ${w.rain}%", 9, cyan)
                        }
                    }
                    3 -> {
                        Sprite(3, w, Modifier.weight(1f).align(Alignment.CenterHorizontally))
                        Row(verticalAlignment = Alignment.Bottom) {
                            T("${w.temp}°C", 28, ink, bold = true, font = font)
                            T(w.desc, 11, ink, Modifier.padding(start = 6.dp, bottom = 4.dp), font = font)
                        }
                        Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(4.dp)) {
                            Chip("🌬 ${w.wind} km/j", ink)
                            val q = w.aqi
                            Chip("AQI: ${q ?: "--"} ${if (q == null) "" else if (q <= 50) "Baik" else if (q <= 100) "Sedang" else "Buruk"}", ink)
                        }
                    }
                    4 -> {
                        Row {
                            Column(Modifier.weight(1f)) {
                                T("${w.temp}°C", 30, cyan, bold = true, font = FontFamily.Monospace)
                                T(w.desc, 11, ink)
                            }
                            Sprite(4, w, Modifier.size(52.dp))
                        }
                        Row(Modifier.weight(1f).padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Canvas(Modifier.size(56.dp)) {
                                val r = size.width / 2
                                listOf(1f, .66f, .33f).forEach { drawCircle(cyan.copy(alpha = .4f), r * it, style = Stroke(1f)) }
                                drawLine(cyan.copy(alpha = .3f), Offset(0f, r), Offset(size.width, r))
                                drawLine(cyan.copy(alpha = .3f), Offset(r, 0f), Offset(r, size.height))
                                drawArc(cyan.copy(alpha = .3f), -80f, 60f, true)
                                drawCircle(Color(0xFFFFB347), 2.dp.toPx(), Offset(r * 1.4f, r * .65f))
                            }
                            Column(Modifier.padding(start = 6.dp), Arrangement.spacedBy(4.dp)) {
                                T("💧 Hujan: ${w.rain}%", 9, ink)
                                T("🌬 ${w.dir} ${w.wind} km/j", 9, ink)
                                T("⏱ ${w.pressure} hPa", 9, ink)
                            }
                        }
                    }
                    else -> {
                        Sprite(5, w, Modifier.weight(1f).align(Alignment.CenterHorizontally))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            T("${w.temp}°", 32, Color(0xFF6A62C9), bold = true)
                            T(w.desc, 11, ink, Modifier.padding(start = 6.dp))
                        }
                        Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(4.dp)) {
                            Chip("🌧 ${w.rain}%", ink)
                            Chip("🌬 ${w.wind} km/j", ink)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ClassicWeather(w: Wx) = Column(
    Modifier.size(130.dp).clip(RoundedCornerShape(50, 50, 25, 50)).background(Strong),
    Arrangement.Center, Alignment.CenterHorizontally,
) {
    Text("${w.temp}°", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Bold)
    Sprite(0, w, Modifier.size(58.dp))
}

@Composable
fun WeatherStyleScreen(prefs: SharedPreferences, openLocation: () -> Unit, close: () -> Unit) {
    val w = rememberWx(prefs, 0)
    BackHandler(onBack = close)
    Surface(Modifier.fillMaxSize().themeBg(PageBg), color = if (Theme.gradient) Color.Transparent else PageBg,
        contentColor = MaterialTheme.colorScheme.onSurface) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(10.dp)) {
            TopBar(close)
            PageTitle("Widget cuaca", "Ketuk gaya yang ingin dipakai")
            androidx.compose.material3.FilledTonalButton(openLocation, Modifier.fillMaxWidth()) {
                androidx.compose.material3.Icon(Ic.Place, null)
                androidx.compose.material3.Text("  Lokasi cuaca: ${w.city}")
            }
            Text("Ikon cuaca", Modifier.padding(start = 8.dp, top = 6.dp), Purple, style = MaterialTheme.typography.titleSmall)
            IconSetPicker(prefs, w)
            Text("Gaya widget", Modifier.padding(start = 8.dp, top = 6.dp), Purple, style = MaterialTheme.typography.titleSmall)
            val columns = if (LocalEmbedded.current) 3 else 2
            WeatherStyles.indices.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { i ->
                        PickCard(WeatherStyles[i], WeatherStyle.selected == i, Modifier.weight(1f), {
                            WeatherStyle.selected = i; prefs.edit().putInt("weatherStyle", i).apply()
                        }) {
                            Square(if (i == 0) 130f else 170f, Modifier.fillMaxSize()) {
                                if (i == 0) ClassicWeather(w) else WeatherCard(i, w, Modifier.fillMaxSize())
                            }
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Deretan set ikon; pratinjaunya cerah, berawan, badai, dan malam. */
@Composable
private fun IconSetPicker(prefs: SharedPreferences, w: Wx) =
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        val samples = listOf(w.copy(code = 0, day = true), w.copy(code = 2, day = true), w.copy(code = 95), w.copy(code = 0, day = false))
        for (set in -1..WeatherIconSets.lastIndex) {
            val name = if (set < 0) "Bawaan" else WeatherIconSets[set].first
            PickCard(name, WeatherStyle.icons == set, Modifier.width(112.dp), {
                WeatherStyle.icons = set; prefs.edit().putInt("weatherIcons", set).apply()
            }) {
                Column(Modifier.fillMaxSize()) {
                    samples.indices.chunked(2).forEach { row ->
                        Row(Modifier.weight(1f)) {
                            // "Bawaan" mencampur beberapa set, sesuai perilakunya di widget
                            row.forEach { Sprite(it, samples[it], Modifier.weight(1f), set) }
                        }
                    }
                }
            }
        }
    }

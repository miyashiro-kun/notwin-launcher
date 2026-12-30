package com.ian.notwin

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.launch
import android.app.AlarmManager
import android.content.SharedPreferences
import android.graphics.Paint
import android.graphics.Typeface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.*

private val BasicClockStyles = listOf("Klasik", "Krem", "Neon", "Merah", "Mint", "Biru")
val ClockStyles = BasicClockStyles + MaterialClockStyles + ExtraClockStyles

object ClockStyle {
    var selected by mutableIntStateOf(0)
    fun load(p: SharedPreferences) { selected = p.getInt("clockStyle", 0).coerceIn(ClockStyles.indices) }
}

/** Titik pada jarak r dari c; turn 0..1 searah jarum jam mulai dari angka 12. */
private fun polar(c: Offset, turn: Float, r: Float): Offset {
    val a = (turn - .25f) * 2 * PI.toFloat()
    return c + Offset(cos(a), sin(a)) * r
}

private fun DrawScope.ray(c: Offset, turn: Float, from: Float, to: Float, width: Float, color: Color, cap: StrokeCap = StrokeCap.Round) =
    drawLine(color, polar(c, turn, from), polar(c, turn, to), width, cap)

private fun DrawScope.label(
    text: String, x: Float, y: Float, size: Float, color: Color,
    align: Paint.Align = Paint.Align.CENTER, condensed: Boolean = false, clock: Boolean = false,
) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color.toArgb()
        textAlign = align
        typeface = Typeface.create(if (condensed) "sans-serif-condensed" else "sans-serif", Typeface.BOLD)
    }
    if (clock) ClockFont.applyTo(paint, text)
    drawContext.canvas.nativeCanvas.drawText(text, x, y, paint)
}

private fun DrawScope.box(x: Float, y: Float, w: Float, h: Float, color: Color, r: Float = 0f) =
    drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(r))

/** Semua gaya digambar pada bidang 224 x 224 lalu diskalakan ke ukuran widget. */
@Composable
fun ClockCard(style: Int, city: String, modifier: Modifier) {
    val ctx = LocalContext.current
    val now by produceState(Calendar.getInstance()) {
        while (true) { value = Calendar.getInstance(); delay(1000 - System.currentTimeMillis() % 1000) }
    }
    fun fmt(pattern: String, at: Date = now.time) = SimpleDateFormat(pattern, Locale("id")).format(at)
    val alarm = remember(now[Calendar.MINUTE]) {
        ctx.getSystemService(AlarmManager::class.java).nextAlarmClock?.let { fmt("HH:mm", Date(it.triggerTime)) }
    }
    val second = now[Calendar.SECOND]
    val minute = now[Calendar.MINUTE]
    val mTurn = minute / 60f
    val hTurn = (now[Calendar.HOUR] + mTurn) / 12f
    val time = fmt("HH:mm")

    val accent = Theme.accent
    Canvas(modifier.aspectRatio(1f).then(
        if (chunky) Modifier.slab(RoundedCornerShape(22.dp), Tile) else Modifier.clip(RoundedCornerShape(22.dp)),
    )) {
        scale(size.width / 224f, Offset.Zero) {
            val c = Offset(112f, 112f)
            fun all(color: Color) = box(0f, 0f, 224f, 224f, color)
            when (style) {
                1 -> {
                    val navy = Color(0xFF23344F)
                    all(Color(0xFFFDF5E1))
                    repeat(12) { drawCircle(navy, if (it % 3 == 0) 5f else 3.5f, polar(c, it / 12f, 89f)) }
                    label(time, 17f, 119f, 23f, navy, Paint.Align.LEFT, clock = true)
                    label(fmt("EEE • d MMM").uppercase(), 18f, 136f, 10f, navy, Paint.Align.LEFT)
                    ray(c, hTurn, 0f, 57f, 9f, navy)
                    ray(c, mTurn, 0f, 83f, 6f, navy)
                    ray(c, second / 60f, -24f, 86f, 2f, Color(0xFFE0605A))
                    drawCircle(navy, 9f, c)
                    drawCircle(Color(0xFFE0605A), 4f, c)
                }
                2 -> {
                    val cyan = Color(0xFF22E0F5)
                    val red = Color(0xFFF26B6B)
                    all(Color(0xFF1B2230))
                    repeat(60) {
                        val color = if (it > second) Color(0xFF364150) else if (it < 23) red else cyan
                        ray(c, it / 60f, 82f, 96f, 4.5f, color, StrokeCap.Butt)
                    }
                    label(time, 104f, 121f, 45f, cyan, condensed = true, clock = true)
                    label(":%02d".format(second), 160f, 121f, 16f, red, Paint.Align.LEFT, true)
                    val date = fmt("EEE d MMM").uppercase()
                    if (alarm == null) label(date, 112f, 140f, 10f, cyan)
                    else {
                        label(date, 110f, 140f, 9f, cyan, Paint.Align.RIGHT)
                        label("• ALARM $alarm", 113f, 140f, 9f, red, Paint.Align.LEFT)
                    }
                }
                3 -> {
                    val red = Color(0xFFD9574F)
                    val cream = Color(0xFFF7EFDD)
                    val blue = Color(0xFF2D4F86)
                    val face = Offset(77f, 112f)
                    all(red)
                    box(77f, 0f, 147f, 112f, cream)
                    drawCircle(cream, 62f, face)
                    repeat(12) { ray(face, it / 12f, 45f, 55f, 3f, red) }
                    label(time, 164f, 51f, 36f, red, condensed = true, clock = true)
                    label(fmt("EEE").uppercase(), 185f, 142f, 23f, cream, condensed = true)
                    label(fmt("d"), 185f, 178f, 39f, cream, condensed = true)
                    label(fmt("MMM").uppercase(), 185f, 204f, 23f, cream, condensed = true)
                    ray(face, hTurn, 0f, 32f, 7f, blue)
                    ray(face, mTurn, 0f, 49f, 5f, blue)
                    drawCircle(blue, 7f, face)
                }
                4 -> {
                    val green = Color(0xFF35604F)
                    val coral = Color(0xFFEA7660)
                    val cream = Color(0xFFF7F1DF)
                    all(Color(0xFFD3E8E0))
                    label(fmt("hh:mm"), 108f, 124f, 76f, green, condensed = true, clock = true)
                    drawCircle(coral, 17f, Offset(194f, 73f))
                    label(if (now[Calendar.AM_PM] == Calendar.AM) "AM" else "PM", 194f, 78f, 13f, Color.White)
                    box(30f, 141f, 164f, 26f, cream, 5f)
                    label(fmt("EEEE • d MMMM").uppercase(), 112f, 159f, 12f, green, condensed = true)
                }
                in BasicClockStyles.size until BasicClockStyles.size + MaterialClockStyles.size ->
                    materialClock(style - BasicClockStyles.size, now)
                in BasicClockStyles.size + MaterialClockStyles.size..ClockStyles.lastIndex ->
                    extraClock(style - BasicClockStyles.size - MaterialClockStyles.size, now, accent)
                else -> {
                    val orange = Color(0xFFF58220)
                    all(Color(0xFF4256B0))
                    repeat(60) {
                        if (it % 5 == 0) ray(c, it / 60f, 80f, 97f, 3.5f, orange)
                        else ray(c, it / 60f, 89f, 96f, 1.5f, Color(0xFF9DABE6))
                    }
                    label(time, 112f, 74f, 27f, Color.White, clock = true)
                    ray(c, hTurn, 0f, 52f, 8f, orange)
                    ray(c, mTurn, 0f, 76f, 5f, Color.White)
                    drawCircle(orange, 8f, c)
                    drawCircle(Color.White, 4f, c)
                    box(79f, 138f, 66f, 22f, orange, 5f)
                    label(fmt("EEE d").uppercase(), 112f, 154f, 13f, Color.White)
                    label(city.uppercase().take(16), 112f, 175f, 10f, Color.White)
                }
            }
        }
    }
}

@Composable
fun ClockStyleScreen(prefs: SharedPreferences, close: () -> Unit) {
    val city = rememberWx(prefs, 0).city
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            if (!io { ClockFont.import(ctx, prefs, uri) })
                Toast.makeText(ctx, "File itu bukan font TTF/OTF yang bisa dibaca", Toast.LENGTH_SHORT).show()
        }
    }
    BackHandler(onBack = close)
    Surface(Modifier.fillMaxSize().themeBg(PageBg), color = if (Theme.gradient) Color.Transparent else PageBg,
        contentColor = MaterialTheme.colorScheme.onSurface) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(10.dp)) {
            TopBar(close)
            PageTitle("Widget jam", "Ketuk gaya yang ingin dipakai")
            Column(Modifier.fillMaxWidth().slab(Big, Tile).padding(18.dp), Arrangement.spacedBy(8.dp)) {
                Text("Font jam", color = Purple, style = MaterialTheme.typography.titleMedium)
                Text(ClockFont.name.ifEmpty { "Bawaan" }, style = MaterialTheme.typography.bodySmall)
                Text("12:45", fontSize = 40.sp, fontFamily = ClockFont.family)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ picker.launch(arrayOf("*/*")) }) { Text("Pilih file TTF/OTF") }
                    if (ClockFont.face != null) TextButton({ ClockFont.reset(ctx, prefs) }) { Text("Pakai bawaan") }
                }
            }
            val columns = if (LocalEmbedded.current) 3 else 2
            ClockStyles.indices.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { i ->
                        PickCard(ClockStyles[i], ClockStyle.selected == i, Modifier.weight(1f), {
                            ClockStyle.selected = i; prefs.edit().putInt("clockStyle", i).apply()
                        }) {
                            Square(130f, Modifier.fillMaxSize()) {
                                if (i == 0) AnalogClock() else ClockCard(i, city, Modifier.fillMaxSize())
                            }
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

package com.ian.notwin

import android.app.WallpaperManager
import android.content.SharedPreferences
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.util.Calendar

object Theme {
    var mode by mutableIntStateOf(0) // 0 terang, 1 gelap, 2 adaptif
    var accent by mutableStateOf(Color(0xFF6A4C9C))
    var hour by mutableIntStateOf(Calendar.getInstance()[Calendar.HOUR_OF_DAY])
    val dark get() = mode == 1 || (mode == 2 && hour !in 6..17)
    fun load(p: SharedPreferences) {
        mode = p.getInt("mode", 0)
        accent = Color(p.getInt("accent", 0xFF6A4C9C.toInt()))
    }
}

val Purple get() = Theme.accent
val OnAccent get() = if (Theme.accent.luminance() > .45f) Color.Black else Color.White
val Dark get() = if (Theme.dark) Color(0xFFE8E3F0) else Color(0xFF514A5E)
val Strong get() = lerp(Theme.accent, Color.Black, .4f)
val Menu get() = if (Theme.dark) lerp(Color(0xFF17151D), Theme.accent, .1f).copy(alpha = .95f)
    else lerp(Color.White, Theme.accent, .25f).copy(alpha = .95f)
val Card get() = Color.White.copy(alpha = if (Theme.dark) .09f else .6f)

private fun Modifier.pick(onPick: (Float, Float) -> Unit) = pointerInput(Unit) {
    awaitEachGesture {
        fun send(o: Offset) = onPick((o.x / size.width).coerceIn(0f, 1f), (o.y / size.height).coerceIn(0f, 1f))
        val down = awaitFirstDown()
        down.consume()
        send(down.position)
        drag(down.id) { it.consume(); send(it.position) }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(title, Modifier.padding(top = 20.dp, bottom = 8.dp), color = Purple, style = MaterialTheme.typography.titleMedium)
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
fun PersonalizeScreen(prefs: SharedPreferences, close: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(Theme.accent.toArgb(), it) } }
    var h by remember { mutableFloatStateOf(hsv[0]) }
    var s by remember { mutableFloatStateOf(hsv[1]) }
    var v by remember { mutableFloatStateOf(hsv[2]) }
    fun apply() {
        Theme.accent = Color.hsv(h, s, v)
        prefs.edit().putInt("accent", Theme.accent.toArgb()).apply()
    }
    var image by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { if (it != null) image = it }
    val preview by produceState<ImageBitmap?>(null, image) {
        value = image?.let { uri ->
            io {
                runCatching {
                    val options = BitmapFactory.Options().apply { inSampleSize = 4 }
                    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }?.asImageBitmap()
                }.getOrNull()
            }
        }
    }

    BackHandler(onBack = close)
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp)) {
            TextButton(close) { Text("‹ Kembali") }
            Text("Personalisasi", style = MaterialTheme.typography.headlineMedium)

            Section("Tema") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("☀️\nTerang", "🌙\nGelap", "🌓\nAdaptif").forEachIndexed { i, label ->
                        Box(
                            Modifier.weight(1f).height(72.dp).clip(Soft)
                                .background(if (Theme.mode == i) Purple else MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { Theme.mode = i; prefs.edit().putInt("mode", i).apply() },
                            Alignment.Center,
                        ) {
                            Text(label, color = if (Theme.mode == i) OnAccent else Dark,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                }
                Text("Adaptif: terang pukul 06.00–18.00, gelap di luar itu.", style = MaterialTheme.typography.bodySmall)
            }

            Section("Warna aksen") {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    listOf(0xFF6A4C9C, 0xFF2563EB, 0xFF4FD1FF, 0xFF0F9D75, 0xFFE8710A, 0xFFD6336C).forEach { c ->
                        Box(Modifier.size(38.dp).clip(Round).background(Color(c)).clickable {
                            android.graphics.Color.colorToHSV(c.toInt(), hsv)
                            h = hsv[0]; s = hsv[1]; v = hsv[2]; apply()
                        })
                    }
                }
                Canvas(Modifier.fillMaxWidth().height(150.dp).clip(Soft).pick { x, y -> s = x; v = 1 - y; apply() }) {
                    drawRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(h, 1f, 1f))))
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    val at = Offset(s * size.width, (1 - v) * size.height)
                    drawCircle(Color.White, 10.dp.toPx(), at)
                    drawCircle(Purple, 7.dp.toPx(), at)
                }
                Canvas(Modifier.fillMaxWidth().height(28.dp).clip(Round).pick { x, _ -> h = x * 359f; apply() }) {
                    drawRect(Brush.horizontalGradient(List(7) { Color.hsv(it * 60f % 360f, 1f, 1f) }))
                    drawCircle(Color.White, size.height / 2.5f, Offset(h / 359f * size.width, size.height / 2))
                }
            }

            Section("Ikon aplikasi") {
                @Composable
                fun Toggle(title: String, note: String, on: Boolean, enabled: Boolean = true, set: (Boolean) -> Unit) =
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(title)
                            Text(note, style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(on, set, enabled = enabled)
                    }
                Toggle("Adaptive icon", "Samakan bentuk semua ikon", IconStyle.enabled) {
                    IconStyle.enabled = it; prefs.edit().putBoolean("adaptive", it).apply()
                }
                if (IconStyle.enabled) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                        ShapeNames.forEachIndexed { i, name ->
                            FilterChip(IconStyle.shape == i, { IconStyle.shape = i; prefs.edit().putInt("iconShape", i).apply() }, { Text(name) })
                        }
                    }
                    val supported = android.os.Build.VERSION.SDK_INT >= 33
                    Toggle("Warna mengikuti aksen", if (supported) "Untuk aplikasi yang mendukung ikon bertema" else "Butuh Android 13 ke atas",
                        IconStyle.tinted && supported, supported) {
                        IconStyle.tinted = it; prefs.edit().putBoolean("iconTint", it).apply()
                    }
                }
            }

            Section("Wallpaper lockscreen") {
                preview?.let {
                    Image(it, null, Modifier.align(Alignment.CenterHorizontally).size(150.dp, 300.dp).clip(Soft),
                        contentScale = ContentScale.Crop)
                }
                OutlinedButton(
                    { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    Modifier.fillMaxWidth(),
                ) { Text("Pilih gambar") }
                image?.let { uri ->
                    Button({
                        busy = true
                        scope.launch {
                            val ok = io {
                                runCatching {
                                    ctx.contentResolver.openInputStream(uri)!!.use {
                                        WallpaperManager.getInstance(ctx).setStream(it, null, true, WallpaperManager.FLAG_LOCK)
                                    }
                                }.isSuccess
                            }
                            busy = false
                            Toast.makeText(ctx, if (ok) "Wallpaper lockscreen dipasang" else "Gagal memasang", Toast.LENGTH_SHORT).show()
                        }
                    }, Modifier.fillMaxWidth(), enabled = !busy) { Text(if (busy) "Memasang…" else "Pasang di lockscreen") }
                }
            }
        }
    }
}

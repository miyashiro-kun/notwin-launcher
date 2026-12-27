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
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().clip(Big).background(Tile).padding(18.dp), Arrangement.spacedBy(12.dp)) {
        Text(title, color = Purple, style = MaterialTheme.typography.titleMedium)
        content()
    }

@Composable
fun PersonalizeScreen(prefs: SharedPreferences, close: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(Theme.accent.toArgb(), it) } }
    var h by remember { mutableFloatStateOf(hsv[0]) }
    var s by remember { mutableFloatStateOf(hsv[1]) }
    var v by remember { mutableFloatStateOf(hsv[2]) }
    fun hexOf() = "#%06X".format(Theme.accent.toArgb() and 0xFFFFFF)
    var hex by remember { mutableStateOf(hexOf()) }
    fun apply() {
        Theme.accent = Color.hsv(h, s, v)
        hex = hexOf()
        prefs.edit().putInt("accent", Theme.accent.toArgb()).apply()
    }
    fun choose(c: Int) {
        android.graphics.Color.colorToHSV(c, hsv)
        h = hsv[0]; s = hsv[1]; v = hsv[2]; apply()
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
    Surface(Modifier.fillMaxSize(), color = PageBg) {
        Column(Modifier.safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
            TopBar(close) {
                RoundAction(Ic.Reset, "Warna bawaan") { choose(0xFF6A4C9C.toInt()) }
                RoundAction(Ic.Done, "Selesai", close)
            }
            PageTitle("Tema & ikon", "Warna, bentuk ikon, dan wallpaper")
            Column(Modifier.clip(Big).background(Tile)) {
                listOf("Terang" to "Latar cerah sepanjang hari", "Gelap" to "Nyaman untuk mata di malam hari",
                    "Adaptif" to "Terang 06.00–18.00, gelap di luar itu").forEachIndexed { i, (name, note) ->
                    val on = Theme.mode == i
                    Row(
                        Modifier.fillMaxWidth().background(if (on) Picked else Color.Transparent)
                            .clickable { Theme.mode = i; prefs.edit().putInt("mode", i).apply() }.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(on, null)
                        Column(Modifier.padding(start = 14.dp)) {
                            Text(name)
                            if (on) Text(note, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            Section("Warna aksen") {
                Text("Hue: ${h.toInt()}°")
                Slider(h, { h = it; apply() }, valueRange = 0f..359f)
                Text("Chroma: ${(s * 100).toInt()}")
                Slider(s, { s = it; apply() })
                Text("Kecerahan: ${(v * 100).toInt()}")
                Slider(v, { v = it; apply() })
            }
            TextField(
                hex,
                { text ->
                    hex = text.take(7)
                    val clean = hex.removePrefix("#")
                    if (clean.length == 6) clean.toIntOrNull(16)?.let { choose(it or 0xFF000000.toInt()) }
                },
                Modifier.fillMaxWidth(), label = { Text("Kode warna") }, singleLine = true, shape = Round,
                colors = TextFieldDefaults.colors(focusedContainerColor = Tile, unfocusedContainerColor = Tile,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
            )
            listOf(0xFF6A4C9C, 0xFF2563EB, 0xFF4FD1FF, 0xFF0F9D75, 0xFFE8710A, 0xFFD6336C).chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { c ->
                        Box(Modifier.weight(1f).height(72.dp).clip(Big).background(Tile).clickable { choose(c.toInt()) }, Alignment.Center) {
                            Box(Modifier.size(42.dp).clip(Round).background(Color(c)))
                        }
                    }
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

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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.util.Calendar

object Theme {
    var mode by mutableIntStateOf(0) // 0 terang, 1 gelap, 2 adaptif, 3 glass, 4 gradient
    var accent by mutableStateOf(Color(0xFF6A4C9C))
    var accent2 by mutableStateOf(Color(0xFFD6457A))
    val gradient get() = mode == 4
    var hour by mutableIntStateOf(Calendar.getInstance()[Calendar.HOUR_OF_DAY])
    val glass get() = mode == 3
    // glass memakai kaca gelap, jadi teksnya terang
    val dark get() = mode == 1 || glass || gradient || (mode == 2 && hour !in 6..17)
    fun load(p: SharedPreferences) {
        mode = p.getInt("mode", 0)
        accent = Color(p.getInt("accent", 0xFF6A4C9C.toInt()))
        accent2 = Color(p.getInt("accent2", 0xFFD6457A.toInt()))
    }
}

val Purple get() = Theme.accent
val OnAccent get() = if (Theme.accent.luminance() > .45f) Color.Black else Color.White
val Dark get() = if (Theme.dark) Color(0xFFE8E3F0) else Color(0xFF514A5E)
val Strong get() = lerp(Theme.accent, Color.Black, .4f)
val Menu get() = if (Theme.gradient) gradientMid().copy(alpha = .97f)
    else if (Theme.glass) lerp(Color(0xFF17151D), Theme.accent, .15f).copy(alpha = .7f)
    else if (Theme.dark) lerp(Color(0xFF17151D), Theme.accent, .1f).copy(alpha = .95f)
    else lerp(Color.White, Theme.accent, .25f).copy(alpha = .95f)
val Card get() = Color.White.copy(alpha = if (Theme.glass) .12f else if (Theme.dark) .09f else .6f)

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
private fun ShapeCell(shape: Int, on: Boolean, modifier: Modifier, pick: () -> Unit) {
    val color = if (on) Theme.accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .35f)
    Column(
        modifier.clip(Big).background(if (on) Picked else Color.Transparent).border(2.dp, if (on) Theme.accent else Picked, Big)
            .clickable(onClick = pick).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.size(48.dp)) { drawPath(iconShapePath(size.width.toInt(), shape).asComposePath(), color) }
        Text(ShapeNames[shape], Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun PersonalizeScreen(prefs: SharedPreferences, toWallpaper: Boolean = false, close: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(Theme.accent.toArgb(), it) } }
    var h by remember { mutableFloatStateOf(hsv[0]) }
    var s by remember { mutableFloatStateOf(hsv[1]) }
    var v by remember { mutableFloatStateOf(hsv[2]) }
    var slot by remember { mutableIntStateOf(0) } // warna gradient yang sedang diatur
    fun apply() {
        val c = Color.hsv(h, s, v)
        val second = Theme.gradient && slot == 1
        if (second) Theme.accent2 = c else Theme.accent = c
        prefs.edit().putInt(if (second) "accent2" else "accent", c.toArgb()).apply()
    }
    /** Pindahkan posisi picker ke warna yang dipilih. */
    fun select(i: Int) {
        slot = i
        android.graphics.Color.colorToHSV((if (i == 1) Theme.accent2 else Theme.accent).toArgb(), hsv)
        h = hsv[0]; s = hsv[1]; v = hsv[2]
    }
    fun choose(c: Int) {
        android.graphics.Color.colorToHSV(c, hsv)
        h = hsv[0]; s = hsv[1]; v = hsv[2]; apply()
    }
    var image by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var target by remember { mutableIntStateOf(2) }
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
    Surface(Modifier.fillMaxSize().themeBg(PageBg), color = if (Theme.gradient) Color.Transparent else PageBg,
        contentColor = MaterialTheme.colorScheme.onSurface) {
        Column(Modifier.safeDrawingPadding().imePadding().verticalScroll(rememberScrollState(if (toWallpaper) Int.MAX_VALUE else 0)).padding(16.dp), Arrangement.spacedBy(12.dp)) {
            TopBar(close) {
                RoundAction(Ic.Reset, "Warna bawaan") {
                    Theme.accent2 = Color(0xFFD6457A)
                    prefs.edit().putInt("accent2", 0xFFD6457A.toInt()).apply()
                    slot = 0
                    choose(0xFF6A4C9C.toInt())
                }
                if (!LocalEmbedded.current) RoundAction(Ic.Done, "Selesai", close)
            }
            PageTitle("Tema & ikon", "Warna, bentuk ikon, dan wallpaper")
            Column(Modifier.clip(Big).background(Tile)) {
                listOf("Terang" to "Latar cerah sepanjang hari", "Gelap" to "Nyaman untuk mata di malam hari",
                    "Adaptif" to "Terang 06.00–18.00, gelap di luar itu",
                    "Glass" to "Permukaan tembus pandang di atas wallpaper",
                    "Gradient" to "Latar perpaduan dua warna pilihanmu").forEachIndexed { i, (name, note) ->
                    val on = Theme.mode == i
                    Row(
                        Modifier.fillMaxWidth().background(if (on) Picked else Color.Transparent)
                            .clickable { Theme.mode = i; prefs.edit().putInt("mode", i).apply(); select(0) }.padding(18.dp),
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
            Section(if (Theme.gradient) "Warna gradient" else "Warna aksen") {
                if (Theme.gradient) {
                    Box(Modifier.fillMaxWidth().height(56.dp).clip(Soft).background(gradientBrush()))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(Theme.accent, Theme.accent2).forEachIndexed { i, c ->
                            FilterChip(slot == i, { select(i) }, { Text("Warna ${i + 1}") }, Modifier.weight(1f),
                                leadingIcon = { Box(Modifier.size(18.dp).clip(Round).background(c)) })
                        }
                    }
                }
                // bidang saturasi x kecerahan, lalu bilah hue
                Canvas(Modifier.fillMaxWidth().height(200.dp).pick { x, y -> s = x; v = 1f - y; apply() }) {
                    val round = CornerRadius(16.dp.toPx())
                    drawRoundRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(h, 1f, 1f))), cornerRadius = round)
                    drawRoundRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)), cornerRadius = round)
                    val at = Offset(size.width * s, size.height * (1f - v))
                    drawCircle(Color.hsv(h, s, v), 13.dp.toPx(), at)
                    drawCircle(Color.White, 13.dp.toPx(), at, style = Stroke(3.dp.toPx()))
                }
                Canvas(Modifier.fillMaxWidth().height(28.dp).pick { x, _ -> h = x * 359f; apply() }) {
                    val round = CornerRadius(size.height / 2)
                    drawRoundRect(Brush.horizontalGradient(List(7) { Color.hsv(it * 60f % 360f, 1f, 1f) }), cornerRadius = round)
                    val r = size.height / 2
                    val at = Offset((size.width * h / 359f).coerceIn(r, size.width - r), r)
                    drawCircle(Color.hsv(h, 1f, 1f), r, at)
                    drawCircle(Color.White, r, at, style = Stroke(3.dp.toPx()))
                }
            }
            Section("Icon pack") {
                val focused = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
                // dibaca ulang sepulang dari Play Store
                val packs by produceState(emptyList<Pair<String, String>>(), focused) { value = io { IconPack.installed(ctx) } }
                (listOf("" to "Bawaan") + packs).forEach { (pkg, name) ->
                    Row(
                        Modifier.fillMaxWidth().clip(Soft).background(if (IconPack.selected == pkg) Picked else Color.Transparent)
                            .clickable { IconPack.selected = pkg; prefs.edit().putString("iconPack", pkg).apply() }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(IconPack.selected == pkg, null)
                        Text(name, Modifier.padding(start = 12.dp))
                    }
                }
                if (packs.isEmpty()) Text("Belum ada icon pack terpasang. Pasang dari Play Store, lalu kembali ke sini.",
                    style = MaterialTheme.typography.bodySmall)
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
                    ShapeNames.indices.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { i ->
                                ShapeCell(i, IconStyle.shape == i, Modifier.weight(1f)) {
                                    IconStyle.shape = i; prefs.edit().putInt("iconShape", i).apply()
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    val supported = android.os.Build.VERSION.SDK_INT >= 33
                    Toggle("Warna mengikuti aksen", if (supported) "Untuk aplikasi yang mendukung ikon bertema" else "Butuh Android 13 ke atas",
                        IconStyle.tinted && supported, supported) {
                        IconStyle.tinted = it; prefs.edit().putBoolean("iconTint", it).apply()
                    }
                }
            }

            Section("Wallpaper") {
                val targets = listOf(
                    "Home" to WallpaperManager.FLAG_SYSTEM,
                    "Lockscreen" to WallpaperManager.FLAG_LOCK,
                    "Keduanya" to (WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    targets.forEachIndexed { i, (name, _) ->
                        FilterChip(target == i, { target = i }, { Text(name, maxLines = 1) }, Modifier.weight(1f))
                    }
                }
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
                        val (name, flags) = targets[target]
                        busy = true
                        scope.launch {
                            val ok = io {
                                runCatching {
                                    ctx.contentResolver.openInputStream(uri)!!.use {
                                        WallpaperManager.getInstance(ctx).setStream(it, null, true, flags)
                                    }
                                }.isSuccess
                            }
                            busy = false
                            Toast.makeText(ctx, if (ok) "Wallpaper dipasang: $name" else "Gagal memasang", Toast.LENGTH_SHORT).show()
                        }
                    }, Modifier.fillMaxWidth(), enabled = !busy) { Text(if (busy) "Memasang…" else "Pasang wallpaper") }
                }
            }
        }
    }
}

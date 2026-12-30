package com.ian.notwin

import android.content.SharedPreferences
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp

private const val COLS = 5
private const val ROWS = 6
private val Kinds = mapOf("clock" to "Jam", "weather" to "Cuaca", "music" to "Musik", "app" to "Aplikasi")

data class HomeItem(val kind: String, val pkg: String, val x: Int, val y: Int, val w: Int, val h: Int) {
    fun hits(o: HomeItem) = x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h
}

/** Isi layar utama, disimpan sebagai "jenis,paket,x,y,w,h;…". */
object HomeStore {
    var items by mutableStateOf(listOf<HomeItem>())
        private set
    var locked by mutableStateOf(false)
        private set
    var editor by mutableStateOf(false)
    private lateinit var prefs: SharedPreferences

    fun load(p: SharedPreferences) {
        prefs = p
        locked = p.getBoolean("homeLocked", false)
        items = p.getString("homeItems", "")!!.split(';').mapNotNull {
            runCatching {
                val s = it.split(',')
                HomeItem(s[0], s[1], s[2].toInt(), s[3].toInt(), s[4].toInt(), s[5].toInt())
            }.getOrNull()
        }
    }
    private fun save(list: List<HomeItem>) {
        items = list
        prefs.edit().putString("homeItems", list.joinToString(";") { "${it.kind},${it.pkg},${it.x},${it.y},${it.w},${it.h}" }).apply()
    }
    fun lock(on: Boolean) { locked = on; prefs.edit().putBoolean("homeLocked", on).apply() }
    fun fits(item: HomeItem, ignore: HomeItem? = null) =
        item.w in 1..COLS && item.h in 1..ROWS && item.x >= 0 && item.y >= 0 && item.x + item.w <= COLS && item.y + item.h <= ROWS &&
            items.none { it != ignore && it.hits(item) }
    fun spot(kind: String, pkg: String, w: Int, h: Int): HomeItem? =
        (0 until ROWS).flatMap { y -> (0 until COLS).map { x -> HomeItem(kind, pkg, x, y, w, h) } }.firstOrNull { fits(it) }
    fun add(item: HomeItem) = save(items + item)
    fun replace(old: HomeItem, new: HomeItem) = save(items.map { if (it == old) new else it })
    fun remove(item: HomeItem) { release(item); save(items - item) }
    fun clear() { items.forEach(::release); save(emptyList()) }
    private fun release(item: HomeItem) { if (item.kind == "sys") item.pkg.toIntOrNull()?.let(SystemWidgets::delete) }
}

@Composable
fun HomeGrid(apps: List<App>, launch: (String) -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("notwin", 0) }
    var menu by remember { mutableStateOf<HomeItem?>(null) }
    var sizing by remember { mutableStateOf<HomeItem?>(null) }
    BoxWithConstraints(Modifier.fillMaxSize().padding(8.dp)) {
        val cw = maxWidth / COLS
        val ch = maxHeight / ROWS
        HomeStore.items.forEach { item ->
            key(item) {
                val app = if (item.kind == "app") apps.find { it.pkg == item.pkg } else null
                // aplikasi yang sudah dihapus disembunyikan
                if (item.kind != "app" || app != null) Box(
                    Modifier.offset(cw * item.x, ch * item.y).size(cw * item.w, ch * item.h).padding(4.dp)
                        // tahan: buka menu, sebelum tombol di dalam widget menerima sentuhan
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(false, PointerEventPass.Initial)
                                val ended = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                    do {
                                        val c = awaitPointerEvent(PointerEventPass.Initial).changes.first()
                                    } while (c.pressed && (c.position - down.position).getDistance() < viewConfiguration.touchSlop)
                                }
                                if (ended == null) {
                                    menu = item
                                    do {
                                        val e = awaitPointerEvent(PointerEventPass.Initial)
                                        e.changes.forEach { it.consume() }
                                    } while (e.changes.any { it.pressed })
                                }
                            }
                        }
                        // supaya tahan di widget tidak ikut membuka menu layar utama
                        .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(false).consume() } },
                    Alignment.Center,
                ) {
                    if (app != null) Column(
                        Modifier.fillMaxSize().clickable { launch(app.pkg) },
                        Arrangement.Center, Alignment.CenterHorizontally,
                    ) {
                        Image(app.icon, app.label, Modifier.size(min(cw * item.w, ch * item.h) * .6f).appIcon())
                        Text(app.label, color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } else if (item.kind == "sys") SystemWidgetBody(item.pkg.toInt())
                    else WidgetBody(item.kind, prefs)
                    DropdownMenu(menu == item, { menu = null }) {
                        if (!HomeStore.locked) {
                            DropdownMenuItem({ Text("Ukuran & posisi") }, { menu = null; sizing = item })
                            DropdownMenuItem({ Text(if (app != null) "Hapus ikon" else "Hapus widget") }, { menu = null; HomeStore.remove(item) })
                        }
                        if (app != null) DropdownMenuItem({ Text("Info aplikasi") }, { menu = null; appInfo(ctx, app.pkg) })
                        DropdownMenuItem({ Text("Pengaturan layar utama") }, { menu = null; HomeStore.editor = true })
                    }
                }
            }
        }
    }
    sizing?.let { old -> SizeDialog(old) { sizing = null } }
}

/** Widget digambar pada ukuran rancangan lalu diskalakan ke petaknya. */
@Composable
private fun WidgetBody(kind: String, prefs: SharedPreferences) = BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
    val music = kind == "music"
    val short = min(maxWidth, maxHeight)
    val width = if (music) 300.dp else 170.dp * (maxWidth / short)
    val height = if (music) 198.dp else 170.dp * (maxHeight / short)
    val scale = minOf(maxWidth / width, maxHeight / height)
    Box(Modifier.requiredSize(width, height).graphicsLayer { scaleX = scale; scaleY = scale }, Alignment.Center) {
        if (music) MusicFace(MusicStyle.selected) else {
            val wx = rememberWx(prefs, 0)
            if (kind == "clock") {
                if (ClockStyle.selected == 0) AnalogClock() else ClockCard(ClockStyle.selected, wx.city, Modifier.fillMaxSize())
            } else {
                if (WeatherStyle.selected == 0) ClassicWeather(wx) else WeatherCard(WeatherStyle.selected, wx, Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun Stepper(label: String, value: Int, range: IntRange, set: (Int) -> Unit) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        TextButton({ set(value - 1) }, enabled = value > range.first) { Text("−") }
        Text("$value")
        TextButton({ set(value + 1) }, enabled = value < range.last) { Text("+") }
    }

@Composable
private fun SizeDialog(old: HomeItem, close: () -> Unit) {
    var item by remember { mutableStateOf(old) }
    val ok = HomeStore.fits(item, old)
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Ukuran & posisi") },
        text = {
            Column {
                Stepper("Lebar", item.w, 1..COLS) { item = item.copy(w = it) }
                Stepper("Tinggi", item.h, 1..ROWS) { item = item.copy(h = it) }
                Stepper("Kolom", item.x + 1, 1..COLS) { item = item.copy(x = it - 1) }
                Stepper("Baris", item.y + 1, 1..ROWS) { item = item.copy(y = it - 1) }
                if (!ok) Text("Keluar layar atau menimpa isi lain", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = { TextButton({ HomeStore.replace(old, item); close() }, enabled = ok) { Text("Simpan") } },
        dismissButton = { TextButton(close) { Text("Batal") } },
    )
}

@Composable
fun HomeEditor(apps: List<App>) {
    if (!HomeStore.editor) return
    var kind by remember { mutableStateOf("clock") }
    var w by remember { mutableIntStateOf(2) }
    var h by remember { mutableIntStateOf(2) }
    var app by remember { mutableStateOf<App?>(null) }
    var picking by remember { mutableStateOf(false) }
    var sure by remember { mutableStateOf(false) }
    val spot = if (kind == "app" && app == null) null else HomeStore.spot(kind, if (kind == "app") app!!.pkg else "", w, h)
    AlertDialog(
        onDismissRequest = { HomeStore.editor = false },
        title = { Text("Layar utama") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
                    Kinds.forEach { (id, name) ->
                        FilterChip(kind == id, { kind = id; w = if (id == "app") 1 else if (id == "music") 4 else 2; h = if (id == "app") 1 else 2 }, { Text(name) })
                    }
                }
                if (kind == "app") Box {
                    OutlinedButton({ picking = true }) { Text(app?.label ?: "Pilih aplikasi") }
                    DropdownMenu(picking, { picking = false }) {
                        apps.sortedBy { it.label.lowercase() }.forEach { DropdownMenuItem({ Text(it.label) }, { app = it; picking = false }) }
                    }
                }
                Stepper("Lebar", w, 1..COLS) { w = it }
                Stepper("Tinggi", h, 1..ROWS) { h = it }
                Button({ spot?.let(HomeStore::add) }, Modifier.fillMaxWidth(), spot != null && !HomeStore.locked) { Text("Tambahkan") }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Kunci tata letak", Modifier.weight(1f))
                    Switch(HomeStore.locked, HomeStore::lock)
                }
                TextButton({ if (sure) HomeStore.clear(); sure = !sure }, enabled = !HomeStore.locked) {
                    Text(if (sure) "Ketuk lagi untuk menghapus semua" else "Hapus semua")
                }
            }
        },
        confirmButton = { TextButton({ HomeStore.editor = false }) { Text("Selesai") } },
    )
}

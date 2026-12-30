package com.ian.notwin

import android.content.Context
import android.content.SharedPreferences
import android.os.VibrationEffect
import android.os.Vibrator
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.PopupProperties
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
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

private val COL_RANGE = 4..8
private val ROW_RANGE = 4..10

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
    var appPicking by mutableStateOf(false)
    /** Ukuran kisi layar utama. */
    var cols by mutableIntStateOf(5)
        private set
    var rows by mutableIntStateOf(6)
        private set
    /** Kisi tidak boleh diperkecil sampai memotong widget yang sudah terpasang. */
    val minCols get() = maxOf(COL_RANGE.first, items.maxOfOrNull { it.x + it.w } ?: 0)
    val minRows get() = maxOf(ROW_RANGE.first, items.maxOfOrNull { it.y + it.h } ?: 0)
    private lateinit var prefs: SharedPreferences

    fun load(p: SharedPreferences) {
        prefs = p
        locked = p.getBoolean("homeLocked", false)
        cols = p.getInt("homeCols", 5).coerceIn(COL_RANGE)
        rows = p.getInt("homeRows", 6).coerceIn(ROW_RANGE)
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
    fun resize(w: Int, h: Int) {
        cols = w.coerceIn(minCols, COL_RANGE.last)
        rows = h.coerceIn(minRows, ROW_RANGE.last)
        prefs.edit().putInt("homeCols", cols).putInt("homeRows", rows).apply()
    }
    fun fits(item: HomeItem, ignore: HomeItem? = null) =
        item.w in 1..cols && item.h in 1..rows && item.x >= 0 && item.y >= 0 && item.x + item.w <= cols && item.y + item.h <= rows &&
            items.none { it != ignore && it.hits(item) }
    fun spot(kind: String, pkg: String, w: Int, h: Int): HomeItem? =
        (0 until rows).flatMap { y -> (0 until cols).map { x -> HomeItem(kind, pkg, x, y, w, h) } }.firstOrNull { fits(it) }
    fun add(item: HomeItem) = save(items + item)
    fun replace(old: HomeItem, new: HomeItem) = save(items.map { if (it == old) new else it })
    fun remove(item: HomeItem) { release(item); save(items - item) }
    private fun release(item: HomeItem) { if (item.kind == "sys") item.pkg.toIntOrNull()?.let(SystemWidgets::delete) }
}

@Composable
fun HomeGrid(apps: List<App>, launch: (String) -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("notwin", 0) }
    var menu by remember { mutableStateOf<HomeItem?>(null) }
    var sizing by remember { mutableStateOf<HomeItem?>(null) }
    var preview by remember { mutableStateOf<HomeItem?>(null) }
    var dragged by remember { mutableStateOf<HomeItem?>(null) }
    var delta by remember { mutableStateOf(Offset.Zero) }
    // widget yang sedang ditahan jari
    var held by remember { mutableStateOf<HomeItem?>(null) }
    val cols = HomeStore.cols
    val rows = HomeStore.rows
    BackHandler(sizing != null) { sizing = null }
    BoxWithConstraints(Modifier.fillMaxSize().padding(8.dp)) {
        val cw = maxWidth / cols
        val ch = maxHeight / rows
        val cwPx = with(LocalDensity.current) { cw.toPx() }
        val chPx = with(LocalDensity.current) { ch.toPx() }
        fun moved(item: HomeItem) = item.copy(
            x = (item.x + (delta.x / cwPx).roundToInt()).coerceIn(0, cols - item.w),
            y = (item.y + (delta.y / chPx).roundToInt()).coerceIn(0, rows - item.h),
        )
        @Composable
        fun Outline(at: HomeItem, old: HomeItem) = Box(
            Modifier.offset(cw * at.x, ch * at.y).size(cw * at.w, ch * at.h).padding(2.dp)
                .border(2.dp, if (HomeStore.fits(at, old)) Color.White else Color.Red, RoundedCornerShape(20.dp)),
        )
        // petak tujuan selagi diseret
        dragged?.let { Outline(moved(it), it) }
        HomeStore.items.forEach { item ->
            key(item) {
                val app = if (item.kind == "app") apps.find { it.pkg == item.pkg } else null
                // aplikasi yang sudah dihapus disembunyikan
                if (item.kind != "app" || app != null) Box(
                    Modifier.zIndex(if (dragged == item) 1f else 0f)
                        .offset(cw * item.x, ch * item.y).size(cw * item.w, ch * item.h).padding(4.dp)
                        // tahan: getar, mengecil, menu langsung muncul. Lanjut geser: menu ditutup, widget pindah.
                        .pointerInput(cw, ch) {
                            awaitEachGesture {
                                val down = awaitFirstDown(false, PointerEventPass.Initial)
                                val ended = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                    do {
                                        val c = awaitPointerEvent(PointerEventPass.Initial).changes.first()
                                    } while (c.pressed && (c.position - down.position).getDistance() < viewConfiguration.touchSlop)
                                }
                                if (ended == null) {
                                    vibrate(ctx)
                                    held = item
                                    menu = item
                                    try {
                                        do {
                                            val e = awaitPointerEvent(PointerEventPass.Initial)
                                            val total = e.changes.first().position - down.position
                                            if (!HomeStore.locked && (dragged == item || total.getDistance() > viewConfiguration.touchSlop)) {
                                                menu = null
                                                sizing = null
                                                dragged = item
                                                delta = total
                                            }
                                            e.changes.forEach { it.consume() }
                                        } while (e.changes.any { it.pressed })
                                        // lepas: posisi baru langsung diterapkan
                                        if (dragged == item) {
                                            val to = moved(item)
                                            if (to != item && HomeStore.fits(to, item)) HomeStore.replace(item, to)
                                        }
                                    } finally {
                                        held = null
                                        dragged = null
                                    }
                                }
                            }
                        }
                        // supaya tahan di widget tidak ikut membuka menu layar utama
                        .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(false).consume() } },
                    Alignment.Center,
                ) {
                    val press by animateFloatAsState(
                        if (held == item || menu == item || sizing == item) .9f else 1f, spring(.5f, 600f), label = "tahan",
                    )
                    // yang bergeser hanya isinya, supaya koordinat sentuhan tetap stabil
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        scaleX = press; scaleY = press
                        if (dragged == item) { translationX = delta.x; translationY = delta.y; alpha = .85f }
                    }, Alignment.Center) {
                        if (app != null) Column(
                            Modifier.fillMaxSize().clickable { launch(app.pkg) },
                            Arrangement.Center, Alignment.CenterHorizontally,
                        ) {
                            Image(app.icon, app.label, Modifier.size(min(cw * item.w, ch * item.h) * .6f).appIcon())
                            Text(app.label, color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        } else if (item.kind == "sys") SystemWidgetBody(item.pkg.toInt())
                        else WidgetBody(item.kind, prefs)
                    }
                    // selama jari masih menempel menu tidak mengambil fokus, supaya geseran tidak terputus
                    DropdownMenu(
                        menu == item, { menu = null }, shape = RoundedCornerShape(20.dp),
                        properties = PopupProperties(focusable = held != item),
                    ) {
                        @Composable
                        fun Entry(label: String, icon: ImageVector, action: () -> Unit) = DropdownMenuItem(
                            text = { Text(label) }, leadingIcon = { Icon(icon, null, Modifier.size(20.dp), Purple) },
                            onClick = { menu = null; action() },
                        )
                        if (!HomeStore.locked) {
                            Entry("Ubah ukuran", Ic.Edit) { sizing = item; preview = item }
                            Entry(if (app != null) "Hapus ikon" else "Hapus widget", Ic.Trash) { HomeStore.remove(item) }
                        }
                        if (app != null) Entry("Info aplikasi", Ic.Info) { appInfo(ctx, app.pkg) }
                        Entry("Layar utama", Ic.Grid) { HomeStore.editor = true }
                    }
                }
            }
        }
        // mode ubah ukuran: pegangan diam di sudut lama, bingkai menunjukkan ukuran baru
        sizing?.takeIf { it in HomeStore.items }?.let { old ->
            Outline(preview ?: old, old)
            // ketuk di mana saja untuk selesai; perubahan sudah tersimpan saat pegangan dilepas
            Box(Modifier.fillMaxSize().zIndex(1.5f).pointerInput(Unit) { detectTapGestures { sizing = null } })
            listOf(false, true).forEach { end ->
                var total by remember(old) { mutableStateOf(Offset.Zero) }
                Box(
                    Modifier.zIndex(2f)
                        .offset(cw * (if (end) old.x + old.w else old.x) - 16.dp, ch * (if (end) old.y + old.h else old.y) - 16.dp)
                        .size(32.dp).background(Color.White, CircleShape)
                        .pointerInput(old) {
                            detectDragGestures(
                                onDragStart = { total = Offset.Zero; preview = old },
                                onDragEnd = {
                                    val to = preview ?: old
                                    if (to != old && HomeStore.fits(to, old)) { HomeStore.replace(old, to); sizing = to; preview = to }
                                    else preview = old
                                },
                                onDragCancel = { preview = old },
                            ) { change, amount ->
                                change.consume()
                                total += amount
                                val dx = (total.x / cwPx).roundToInt()
                                val dy = (total.y / chPx).roundToInt()
                                preview = if (end) old.copy(w = (old.w + dx).coerceIn(1, cols - old.x), h = (old.h + dy).coerceIn(1, rows - old.y))
                                else {
                                    val x = (old.x + dx).coerceIn(0, old.x + old.w - 1)
                                    val y = (old.y + dy).coerceIn(0, old.y + old.h - 1)
                                    old.copy(x = x, y = y, w = old.x + old.w - x, h = old.y + old.h - y)
                                }
                            }
                        },
                )
            }
        }
    }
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

/** Getar pendek sebagai tanda widget sudah tertahan. */
private fun vibrate(ctx: Context) {
    ctx.getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createOneShot(35, VibrationEffect.DEFAULT_AMPLITUDE))
}

@Composable
private fun Stepper(label: String, note: String, value: Int, range: IntRange, set: (Int) -> Unit) =
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FilledTonalIconButton({ set(value - 1) }, enabled = value > range.first) { Text("−", fontSize = 22.sp) }
        Text("$value", Modifier.width(44.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
        FilledTonalIconButton({ set(value + 1) }, enabled = value < range.last) { Text("+", fontSize = 22.sp) }
    }

/** Lembar bawah: ukuran kisi dan kunci tata letak (langsung diterapkan), serta pemilih ikon aplikasi. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeEditor(apps: List<App>) {
    val ctx = LocalContext.current
    if (HomeStore.editor) ModalBottomSheet(
        { HomeStore.editor = false }, containerColor = MaterialTheme.colorScheme.surfaceContainer,
        // latar tidak digelapkan pekat supaya perubahan kisi tetap terlihat
        scrimColor = Color.Black.copy(alpha = .2f),
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            Text("Layar utama", Modifier.padding(bottom = 16.dp), style = MaterialTheme.typography.headlineSmall)
            val free = !HomeStore.locked
            Card(shape = Big, colors = CardDefaults.cardColors(containerColor = Tile)) {
                val minW = HomeStore.minCols
                val minH = HomeStore.minRows
                Stepper("Lebar", "Jumlah kolom", HomeStore.cols, if (free) minW..COL_RANGE.last else HomeStore.cols..HomeStore.cols) {
                    HomeStore.resize(it, HomeStore.rows)
                }
                HorizontalDivider(color = PageBg, thickness = 2.dp)
                Stepper("Tinggi", "Jumlah baris", HomeStore.rows, if (free) minH..ROW_RANGE.last else HomeStore.rows..HomeStore.rows) {
                    HomeStore.resize(HomeStore.cols, it)
                }
            }
            Spacer(Modifier.height(10.dp))
            Card(shape = Big, colors = CardDefaults.cardColors(containerColor = Tile)) {
                Row(
                    Modifier.fillMaxWidth().toggleable(HomeStore.locked, role = Role.Switch, onValueChange = HomeStore::lock).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Kunci tata letak", style = MaterialTheme.typography.titleMedium)
                        Text("Widget tidak bisa digeser atau diubah", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(HomeStore.locked, null)
                }
            }
        }
    }
    if (HomeStore.appPicking) ModalBottomSheet(
        { HomeStore.appPicking = false }, containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        val sorted = remember(apps) { apps.sortedBy { it.label.lowercase() } }
        LazyColumn {
            items(sorted, key = { it.pkg }) { app ->
                ListItem(
                    headlineContent = { Text(app.label) },
                    leadingContent = { Image(app.icon, null, Modifier.size(40.dp).appIcon()) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable {
                        val spot = HomeStore.spot("app", app.pkg, 1, 1)
                        if (spot != null) HomeStore.add(spot)
                        else Toast.makeText(ctx, tr("Layar utama penuh"), Toast.LENGTH_SHORT).show()
                        HomeStore.appPicking = false
                    },
                )
            }
        }
    }
}

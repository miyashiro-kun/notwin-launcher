package com.ian.notwin

import android.content.*
import android.media.AudioManager
import android.view.KeyEvent
import android.widget.Toast
import android.media.MediaMetadata
import android.media.session.PlaybackState
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.*
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import android.os.SystemClock
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import java.util.Calendar
import kotlin.math.*

val Round = RoundedCornerShape(50)
val Soft get() = RoundedCornerShape(if (Theme.neo) 8.dp else if (Theme.clay) 28.dp else 24.dp)

suspend fun <T> io(block: () -> T) = withContext(Dispatchers.IO) { block() }
fun Modifier.tap(onTap: () -> Unit) = pointerInput(Unit) { detectTapGestures { onTap() } }

@Composable
@OptIn(ExperimentalFoundationApi::class)
fun AppItem(app: App, onLongClick: () -> Unit, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(app.icon, null, Modifier.size(42.dp).appIcon())
        Text(app.label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Dark)
    }
}

private val AppCell = 84.dp

@Composable
fun StartMenu(
    apps: List<App>, recent: List<App>, prefs: SharedPreferences, version: Int, query: String, onQuery: (String) -> Unit,
    focusSearch: Int, launch: (String) -> Unit, openPicker: () -> Unit, openSettings: () -> Unit, changed: () -> Unit,
    openDetail: () -> Unit, openLayouts: () -> Unit,
) {
    val ctx = LocalContext.current
    val layout = StartLayout.selected
    val focus = remember { FocusRequester() }
    var searching by remember { mutableStateOf(false) }
    // layout ringkas berpindah ke daftar lengkap lewat tombol atau pencarian
    var showAll by remember { mutableStateOf(false) }
    var focused by remember { mutableIntStateOf(0) }
    val focusManager = LocalFocusManager.current
    val inSearch = searching || query.isNotEmpty()
    fun closeSearch() { onQuery(""); focusManager.clearFocus(); showAll = false }
    BackHandler(inSearch || showAll) { closeSearch() }
    val pins = remember(version, apps) {
        prefs.getString("pins", "")!!.split(",").mapNotNull { p -> apps.find { it.pkg == p } }
    }
    fun togglePin(app: App) {
        val ids = pins.map { it.pkg }
        if (app.pkg !in ids && ids.size >= MaxPins)
            Toast.makeText(ctx, tr("Maksimal $MaxPins pin"), Toast.LENGTH_SHORT).show()
        else {
            val next = if (app.pkg in ids) ids - app.pkg else ids + app.pkg
            prefs.edit().putString("pins", next.joinToString(",")).apply()
            changed()
        }
    }
    // di luar daftar supaya cuaca tidak diambil ulang setiap kali digulir
    val wx = rememberWx(prefs, version)
    val sheet = if (Theme.clay) clayTint(.2f) else if (Theme.neo) lerp(NeoPaper, Theme.accent, if (Theme.dark) .18f else .3f) else if (Theme.gradient) gradientMid() else if (Theme.glass) glassTint(.16f, .45f) else if (Theme.dark) lerp(Color(0xFF121117), Theme.accent, .06f) else lerp(Color.White, Theme.accent, .18f)
    val state = MenuState(apps, recent, prefs, query, onQuery, pins, launch, ::togglePin, wx, openSettings, openDetail, openLayouts)
    when (layout) {
        4 -> { TabLayout(state, sheet, focusSearch); return }
        5 -> { SidebarLayout(state, sheet, focusSearch); return }
    }
    LaunchedEffect(focusSearch) { if (focusSearch > 0 && layout != 0) showAll = true }
    if (layout == 43) {
        val wantFocus = focusSearch > focused
        MetroPanel(state, sheet, showAll || inSearch, focus, wantFocus, { focused = focusSearch }, { showAll = true }) { closeSearch() }
        return
    }
    // pindah antara layout ringkas dan drawer dianimasikan: tinggi melar, isi naik/turun
    AnimatedContent(
        layout != 0 && !showAll && !inSearch,
        transitionSpec = {
            val toDrawer = !targetState
            (slideInVertically(spring(.7f, 300f)) { if (toDrawer) it / 3 else -it / 6 } +
                scaleIn(spring(.65f, 300f), .85f, TransformOrigin(.5f, 1f)) + fadeIn(tween(220, 60)))
                .togetherWith(
                    slideOutVertically(tween(260)) { if (toDrawer) -it / 8 else it / 3 } +
                        scaleOut(tween(260), .9f) + fadeOut(tween(150)),
                )
                .using(SizeTransform { _, _ -> spring(.82f, 320f) })
        },
        contentAlignment = Alignment.BottomCenter,
        label = "drawer",
    ) { home ->
        if (home) {
            HomeLayout(layout, state, sheet) { showAll = true }
            return@AnimatedContent
        }
        val born = remember { SystemClock.uptimeMillis() }
        LaunchedEffect(focusSearch) { if (focusSearch > focused) { focused = focusSearch; focus.requestFocus() } }
        var sort by remember { mutableIntStateOf(prefs.getInt("drawerSort", 0)) }
        var mode by remember { mutableIntStateOf(prefs.getInt("drawerMode", 0)) }
        val found = remember(apps, query, sort) {
            apps.filter { it.label.contains(query, true) }.let { list -> if (sort == 1) list.sortedByDescending { it.installed } else list }
        }
        val grid = rememberLazyGridState()
        LaunchedEffect(inSearch, query, sort, mode) { grid.scrollToItem(0) }
        val colors = MaterialTheme.colorScheme
        val closable = inSearch || showAll
        Column(
            Modifier.fillMaxSize().padding(start = Gap, end = Gap, top = Gap).clip(RoundedCornerShape(32.dp))
                .glassSheet(sheet).glassEdge(RoundedCornerShape(32.dp)).tap {}.padding(Gap),
        ) {
            // search bar Material 3, tombol pengaturan ada di ujung kanan
            TextField(
                query, onQuery,
                Modifier.fillMaxWidth().then(if (chunky) Modifier.padding(end = 4.dp, bottom = 4.dp).slab(Round, Tile) else Modifier)
                    .focusRequester(focus).onFocusChanged { searching = it.isFocused },
                placeholder = { Text("Cari aplikasi") },
                leadingIcon = { Icon(Ic.Search, null, Modifier.size(22.dp), colors.onSurfaceVariant) },
                trailingIcon = {
                    Box(
                        Modifier.padding(end = 8.dp).size(40.dp).slab(Round, colors.primaryContainer)
                            .clickable { if (closable) closeSearch() else openSettings() },
                        Alignment.Center,
                    ) {
                        Icon(if (closable) Ic.Close else Ic.Settings, if (closable) "Tutup" else "Pengaturan",
                            Modifier.size(20.dp), colors.onPrimaryContainer)
                    }
                },
                singleLine = true, shape = Round,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Tile, unfocusedContainerColor = Tile,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                ),
            )
            LazyVerticalGrid(
                GridCells.Fixed(4), Modifier.weight(1f).padding(top = Gap).clip(Soft),
                state = grid,
            ) {
                item(key = "widgets", span = { GridItemSpan(maxLineSpan) }) {
                    // nama lengkap supaya tidak tertukar dengan ColumnScope.AnimatedVisibility
                    androidx.compose.animation.AnimatedVisibility(
                        !inSearch && layout == 0,
                        enter = expandVertically(tween(350)) + fadeIn(tween(300)),
                        exit = shrinkVertically(tween(350)) + fadeOut(tween(200)),
                    ) {
                        CompositionLocalProvider(LocalBorn provides born) {
                            StaggerColumn(Gap, Modifier.padding(bottom = Gap)) {
                                Widgets(wx, openDetail)
                                MusicPlayer()
                                Favorites(pins, launch)
                                ShortcutButton(prefs, version, openPicker)
                            }
                        }
                    }
                }
                item(key = "title", span = { GridItemSpan(maxLineSpan) }) {
                    Row(
                        Modifier.fillMaxWidth().slab(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), Tile)
                            .padding(start = 18.dp, end = 10.dp, top = 8.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(if (query.isEmpty()) "Semua aplikasi" else "Hasil pencarian", Modifier.weight(1f),
                            color = Purple, style = MaterialTheme.typography.titleSmall)
                        DrawerChoice("Urutkan", Ic.Sort, sort, listOf("Nama (A-Z)" to Ic.Sort, "Baru dipasang" to Ic.Clock)) {
                            sort = it; prefs.edit().putInt("drawerSort", it).apply()
                        }
                        val modes = listOf("Grid" to Ic.Grid, "Daftar" to Ic.ListView, "Kategori" to Ic.Category)
                        DrawerChoice("Tampilan drawer", modes[mode.coerceIn(0, 2)].second, mode, modes) {
                            mode = it; prefs.edit().putInt("drawerMode", it).apply()
                        }
                    }
                }
                val cell: @Composable (App) -> Unit = { app ->
                    var menu by remember { mutableStateOf(false) }
                    val open = { launch(app.pkg) }
                    Box(
                        if (chunky) {
                            if (mode == 1) Modifier.padding(4.dp).slab(Soft, Tile)
                            else Modifier.height(AppCell + 8.dp).padding(4.dp).slab(Soft, Tile).padding(top = 6.dp)
                        } else if (mode == 1) Modifier.background(Tile) else Modifier.height(AppCell).background(Tile).padding(top = 6.dp),
                    ) {
                        Box(Modifier.popIn(found.indexOf(app), born)) {
                        if (mode == 1) AppRow(app, { menu = true }, open) else AppItem(app, { menu = true }, open)
                    }
                        AppMenu(app, menu, app in pins, { togglePin(app) }) { menu = false }
                    }
                }
                // sel menyambung jadi satu kartu di bawah judul; baris yang tidak penuh diisi supaya tetap utuh
                fun section(list: List<App>, id: String) {
                    items(list, key = { it.pkg }, span = { GridItemSpan(if (mode == 1) maxLineSpan else 1) }) { cell(it) }
                    val rest = if (mode == 1) 0 else (4 - list.size % 4) % 4
                    if (rest > 0) item(key = "fill $id", span = { GridItemSpan(rest) }) {
                        if (!chunky) Spacer(Modifier.height(AppCell).background(Tile))
                    }
                }
                if (mode == 2) {
                    val groups = found.groupBy { it.category }
                    AppCategories.forEach { name ->
                        val list = groups[name] ?: return@forEach
                        item(key = "cat $name", span = { GridItemSpan(maxLineSpan) }) {
                            Text("$name · ${list.size}", Modifier.fillMaxWidth().then(if (chunky) Modifier.padding(4.dp).slab(Soft, Picked) else Modifier.background(Tile))
                                .padding(start = 18.dp, top = 12.dp, bottom = 4.dp),
                                color = Dark, style = MaterialTheme.typography.labelLarge)
                        }
                        section(list, name)
                    }
                } else section(found, "all")
                if (query.isNotEmpty()) item(key = "web", span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.fillMaxWidth().then(if (chunky) Modifier.padding(4.dp).slab(Soft, Tile) else Modifier.background(Tile)).clickable { searchWeb(ctx, query) }.padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Ic.Search, null, Modifier.size(20.dp), Purple)
                        Text("Cari \"$query\" di web", Modifier.padding(start = 12.dp), color = Purple, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                item(key = "end", span = { GridItemSpan(maxLineSpan) }) {
                    if (chunky) Spacer(Modifier.height(8.dp))
                    else Box(Modifier.fillMaxWidth().height(20.dp).slab(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp), Tile))
                }
            }
        }
    }
}

/** Tombol ikon dengan menu pilihan, untuk sortir dan mode drawer. */
@Composable
fun DrawerChoice(label: String, icon: ImageVector, selected: Int, options: List<Pair<String, ImageVector>>, pick: (Int) -> Unit) {
    var show by remember { mutableStateOf(false) }
    Box {
        Box(
            Modifier.padding(start = 6.dp).size(36.dp).slab(Round, MaterialTheme.colorScheme.primaryContainer)
                .clickable { show = true },
            Alignment.Center,
        ) { Icon(icon, label, Modifier.size(20.dp), MaterialTheme.colorScheme.onPrimaryContainer) }
        DropdownMenu(show, { show = false }, shape = RoundedCornerShape(20.dp)) {
            options.forEachIndexed { i, (name, image) ->
                DropdownMenuItem(
                    text = { Text(name) },
                    leadingIcon = { Icon(image, null, Modifier.size(20.dp), Purple) },
                    trailingIcon = if (i == selected) { { Icon(Ic.Done, "Dipilih", Modifier.size(18.dp), Purple) } } else null,
                    onClick = { show = false; pick(i) },
                )
            }
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun AppRow(app: App, onLongClick: () -> Unit, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(horizontal = 18.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(app.icon, null, Modifier.size(40.dp).appIcon())
        Text(app.label, Modifier.padding(start = 16.dp), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Dark)
    }
}

@Composable
private fun Widgets(wx: Wx, openDetail: () -> Unit) {
    val style = WeatherStyle.selected
    val limit = if (isWide()) Modifier.widthIn(max = 260.dp) else Modifier
    Box(Modifier.fillMaxWidth(), Alignment.Center) {
        Row(limit.fillMaxWidth(), Arrangement.spacedBy(Gap)) {
            Square(if (style == 0) 130f else 170f, Modifier.weight(1f).rise(1, From.Left)) {
                if (style == 0) ClassicWeather(wx) else WeatherCard(style, wx, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().clickable(onClickLabel = "Detail cuaca", onClick = openDetail))
            }
            Square(130f, Modifier.weight(1f).rise(2, From.Right)) {
                if (ClockStyle.selected == 0) AnalogClock() else ClockCard(ClockStyle.selected, wx.city, Modifier.fillMaxSize())
            }
        }
    }
}

/** Aplikasi yang dipin, empat per baris. */
@Composable
private fun Favorites(pins: List<App>, launch: (String) -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = 88.dp).slab(Soft, Tile), Alignment.Center) {
        if (pins.isEmpty()) Text("Tahan aplikasi untuk pin ke favorit", color = Dark, fontSize = 13.sp)
        else Column(Modifier.padding(vertical = 4.dp)) {
            pins.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { a ->
                        Column(
                            Modifier.weight(1f).rise(4 + pins.indexOf(a), From.Pop).clip(Soft).clickable { launch(a.pkg) }.padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Image(a.icon, null, Modifier.size(46.dp).appIcon())
                            Text(a.label, Modifier.padding(horizontal = 4.dp), fontSize = 11.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis, color = Dark)
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun ShortcutButton(prefs: SharedPreferences, version: Int, openPicker: () -> Unit) {
    val ctx = LocalContext.current
    val cn = remember(version) { ComponentName.unflattenFromString(prefs.getString("activity", "")!!) }
    val name = remember(version) { prefs.getString("shortcutName", null) ?: "Buat shortcut" }
    val icon = remember(cn, IconStyle.key) {
        cn?.let { runCatching { ctx.packageManager.getActivityIcon(it).styledIcon(ctx).asImageBitmap() }.getOrNull() }
    }
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().height(56.dp).slab(Round, colors.primary)
            .clickable { if (cn == null) openPicker() else startShortcut(ctx, cn) }.padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Image(icon, null, Modifier.size(28.dp).appIcon())
        else Icon(Ic.Bolt, null, Modifier.size(22.dp), colors.onPrimary)
        Text(name, Modifier.padding(start = 10.dp), color = colors.onPrimary, style = MaterialTheme.typography.labelLarge,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Kotak 1:1; isinya dirancang pada ukuran [design] dp lalu diskalakan mengikuti lebar. */
@Composable
fun Square(design: Float, modifier: Modifier, content: @Composable () -> Unit) {
    BoxWithConstraints(modifier.aspectRatio(1f)) {
        val density = Density(constraints.maxWidth / design, 1f)
        CompositionLocalProvider(LocalDensity provides density) {
            Box(Modifier.fillMaxSize(), Alignment.Center) { content() }
        }
    }
}

@Composable
fun AnalogClock() {
    var now by remember { mutableStateOf(Calendar.getInstance()) }
    LaunchedEffect(Unit) { while (true) { now = Calendar.getInstance(); delay(1000) } }
    Canvas(Modifier.size(130.dp)) {
        val r = size.minDimension / 2
        drawCircle(Card, r)
        drawCircle(Menu, r * .9f)
        fun hand(turn: Float, len: Float, w: Float, color: Color) {
            val a = turn * 2 * PI.toFloat() - PI.toFloat() / 2
            drawLine(color, center, center + Offset(cos(a), sin(a)) * (r * len), w.dp.toPx(), StrokeCap.Round)
        }
        repeat(12) { i ->
            val a = i * PI.toFloat() / 6
            drawCircle(Dark, 2.dp.toPx(), center + Offset(cos(a), sin(a)) * (r * .78f))
        }
        val m = now[Calendar.MINUTE]
        hand((now[Calendar.HOUR] + m / 60f) / 12, .45f, 6f, Dark)
        hand(m / 60f, .68f, 4f, Purple)
        hand(now[Calendar.SECOND] / 60f, .72f, 1.5f, Color(0xFFE58A00))
    }
}

/** Seekbar ala Android 16: gelombang saat diputar, lurus saat jeda, thumb batang tegak yang diam.
 *  Gelombang mereda menjelang thumb supaya ujung garisnya selalu sejajar dengan thumb. */
@Composable
fun WaveSeekBar(
    progress: Float, playing: Boolean, color: Color = Purple, modifier: Modifier = Modifier,
    onSeek: (Float) -> Unit,
) {
    val seek by rememberUpdatedState(onSeek)
    var drag by remember { mutableStateOf<Float?>(null) }
    val thumb by animateDpAsState(if (drag == null) 4.dp else 2.dp, label = "thumb")
    val live = isLive()
    val amplitude by animateFloatAsState(if (playing && live && drag == null) 3f else 0f, label = "amplitude")
    val waving by remember { derivedStateOf { amplitude > .01f } }
    // gelombang hanya berjalan selama terlihat bergerak
    val phase = if (live && (playing || waving)) rememberInfiniteTransition(label = "wave").animateFloat(
        0f, 2 * PI.toFloat(), infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "phase",
    ) else null
    Canvas(
        modifier.fillMaxWidth().height(24.dp)
            .pointerInput(Unit) { detectTapGestures { seek((it.x / size.width).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { drag = (it.x / size.width).coerceIn(0f, 1f) },
                    onDragEnd = { drag?.let(seek); drag = null },
                    onDragCancel = { drag = null },
                ) { change, _ -> drag = (change.position.x / size.width).coerceIn(0f, 1f) }
            },
    ) {
        val pad = 6.dp.toPx()
        val width = size.width - 2 * pad
        val end = pad + width * (drag ?: progress).coerceIn(0f, 1f)
        val y = size.height / 2
        val length = 24.dp.toPx()
        val gap = 6.dp.toPx() + thumb.toPx() / 2
        val played = end - gap
        fun wave(x: Float) = y + amplitude.dp.toPx() * ((played - x) / length).coerceIn(0f, 1f) *
            sin(x / length * 2 * PI.toFloat() - (phase?.value ?: 0f))
        val path = Path().apply {
            moveTo(pad, wave(pad))
            var x = pad
            while (x < played) { x = minOf(x + 3f, played); lineTo(x, wave(x)) }
        }
        val rest = minOf(end + gap, pad + width)
        drawLine(color.copy(alpha = .28f), Offset(rest, y), Offset(pad + width, y), 4.dp.toPx(), StrokeCap.Round)
        drawCircle(color, 2.dp.toPx(), Offset(pad + width, y))
        if (played > pad) drawPath(path, color, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
        drawRoundRect(
            color, Offset(end - thumb.toPx() / 2, y - 10.dp.toPx()),
            androidx.compose.ui.geometry.Size(thumb.toPx(), 20.dp.toPx()),
            androidx.compose.ui.geometry.CornerRadius(thumb.toPx() / 2),
        )
    }
}

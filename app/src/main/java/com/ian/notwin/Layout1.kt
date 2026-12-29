package com.ian.notwin

import android.app.Activity
import android.content.*
import android.net.Uri
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Layout nomor 2 sampai 15 (nomor 1, Standar, ada di StartMenu.kt).

/** Judul bagian dengan tombol bulat di kanan. */
@Composable
private fun SectionHead(title: String, icon: ImageVector? = null, label: String = "", onClick: () -> Unit = {}) =
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        MenuLabel(title, 14, modifier = Modifier.weight(1f), bold = true)
        if (icon != null) Box(Modifier.size(34.dp).clip(Round).background(Picked).clickable(onClick = onClick), Alignment.Center) {
            Icon(icon, label, Modifier.size(18.dp), Dark)
        }
    }

fun searchWeb(c: Context, query: String) {
    runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}"))) }
        .onFailure { Toast.makeText(c, "Tidak ada browser", Toast.LENGTH_SHORT).show() }
}

@Composable
private fun SearchBar(s: MenuState, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK)
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(s.onQuery)
    }
    TextField(
        s.query, s.onQuery, modifier.fillMaxWidth(),
        placeholder = { Text("Cari aplikasi atau web", maxLines = 1) },
        leadingIcon = { Icon(Ic.Search, null, Modifier.size(22.dp), Dark) },
        trailingIcon = {
            val typing = s.query.isNotEmpty()
            IconButton({
                if (typing) s.onQuery("")
                else runCatching {
                    voice.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM))
                }.onFailure { Toast.makeText(ctx, "Pencarian suara tidak tersedia", Toast.LENGTH_SHORT).show() }
            }) { Icon(if (typing) Ic.Close else Ic.Mic, if (typing) "Hapus" else "Cari dengan suara", Modifier.size(20.dp), Dark) }
        },
        singleLine = true, shape = Round,
        colors = TextFieldDefaults.colors(focusedContainerColor = Tile, unfocusedContainerColor = Tile,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
    )
}

@Composable
private fun WeatherChip(s: MenuState, modifier: Modifier = Modifier) =
    Row(modifier.clip(Round).background(Tile).clickable(onClick = s.openDetail).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Ic.Humidity, null, Modifier.size(16.dp), Purple)
        MenuLabel("${s.wx.temp}° • Kelembapan ${s.wx.humidity}%", 12, modifier = Modifier.padding(start = 6.dp))
    }

/** Aplikasi terakhir dibuka. */
@Composable
private fun LastOpened(s: MenuState, modifier: Modifier = Modifier) {
    val last = s.recent.firstOrNull() ?: return
    Row(modifier.clip(Round).background(Picked).clickable { s.launch(last.pkg) }.padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Image(last.icon, null, Modifier.size(24.dp).appIcon())
        MenuLabel("Terakhir dibuka: ${last.label}", 12, modifier = Modifier.weight(1f, fill = false).padding(horizontal = 10.dp))
        Icon(Ic.Next, null, Modifier.size(16.dp), Dark)
    }
}

@Composable
private fun rememberSort(prefs: SharedPreferences) = remember { mutableIntStateOf(prefs.getInt("drawerSort", 0)) }

private fun List<App>.matching(query: String, sort: Int) =
    filter { it.label.contains(query, true) }.let { list -> if (sort == 1) list.sortedByDescending { it.installed } else list }

@Composable
private fun SortButton(s: MenuState, sort: MutableIntState) =
    DrawerChoice("Urutkan", Ic.Sort, sort.intValue, listOf("Nama (A-Z)" to Ic.Sort, "Baru dipasang" to Ic.Clock)) {
        sort.intValue = it; s.prefs.edit().putInt("drawerSort", it).apply()
    }

@Composable
private fun WebRow(query: String) {
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth().clip(Round).clickable { searchWeb(ctx, query) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Ic.Search, null, Modifier.size(20.dp), Purple)
        MenuLabel("Cari \"$query\" di web", 13, Purple, Modifier.padding(start = 10.dp))
    }
}

@Composable
private fun MiniControls(m: NowPlaying, color: Color) = Row(verticalAlignment = Alignment.CenterVertically) {
    PlayerListButton()
    listOf(Triple(R.drawable.ic_prev, "Sebelumnya", m.prev), Triple(if (m.playing) R.drawable.ic_pause else R.drawable.ic_play, "Putar atau jeda", m.play),
        Triple(R.drawable.ic_next, "Berikutnya", m.next)).forEach { (icon, label, click) ->
        Box(Modifier.size(40.dp).clip(Round).clickable(onClick = click), Alignment.Center) {
            Icon(painterResource(icon), label, Modifier.size(20.dp), color)
        }
    }
}

/** Kipas: busur dengan tombol utama besar menonjol di tengah. */
@Composable
private fun FanFooter(s: MenuState, openAll: () -> Unit) =
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally), Alignment.Bottom) {
        Box(Modifier.rise(7, From.Left)) {
            PowerButton { open -> Key(Ic.Power, "Daya", Modifier.size(48.dp), CircleShape, Tile, Dark, open) }
        }
        Key(Ic.Grid, "Semua aplikasi", Modifier.padding(bottom = 14.dp).rise(8, From.Pop).size(76.dp), CircleShape, Purple, OnAccent, openAll)
        Key(Ic.Settings, "Pengaturan", Modifier.rise(9, From.Right).size(48.dp), CircleShape, Tile, Dark, s.openSettings)
    }

/** Gelembung: tiga gelembung beda ukuran yang ikut mengapung. */
@Composable
private fun BubbleFooter(s: MenuState, openAll: () -> Unit) {
    val phase = rememberLoop(3600)
    fun Modifier.float(i: Int) = graphicsLayer { translationY = kotlin.math.sin(phase.value + i * 2f) * 5.dp.toPx() }
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        Box(Modifier.float(0)) { PowerButton { open -> Key(Ic.Power, "Daya", Modifier.size(52.dp), CircleShape, Tile, Dark, open) } }
        Row(Modifier.float(1).height(60.dp).clip(Round).background(Purple).clickable(onClick = openAll).padding(horizontal = 26.dp),
            verticalAlignment = Alignment.CenterVertically) { MenuLabel("${s.apps.size} aplikasi", 15, OnAccent, bold = true) }
        Key(Ic.Settings, "Pengaturan", Modifier.float(2).size(44.dp), CircleShape, Picked, Dark, s.openSettings)
    }
}

/** Ombak: geser tombolnya ke kanan untuk membuka semua aplikasi. */
@Composable
private fun SlideFooter(s: MenuState, openAll: () -> Unit) {
    val scope = rememberCoroutineScope()
    val x = remember { Animatable(0f) }
    val open by rememberUpdatedState(openAll)
    BoxWithConstraints(Modifier.fillMaxWidth().height(60.dp).clip(Round).background(Tile)) {
        val end = with(LocalDensity.current) { (maxWidth - 60.dp).toPx() }
        MenuLabel("Geser untuk semua aplikasi  ›››", 13, Purple, Modifier.align(Alignment.Center))
        Key(Ic.Grid, "Semua aplikasi", Modifier.graphicsLayer { translationX = x.value }.padding(5.dp).size(50.dp)
            .pointerInput(end) {
                detectHorizontalDragGestures(
                    onDragEnd = { scope.launch { if (x.value > end * .6f) open(); x.animateTo(0f, spring(.5f, 300f)) } },
                    onDragCancel = { scope.launch { x.animateTo(0f) } },
                ) { _, d -> scope.launch { x.snapTo((x.value + d).coerceIn(0f, end)) } }
            }, CircleShape, Purple, OnAccent, openAll)
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        Box(Modifier.weight(1f)) { PowerButton { show -> WaveKey(Ic.PowerBold, "Daya", show) } }
        Box(Modifier.weight(1f)) { WaveKey(Ic.Gear, "Pengaturan", s.openSettings) }
    }
}

/** Tombol pil footer Ombak: ikon dalam lingkaran aksen di samping label. */
@Composable
private fun WaveKey(icon: ImageVector, label: String, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().height(52.dp).clip(Round).background(Tile).clickable(onClick = onClick).padding(6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(Purple), Alignment.Center) {
            Icon(icon, null, Modifier.size(22.dp), OnAccent)
        }
        MenuLabel(label, 13, modifier = Modifier.weight(1f).padding(start = 10.dp), bold = true)
    }

/** Papan flip: tombol kotak bergaya papan keberangkatan. */
@Composable
private fun BoardFooter(s: MenuState, openAll: () -> Unit) {
    @Composable
    fun Plate(text: String, modifier: Modifier, onClick: () -> Unit) =
        Box(modifier.height(48.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF17151A)).clickable(onClick = onClick), Alignment.Center) {
            Text(text, color = Color(0xFFFFC857), fontSize = 12.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color.Black))
        }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        Box(Modifier.weight(1f).rise(7, From.Left)) { PowerButton { open -> Plate("DAYA", Modifier.fillMaxWidth(), open) } }
        Plate("SEMUA · ${s.apps.size} ›", Modifier.weight(2f).rise(8), openAll)
        Plate("ATUR", Modifier.weight(1f).rise(9, From.Right), s.openSettings)
    }
}

@Composable
fun PinnedHome(s: MenuState, openAll: () -> Unit) {
    val now = rememberNow()
    Row(Modifier.fillMaxWidth().height(96.dp), Arrangement.spacedBy(Gap)) {
        CardBox(Modifier.weight(1f).fillMaxHeight().rise(1, From.Left).clickable(onClick = s.openDetail)) {
            Spacer(Modifier.weight(1f))
            Text(ClockFont.line(now.fmt("HH:mm"), " • ${s.wx.temp}°"), color = Dark, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            MenuLabel("Titik embun ${s.wx.dew}°", 12)
            MenuLabel("Kelembapan ${s.wx.humidity}%", 12)
            Spacer(Modifier.weight(1f))
        }
        LayoutPlayer(0, Modifier.weight(1f).fillMaxHeight().rise(2, From.Right))
    }
    CardBox(Modifier.fillMaxWidth()) {
        SectionHead("Disematkan", Ic.Next, "Semua aplikasi", openAll)
        PinGrid(s.pins.take(8), s, 4)
    }
    if (s.recent.isNotEmpty()) CardBox(Modifier.fillMaxWidth()) {
        SectionHead("Terbaru & Saran")
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            s.recent.drop(1).take(6).forEach { app ->
                Row(Modifier.clip(RoundedCornerShape(14.dp)).background(Picked).clickable { s.launch(app.pkg) }.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Image(app.icon, null, Modifier.size(24.dp).appIcon())
                    MenuLabel(app.label, 12, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
        LastOpened(s, Modifier.padding(top = 8.dp))
    }
    CardBox(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(40, s.openLayouts)
            MenuLabel(StartLayout.userName, 14, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
            PowerButton(40)
            Spacer(Modifier.width(8.dp))
            CircleBtn(Ic.Settings, "Pengaturan", 40, s.openSettings)
        }
    }
    Box(Modifier.fillMaxWidth(), Alignment.Center) { AllAppsButton("Semua aplikasi", Modifier, false, openAll) }
}

@Composable
fun ClockHome(s: MenuState, openAll: () -> Unit, edit: () -> Unit) {
    val now = rememberNow()
    Row(Modifier.fillMaxWidth().height(148.dp), Arrangement.spacedBy(Gap)) {
        Column(Modifier.weight(1.8f).fillMaxHeight().rise(1, From.Left).clip(Big).background(Tile), Arrangement.Center, Alignment.CenterHorizontally) {
            Text(now.fmt("HH:mm"), color = Purple, fontSize = 58.sp, lineHeight = 64.sp, fontFamily = ClockFont.family, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            MenuLabel(now.fmt("EEE, d MMM").uppercase(), 16, Purple, bold = true)
        }
        Column(Modifier.weight(1f).fillMaxHeight().rise(2, From.Right).clip(Big).background(Tile).clickable(onClick = s.openDetail),
            Arrangement.Center, Alignment.CenterHorizontally) {
            Sprite(6, s.wx, Modifier.size(36.dp))
            Text("${s.wx.temp}°", color = Dark, fontSize = 30.sp, lineHeight = 36.sp)
            MenuLabel("Titik embun ${s.wx.dew}°", 11)
            MenuLabel("${s.wx.humidity}% Lembap", 11)
        }
    }
    LayoutPlayer(1, Modifier.fillMaxWidth())
    CardBox(Modifier.fillMaxWidth()) {
        SectionHead("Disematkan", Ic.Edit, "Edit sematan", edit)
        PinGrid(s.pins.take(4), s, 4)
    }
    BottomBar(s, "Buka Semua Aplikasi", true, openAll)
}

@Composable
fun HelloHome(s: MenuState, openAll: () -> Unit, edit: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Avatar(36, s.openLayouts)
        MenuLabel("Halo, ${StartLayout.userName}", 15, modifier = Modifier.weight(1f).padding(horizontal = 10.dp), bold = true)
        WeatherChip(s)
    }
    // kolom cari di sini hanya pintu masuk ke daftar lengkap
    Row(Modifier.fillMaxWidth().height(50.dp).clip(Round).background(Tile).clickable(onClick = openAll).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Ic.Search, null, Modifier.size(20.dp), Dark)
        MenuLabel("Cari aplikasi atau web", 14, modifier = Modifier.padding(start = 12.dp))
    }
    LayoutPlayer(2, Modifier.fillMaxWidth())
    Column {
        SectionHead("Favorit", Ic.Edit, "Edit favorit", edit)
        PinGrid(s.pins.take(6), s, 3, card = true)
    }
    if (s.recent.isNotEmpty()) Column {
        SectionHead("Lanjut Aktivitas")
        LastOpened(s, Modifier.fillMaxWidth())
    }
    BottomBar(s, "Semua Aplikasi (${s.apps.size})", false, openAll)
}

/** Layout 4: tab kategori. */
@Composable
fun TabLayout(s: MenuState, sheet: Color, focusSearch: Int) {
    val focus = remember { FocusRequester() }
    // tombol "Cari" di taskbar langsung mengarah ke kolom cari
    LaunchedEffect(focusSearch) { if (focusSearch > 0) focus.requestFocus() }
    val now = rememberNow()
    val sort = rememberSort(s.prefs)
    // null = semua, "" = favorit, selain itu nama kategori
    var tab by remember { mutableStateOf<String?>(null) }
    val searching = s.query.isNotEmpty()
    val shown = s.apps.matching(s.query, sort.intValue).filter {
        searching || tab == null || (if (tab == "") it in s.pins else it.category == tab)
    }
    MenuScene { Column(
        Modifier.fillMaxSize().padding(start = Gap, end = Gap, top = Gap).clip(RoundedCornerShape(32.dp))
            .themeBg(sheet).glassEdge(RoundedCornerShape(32.dp)).tap {}.padding(Gap),
        Arrangement.spacedBy(Gap),
    ) {
        if (!searching) {
            Row(Modifier.fillMaxWidth().rise(0, From.Left), Arrangement.SpaceBetween) {
                Row(Modifier.clip(Round).background(Tile).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Ic.Clock, null, Modifier.size(16.dp), Purple)
                    Text(ClockFont.line(now.fmt("HH:mm"), now.fmt(" • EEE, d MMM")), Modifier.padding(start = 6.dp), Dark, 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                WeatherChip(s)
            }
            LayoutPlayer(3, Modifier.fillMaxWidth().rise(2, From.Right))
        }
        Column(Modifier.weight(1f).rise(4).clip(Big).background(Tile).padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(Modifier.padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                MenuLabel(if (searching) "Hasil pencarian" else "Semua Aplikasi", 14, Purple, Modifier.weight(1f), bold = true)
                SortButton(s, sort)
            }
            if (!searching) Row(Modifier.padding(vertical = 8.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                val present = s.apps.map { it.category }.toSet()
                (listOf<String?>(null) + AppCategories.filter { it in present } + "").forEach { name ->
                    FilterChip(tab == name, { tab = name }, { Text(when (name) { null -> "Semua"; "" -> "Favorit"; else -> name.toString() }) }, shape = Round)
                }
            }
            LazyVerticalGrid(GridCells.Fixed(3), Modifier.weight(1f)) {
                items(shown, key = { it.pkg }) { app ->
                    var menu by remember { mutableStateOf(false) }
                    Box(Modifier.rise(5 + shown.indexOf(app) % 12, From.Pop)) {
                        AppItem(app, { menu = true }) { s.launch(app.pkg) }
                        AppMenu(app, menu, app in s.pins, { s.togglePin(app) }) { menu = false }
                    }
                }
                if (searching) item(span = { GridItemSpan(maxLineSpan) }) { WebRow(s.query) }
            }
        }
        SearchBar(s, Modifier.rise(6).focusRequester(focus))
        Row(Modifier.fillMaxWidth().rise(7), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            PowerButton()
            Box(Modifier.clip(Round).background(Tile).padding(horizontal = 14.dp, vertical = 8.dp)) { MenuLabel("${s.apps.size} aplikasi", 12) }
            CircleBtn(Ic.Settings, "Pengaturan", onClick = s.openSettings)
        }
    } }
}

/** Layout 5: sidebar. */
@Composable
@OptIn(ExperimentalFoundationApi::class)
fun SidebarLayout(s: MenuState, sheet: Color, focusSearch: Int) {
    val focus = remember { FocusRequester() }
    // tombol "Cari" di taskbar langsung mengarah ke kolom cari
    LaunchedEffect(focusSearch) { if (focusSearch > 0) focus.requestFocus() }
    val now = rememberNow()
    val sort = rememberSort(s.prefs)
    val searching = s.query.isNotEmpty()
    MenuScene { Row(
        Modifier.fillMaxSize().padding(start = Gap, end = Gap, top = Gap).clip(RoundedCornerShape(32.dp))
            .themeBg(sheet).glassEdge(RoundedCornerShape(32.dp)).tap {}.padding(Gap),
    ) {
        Column(Modifier.width(78.dp).fillMaxHeight().rise(0, From.Left), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(Gap)) {
                CardBox(Modifier.fillMaxWidth().rise(2, From.Pop)) {
                    listOf("HH", "mm").forEach {
                        Text(now.fmt(it), Modifier.fillMaxWidth(), Purple, 38.sp, fontFamily = ClockFont.family, fontWeight = FontWeight.Bold,
                            lineHeight = 40.sp, textAlign = TextAlign.Center)
                    }
                    Text(now.fmt("EEE, d MMM").uppercase(), Modifier.fillMaxWidth().padding(top = 6.dp), Purple, 9.sp,
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
                }
                Column(Modifier.fillMaxWidth().clip(Big).background(Tile).clickable(onClick = s.openDetail).padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    MenuLabel("${s.wx.temp}°", 24)
                    Sprite(6, s.wx, Modifier.size(32.dp))
                    MenuLabel("${s.wx.humidity}%", 16, modifier = Modifier.padding(top = 6.dp))
                    MenuLabel("Lembap", 10)
                    MenuLabel("Embun ${s.wx.dew}°", 10, modifier = Modifier.padding(top = 6.dp))
                }
            }
            Avatar(44, s.openLayouts)
            MenuLabel(StartLayout.userName, 11, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
            PowerButton()
            Spacer(Modifier.height(8.dp))
            CircleBtn(Ic.Settings, "Pengaturan", onClick = s.openSettings)
        }
        VerticalDivider(Modifier.padding(horizontal = 8.dp), color = Dark.copy(alpha = .15f))
        Column(Modifier.weight(1f), Arrangement.spacedBy(Gap)) {
            SearchBar(s, Modifier.rise(1, From.Right).focusRequester(focus))
            if (!searching) LayoutPlayer(4, Modifier.fillMaxWidth().rise(3, From.Right))
            Column(Modifier.weight(1f).rise(4).clip(Big).background(Tile).padding(8.dp)) {
                Row(Modifier.padding(start = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    MenuLabel(if (searching) "Hasil pencarian" else "Semua Aplikasi", 14, Purple, Modifier.weight(1f), bold = true)
                    SortButton(s, sort)
                }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(s.apps.matching(s.query, sort.intValue), key = { it.pkg }) { app ->
                        var menu by remember { mutableStateOf(false) }
                        Box(Modifier.rise(5 + s.apps.indexOf(app) % 10, From.Right)) {
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Picked)
                                    .combinedClickable(onClick = { s.launch(app.pkg) }, onLongClick = { menu = true })
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Image(app.icon, null, Modifier.size(32.dp).appIcon())
                                MenuLabel(app.label, 14, modifier = Modifier.padding(start = 12.dp))
                            }
                            AppMenu(app, menu, app in s.pins, { s.togglePin(app) }) { menu = false }
                        }
                    }
                    if (searching) item { WebRow(s.query) }
                }
            }
        }
    } }
}

/** Layout 6: aplikasi mengorbit jam, cincin visualizer di tengah. */
@Composable
fun OrbitHome(s: MenuState, openAll: () -> Unit) {
    val now = rememberNow()
    val m = rememberNowPlaying()
    val spin = remember { Animatable(0f) }
    LaunchedEffect(Unit) { spin.animateTo(1f, spring(.6f, 70f)) }
    val list = s.featured(8)
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f), Alignment.Center) {
        val radius = maxWidth / 2 - 30.dp
        if (MusicStyle.enabled) AudioBars(m.playing, Purple, Modifier.size(maxWidth * .56f), BarsRing)
        Column(Modifier.size(maxWidth * .38f).clip(CircleShape).background(Tile).clickable(enabled = MusicStyle.enabled, onClick = m.play),
            Arrangement.Center, Alignment.CenterHorizontally) {
            MenuLabel(now.fmt("HH:mm"), 30, Purple, bold = true, font = ClockFont.family)
            MenuLabel(if (m.playing && MusicStyle.enabled) m.title else now.fmt("EEE, d MMM"), 11, modifier = Modifier.padding(horizontal = 12.dp))
        }
        list.forEachIndexed { i, app ->
            val angle = (i * 2 * Math.PI / list.size - Math.PI / 2 - (1 - spin.value) * Math.PI).toFloat()
            LiveIcon(app, s, 52, Modifier.offset(radius * (kotlin.math.cos(angle) * spin.value), radius * (kotlin.math.sin(angle) * spin.value)))
        }
    }
    BottomBar(s, "Semua aplikasi", false, openAll)
}

/** Layout 7: ubin tak sama besar. */
@Composable
fun BentoHome(s: MenuState, openAll: () -> Unit) {
    val now = rememberNow()
    val m = rememberNowPlaying()
    val list = s.featured(6)
    Row(Modifier.fillMaxWidth().height(150.dp), Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1.5f).fillMaxHeight().clip(Big).background(Theme.accent).padding(16.dp), Arrangement.Bottom) {
            MenuLabel(now.fmt("HH:mm"), 46, OnAccent, bold = true, font = ClockFont.family)
            MenuLabel(now.fmt("EEEE, d MMMM"), 12, OnAccent)
        }
        Column(Modifier.weight(1f).fillMaxHeight().clip(CircleShape).background(Tile).clickable(onClick = s.openDetail),
            Arrangement.Center, Alignment.CenterHorizontally) {
            Sprite(6, s.wx, Modifier.size(38.dp))
            MenuLabel("${s.wx.temp}°", 30)
        }
    }
    Row(Modifier.fillMaxWidth().height(168.dp), Arrangement.spacedBy(8.dp)) {
        if (MusicStyle.enabled) {
            Column(Modifier.weight(1f).fillMaxHeight().clip(Big).background(Tile).padding(12.dp), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
                MenuLabel(m.title, 13, bold = true)
                AudioBars(m.playing, Purple, Modifier.fillMaxWidth().height(70.dp))
                MiniControls(m, Dark)
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
            list.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().weight(1f).clip(Big).background(Tile), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                    row.forEach { LiveIcon(it, s, 44) }
                }
            }
        }
    }
    BottomBar(s, "Semua aplikasi", true, openAll)
}

/** Layout 8: gaya terminal. */
@Composable
fun TerminalHome(s: MenuState, openAll: () -> Unit) {
    val now = rememberNow()
    val m = rememberNowPlaying()
    val green = lerp(Color(0xFF6CFF9A), Theme.accent, .25f)
    val head = "${StartLayout.userName.lowercase()}@notwin:~$ ls --pinned"
    var typed by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (typed < head.length) { delay(18); typed++ } }
    @Composable
    fun Line(text: String, modifier: Modifier = Modifier, color: Color = green) =
        Text(text, modifier, color, 13.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF0C120E)).padding(14.dp)) {
        Text(ClockFont.line(now.fmt("HH:mm:ss"), "  ${s.wx.temp}°C  rh=${s.wx.humidity}%"), Modifier.clickable(onClick = s.openDetail),
            Color.White.copy(alpha = .6f), 13.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Line(head.take(typed) + "▌")
        s.featured(7).forEachIndexed { i, app ->
            if (typed >= head.length) Row(Modifier.fillMaxWidth().clickable { s.launch(app.pkg) }.padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Image(app.icon, null, Modifier.size(22.dp).appIcon())
                Line("[${i + 1}] ./${app.label.lowercase().replace(' ', '-')}", Modifier.padding(start = 10.dp), Color.White)
            }
        }
        if (MusicStyle.enabled) {
            Line("$ play \"${m.title}\"", Modifier.padding(top = 8.dp))
            AudioBars(m.playing, green, Modifier.fillMaxWidth().height(44.dp), BarsBottom)
            MiniControls(m, green)
        }
        Line("$ apps --all  (${s.apps.size})", Modifier.fillMaxWidth().clickable(onClick = openAll).padding(vertical = 6.dp))
    }
    BottomBar(s, "Semua aplikasi", false, openAll)
}

/** Layout 9: tumpukan kartu yang digeser. */
@Composable
fun DeckHome(s: MenuState, openAll: () -> Unit) {
    val now = rememberNow()
    val m = rememberNowPlaying()
    val list = s.featured(8)
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        MenuLabel(now.fmt("HH:mm"), 34, Purple, bold = true, font = ClockFont.family)
        WeatherChip(s)
    }
    val pager = rememberPagerState { list.size }
    HorizontalPager(pager, Modifier.fillMaxWidth().height(210.dp), contentPadding = PaddingValues(horizontal = 76.dp)) { page ->
        val app = list[page]
        Column(Modifier.fillMaxSize().graphicsLayer {
            val off = (pager.currentPage - page + pager.currentPageOffsetFraction).coerceIn(-1.5f, 1.5f)
            rotationZ = off * -9f
            val k = 1f - kotlin.math.abs(off) * .18f
            scaleX = k; scaleY = k
            translationX = off * size.width * .12f
            alpha = 1f - kotlin.math.abs(off) * .35f
        }.clip(RoundedCornerShape(28.dp)).background(Tile).clickable { s.launch(app.pkg) },
            Arrangement.Center, Alignment.CenterHorizontally) {
            Image(app.icon, null, Modifier.size(88.dp).appIcon())
            MenuLabel(app.label, 15, modifier = Modifier.padding(12.dp), bold = true)
        }
    }
    if (MusicStyle.enabled) {
        CardBox(Modifier.fillMaxWidth()) {
            MenuLabel(m.title, 13, bold = true)
            AudioBars(m.playing, Purple, Modifier.fillMaxWidth().height(46.dp), BarsWave)
            Box(Modifier.fillMaxWidth(), Alignment.Center) { MiniControls(m, Dark) }
        }
    }
    BottomBar(s, "Semua aplikasi", true, openAll)
}

/** Layout 10: piringan hitam berputar, pelan-pelan berhenti saat dijeda. */
@Composable
fun VinylHome(s: MenuState, openAll: () -> Unit) {
    val m = rememberNowPlaying()
    val speed by animateFloatAsState(if (m.playing) 1f else 0f, tween(1100), label = "putar")
    var angle by remember { mutableFloatStateOf(0f) }
    val current by rememberUpdatedState(speed)
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) withFrameNanos { t ->
            if (last != 0L) angle = (angle + (t - last) / 1e9f * 80f * current) % 360f
            last = t
        }
    }
    if (MusicStyle.enabled) {
        Box(Modifier.fillMaxWidth().height(230.dp), Alignment.Center) {
            AudioBars(m.playing, Purple, Modifier.size(230.dp), BarsRing)
            Box(Modifier.size(158.dp).graphicsLayer { rotationZ = angle }.clip(CircleShape).background(Color(0xFF17151A))
                .clickable(onClick = m.play), Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    for (i in 1..6) drawCircle(Color.White.copy(alpha = .09f), size.minDimension / 2 * (.5f + i * .07f), style = Stroke(1.dp.toPx()))
                }
                Box(Modifier.size(74.dp).clip(CircleShape).background(Theme.accent), Alignment.Center) {
                    if (m.art != null) Image(m.art, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                    else Icon(painterResource(R.drawable.ic_music), null, Modifier.size(32.dp), OnAccent)
                }
            }
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            MenuLabel(m.title, 16, bold = true)
            MenuLabel(m.artist, 12)
            MiniControls(m, Dark)
        }
    }
    Row(Modifier.fillMaxWidth().clip(Round).background(Tile).padding(8.dp), Arrangement.SpaceEvenly) {
        s.featured(5).forEach { LiveIcon(it, s, 46) }
    }
    BottomBar(s, "Semua aplikasi", false, openAll)
}

/** Layout 11: aplikasi mekar seperti kipas dari bawah. */
@Composable
fun FanHome(s: MenuState, openAll: () -> Unit) {
    val now = rememberNow()
    val list = s.featured(8)
    BoxWithConstraints(Modifier.fillMaxWidth().height(230.dp), Alignment.BottomCenter) {
        val outer = maxWidth / 2 - 30.dp
        list.forEachIndexed { i, app ->
            val pop = rememberPop(i)
            val back = i >= 5
            val count = if (back) list.size - 5 else minOf(list.size, 5)
            val j = if (back) i - 5 else i
            val target = Math.PI * (1.0 + (j + .5) / count)
            val radius = if (back) outer * .56f else outer
            val angle = (Math.PI + (target - Math.PI) * pop.value).toFloat()
            LiveIcon(app, s, 52, Modifier.offset(radius * (kotlin.math.cos(angle) * pop.value), radius * (kotlin.math.sin(angle) * pop.value))
                .graphicsLayer { rotationZ = (1f - pop.value) * -120f })
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            MenuLabel(now.fmt("HH:mm"), 30, Purple, bold = true, font = ClockFont.family)
            MenuLabel(now.fmt("EEE, d MMM"), 11)
            Row(Modifier.padding(top = 4.dp).clip(Round).background(Tile).clickable(onClick = s.openDetail)
                .padding(horizontal = 10.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Sprite(6, s.wx, Modifier.size(20.dp))
                MenuLabel("${s.wx.temp}°", 14, modifier = Modifier.padding(start = 6.dp), bold = true)
            }
        }
    }
    LayoutPlayer(2, Modifier.fillMaxWidth())
    FanFooter(s, openAll)
}

/** Layout 12: gelembung beragam ukuran yang mengapung. */
@Composable
fun BubbleHome(s: MenuState, openAll: () -> Unit) {
    val phase = rememberLoop(5200)
    val list = s.featured(9)
    val sizes = listOf(84, 62, 70, 58, 92, 64, 72, 80, 60)
    val now = rememberNow()
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Avatar(56, s.openLayouts)
        Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp, 28.dp, 28.dp, 28.dp)).background(Tile)
            .padding(horizontal = 16.dp, vertical = 9.dp)) {
            MenuLabel(greeting(now.fmt("H").toInt()), 12)
            MenuLabel(StartLayout.userName, 18, Purple, bold = true)
        }
        Column(Modifier.size(64.dp).clip(CircleShape).background(Picked).clickable(onClick = s.openDetail),
            Arrangement.Center, Alignment.CenterHorizontally) {
            MenuLabel(now.fmt("HH:mm"), 14, bold = true, font = ClockFont.family)
            MenuLabel("${s.wx.temp}°", 12)
        }
    }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        list.chunked(3).forEachIndexed { r, row ->
            Row(Modifier.fillMaxWidth().height(96.dp), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                row.forEachIndexed { c, app ->
                    val i = r * 3 + c
                    val pop = rememberPop(i)
                    Box(Modifier.graphicsLayer {
                        scaleX = pop.value; scaleY = pop.value
                        translationY = kotlin.math.sin(phase.value + i * 1.7f) * 6.dp.toPx()
                        translationX = kotlin.math.cos(phase.value + i) * 3.dp.toPx()
                    }) { LiveIcon(app, s, sizes[i]) }
                }
            }
        }
    }
    BubbleFooter(s, openAll)
}

/** Layout 13: ikon berselancar di atas ombak. */
@Composable
fun WaveHome(s: MenuState, openAll: () -> Unit) {
    val now = rememberNow()
    val phase = rememberLoop(2800)
    val color = Purple
    Row(Modifier.fillMaxWidth().clip(Big).background(Tile).clickable(onClick = s.openDetail).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        MenuLabel(now.fmt("HH:mm"), 44, color, bold = true, font = ClockFont.family)
        Box(Modifier.padding(horizontal = 14.dp).size(2.dp, 40.dp).background(Picked))
        Column(Modifier.weight(1f)) {
            MenuLabel(now.fmt("EEEE"), 16, bold = true)
            MenuLabel(now.fmt("d MMMM"), 13)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Sprite(6, s.wx, Modifier.size(30.dp))
            MenuLabel("${s.wx.temp}°", 14, bold = true)
        }
    }
    Box(Modifier.fillMaxWidth().height(170.dp).clip(Big).background(Tile)) {
        Canvas(Modifier.fillMaxSize()) {
            for (layer in 0..2) {
                val path = Path()
                path.moveTo(0f, size.height)
                var x = 0f
                while (x <= size.width + 8f) {
                    path.lineTo(x, size.height * (.58f + layer * .11f) + kotlin.math.sin(x / size.width * 7f + phase.value + layer * 2f) * 14.dp.toPx())
                    x += 8f
                }
                path.lineTo(size.width, size.height); path.close()
                drawPath(path, color.copy(alpha = .14f + layer * .08f))
            }
        }
        Row(Modifier.fillMaxSize().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            s.featured(10).forEachIndexed { i, app ->
                val pop = rememberPop(i)
                Box(Modifier.graphicsLayer {
                    val w = phase.value + i * .9f
                    translationY = kotlin.math.sin(w) * 24.dp.toPx() + (1f - pop.value) * 160.dp.toPx()
                    rotationZ = kotlin.math.cos(w) * 12f
                }) { LiveIcon(app, s, 56) }
            }
        }
    }
    LayoutPlayer(1, Modifier.fillMaxWidth())
    SlideFooter(s, openAll)
}

/** Layout 14: ubin membalik seperti papan jadwal bandara. */
@Composable
fun FlipHome(s: MenuState, openAll: () -> Unit) {
    val now = rememberNow()
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
        now.fmt("HHmm").forEachIndexed { i, digit ->
            val turn = remember { Animatable(-90f) }
            LaunchedEffect(digit) { turn.snapTo(-90f); turn.animateTo(0f, spring(.4f, 200f)) }
            Box(Modifier.size(58.dp, 76.dp).graphicsLayer { rotationX = turn.value }.clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF17151A)), Alignment.Center) { MenuLabel(digit.toString(), 46, Color.White, bold = true, font = ClockFont.family) }
            if (i == 1) Spacer(Modifier.width(8.dp))
        }
    }
    s.featured(6).forEachIndexed { i, app ->
        val pop = rememberPop(i * 2)
        Row(Modifier.fillMaxWidth().graphicsLayer {
            rotationX = (1f - pop.value) * -90f; transformOrigin = TransformOrigin(.5f, 0f); alpha = pop.value.coerceIn(0f, 1f)
        }.clip(RoundedCornerShape(16.dp)).background(Tile).clickable { s.launch(app.pkg) }.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Image(app.icon, null, Modifier.size(30.dp).appIcon())
            MenuLabel(app.label.uppercase(), 13, modifier = Modifier.weight(1f).padding(horizontal = 12.dp), bold = true)
            Icon(Ic.Next, null, Modifier.size(16.dp), Purple)
        }
    }
    BoardFooter(s, openAll)
}

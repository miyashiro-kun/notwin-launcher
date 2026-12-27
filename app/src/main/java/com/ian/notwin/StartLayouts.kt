package com.ian.notwin

import android.app.Activity
import android.content.*
import android.graphics.BitmapFactory
import android.net.Uri
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val StartLayoutNames = listOf("Standar", "Disematkan", "Jam besar", "Halo", "Tab kategori", "Sidebar")
const val MaxPins = 8

object StartLayout {
    var selected by mutableIntStateOf(0)
    var userName by mutableStateOf("User")
    var photoVersion by mutableIntStateOf(0)
    fun load(p: SharedPreferences) {
        selected = p.getInt("startLayout", 0).coerceIn(StartLayoutNames.indices)
        userName = p.getString("userName", "User")!!
    }
}

/** Data dan aksi yang dipakai semua layout. */
class MenuState(
    val apps: List<App>, val recent: List<App>, val prefs: SharedPreferences, val query: String, val onQuery: (String) -> Unit,
    val pins: List<App>, val launch: (String) -> Unit, val togglePin: (App) -> Unit, val wx: Wx,
    val openSettings: () -> Unit, val openDetail: () -> Unit, val openLayouts: () -> Unit,
)

// ---------- potongan yang dipakai bersama ----------

@Composable
private fun rememberNow(): Date {
    val now by produceState(Date()) { while (true) { value = Date(); delay(1000 - System.currentTimeMillis() % 1000) } }
    return now
}

private fun Date.fmt(pattern: String) = SimpleDateFormat(pattern, Locale("id")).format(this)

@Composable
private fun CardBox(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.clip(Big).background(Tile).padding(12.dp), content = content)

@Composable
private fun Label(text: String, size: Int = 13, color: Color = Dark, modifier: Modifier = Modifier, bold: Boolean = false) =
    Text(text, modifier, color, size.sp, fontWeight = if (bold) FontWeight.SemiBold else null,
        lineHeight = (size + 4).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
private fun CircleBtn(icon: ImageVector, label: String, size: Int = 44, onClick: () -> Unit) =
    Box(Modifier.size(size.dp).clip(Round).background(Tile).clickable(onClick = onClick), Alignment.Center) {
        Icon(icon, label, Modifier.size((size / 2).dp), Dark)
    }

/** Mematikan layar dan membuka menu daya hanya bisa lewat ADB bawaan. */
@Composable
private fun PowerButton(size: Int = 44) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var show by remember { mutableStateOf(false) }
    fun run(command: String) {
        show = false
        scope.launch {
            val ok = io {
                Adb.shell(command)?.let { runCatching { it.inputStream.readBytes() }; it.destroy(); true } ?: false
            }
            if (!ok) Toast.makeText(ctx, "Butuh ADB tersambung. Atur di Pengaturan", Toast.LENGTH_SHORT).show()
        }
    }
    Box {
        CircleBtn(Ic.Power, "Daya", size) { show = true }
        DropdownMenu(show, { show = false }, shape = RoundedCornerShape(20.dp)) {
            DropdownMenuItem({ Text("Matikan layar") }, { run("input keyevent 223") })
            DropdownMenuItem({ Text("Menu daya") }, { run("input keyevent --longpress 26") })
        }
    }
}

fun avatarFile(c: Context) = File(c.filesDir, "avatar.jpg")

@Composable
fun Avatar(size: Int, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val photo = remember(StartLayout.photoVersion) {
        runCatching {
            val file = avatarFile(ctx)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            val options = BitmapFactory.Options().apply { inSampleSize = maxOf(1, minOf(bounds.outWidth, bounds.outHeight) / 160) }
            BitmapFactory.decodeFile(file.path, options)?.asImageBitmap()
        }.getOrNull()
    }
    Box(Modifier.size(size.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer).clickable(onClick = onClick), Alignment.Center) {
        if (photo != null) Image(photo, "Profil", Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        else Icon(Ic.Person, "Profil", Modifier.size((size * .6f).dp), Purple)
    }
}

/** Ikon aplikasi di atas ubin, tahan untuk menu. */
@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun PinTile(app: App, s: MenuState, modifier: Modifier, card: Boolean = false) {
    var menu by remember { mutableStateOf(false) }
    Box(modifier) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (card) Tile else Color.Transparent)
                .combinedClickable(onClick = { s.launch(app.pkg) }, onLongClick = { menu = true })
                .padding(vertical = if (card) 12.dp else 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (card) Image(app.icon, null, Modifier.size(36.dp).appIcon())
            else Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(Picked), Alignment.Center) {
                Image(app.icon, null, Modifier.size(40.dp).appIcon())
            }
            Label(app.label, 11, modifier = Modifier.padding(top = 5.dp, start = 4.dp, end = 4.dp))
        }
        AppMenu(app, menu, app in s.pins, { s.togglePin(app) }) { menu = false }
    }
}

@Composable
private fun PinGrid(list: List<App>, s: MenuState, columns: Int, card: Boolean = false) {
    if (list.isEmpty()) Box(Modifier.fillMaxWidth().height(64.dp), Alignment.Center) {
        Label("Tahan aplikasi atau ketuk edit untuk menyematkan", 12)
    }
    else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        list.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                row.forEach { PinTile(it, s, Modifier.weight(1f), card) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Judul bagian dengan tombol bulat di kanan. */
@Composable
private fun SectionHead(title: String, icon: ImageVector? = null, label: String = "", onClick: () -> Unit = {}) =
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Label(title, 14, modifier = Modifier.weight(1f), bold = true)
        if (icon != null) Box(Modifier.size(34.dp).clip(Round).background(Picked).clickable(onClick = onClick), Alignment.Center) {
            Icon(icon, label, Modifier.size(18.dp), Dark)
        }
    }

@Composable
private fun PinEditor(s: MenuState, close: () -> Unit) = AlertDialog(
    onDismissRequest = close,
    confirmButton = { TextButton(close) { Text("Selesai") } },
    title = { Text("Sematkan aplikasi (${s.pins.size}/$MaxPins)") },
    text = {
        LazyColumn(Modifier.heightIn(max = 360.dp)) {
            items(s.apps, key = { it.pkg }) { app ->
                Row(Modifier.fillMaxWidth().clickable { s.togglePin(app) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(app.icon, null, Modifier.size(32.dp).appIcon())
                    Label(app.label, 14, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
                    Checkbox(app in s.pins, null)
                }
            }
        }
    },
)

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
        Label("${s.wx.temp}° • Kelembapan ${s.wx.humidity}%", 12, modifier = Modifier.padding(start = 6.dp))
    }

/** Aplikasi terakhir dibuka. */
@Composable
private fun LastOpened(s: MenuState, modifier: Modifier = Modifier) {
    val last = s.recent.firstOrNull() ?: return
    Row(modifier.clip(Round).background(Picked).clickable { s.launch(last.pkg) }.padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Image(last.icon, null, Modifier.size(24.dp).appIcon())
        Label("Terakhir dibuka: ${last.label}", 12, modifier = Modifier.weight(1f, fill = false).padding(horizontal = 10.dp))
        Icon(Ic.Next, null, Modifier.size(16.dp), Dark)
    }
}

@Composable
private fun AllAppsButton(text: String, modifier: Modifier, filled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val ink = if (filled) colors.onPrimary else Dark
    Row(modifier.height(44.dp).clip(Round).background(if (filled) colors.primary else Tile).clickable(onClick = onClick).padding(horizontal = 16.dp),
        Arrangement.Center, Alignment.CenterVertically) {
        Icon(Ic.Grid, null, Modifier.size(18.dp), ink)
        Label(text, 13, ink, Modifier.padding(start = 8.dp), bold = true)
    }
}

@Composable
private fun BottomBar(s: MenuState, text: String, filled: Boolean, openAll: () -> Unit) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PowerButton()
        Box(Modifier.weight(1f).padding(horizontal = 8.dp), Alignment.Center) { AllAppsButton(text, Modifier, filled, openAll) }
        CircleBtn(Ic.Settings, "Pengaturan", onClick = s.openSettings)
    }

// ---------- layout ringkas: tingginya mengikuti isi dan menempel di bawah ----------

/** Layout 1 sampai 3. */
@Composable
fun HomeLayout(style: Int, s: MenuState, sheet: Color, openAll: () -> Unit) {
    var editing by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().padding(start = Gap, end = Gap, top = Gap).clip(RoundedCornerShape(32.dp))
            .background(sheet).tap {}.verticalScroll(rememberScrollState()).padding(Gap),
        Arrangement.spacedBy(Gap),
    ) {
        when (style) {
            1 -> PinnedHome(s, openAll)
            2 -> ClockHome(s, openAll) { editing = true }
            else -> HelloHome(s, openAll) { editing = true }
        }
    }
    if (editing) PinEditor(s) { editing = false }
}

@Composable
private fun PinnedHome(s: MenuState, openAll: () -> Unit) {
    val now = rememberNow()
    Row(Modifier.fillMaxWidth().height(96.dp), Arrangement.spacedBy(Gap)) {
        CardBox(Modifier.weight(1f).fillMaxHeight().clickable(onClick = s.openDetail)) {
            Spacer(Modifier.weight(1f))
            Label("${now.fmt("HH:mm")} • ${s.wx.temp}°", 17, bold = true)
            Label("Titik embun ${s.wx.dew}°", 12)
            Label("Kelembapan ${s.wx.humidity}%", 12)
            Spacer(Modifier.weight(1f))
        }
        LayoutPlayer(0, Modifier.weight(1f).fillMaxHeight())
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
                    Label(app.label, 12, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
        LastOpened(s, Modifier.padding(top = 8.dp))
    }
    CardBox(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(40, s.openLayouts)
            Label(StartLayout.userName, 14, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
            PowerButton(40)
            Spacer(Modifier.width(8.dp))
            CircleBtn(Ic.Settings, "Pengaturan", 40, s.openSettings)
        }
    }
    Box(Modifier.fillMaxWidth(), Alignment.Center) { AllAppsButton("Semua aplikasi", Modifier, false, openAll) }
}

@Composable
private fun ClockHome(s: MenuState, openAll: () -> Unit, edit: () -> Unit) {
    val now = rememberNow()
    Row(Modifier.fillMaxWidth().height(148.dp), Arrangement.spacedBy(Gap)) {
        Column(Modifier.weight(1.8f).fillMaxHeight().clip(Big).background(Tile), Arrangement.Center, Alignment.CenterHorizontally) {
            Text(now.fmt("HH:mm"), color = Purple, fontSize = 58.sp, lineHeight = 64.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            Label(now.fmt("EEE, d MMM").uppercase(), 16, Purple, bold = true)
        }
        Column(Modifier.weight(1f).fillMaxHeight().clip(Big).background(Tile).clickable(onClick = s.openDetail),
            Arrangement.Center, Alignment.CenterHorizontally) {
            Sprite(6, s.wx, Modifier.size(36.dp))
            Text("${s.wx.temp}°", color = Dark, fontSize = 30.sp, lineHeight = 36.sp)
            Label("Titik embun ${s.wx.dew}°", 11)
            Label("${s.wx.humidity}% Lembap", 11)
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
private fun HelloHome(s: MenuState, openAll: () -> Unit, edit: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Avatar(36, s.openLayouts)
        Label("Halo, ${StartLayout.userName}", 15, modifier = Modifier.weight(1f).padding(horizontal = 10.dp), bold = true)
        WeatherChip(s)
    }
    // kolom cari di sini hanya pintu masuk ke daftar lengkap
    Row(Modifier.fillMaxWidth().height(50.dp).clip(Round).background(Tile).clickable(onClick = openAll).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Ic.Search, null, Modifier.size(20.dp), Dark)
        Label("Cari aplikasi atau web", 14, modifier = Modifier.padding(start = 12.dp))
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

// ---------- layout penuh: daftar aplikasi langsung di dalamnya ----------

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
        Label("Cari \"$query\" di web", 13, Purple, Modifier.padding(start = 10.dp))
    }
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
    Column(
        Modifier.fillMaxSize().padding(start = Gap, end = Gap, top = Gap).clip(RoundedCornerShape(32.dp))
            .background(sheet).tap {}.padding(Gap),
        Arrangement.spacedBy(Gap),
    ) {
        if (!searching) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Row(Modifier.clip(Round).background(Tile).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Ic.Clock, null, Modifier.size(16.dp), Purple)
                    Label(now.fmt("HH:mm • EEE, d MMM"), 12, modifier = Modifier.padding(start = 6.dp))
                }
                WeatherChip(s)
            }
            LayoutPlayer(3, Modifier.fillMaxWidth())
        }
        Column(Modifier.weight(1f).clip(Big).background(Tile).padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(Modifier.padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Label(if (searching) "Hasil pencarian" else "Semua Aplikasi", 14, Purple, Modifier.weight(1f), bold = true)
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
                    Box {
                        AppItem(app, { menu = true }) { s.launch(app.pkg) }
                        AppMenu(app, menu, app in s.pins, { s.togglePin(app) }) { menu = false }
                    }
                }
                if (searching) item(span = { GridItemSpan(maxLineSpan) }) { WebRow(s.query) }
            }
        }
        SearchBar(s, Modifier.focusRequester(focus))
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            PowerButton()
            Box(Modifier.clip(Round).background(Tile).padding(horizontal = 14.dp, vertical = 8.dp)) { Label("${s.apps.size} aplikasi", 12) }
            CircleBtn(Ic.Settings, "Pengaturan", onClick = s.openSettings)
        }
    }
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
    Row(
        Modifier.fillMaxSize().padding(start = Gap, end = Gap, top = Gap).clip(RoundedCornerShape(32.dp))
            .background(sheet).tap {}.padding(Gap),
    ) {
        Column(Modifier.width(78.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(Gap)) {
                CardBox(Modifier.fillMaxWidth()) {
                    listOf("HH", "mm").forEach {
                        Text(now.fmt(it), Modifier.fillMaxWidth(), Purple, 38.sp, fontWeight = FontWeight.Bold,
                            lineHeight = 40.sp, textAlign = TextAlign.Center)
                    }
                    Text(now.fmt("EEE, d MMM").uppercase(), Modifier.fillMaxWidth().padding(top = 6.dp), Purple, 9.sp,
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
                }
                Column(Modifier.fillMaxWidth().clip(Big).background(Tile).clickable(onClick = s.openDetail).padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Label("${s.wx.temp}°", 24)
                    Sprite(6, s.wx, Modifier.size(32.dp))
                    Label("${s.wx.humidity}%", 16, modifier = Modifier.padding(top = 6.dp))
                    Label("Lembap", 10)
                    Label("Embun ${s.wx.dew}°", 10, modifier = Modifier.padding(top = 6.dp))
                }
            }
            Avatar(44, s.openLayouts)
            Label(StartLayout.userName, 11, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
            PowerButton()
            Spacer(Modifier.height(8.dp))
            CircleBtn(Ic.Settings, "Pengaturan", onClick = s.openSettings)
        }
        VerticalDivider(Modifier.padding(horizontal = 8.dp), color = Dark.copy(alpha = .15f))
        Column(Modifier.weight(1f), Arrangement.spacedBy(Gap)) {
            SearchBar(s, Modifier.focusRequester(focus))
            if (!searching) LayoutPlayer(4, Modifier.fillMaxWidth())
            Column(Modifier.weight(1f).clip(Big).background(Tile).padding(8.dp)) {
                Row(Modifier.padding(start = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Label(if (searching) "Hasil pencarian" else "Semua Aplikasi", 14, Purple, Modifier.weight(1f), bold = true)
                    SortButton(s, sort)
                }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(s.apps.matching(s.query, sort.intValue), key = { it.pkg }) { app ->
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Picked)
                                    .combinedClickable(onClick = { s.launch(app.pkg) }, onLongClick = { menu = true })
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Image(app.icon, null, Modifier.size(32.dp).appIcon())
                                Label(app.label, 14, modifier = Modifier.padding(start = 12.dp))
                            }
                            AppMenu(app, menu, app in s.pins, { s.togglePin(app) }) { menu = false }
                        }
                    }
                    if (searching) item { WebRow(s.query) }
                }
            }
        }
    }
}

// ---------- halaman pilihan ----------

@Composable
fun StartLayoutScreen(prefs: SharedPreferences, close: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val ok = io {
                runCatching {
                    ctx.contentResolver.openInputStream(uri)!!.use { input -> avatarFile(ctx).outputStream().use { input.copyTo(it) } }
                }.isSuccess
            }
            if (ok) StartLayout.photoVersion++ else Toast.makeText(ctx, "Gagal membuka foto", Toast.LENGTH_SHORT).show()
        }
    }
    BackHandler(onBack = close)
    Surface(Modifier.fillMaxSize(), color = PageBg) {
        LazyVerticalGrid(
            GridCells.Fixed(2), Modifier.safeDrawingPadding().imePadding().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    TopBar(close)
                    PageTitle("Layout start menu", "Ketuk susunan yang ingin dipakai")
                }
            }
            items(StartLayoutNames.size) { i ->
                StyleCard(StartLayoutNames[i], StartLayout.selected == i, {
                    StartLayout.selected = i; prefs.edit().putInt("startLayout", i).apply()
                }) { Skeleton(200f, 300f, layoutBones(i), background = Picked) }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.fillMaxWidth().clip(Big).background(Tile).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(56) { photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    TextField(
                        StartLayout.userName,
                        { StartLayout.userName = it.take(20); prefs.edit().putString("userName", it.take(20)).apply() },
                        Modifier.weight(1f).padding(start = 14.dp), label = { Text("Nama di start menu") }, singleLine = true,
                        colors = TextFieldDefaults.colors(focusedContainerColor = Tile, unfocusedContainerColor = Tile),
                    )
                }
            }
        }
    }
}

/** Kartu pilihan berisi pratinjau kerangka. */
@Composable
fun StyleCard(name: String, on: Boolean, pick: () -> Unit, preview: @Composable () -> Unit) =
    Column(
        Modifier.fillMaxWidth().clip(Big).background(if (on) Picked else Tile)
            .border(2.dp, if (on) Theme.accent else Color.Transparent, Big).clickable(onClick = pick).padding(10.dp),
    ) {
        preview()
        Row(Modifier.padding(top = 8.dp).height(20.dp), verticalAlignment = Alignment.CenterVertically) {
            if (on) Icon(Ic.Done, "Dipilih", Modifier.padding(end = 6.dp).size(18.dp), Theme.accent)
            Label(name, 13, MaterialTheme.colorScheme.onSurface, bold = true)
        }
    }

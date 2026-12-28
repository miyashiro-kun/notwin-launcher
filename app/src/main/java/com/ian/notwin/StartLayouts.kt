package com.ian.notwin

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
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
import androidx.compose.ui.res.painterResource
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

val StartLayoutNames = listOf("Standar", "Disematkan", "Jam besar", "Halo", "Tab kategori", "Sidebar", "Orbit", "Bento", "Terminal", "Tumpukan kartu", "Piringan hitam", "Kipas", "Gelembung", "Ombak", "Papan flip", "Bentuk hidup", "Dasbor", "Majalah", "Laci halaman", "Linimasa", "Pusat kendali", "Mozaik ekspresif", "Karusel widget", "Kolase miring", "Akordeon", "Rel samping", "Roda putar", "Geser kartu", "Kaca pembesar", "Katapel", "Radar", "Mesin slot", "Telepon putar", "Piano", "Jendela timbul", "Pulau melayang", "Kotak surat", "Tiket")
const val MaxPins = 8

/** Layout tanpa kartu pembungkus. */
private val FloatingLayouts = setOf(34, 35, 37)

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
private fun PowerButton(size: Int = 44, trigger: (@Composable (() -> Unit) -> Unit)? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var show by remember { mutableStateOf(false) }
    fun run(command: String) {
        show = false
        scope.launch {
            val ok = io {
                Adb.shell(command)?.let { runCatching { it.inputStream.readBytes() }; it.destroy(); true } ?: false
            }
            if (!ok) Toast.makeText(ctx, "Butuh root atau ADB. Atur di Pengaturan", Toast.LENGTH_SHORT).show()
        }
    }
    Box {
        if (trigger != null) trigger { show = true } else CircleBtn(Ic.Power, "Daya", size) { show = true }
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
    Box(modifier.rise(2 + s.pins.indexOf(app).coerceAtLeast(0), From.Pop)) {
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

/** Baris bawah: bentuknya berbeda tiap layout. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BottomBar(s: MenuState, text: String, filled: Boolean, openAll: () -> Unit) {
    val power: @Composable (Modifier) -> Unit = { m ->
        PowerButton { open -> Key(Ic.Power, "Daya", m, CircleShape, Tile, Dark, open) }
    }
    Box(Modifier.fillMaxWidth().rise(7)) {
        when (StartLayout.selected % 5) {
            // tombol melayang yang mekar
            0 -> {
                var open by remember { mutableStateOf(false) }
                val turn by animateFloatAsState(if (open) 135f else 0f, spring(.5f, 300f), label = "putar")
                Row(Modifier.fillMaxWidth().animateContentSize(), Arrangement.spacedBy(8.dp, Alignment.End), Alignment.CenterVertically) {
                    if (open) {
                        power(Modifier.size(48.dp))
                        Key(Ic.Settings, "Pengaturan", Modifier.size(48.dp), CircleShape, Tile, Dark, s.openSettings)
                        AllAppsButton("Semua", Modifier, filled, openAll)
                    }
                    Box(Modifier.size(58.dp).graphicsLayer { rotationZ = turn }.clip(RoundedCornerShape(20.dp)).background(Purple)
                        .clickable { open = !open }, Alignment.Center) { Text("+", color = OnAccent, fontSize = 30.sp) }
                }
            }
            // satu pil: ketuk untuk semua, geser kiri daya, geser kanan pengaturan
            1 -> PowerButton { showPower ->
                val x = remember { Animatable(0f) }
                val scope = rememberCoroutineScope()
                Box(Modifier.fillMaxWidth().height(56.dp).clip(Round).background(Tile), Alignment.Center) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), Arrangement.SpaceBetween) {
                        Icon(Ic.Settings, null, Modifier.size(20.dp), Purple)
                        Icon(Ic.Power, null, Modifier.size(20.dp), Purple)
                    }
                    Box(Modifier.graphicsLayer { translationX = x.value }.size(180.dp, 48.dp).clip(Round).background(Purple)
                        .clickable(onClick = openAll).pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragCancel = { scope.launch { x.animateTo(0f) } },
                                onDragEnd = {
                                    if (x.value > 50.dp.toPx()) s.openSettings() else if (x.value < -50.dp.toPx()) showPower()
                                    scope.launch { x.animateTo(0f, spring(.5f, 300f)) }
                                },
                            ) { c, d -> c.consume(); scope.launch { x.snapTo((x.value + d).coerceIn(-90.dp.toPx(), 90.dp.toPx())) } }
                        }, Alignment.Center) { Text("‹ Geser ›", color = OnAccent, fontWeight = FontWeight.Bold) }
                }
            }
            // blok asimetris
            2 -> Row(Modifier.fillMaxWidth().height(96.dp), Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(40.dp, 12.dp, 40.dp, 12.dp)).background(Purple)
                    .clickable(onClick = openAll), Arrangement.Center, Alignment.CenterHorizontally) {
                    Text("${s.apps.size}", color = OnAccent, fontSize = 32.sp, fontWeight = FontWeight.Black)
                    Text("aplikasi", color = OnAccent, fontSize = 12.sp)
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    power(Modifier.size(64.dp, 44.dp))
                    Key(Ic.Settings, "Pengaturan", Modifier.size(64.dp, 44.dp), RoundedCornerShape(14.dp), Picked, Dark, s.openSettings)
                }
            }
            // gagang: tarik ke atas atau ketuk; tahan untuk pengaturan
            3 -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clip(Big).combinedClickable(onClick = openAll, onLongClick = s.openSettings)
                    .pointerInput(Unit) { detectVerticalDragGestures { c, d -> if (d < -12f) { c.consume(); openAll() } } }
                    .padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(72.dp, 6.dp).clip(Round).background(Purple))
                    Text("Tarik · tahan untuk atur", Modifier.padding(top = 8.dp), Dark, 12.sp)
                }
                power(Modifier.size(40.dp))
            }
            // tumpukan gelembung bertumpang tindih
            else -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy((-10).dp), Alignment.CenterVertically) {
                Key(Ic.Grid, "Semua aplikasi", Modifier.size(72.dp), CircleShape, Purple, OnAccent, openAll)
                Key(Ic.Settings, "Pengaturan", Modifier.offset(y = 14.dp).size(52.dp), CircleShape, Picked, Dark, s.openSettings)
                power(Modifier.offset(y = (-8).dp).size(44.dp))
            }
        }
    }
}

// ---------- layout ringkas: tingginya mengikuti isi dan menempel di bawah ----------

/** Layout ringkas: 1 sampai 3 dan 6 sampai 10. */
@Composable
fun HomeLayout(style: Int, s: MenuState, sheet: Color, openAll: () -> Unit) {
    var editing by remember { mutableStateOf(false) }
    MenuScene {
      StaggerColumn(
        Gap,
        Modifier.fillMaxWidth().padding(start = Gap, end = Gap, top = Gap)
            // layout melayang menggambar permukaannya sendiri supaya bisa keluar dari kartu
            .then(if (style in FloatingLayouts) Modifier.verticalScroll(rememberScrollState())
                else Modifier.clip(RoundedCornerShape(32.dp)).background(sheet).tap {}
                    .verticalScroll(rememberScrollState()).padding(Gap)),
      ) {
        when (style) {
            1 -> PinnedHome(s, openAll)
            2 -> ClockHome(s, openAll) { editing = true }
            3 -> HelloHome(s, openAll) { editing = true }
            6 -> OrbitHome(s, openAll)
            7 -> BentoHome(s, openAll)
            8 -> TerminalHome(s, openAll)
            9 -> DeckHome(s, openAll)
            10 -> VinylHome(s, openAll)
            11 -> FanHome(s, openAll)
            12 -> BubbleHome(s, openAll)
            13 -> WaveHome(s, openAll)
            14 -> FlipHome(s, openAll)
            15 -> MorphHome(s, openAll)
            16 -> DashboardHome(s, openAll)
            17 -> MagazineHome(s, openAll)
            18 -> PagedHome(s, openAll)
            19 -> TimelineHome(s, openAll)
            21 -> MosaicHome(s, openAll)
            22 -> CarouselHome(s, openAll)
            23 -> CollageHome(s, openAll)
            24 -> AccordionHome(s, openAll)
            25 -> RailHome(s, openAll)
            26 -> WheelHome(s, openAll)
            27 -> SwipeHome(s, openAll)
            28 -> LensHome(s, openAll)
            29 -> SlingHome(s, openAll)
            30 -> RadarHome(s, openAll)
            31 -> SlotHome(s, openAll)
            32 -> DialHome(s, openAll)
            33 -> PianoHome(s, openAll)
            34 -> PopHome(s, sheet, openAll)
            35 -> IslandHome(s, openAll)
            36 -> InboxHome(s, openAll)
            37 -> TicketHome(s, sheet, openAll)
            else -> ControlHome(s, openAll)
        }
      }
    }
    if (editing) PinEditor(s) { editing = false }
}

@Composable
private fun PinnedHome(s: MenuState, openAll: () -> Unit) {
    val now = rememberNow()
    Row(Modifier.fillMaxWidth().height(96.dp), Arrangement.spacedBy(Gap)) {
        CardBox(Modifier.weight(1f).fillMaxHeight().rise(1, From.Left).clickable(onClick = s.openDetail)) {
            Spacer(Modifier.weight(1f))
            Label("${now.fmt("HH:mm")} • ${s.wx.temp}°", 17, bold = true)
            Label("Titik embun ${s.wx.dew}°", 12)
            Label("Kelembapan ${s.wx.humidity}%", 12)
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
        Column(Modifier.weight(1.8f).fillMaxHeight().rise(1, From.Left).clip(Big).background(Tile), Arrangement.Center, Alignment.CenterHorizontally) {
            Text(now.fmt("HH:mm"), color = Purple, fontSize = 58.sp, lineHeight = 64.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            Label(now.fmt("EEE, d MMM").uppercase(), 16, Purple, bold = true)
        }
        Column(Modifier.weight(1f).fillMaxHeight().rise(2, From.Right).clip(Big).background(Tile).clickable(onClick = s.openDetail),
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
    MenuScene { Column(
        Modifier.fillMaxSize().padding(start = Gap, end = Gap, top = Gap).clip(RoundedCornerShape(32.dp))
            .background(sheet).tap {}.padding(Gap),
        Arrangement.spacedBy(Gap),
    ) {
        if (!searching) {
            Row(Modifier.fillMaxWidth().rise(0, From.Left), Arrangement.SpaceBetween) {
                Row(Modifier.clip(Round).background(Tile).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Ic.Clock, null, Modifier.size(16.dp), Purple)
                    Label(now.fmt("HH:mm • EEE, d MMM"), 12, modifier = Modifier.padding(start = 6.dp))
                }
                WeatherChip(s)
            }
            LayoutPlayer(3, Modifier.fillMaxWidth().rise(2, From.Right))
        }
        Column(Modifier.weight(1f).rise(4).clip(Big).background(Tile).padding(horizontal = 10.dp, vertical = 8.dp)) {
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
            Box(Modifier.clip(Round).background(Tile).padding(horizontal = 14.dp, vertical = 8.dp)) { Label("${s.apps.size} aplikasi", 12) }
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
            .background(sheet).tap {}.padding(Gap),
    ) {
        Column(Modifier.width(78.dp).fillMaxHeight().rise(0, From.Left), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(Gap)) {
                CardBox(Modifier.fillMaxWidth().rise(2, From.Pop)) {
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
            SearchBar(s, Modifier.rise(1, From.Right).focusRequester(focus))
            if (!searching) LayoutPlayer(4, Modifier.fillMaxWidth().rise(3, From.Right))
            Column(Modifier.weight(1f).rise(4).clip(Big).background(Tile).padding(8.dp)) {
                Row(Modifier.padding(start = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Label(if (searching) "Hasil pencarian" else "Semua Aplikasi", 14, Purple, Modifier.weight(1f), bold = true)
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
                                Label(app.label, 14, modifier = Modifier.padding(start = 12.dp))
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

// ---------- layout unik 6 sampai 10 ----------

private fun MenuState.featured(n: Int) =
    (pins + apps.filter { a -> recent.any { it.pkg == a.pkg } } + apps).distinctBy { it.pkg }.take(n)

/** Ikon yang bisa diketuk, tahan untuk menu. */
@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun LiveIcon(app: App, s: MenuState, size: Int, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(30)) {
    var menu by remember { mutableStateOf(false) }
    Box(modifier.rise(2 + s.apps.indexOf(app) % 8, From.Pop).size(size.dp).clip(shape).background(Picked)
        .combinedClickable(onClick = { s.launch(app.pkg) }, onLongClick = { menu = true }), Alignment.Center) {
        Image(app.icon, app.label, Modifier.size((size * .68f).dp).then(if (shape == CircleShape) Modifier.clip(CircleShape) else Modifier.appIcon()))
        AppMenu(app, menu, app in s.pins, { s.togglePin(app) }) { menu = false }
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

/** Layout 6: aplikasi mengorbit jam, cincin visualizer di tengah. */
@Composable
private fun OrbitHome(s: MenuState, openAll: () -> Unit) {
    val now = rememberNow()
    val m = rememberNowPlaying()
    val spin = remember { Animatable(0f) }
    LaunchedEffect(Unit) { spin.animateTo(1f, spring(.6f, 70f)) }
    val list = s.featured(8)
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f), Alignment.Center) {
        val radius = maxWidth / 2 - 30.dp
        AudioBars(m.playing, Purple, Modifier.size(maxWidth * .56f), BarsRing)
        Column(Modifier.size(maxWidth * .38f).clip(CircleShape).background(Tile).clickable(onClick = m.play),
            Arrangement.Center, Alignment.CenterHorizontally) {
            Label(now.fmt("HH:mm"), 30, Purple, bold = true)
            Label(if (m.playing) m.title else now.fmt("EEE, d MMM"), 11, modifier = Modifier.padding(horizontal = 12.dp))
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
private fun BentoHome(s: MenuState, openAll: () -> Unit) {
    val now = rememberNow()
    val m = rememberNowPlaying()
    val list = s.featured(6)
    Row(Modifier.fillMaxWidth().height(150.dp), Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1.5f).fillMaxHeight().clip(Big).background(Theme.accent).padding(16.dp), Arrangement.Bottom) {
            Label(now.fmt("HH:mm"), 46, OnAccent, bold = true)
            Label(now.fmt("EEEE, d MMMM"), 12, OnAccent)
        }
        Column(Modifier.weight(1f).fillMaxHeight().clip(CircleShape).background(Tile).clickable(onClick = s.openDetail),
            Arrangement.Center, Alignment.CenterHorizontally) {
            Sprite(6, s.wx, Modifier.size(38.dp))
            Label("${s.wx.temp}°", 30)
        }
    }
    Row(Modifier.fillMaxWidth().height(168.dp), Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight().clip(Big).background(Tile).padding(12.dp), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
            Label(m.title, 13, bold = true)
            AudioBars(m.playing, Purple, Modifier.fillMaxWidth().height(70.dp))
            MiniControls(m, Dark)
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
private fun TerminalHome(s: MenuState, openAll: () -> Unit) {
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
        Line("${now.fmt("HH:mm:ss")}  ${s.wx.temp}°C  rh=${s.wx.humidity}%", Modifier.clickable(onClick = s.openDetail), Color.White.copy(alpha = .6f))
        Line(head.take(typed) + "▌")
        s.featured(7).forEachIndexed { i, app ->
            if (typed >= head.length) Row(Modifier.fillMaxWidth().clickable { s.launch(app.pkg) }.padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Image(app.icon, null, Modifier.size(22.dp).appIcon())
                Line("[${i + 1}] ./${app.label.lowercase().replace(' ', '-')}", Modifier.padding(start = 10.dp), Color.White)
            }
        }
        Line("$ play \"${m.title}\"", Modifier.padding(top = 8.dp))
        AudioBars(m.playing, green, Modifier.fillMaxWidth().height(44.dp), BarsBottom)
        MiniControls(m, green)
        Line("$ apps --all  (${s.apps.size})", Modifier.fillMaxWidth().clickable(onClick = openAll).padding(vertical = 6.dp))
    }
    BottomBar(s, "Semua aplikasi", false, openAll)
}

/** Layout 9: tumpukan kartu yang digeser. */
@Composable
private fun DeckHome(s: MenuState, openAll: () -> Unit) {
    val now = rememberNow()
    val m = rememberNowPlaying()
    val list = s.featured(8)
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Label(now.fmt("HH:mm"), 34, Purple, bold = true)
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
            Label(app.label, 15, modifier = Modifier.padding(12.dp), bold = true)
        }
    }
    CardBox(Modifier.fillMaxWidth()) {
        Label(m.title, 13, bold = true)
        AudioBars(m.playing, Purple, Modifier.fillMaxWidth().height(46.dp), BarsWave)
        Box(Modifier.fillMaxWidth(), Alignment.Center) { MiniControls(m, Dark) }
    }
    BottomBar(s, "Semua aplikasi", true, openAll)
}

/** Layout 10: piringan hitam berputar, pelan-pelan berhenti saat dijeda. */
@Composable
private fun VinylHome(s: MenuState, openAll: () -> Unit) {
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
        Label(m.title, 16, bold = true)
        Label(m.artist, 12)
        MiniControls(m, Dark)
    }
    Row(Modifier.fillMaxWidth().clip(Round).background(Tile).padding(8.dp), Arrangement.SpaceEvenly) {
        s.featured(5).forEach { LiveIcon(it, s, 46) }
    }
    BottomBar(s, "Semua aplikasi", false, openAll)
}

// ---------- layout ekspresif 11 sampai 15 ----------

/** 0 ke 1 dengan pegas memantul, berurutan menurut [i]. */
@Composable
private fun rememberPop(i: Int): Animatable<Float, AnimationVector1D> {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(i * 45L); a.animateTo(1f, spring(.45f, 220f)) }
    return a
}

@Composable
private fun rememberLoop(millis: Int): State<Float> = rememberInfiniteTransition(label = "loop")
    .animateFloat(0f, 2 * Math.PI.toFloat(), infiniteRepeatable(tween(millis, easing = LinearEasing)), label = "fase")

/** Layout 11: aplikasi mekar seperti kipas dari bawah. */
@Composable
private fun FanHome(s: MenuState, openAll: () -> Unit) {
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
            Label(now.fmt("HH:mm"), 30, Purple, bold = true)
            Label(now.fmt("EEE, d MMM"), 11)
            Row(Modifier.padding(top = 4.dp).clip(Round).background(Tile).clickable(onClick = s.openDetail)
                .padding(horizontal = 10.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Sprite(6, s.wx, Modifier.size(20.dp))
                Label("${s.wx.temp}°", 14, modifier = Modifier.padding(start = 6.dp), bold = true)
            }
        }
    }
    LayoutPlayer(2, Modifier.fillMaxWidth())
    FanFooter(s, openAll)
}

/** Layout 12: gelembung beragam ukuran yang mengapung. */
@Composable
private fun BubbleHome(s: MenuState, openAll: () -> Unit) {
    val phase = rememberLoop(5200)
    val list = s.featured(9)
    val sizes = listOf(84, 62, 70, 58, 92, 64, 72, 80, 60)
    val now = rememberNow()
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Avatar(56, s.openLayouts)
        Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp, 28.dp, 28.dp, 28.dp)).background(Tile)
            .padding(horizontal = 16.dp, vertical = 9.dp)) {
            Label(greeting(now.fmt("H").toInt()), 12)
            Label(StartLayout.userName, 18, Purple, bold = true)
        }
        Column(Modifier.size(64.dp).clip(CircleShape).background(Picked).clickable(onClick = s.openDetail),
            Arrangement.Center, Alignment.CenterHorizontally) {
            Label(now.fmt("HH:mm"), 14, bold = true)
            Label("${s.wx.temp}°", 12)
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
private fun WaveHome(s: MenuState, openAll: () -> Unit) {
    val now = rememberNow()
    val phase = rememberLoop(2800)
    val color = Purple
    Row(Modifier.fillMaxWidth().clip(Big).background(Tile).clickable(onClick = s.openDetail).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Label(now.fmt("HH:mm"), 44, color, bold = true)
        Box(Modifier.padding(horizontal = 14.dp).size(2.dp, 40.dp).background(Picked))
        Column(Modifier.weight(1f)) {
            Label(now.fmt("EEEE"), 16, bold = true)
            Label(now.fmt("d MMMM"), 13)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Sprite(6, s.wx, Modifier.size(30.dp))
            Label("${s.wx.temp}°", 14, bold = true)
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
private fun FlipHome(s: MenuState, openAll: () -> Unit) {
    val now = rememberNow()
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
        now.fmt("HHmm").forEachIndexed { i, digit ->
            val turn = remember { Animatable(-90f) }
            LaunchedEffect(digit) { turn.snapTo(-90f); turn.animateTo(0f, spring(.4f, 200f)) }
            Box(Modifier.size(58.dp, 76.dp).graphicsLayer { rotationX = turn.value }.clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF17151A)), Alignment.Center) { Label(digit.toString(), 46, Color.White, bold = true) }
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
            Label(app.label.uppercase(), 13, modifier = Modifier.weight(1f).padding(horizontal = 12.dp), bold = true)
            Icon(Ic.Next, null, Modifier.size(16.dp), Purple)
        }
    }
    BoardFooter(s, openAll)
}

/** Layout 15: ubin yang bentuknya terus berubah. */
@Composable
private fun MorphHome(s: MenuState, openAll: () -> Unit) {
    val now = rememberNow()
    val phase = rememberLoop(6000)
    fun morph(i: Int): RoundedCornerShape {
        fun c(k: Int) = (32 + 18 * kotlin.math.sin(phase.value + i + k * 1.6f)).toInt()
        return RoundedCornerShape(c(0), c(1), c(2), c(3))
    }
    Box(Modifier.fillMaxWidth().height(160.dp), Alignment.Center) {
        val color = Theme.accent
        Canvas(Modifier.size(150.dp)) {
            rotate(phase.value * 57.2958f) {
                for (i in 0..7) rotate(i * 45f) { drawCircle(color, size.minDimension * .2f, center.copy(y = size.minDimension * .22f)) }
            }
            drawCircle(color, size.minDimension * .36f)
        }
        Label(now.fmt("HH:mm"), 34, OnAccent, bold = true)
    }
    s.featured(8).chunked(4).forEachIndexed { r, row ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            row.forEachIndexed { c, app ->
                val i = r * 4 + c
                val pop = rememberPop(i)
                Box(Modifier.weight(1f).aspectRatio(1f).graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                    .clip(morph(i)).background(Picked).clickable { s.launch(app.pkg) }, Alignment.Center) {
                    Image(app.icon, app.label, Modifier.size(44.dp).appIcon())
                }
            }
            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    ShapeFooter(s, openAll)
}

// ---------- baris bawah khas tiap layout ekspresif ----------

@Composable
private fun Key(icon: ImageVector, label: String, modifier: Modifier, shape: Shape, bg: Color, ink: Color, onClick: () -> Unit) =
    Box(modifier.clip(shape).background(bg).clickable(onClick = onClick), Alignment.Center) {
        Icon(icon, label, Modifier.size(22.dp), ink)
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
            verticalAlignment = Alignment.CenterVertically) { Label("${s.apps.size} aplikasi", 15, OnAccent, bold = true) }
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
        Label("Geser untuk semua aplikasi  ›››", 13, Purple, Modifier.align(Alignment.Center))
        Key(Ic.Grid, "Semua aplikasi", Modifier.graphicsLayer { translationX = x.value }.padding(5.dp).size(50.dp)
            .pointerInput(end) {
                detectHorizontalDragGestures(
                    onDragEnd = { scope.launch { if (x.value > end * .6f) open(); x.animateTo(0f, spring(.5f, 300f)) } },
                    onDragCancel = { scope.launch { x.animateTo(0f) } },
                ) { _, d -> scope.launch { x.snapTo((x.value + d).coerceIn(0f, end)) } }
            }, CircleShape, Purple, OnAccent, openAll)
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        PowerButton { show -> Label("⏻  Daya", 13, modifier = Modifier.clip(Round).clickable(onClick = show).padding(12.dp)) }
        Label("Pengaturan  ⚙", 13, modifier = Modifier.clip(Round).clickable(onClick = s.openSettings).padding(12.dp))
    }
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

/** Bentuk hidup: tiap tombol punya bentuk sendiri yang bergerak. */
@Composable
private fun ShapeFooter(s: MenuState, openAll: () -> Unit) {
    val phase = rememberLoop(4000)
    val corner = (30 + 20 * kotlin.math.sin(phase.value)).toInt()
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        PowerButton { open ->
            Key(Ic.Power, "Daya", Modifier.size(56.dp), RoundedCornerShape(50, 50, 12, 50), Picked, Dark, open)
        }
        Row(Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(corner, 50 - corner, corner, 50 - corner))
            .background(Purple).clickable(onClick = openAll), Arrangement.Center, Alignment.CenterVertically) {
            Label("Semua aplikasi", 14, OnAccent, bold = true)
        }
        Box(Modifier.size(56.dp), Alignment.Center) {
            Box(Modifier.matchParentSize().graphicsLayer { rotationZ = phase.value * 57.2958f }
                .clip(RoundedCornerShape(34)).background(Picked))
            Key(Ic.Settings, "Pengaturan", Modifier.size(56.dp), CircleShape, Color.Transparent, Dark, s.openSettings)
        }
    }
}

// ---------- layout 16 sampai 20 ----------

private fun greeting(hour: Int) = when (hour) {
    in 4..10 -> "Selamat pagi"
    in 11..14 -> "Selamat siang"
    in 15..17 -> "Selamat sore"
    else -> "Selamat malam"
}

/** Pemandangan sesuai waktu: langit, matahari atau bulan, dan dua bukit. */
@Composable
private fun DayScene(hour: Int, modifier: Modifier) = Canvas(modifier) {
    val night = hour !in 4..17
    val (sky, horizon, hill) = when (hour) {
        in 4..10 -> Triple(Color(0xFF5B8DD9), Color(0xFFFFB98A), Color(0xFF3F7D5A))
        in 11..14 -> Triple(Color(0xFF1E7FD6), Color(0xFF8ED0F5), Color(0xFF3C8D45))
        in 15..17 -> Triple(Color(0xFF6B4C9A), Color(0xFFF2813F), Color(0xFF4A3B52))
        else -> Triple(Color(0xFF0B1030), Color(0xFF2E3566), Color(0xFF141A2E))
    }
    val w = size.width
    val h = size.height
    drawRect(Brush.verticalGradient(listOf(sky, horizon)))
    val y = when (hour) { in 4..10 -> .50f; in 11..14 -> .24f; in 15..17 -> .56f; else -> .28f }
    val orb = Offset(w * .78f, h * y)
    val color = if (night) Color(0xFFF1EFD8) else Color(0xFFFFE08A)
    if (!night) drawCircle(color.copy(alpha = .3f), h * .24f, orb)
    drawCircle(color, h * .15f, orb)
    if (night) {
        drawCircle(sky, h * .13f, orb + Offset(h * .08f, -h * .05f))
        listOf(.45f to .14f, .58f to .34f, .66f to .10f, .92f to .46f, .52f to .55f).forEach { (x, t) ->
            drawCircle(Color.White.copy(alpha = .8f), 1.5.dp.toPx(), Offset(w * x, h * t))
        }
    }
    fun hills(top: Float, alpha: Float) = drawPath(Path().apply {
        moveTo(0f, h * (top + .08f))
        quadraticBezierTo(w * .28f, h * (top - .14f), w * .58f, h * (top + .06f))
        quadraticBezierTo(w * .82f, h * (top + .18f), w, h * (top - .02f))
        lineTo(w, h); lineTo(0f, h); close()
    }, hill.copy(alpha = alpha))
    hills(.70f, .6f)
    hills(.84f, 1f)
}

/** Layout 16: dasbor dengan notifikasi di dalamnya dan rel aplikasi di kanan. */
@Composable
private fun DashboardHome(s: MenuState, openAll: () -> Unit) {
    val now = rememberNow()
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
            val hour = now.fmt("H").toInt()
            Box(Modifier.fillMaxWidth().height(132.dp).rise(1, From.Left).clip(Big).clickable(onClick = s.openDetail)) {
                DayScene(hour, Modifier.matchParentSize())
                Column(Modifier.fillMaxHeight().padding(16.dp)) {
                    Label(greeting(hour), 12, Color.White, bold = true)
                    Label(now.fmt("HH:mm"), 44, Color.White, bold = true)
                    Spacer(Modifier.weight(1f))
                    Label("${now.fmt("EEE, d MMM")} · ${s.wx.temp}°", 13, Color.White, bold = true)
                }
            }
            val notes = NotifListener.items.take(3)
            if (notes.isEmpty()) CardBox(Modifier.fillMaxWidth()) { Label("Tidak ada notifikasi baru", 12) }
            notes.forEachIndexed { i, n -> Box(Modifier.rise(2 + i, From.Left)) { InlineNotif(n) } }
            LayoutPlayer(4, Modifier.fillMaxWidth())
        }
        Column(Modifier.clip(Round).background(Tile).padding(6.dp), Arrangement.spacedBy(8.dp)) {
            s.featured(6).forEach { LiveIcon(it, s, 50, shape = CircleShape) }
            Key(Ic.Grid, "Semua aplikasi", Modifier.size(50.dp), CircleShape, Purple, OnAccent, openAll)
            Key(Ic.Settings, "Pengaturan", Modifier.size(50.dp), CircleShape, Picked, Dark, s.openSettings)
        }
    }
}

/** Layout 17: judul tanggal raksasa dan daftar dua kolom. */
@Composable
private fun MagazineHome(s: MenuState, openAll: () -> Unit) {
    val now = rememberNow()
    Row(Modifier.fillMaxWidth().rise(0, From.Left).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(now.fmt("dd"), color = Purple, fontWeight = FontWeight.Black, style = TextStyle(
            fontSize = 76.sp, lineHeight = 76.sp, platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
        ))
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Label(now.fmt("EEEE").uppercase(), 20, bold = true)
            Label(now.fmt("MMMM yyyy"), 13)
            Label(now.fmt("HH:mm"), 16, Purple, bold = true)
        }
        Column(Modifier.clip(Big).clickable(onClick = s.openDetail).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Sprite(6, s.wx, Modifier.size(34.dp))
            Label("${s.wx.temp}°", 22)
        }
    }
    HorizontalDivider(thickness = 3.dp, color = Purple)
    s.featured(10).chunked(2).forEachIndexed { r, row ->
        Row(Modifier.fillMaxWidth().rise(1 + r, if (r % 2 == 0) From.Left else From.Right), Arrangement.spacedBy(12.dp)) {
            row.forEachIndexed { c, app ->
                Row(Modifier.weight(1f).clip(Round).clickable { s.launch(app.pkg) }.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Label("%02d".format(r * 2 + c + 1), 11, Purple, bold = true)
                    Image(app.icon, null, Modifier.padding(horizontal = 8.dp).size(28.dp).appIcon())
                    Label(app.label, 13)
                }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    FilledTonalButton(openAll, Modifier.fillMaxWidth()) { Text("Baca semua ${s.apps.size} aplikasi →") }
}

/** Layout 18: kartu widget digeser di atas, aplikasi berhalaman di bawah. */
@Composable
private fun PagedHome(s: MenuState, openAll: () -> Unit) {
    val now = rememberNow()
    Row(Modifier.fillMaxWidth().clip(Big).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        Column(Modifier.size(132.dp).rise(1, From.Pop).clip(CircleShape).background(Purple), Arrangement.Center, Alignment.CenterHorizontally) {
            Label(now.fmt("HH:mm"), 30, OnAccent, bold = true)
        }
        Column(Modifier.size(132.dp).rise(2, From.Pop).clip(Big).background(Tile).clickable(onClick = s.openDetail), Arrangement.Center, Alignment.CenterHorizontally) {
            Sprite(6, s.wx, Modifier.size(44.dp))
            Label("${s.wx.temp}° · ${s.wx.humidity}%", 15)
        }
        LayoutPlayer(0, Modifier.size(280.dp, 132.dp).rise(3, From.Right))
    }
    val pages = s.featured(24).chunked(8)
    val pager = rememberPagerState { pages.size }
    HorizontalPager(pager, Modifier.fillMaxWidth().height(176.dp).clip(Big).background(Tile)) { p ->
        Column(Modifier.padding(8.dp)) { PinGrid(pages[p], s, 4) }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.Center, Alignment.CenterVertically) {
        repeat(pages.size) { i ->
            val w by animateDpAsState(if (i == pager.currentPage) 24.dp else 8.dp, spring(.5f, 300f), label = "titik")
            Box(Modifier.padding(3.dp).size(w, 8.dp).clip(Round).background(Purple))
        }
        Spacer(Modifier.weight(1f))
        ExtendedFloatingActionButton(openAll) { Text("Semua") }
    }
}

/** Layout 19: aplikasi terakhir sebagai linimasa. */
@Composable
private fun TimelineHome(s: MenuState, openAll: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Avatar(48, s.openLayouts)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Label("Jejakmu, ${StartLayout.userName}", 17, Purple, bold = true)
            Label("Lanjutkan dari terakhir dibuka", 12)
        }
        Key(Ic.Settings, "Pengaturan", Modifier.size(44.dp), CircleShape, Tile, Dark, s.openSettings)
    }
    Column {
        s.recent.ifEmpty { s.apps }.take(5).forEachIndexed { i, app ->
            Row(Modifier.fillMaxWidth().height(62.dp).rise(1 + i, From.Right), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(28.dp).fillMaxHeight(), Alignment.Center) {
                    Box(Modifier.width(3.dp).fillMaxHeight().background(Picked))
                    Box(Modifier.size(if (i == 0) 18.dp else 12.dp).clip(Round).background(Purple))
                }
                Row(Modifier.weight(1f).padding(vertical = 4.dp).clip(Big).background(if (i == 0) Picked else Tile)
                    .clickable { s.launch(app.pkg) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(app.icon, null, Modifier.size(32.dp).appIcon())
                    Label(app.label, 14, modifier = Modifier.weight(1f).padding(start = 12.dp))
                    Icon(Ic.Next, null, Modifier.size(16.dp), Purple)
                }
            }
        }
    }
    OutlinedButton(openAll, Modifier.fillMaxWidth()) { Text("Semua aplikasi") }
}

/** Layout 20: pusat kendali, pemutar besar, aplikasi di baris bawah. */
@Composable
private fun ControlHome(s: MenuState, openAll: () -> Unit) {
    val ctx = LocalContext.current
    fun system(action: String) { runCatching { ctx.startActivity(Intent(action)) } }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        listOf<Triple<ImageVector, String, () -> Unit>>(
            Triple(Ic.Wifi, "Wi-Fi", { system(android.provider.Settings.ACTION_WIFI_SETTINGS) }),
            Triple(Ic.Headphones, "Bluetooth", { system(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS) }),
            Triple(Ic.Volume, "Suara", { system(android.provider.Settings.ACTION_SOUND_SETTINGS) }),
            Triple(Ic.Settings, "Setelan", s.openSettings),
        ).forEachIndexed { i, (icon, label, click) ->
            Column(Modifier.weight(1f).rise(1 + i, From.Pop), horizontalAlignment = Alignment.CenterHorizontally) {
                Key(icon, label, Modifier.fillMaxWidth().height(58.dp), RoundedCornerShape(if (i % 2 == 0) 50 else 30), if (i % 2 == 0) Picked else Tile, Dark, click)
                Label(label, 11)
            }
        }
    }
    MusicPlayer()
    NotifListener.items.firstOrNull()?.let { InlineNotif(it) }
    Row(Modifier.fillMaxWidth().clip(Round).background(Tile).padding(8.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        Key(Ic.Grid, "Semua aplikasi", Modifier.size(48.dp), CircleShape, Purple, OnAccent, openAll)
        s.featured(10).forEach { LiveIcon(it, s, 48) }
    }
}

package com.ian.notwin

import android.content.*
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch

// Daftar layout, data bersama, pemilih layout, dan halaman pilihan.

val StartLayoutNames = listOf("Standar", "Disematkan", "Jam besar", "Halo", "Tab kategori", "Sidebar", "Orbit", "Bento", "Terminal", "Tumpukan kartu", "Piringan hitam", "Kipas", "Gelembung", "Ombak", "Papan flip", "Bentuk hidup", "Dasbor", "Majalah", "Laci halaman", "Linimasa", "Pusat kendali", "Mozaik ekspresif", "Karusel widget", "Kolase miring", "Akordeon", "Rel samping", "Roda putar", "Geser kartu", "Kaca pembesar", "Katapel", "Radar", "Mesin slot", "Telepon putar", "Piano", "Jendela timbul", "Pulau melayang", "Kotak surat", "Tiket", "Kubah", "Tali tarik", "Bunga mekar", "Tuas geser", "Mesin kapsul", "Metro")

const val MaxPins = 8

/** Layout tanpa kartu pembungkus. */
private val FloatingLayouts = setOf(34, 35, 37, 38, 39, 42, 43)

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
                else Modifier.clip(RoundedCornerShape(32.dp)).themeBg(sheet).glassEdge(RoundedCornerShape(32.dp)).tap {}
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
            38 -> DomeHome(s, sheet, openAll)
            39 -> StringHome(s, sheet, openAll)
            40 -> BloomHome(s, sheet, openAll)
            41 -> LeverHome(s, sheet, openAll)
            42 -> CapsuleHome(s, sheet, openAll)
            43 -> MetroHome(s, sheet, openAll)
            else -> ControlHome(s, openAll)
        }
      }
    }
    if (editing) PinEditor(s) { editing = false }
}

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
    Surface(Modifier.fillMaxSize().themeBg(PageBg), color = if (Theme.gradient) Color.Transparent else PageBg,
        contentColor = MaterialTheme.colorScheme.onSurface) {
        LazyVerticalGrid(
            if (LocalEmbedded.current) GridCells.Adaptive(140.dp) else GridCells.Fixed(2), Modifier.safeDrawingPadding().imePadding().padding(horizontal = 16.dp),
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
            MenuLabel(name, 13, MaterialTheme.colorScheme.onSurface, bold = true)
        }
    }

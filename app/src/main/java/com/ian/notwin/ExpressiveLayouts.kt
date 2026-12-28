package com.ian.notwin

import androidx.compose.animation.core.*
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------- widget sesuai pilihan di Pengaturan ----------

@Composable
private fun ChosenClock(s: MenuState, modifier: Modifier) =
    Square(130f, modifier) {
        if (ClockStyle.selected == 0) AnalogClock() else ClockCard(ClockStyle.selected, s.wx.city, Modifier.fillMaxSize())
    }

@Composable
private fun ChosenWeather(s: MenuState, modifier: Modifier, onClick: () -> Unit = s.openDetail) {
    val style = WeatherStyle.selected
    Square(if (style == 0) 130f else 170f, modifier) {
        if (style == 0) ClassicWeather(s.wx) else WeatherCard(style, s.wx, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().clickable(onClickLabel = "Detail cuaca", onClick = onClick))
    }
}

// ---------- potongan expressive ----------

@Composable
private fun rememberTime(pattern: String): String {
    val now by produceState(Date()) { while (true) { value = Date(); delay(1000 - System.currentTimeMillis() % 1000) } }
    return SimpleDateFormat(pattern, Locale("id")).format(now)
}

/** Tombol yang bentuknya berubah dari pil menjadi kotak membulat saat ditekan. */
@Composable
private fun MorphButton(
    icon: ImageVector, label: String, modifier: Modifier, filled: Boolean, text: String? = null, onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val corner by animateDpAsState(if (pressed) 14.dp else 32.dp, spring(.5f, 600f), label = "sudut")
    val colors = MaterialTheme.colorScheme
    val ink = if (filled) colors.onPrimary else colors.onSecondaryContainer
    Row(
        modifier.clip(RoundedCornerShape(corner.coerceAtLeast(0.dp)))
            .background(if (filled) colors.primary else colors.secondaryContainer)
            .clickable(source, LocalIndication.current, onClick = onClick),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        Icon(icon, label, Modifier.size(22.dp), ink)
        if (text != null) Text(text, Modifier.padding(start = 8.dp), ink, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppDot(app: App, s: MenuState, size: Int, modifier: Modifier = Modifier) {
    var menu by remember { mutableStateOf(false) }
    Box(modifier, Alignment.Center) {
        Box(
            Modifier.size(size.dp).clip(RoundedCornerShape((size / 3).dp)).background(Tile)
                .combinedClickable(onClick = { s.launch(app.pkg) }, onLongClick = { menu = true }),
            Alignment.Center,
        ) { Image(app.icon, app.label, Modifier.size((size * .68f).dp).appIcon()) }
        AppMenu(app, menu, app in s.pins, { s.togglePin(app) }) { menu = false }
    }
}

/** Pin, atau aplikasi terakhir kalau belum ada pin. */
private fun MenuState.dock(count: Int) = (pins + recent + apps).distinctBy { it.pkg }.take(count)

@Composable
private fun DockRow(s: MenuState) =
    Row(Modifier.fillMaxWidth().rise(5).clip(Round).background(Picked).padding(8.dp), Arrangement.SpaceEvenly) {
        s.dock(5).forEach { AppDot(it, s, 46) }
    }

@Composable
private fun Footer(s: MenuState, openAll: () -> Unit) =
    Row(Modifier.fillMaxWidth().rise(6), Arrangement.spacedBy(8.dp)) {
        MorphButton(Ic.Grid, "Semua aplikasi", Modifier.weight(1f).height(56.dp), true, "Semua aplikasi", openAll)
        MorphButton(Ic.Settings, "Pengaturan", Modifier.size(56.dp), false, onClick = s.openSettings)
    }

// ---------- 21: Mozaik ----------

@Composable
fun MosaicHome(s: MenuState, openAll: () -> Unit) {
    Column(
        Modifier.padding(start = 10.dp).rise(0, From.Left).clip(RoundedCornerShape(28.dp)).background(Tile)
            .padding(horizontal = 22.dp, vertical = 10.dp),
    ) {
        Text(rememberTime("EEEE"), color = Purple, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Black)
        Text(rememberTime("d MMMM yyyy"), color = Dark, fontSize = 15.sp, lineHeight = 20.sp)
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Gap)) {
        ChosenClock(s, Modifier.weight(1.6f).rise(1, From.Left).clip(RoundedCornerShape(48.dp, 16.dp, 48.dp, 16.dp)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Gap)) {
            ChosenWeather(s, Modifier.fillMaxWidth().rise(2, From.Right))
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                // mengisi sisa tinggi di samping jam
                val rest = (maxWidth * .6f - Gap).coerceAtLeast(44.dp)
                MorphButton(Ic.Grid, "Semua aplikasi", Modifier.fillMaxWidth().height(rest).rise(3, From.Pop), true, onClick = openAll)
            }
        }
    }
    Box(Modifier.fillMaxWidth().rise(4)) { MusicPlayer() }
    DockRow(s)
    MorphButton(Ic.Settings, "Pengaturan", Modifier.fillMaxWidth().height(48.dp), false, "Pengaturan", s.openSettings)
}

// ---------- 22: Karusel ----------

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CarouselHome(s: MenuState, openAll: () -> Unit) {
    val pager = rememberPagerState { 3 }
    val scope = rememberCoroutineScope()
    Row(Modifier.fillMaxWidth().height(52.dp), Arrangement.spacedBy(4.dp)) {
        listOf("Jam" to Ic.Clock, "Cuaca" to Ic.Cloud, "Musik" to Ic.Music).forEachIndexed { i, (name, icon) ->
            val on = pager.currentPage == i
            val wide by animateFloatAsState(if (on) 2f else 1f, spring(.6f, 350f), label = "lebar")
            MorphButton(icon, name, Modifier.weight(wide.coerceAtLeast(.1f)).fillMaxHeight(), on, if (on) name else null) {
                scope.launch { pager.animateScrollToPage(i) }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val tall = maxWidth * .66f + 40.dp
        HorizontalPager(pager, Modifier.fillMaxWidth().height(tall), pageSpacing = Gap) { page ->
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    // halaman samping mengecil saat digeser
                    val away = kotlin.math.abs(pager.currentPage - page + pager.currentPageOffsetFraction).coerceIn(0f, 1f)
                    scaleX = 1f - away * .18f
                    scaleY = scaleX
                    alpha = 1f - away * .5f
                },
                Alignment.Center,
            ) {
                when (page) {
                    0 -> ChosenClock(s, Modifier.size(tall))
                    1 -> ChosenWeather(s, Modifier.size(tall))
                    else -> MusicPlayer()
                }
            }
        }
    }
    DockRow(s)
    Footer(s, openAll)
}

// ---------- 23: Kolase miring ----------

@Composable
fun CollageHome(s: MenuState, openAll: () -> Unit) {
    var front by remember { mutableIntStateOf(0) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val side = maxWidth * .6f
        Box(Modifier.fillMaxWidth().height(side * 1.45f)) {
            @Composable
            fun Sticker(id: Int, align: Alignment, angle: Float, content: @Composable () -> Unit) {
                val on = front == id
                val turn by animateFloatAsState(if (on) angle / 3 else angle, spring(.45f, 250f), label = "miring")
                val grow by animateFloatAsState(if (on) 1f else .9f, spring(.45f, 250f), label = "besar")
                Box(
                    Modifier.align(align).padding(6.dp).size(side).zIndex(if (on) 1f else 0f)
                        .graphicsLayer { rotationZ = turn; scaleX = grow; scaleY = grow },
                ) {
                    content()
                    // yang di belakang: ketuk untuk membawanya ke depan
                    if (!on) Box(Modifier.matchParentSize().clickable { front = id })
                }
            }
            Sticker(0, Alignment.TopStart, -9f) { ChosenClock(s, Modifier.fillMaxSize()) }
            Sticker(1, Alignment.BottomEnd, 8f) { ChosenWeather(s, Modifier.fillMaxSize()) }
        }
    }
    Box(Modifier.fillMaxWidth().rise(3).graphicsLayer { rotationZ = -1.5f }) { MusicPlayer() }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
        s.dock(5).forEachIndexed { i, app ->
            AppDot(app, s, 50, Modifier.rise(4 + i, From.Pop).graphicsLayer { rotationZ = if (i % 2 == 0) -8f else 8f })
        }
    }
    Footer(s, openAll)
}

// ---------- 24: Akordeon ----------

@Composable
fun AccordionHome(s: MenuState, openAll: () -> Unit) {
    var open by remember { mutableIntStateOf(s.prefs.getInt("accordion", 0)) }
    val song = rememberNowPlaying()
    fun pick(i: Int) { open = i; s.prefs.edit().putInt("accordion", i).apply() }

    @Composable
    fun Section(id: Int, title: String, summary: String, icon: ImageVector, content: @Composable () -> Unit) {
        val on = open == id
        val corner by animateDpAsState(if (on) 36.dp else 26.dp, spring(.5f, 400f), label = "sudut")
        val fill by androidx.compose.animation.animateColorAsState(if (on) Picked else Tile, label = "warna")
        Column(Modifier.fillMaxWidth().rise(1 + id).clip(RoundedCornerShape(corner.coerceAtLeast(0.dp))).background(fill)) {
            Row(Modifier.fillMaxWidth().clickable { pick(if (on) -1 else id) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(if (on) 16.dp else 24.dp)).background(Purple), Alignment.Center) {
                    Icon(icon, null, Modifier.size(24.dp), OnAccent)
                }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(title, color = Dark, fontSize = 12.sp)
                    Text(summary, color = Dark, fontSize = 20.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Ic.Next, if (on) "Tutup" else "Buka", Modifier.size(20.dp).graphicsLayer { rotationZ = if (on) 90f else 0f }, Dark)
            }
            androidx.compose.animation.AnimatedVisibility(
                on, enter = expandVertically(spring(.7f, 300f)) + fadeIn(), exit = shrinkVertically(spring(.8f, 350f)) + fadeOut(),
            ) {
                Box(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp), Alignment.Center) { content() }
            }
        }
    }
    Section(0, "Jam & tanggal", rememberTime("HH:mm • d MMM"), Ic.Clock) { ChosenClock(s, Modifier.fillMaxWidth(.82f)) }
    Section(1, "Cuaca di ${s.wx.city}", "${s.wx.temp}° ${s.wx.desc}", Ic.Cloud) { ChosenWeather(s, Modifier.fillMaxWidth(.82f)) }
    Section(2, "Musik", song.title, Ic.Music) { MusicPlayer() }
    DockRow(s)
    Footer(s, openAll)
}

// ---------- 25: Rel samping ----------

@Composable
fun RailHome(s: MenuState, openAll: () -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Gap)) {
        Column(
            Modifier.width(60.dp).rise(1, From.Left).clip(Round).background(Picked).padding(vertical = 8.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
        ) {
            MorphButton(Ic.Grid, "Semua aplikasi", Modifier.size(48.dp), true, onClick = openAll)
            s.dock(6).forEach { AppDot(it, s, 46) }
            MorphButton(Ic.Settings, "Pengaturan", Modifier.size(48.dp), false, onClick = s.openSettings)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Gap)) {
            Text(rememberTime("HH:mm"), Modifier.rise(2, From.Right), Purple, 60.sp, fontWeight = FontWeight.Black, maxLines = 1)
            Text("Halo, ${StartLayout.userName}", color = Dark, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                ChosenClock(s, Modifier.weight(1f).rise(3, From.Pop))
                ChosenWeather(s, Modifier.weight(1f).rise(4, From.Pop))
            }
            Box(Modifier.fillMaxWidth().rise(5)) { MusicPlayer() }
        }
    }
}

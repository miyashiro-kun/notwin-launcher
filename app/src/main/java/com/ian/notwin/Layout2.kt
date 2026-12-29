package com.ian.notwin

import android.content.*
import androidx.compose.animation.core.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import kotlin.math.*
import kotlinx.coroutines.launch

// Layout nomor 16 sampai 30.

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
            MenuLabel("Semua aplikasi", 14, OnAccent, bold = true)
        }
        Box(Modifier.size(56.dp), Alignment.Center) {
            Box(Modifier.matchParentSize().graphicsLayer { rotationZ = phase.value * 57.2958f }
                .clip(RoundedCornerShape(34)).background(Picked))
            Key(Ic.Settings, "Pengaturan", Modifier.size(56.dp), CircleShape, Color.Transparent, Dark, s.openSettings)
        }
    }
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

@Composable
private fun Header(s: MenuState) {
    val now = rememberNow()
    Row(Modifier.fillMaxWidth().rise(0).clip(CircleShape).background(Picked).clickable(onClick = s.openDetail)
        .padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(now.fmt("HH:mm"), Modifier.weight(1f), Dark, 28.sp, fontFamily = ClockFont.family, fontWeight = FontWeight.Black)
        Text("${s.wx.temp}° ${s.wx.city}", color = Purple, maxLines = 1)
    }
}

@Composable
private fun AppBall(app: App, size: Dp, modifier: Modifier = Modifier) =
    Box(modifier.size(size).clip(CircleShape).background(Tile), Alignment.Center) {
        Image(app.icon, app.label, Modifier.size(size * .68f).clip(CircleShape))
    }

/** Layout 15: ubin yang bentuknya terus berubah. */
@Composable
fun MorphHome(s: MenuState, openAll: () -> Unit) {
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
        MenuLabel(now.fmt("HH:mm"), 34, OnAccent, bold = true, font = ClockFont.family)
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

/** Layout 16: dasbor dengan notifikasi di dalamnya dan rel aplikasi di kanan. */
@Composable
fun DashboardHome(s: MenuState, openAll: () -> Unit) {
    val now = rememberNow()
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
            val hour = now.fmt("H").toInt()
            Box(Modifier.fillMaxWidth().height(132.dp).rise(1, From.Left).clip(Big).clickable(onClick = s.openDetail)) {
                DayScene(hour, Modifier.matchParentSize())
                Column(Modifier.fillMaxHeight().padding(16.dp)) {
                    MenuLabel(greeting(hour), 12, Color.White, bold = true)
                    MenuLabel(now.fmt("HH:mm"), 44, Color.White, bold = true, font = ClockFont.family)
                    Spacer(Modifier.weight(1f))
                    MenuLabel("${now.fmt("EEE, d MMM")} · ${s.wx.temp}°", 13, Color.White, bold = true)
                }
            }
            val notes = NotifListener.items.take(3)
            if (notes.isEmpty()) CardBox(Modifier.fillMaxWidth()) { MenuLabel("Tidak ada notifikasi baru", 12) }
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
fun MagazineHome(s: MenuState, openAll: () -> Unit) {
    val now = rememberNow()
    Row(Modifier.fillMaxWidth().rise(0, From.Left).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(now.fmt("dd"), color = Purple, fontWeight = FontWeight.Black, style = TextStyle(
            fontSize = 76.sp, lineHeight = 76.sp, platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
        ))
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            MenuLabel(now.fmt("EEEE").uppercase(), 20, bold = true)
            MenuLabel(now.fmt("MMMM yyyy"), 13)
            MenuLabel(now.fmt("HH:mm"), 16, Purple, bold = true, font = ClockFont.family)
        }
        Column(Modifier.clip(Big).clickable(onClick = s.openDetail).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Sprite(6, s.wx, Modifier.size(34.dp))
            MenuLabel("${s.wx.temp}°", 22)
        }
    }
    HorizontalDivider(thickness = 3.dp, color = Purple)
    s.featured(10).chunked(2).forEachIndexed { r, row ->
        Row(Modifier.fillMaxWidth().rise(1 + r, if (r % 2 == 0) From.Left else From.Right), Arrangement.spacedBy(12.dp)) {
            row.forEachIndexed { c, app ->
                Row(Modifier.weight(1f).clip(Round).clickable { s.launch(app.pkg) }.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    MenuLabel("%02d".format(r * 2 + c + 1), 11, Purple, bold = true)
                    Image(app.icon, null, Modifier.padding(horizontal = 8.dp).size(28.dp).appIcon())
                    MenuLabel(app.label, 13)
                }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    FilledTonalButton(openAll, Modifier.fillMaxWidth()) { Text("Baca semua ${s.apps.size} aplikasi →") }
}

/** Layout 18: kartu widget digeser di atas, aplikasi berhalaman di bawah. */
@Composable
fun PagedHome(s: MenuState, openAll: () -> Unit) {
    val now = rememberNow()
    Row(Modifier.fillMaxWidth().clip(Big).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        Column(Modifier.size(132.dp).rise(1, From.Pop).clip(CircleShape).background(Purple), Arrangement.Center, Alignment.CenterHorizontally) {
            MenuLabel(now.fmt("HH:mm"), 30, OnAccent, bold = true, font = ClockFont.family)
        }
        Column(Modifier.size(132.dp).rise(2, From.Pop).clip(Big).background(Tile).clickable(onClick = s.openDetail), Arrangement.Center, Alignment.CenterHorizontally) {
            Sprite(6, s.wx, Modifier.size(44.dp))
            MenuLabel("${s.wx.temp}° · ${s.wx.humidity}%", 15)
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
fun TimelineHome(s: MenuState, openAll: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Avatar(48, s.openLayouts)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            MenuLabel("Jejakmu, ${StartLayout.userName}", 17, Purple, bold = true)
            MenuLabel("Lanjutkan dari terakhir dibuka", 12)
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
                    MenuLabel(app.label, 14, modifier = Modifier.weight(1f).padding(start = 12.dp))
                    Icon(Ic.Next, null, Modifier.size(16.dp), Purple)
                }
            }
        }
    }
    OutlinedButton(openAll, Modifier.fillMaxWidth()) { Text("Semua aplikasi") }
}

/** Layout 20: pusat kendali, pemutar besar, aplikasi di baris bawah. */
@Composable
fun ControlHome(s: MenuState, openAll: () -> Unit) {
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
                MenuLabel(label, 11)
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
    if (MusicStyle.enabled) Box(Modifier.fillMaxWidth().rise(4)) { MusicPlayer() }
    DockRow(s)
    MorphButton(Ic.Settings, "Pengaturan", Modifier.fillMaxWidth().height(48.dp), false, "Pengaturan", s.openSettings)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CarouselHome(s: MenuState, openAll: () -> Unit) {
    // halaman musik (yang terakhir) dibuang saat widgetnya dimatikan
    val pager = rememberPagerState { if (MusicStyle.enabled) 3 else 2 }
    val scope = rememberCoroutineScope()
    Row(Modifier.fillMaxWidth().height(52.dp), Arrangement.spacedBy(4.dp)) {
        listOf("Jam" to Ic.Clock, "Cuaca" to Ic.Cloud, "Musik" to Ic.Music).take(pager.pageCount).forEachIndexed { i, (name, icon) ->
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
    if (MusicStyle.enabled) Box(Modifier.fillMaxWidth().rise(3).graphicsLayer { rotationZ = -1.5f }) { MusicPlayer() }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
        s.top(5).forEachIndexed { i, app ->
            AppDot(app, s, 50, Modifier.rise(4 + i, From.Pop).graphicsLayer { rotationZ = if (i % 2 == 0) -8f else 8f })
        }
    }
    Footer(s, openAll)
}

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
    if (MusicStyle.enabled) Section(2, "Musik", song.title, Ic.Music) { MusicPlayer() }
    DockRow(s)
    Footer(s, openAll)
}

@Composable
fun RailHome(s: MenuState, openAll: () -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Gap)) {
        Column(
            Modifier.width(60.dp).rise(1, From.Left).clip(Round).background(Picked).padding(vertical = 8.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
        ) {
            MorphButton(Ic.Grid, "Semua aplikasi", Modifier.size(48.dp), true, onClick = openAll)
            s.top(6).forEach { AppDot(it, s, 46) }
            MorphButton(Ic.Settings, "Pengaturan", Modifier.size(48.dp), false, onClick = s.openSettings)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Gap)) {
            Text(rememberTime("HH:mm"), Modifier.rise(2, From.Right), Purple, 60.sp, fontFamily = ClockFont.family, fontWeight = FontWeight.Black, maxLines = 1)
            Text("Halo, ${StartLayout.userName}", color = Dark, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                ChosenClock(s, Modifier.weight(1f).rise(3, From.Pop))
                ChosenWeather(s, Modifier.weight(1f).rise(4, From.Pop))
            }
            if (MusicStyle.enabled) Box(Modifier.fillMaxWidth().rise(5)) { MusicPlayer() }
        }
    }
}

/** Putar roda dengan jari; ikon di puncak terpilih, ketuk tengah untuk membuka. */
@Composable
fun WheelHome(s: MenuState, openAll: () -> Unit) {
    val apps = s.top(10)
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val angle = remember { Animatable(0f) }
    val step = 360f / apps.size.coerceAtLeast(1)
    val picked = if (apps.isEmpty()) 0 else Math.floorMod((-angle.value / step).roundToInt(), apps.size)
    LaunchedEffect(picked) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    Header(s)
    BoxWithConstraints(Modifier.fillMaxWidth().height(300.dp).pointerInput(apps.size) {
        val c = Offset(size.width / 2f, size.height / 2f)
        fun deg(o: Offset) = Math.toDegrees(atan2(o.y - c.y, o.x - c.x).toDouble()).toFloat()
        fun snap() { scope.launch { angle.animateTo((angle.value / step).roundToInt() * step, spring(.5f, 300f)) } }
        detectDragGestures(onDragEnd = { snap() }, onDragCancel = { snap() }) { change, _ ->
            change.consume()
            var d = deg(change.position) - deg(change.previousPosition)
            if (d > 180) d -= 360 else if (d < -180) d += 360
            scope.launch { angle.snapTo(angle.value + d) }
        }
    }, Alignment.Center) {
        val r = min(maxWidth.value, 300f) / 2 - 32
        apps.forEachIndexed { i, app ->
            val a = Math.toRadians((angle.value + i * step - 90).toDouble())
            AppBall(app, if (i == picked) 60.dp else 46.dp,
                Modifier.offset((r * cos(a)).toFloat().dp, (r * sin(a)).toFloat().dp).clip(CircleShape).clickable { s.launch(app.pkg) })
        }
        apps.getOrNull(picked)?.let { app ->
            Column(Modifier.size(128.dp).clip(CircleShape).background(Picked).clickable { s.launch(app.pkg) },
                Arrangement.Center, Alignment.CenterHorizontally) {
                Image(app.icon, null, Modifier.size(56.dp).clip(CircleShape))
                Text(app.label, Modifier.padding(horizontal = 12.dp), Dark, 13.sp, maxLines = 1)
            }
        }
    }
    BottomBar(s, "Semua", true, openAll)
}

/** Geser kartu ke kanan untuk membuka, ke kiri untuk melewati. */
@Composable
fun SwipeHome(s: MenuState, openAll: () -> Unit) {
    val apps = s.top(12)
    var index by remember { mutableIntStateOf(0) }
    val x = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    Header(s)
    Box(Modifier.fillMaxWidth().height(300.dp), Alignment.Center) {
        for (depth in 2 downTo 0) {
            if (apps.isEmpty()) break
            val app = apps[(index + depth) % apps.size]
            key(app.pkg) {
                Column(
                    Modifier.size(220.dp, 260.dp).graphicsLayer {
                        if (depth == 0) { translationX = x.value; rotationZ = x.value / 30f }
                        else { translationY = -depth * 16.dp.toPx(); scaleX = 1f - depth * .08f; scaleY = scaleX }
                    }.clip(Big).background(if (depth == 0) Picked else Tile)
                        .then(if (depth > 0) Modifier else Modifier.clickable { s.launch(app.pkg) }.pointerInput(app.pkg, apps.size) {
                            detectHorizontalDragGestures(
                                onDragCancel = { scope.launch { x.animateTo(0f) } },
                                onDragEnd = {
                                    scope.launch {
                                        val limit = size.width * .35f
                                        if (x.value > limit) s.launch(app.pkg)
                                        else if (x.value < -limit) { x.animateTo(-size.width * 2f, tween(180)); index++; x.snapTo(0f) }
                                        x.animateTo(0f, spring(.5f, 300f))
                                    }
                                },
                            ) { change, dx -> change.consume(); scope.launch { x.snapTo(x.value + dx) } }
                        }),
                    Arrangement.Center, Alignment.CenterHorizontally,
                ) {
                    Image(app.icon, app.label, Modifier.size(112.dp).clip(CircleShape))
                    Text(app.label, Modifier.padding(16.dp), Dark, 22.sp, fontWeight = FontWeight.Black, maxLines = 1)
                    Text(if (x.value > 60) "Lepas untuk membuka" else if (x.value < -60) "Lewati" else "Geser atau ketuk", color = Purple, fontSize = 12.sp)
                }
            }
        }
    }
    BottomBar(s, "Semua", true, openAll)
}

/** Usap kisi ikon; ikon di bawah jari membesar, lepas untuk membuka. */
@Composable
fun LensHome(s: MenuState, openAll: () -> Unit) {
    val apps = s.top(20)
    var touch by remember { mutableStateOf<Offset?>(null) }
    var target by remember { mutableIntStateOf(-1) }
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    LaunchedEffect(target) { if (target >= 0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    Header(s)
    Text(apps.getOrNull(target)?.label ?: "Usap, lalu lepas untuk membuka", Modifier.fillMaxWidth().padding(start = 8.dp), Dark,
        20.sp, fontWeight = FontWeight.Black, maxLines = 1)
    BoxWithConstraints(Modifier.fillMaxWidth().height(340.dp).pointerInput(apps) {
        fun at(o: Offset) = ((o.y / (size.height / 5f)).toInt().coerceIn(0, 4) * 4 + (o.x / (size.width / 4f)).toInt().coerceIn(0, 3))
        fun end() { touch = null; target = -1 }
        detectDragGestures(
            onDragStart = { touch = it; target = at(it) },
            onDragEnd = { apps.getOrNull(target)?.let { s.launch(it.pkg) }; end() },
            onDragCancel = { end() },
        ) { change, _ -> change.consume(); touch = change.position; target = at(change.position) }
    }) {
        val w = maxWidth / 4
        apps.forEachIndexed { i, app ->
            val center = with(density) { Offset((w * (i % 4) + w / 2).toPx(), (68.dp * (i / 4) + 34.dp).toPx()) }
            val near = touch?.let { (1f - (it - center).getDistance() / with(density) { 110.dp.toPx() }).coerceAtLeast(0f) } ?: 0f
            val grow by animateFloatAsState(1f + near * .7f, spring(.6f, 600f), label = "lensa")
            Box(Modifier.offset(w * (i % 4), 68.dp * (i / 4)).size(w, 68.dp)
                .graphicsLayer { scaleX = grow; scaleY = grow }.clickable { s.launch(app.pkg) }, Alignment.Center) {
                AppBall(app, 48.dp)
            }
        }
    }
    BottomBar(s, "Semua", true, openAll)
}

/** Tarik bola ke arah aplikasi lalu lepas untuk meluncurkannya. */
@Composable
fun SlingHome(s: MenuState, openAll: () -> Unit) {
    val apps = s.top(6)
    var pull by remember { mutableStateOf(Offset.Zero) }
    var held by remember { mutableStateOf(false) }
    val shown by animateOffsetAsState(pull, if (held) snap() else spring(.35f, 300f), label = "tarik")
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    fun aim(): Int = if (apps.isEmpty() || pull.getDistance() < with(density) { 48.dp.toPx() }) -1
        else Math.floorMod(((Math.toDegrees(atan2(pull.y, pull.x).toDouble()) + 90) / (360.0 / apps.size)).roundToInt(), apps.size)
    val target = aim()
    LaunchedEffect(target) { if (target >= 0) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    Header(s)
    Box(Modifier.fillMaxWidth().height(300.dp), Alignment.Center) {
        apps.forEachIndexed { i, app ->
            val a = Math.toRadians(i * 360.0 / apps.size - 90)
            val size by animateDpAsState(if (i == target) 76.dp else 54.dp, spring(.5f, 400f), label = "sasaran")
            AppBall(app, size.coerceAtLeast(0.dp), Modifier.offset((116 * cos(a)).toFloat().dp, (116 * sin(a)).toFloat().dp)
                .clip(CircleShape).clickable { s.launch(app.pkg) })
        }
        Box(Modifier.graphicsLayer { translationX = shown.x; translationY = shown.y }.size(84.dp).clip(CircleShape).background(Purple)
            .pointerInput(apps) {
                fun release() { held = false; pull = Offset.Zero }
                detectDragGestures(
                    onDragStart = { held = true },
                    onDragEnd = { apps.getOrNull(aim())?.let { s.launch(it.pkg) }; release() },
                    onDragCancel = { release() },
                ) { change, d ->
                    change.consume()
                    val next = pull + d
                    val max = 100.dp.toPx()
                    pull = if (next.getDistance() > max) next * (max / next.getDistance()) else next
                }
            }, Alignment.Center) {
            Text(apps.getOrNull(target)?.label ?: "Tarik", Modifier.padding(6.dp), OnAccent, 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
    BottomBar(s, "Semua", true, openAll)
}

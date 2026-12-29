package com.ian.notwin

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlin.math.*
import kotlinx.coroutines.launch

// Layout nomor 31 sampai 43.

private fun polar(deg: Float, r: Float) =
    Modifier.offset((r * cos(Math.toRadians(deg.toDouble()))).toFloat().dp, (r * sin(Math.toRadians(deg.toDouble()))).toFloat().dp)

/** Kartu jam dan cuaca, dipakai sebagai kepala Radar dan Telepon putar. */
@Composable
private fun StatusHeader(s: MenuState) =
    Row(Modifier.fillMaxWidth().height(84.dp).rise(0), Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(24.dp, 12.dp, 12.dp, 24.dp)).background(Tile)
            .padding(horizontal = 18.dp), Arrangement.Center) {
            Text(rememberTime("HH:mm"), color = Purple, fontSize = 34.sp, lineHeight = 38.sp, fontFamily = ClockFont.family, fontWeight = FontWeight.Black, maxLines = 1)
            Text(rememberTime("EEEE, d MMM"), color = Dark, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1)
        }
        Row(Modifier.fillMaxHeight().clip(RoundedCornerShape(12.dp, 24.dp, 24.dp, 12.dp)).background(Picked)
            .clickable(onClick = s.openDetail).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Sprite(0, s.wx, Modifier.size(40.dp))
            Column(Modifier.padding(start = 8.dp).widthIn(max = 84.dp)) {
                Text("${s.wx.temp}°", color = Dark, fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.Black, maxLines = 1)
                Text(s.wx.city, color = Dark, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }

/** Tombol ikon dengan nama di bawahnya. */
@Composable
private fun RoundKey(icon: ImageVector, label: String, size: Int = 52, filled: Boolean = false, onClick: () -> Unit) =
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(size.dp).clip(RoundedCornerShape((size * .36f).dp)).background(if (filled) Purple else Tile)
            .clickable(onClick = onClick), Alignment.Center) {
            Icon(icon, label, Modifier.size((size * .44f).dp), if (filled) OnAccent else Purple)
        }
        Text(label, Modifier.padding(top = 4.dp), Dark, 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }

/** Pemutar satu baris. */
@Composable
fun MiniMusic(modifier: Modifier = Modifier) {
    if (!MusicStyle.enabled) return
    val m = rememberNowPlaying()
    Row(modifier.height(60.dp).clip(CircleShape).background(Tile).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(Picked), Alignment.Center) {
            val art = m.art
            if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Icon(Ic.Music, null, Modifier.size(20.dp), Purple)
        }
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(m.title, color = Dark, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(m.artist, color = Dark, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        listOf(
            Triple(R.drawable.ic_prev, "Sebelumnya", m.prev),
            Triple(if (m.playing) R.drawable.ic_pause else R.drawable.ic_play, "Putar atau jeda", m.play),
            Triple(R.drawable.ic_next, "Berikutnya", m.next),
        ).forEach { (icon, label, click) ->
            Box(Modifier.size(34.dp).clip(CircleShape).clickable(onClick = click), Alignment.Center) {
                Icon(painterResource(icon), label, Modifier.size(18.dp), Purple)
            }
        }
    }
}

private class TicketShape(private val cut: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val corner = with(density) { 28.dp.toPx() }
        val notch = with(density) { 14.dp.toPx() }
        val body = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(corner))) }
        val holes = Path().apply {
            addOval(Rect(Offset(0f, cut), notch))
            addOval(Rect(Offset(size.width, cut), notch))
        }
        return Outline.Generic(Path.combine(PathOperation.Difference, body, holes))
    }
}

/** Radar: sapuan berputar, aplikasi yang tersapu menyala. */
@Composable
fun RadarHome(s: MenuState, openAll: () -> Unit) {
    val apps = s.top(9)
    val sweep by rememberInfiniteTransition(label = "radar").animateFloat(0f, 360f,
        infiniteRepeatable(tween(4000, easing = LinearEasing)), label = "sapu")
    val color = Purple
    StatusHeader(s)
    BoxWithConstraints(Modifier.fillMaxWidth(), Alignment.Center) {
        val side = minOf(maxWidth, 300.dp)
        val k = side / 300.dp
        Box(Modifier.size(side).clip(CircleShape).background(Tile).drawBehind {
            for (i in 1..3) drawCircle(color.copy(alpha = .25f), size.minDimension / 6 * i - 1.dp.toPx(), style = Stroke(1.5.dp.toPx()))
            rotate(sweep) { drawCircle(Brush.sweepGradient(listOf(Color.Transparent, color.copy(alpha = .45f)))) }
        }, Alignment.Center) {
            apps.forEachIndexed { i, app ->
                val a = i * 137f % 360
                val r = (52f + i * 41 % 72) * k
                val age = (sweep - a + 360) % 360
                Image(app.icon, app.label, polar(a, r).size(40.dp * k)
                    .graphicsLayer { alpha = 1f - age / 600f; scaleX = if (age < 40) 1.25f else 1f; scaleY = scaleX }
                    .clip(CircleShape).clickable { s.launch(app.pkg) })
            }
            Box(Modifier.size(52.dp).clip(CircleShape).background(Purple).clickable(onClick = openAll), Alignment.Center) {
                Icon(Ic.Grid, "Semua aplikasi", Modifier.size(24.dp), OnAccent)
            }
        }
    }
    Row(Modifier.fillMaxWidth().height(48.dp).clip(CircleShape).background(Picked).clickable(onClick = s.openSettings),
        Arrangement.Center, Alignment.CenterVertically) {
        Icon(Ic.Settings, null, Modifier.size(20.dp), Purple)
        Text("Atur radar & launcher", Modifier.padding(start = 10.dp), Dark, 13.sp, fontWeight = FontWeight.Bold)
    }
}

/** Mesin slot: tiga gulungan aplikasi, tombol acak di tengah. */
@Composable
fun SlotHome(s: MenuState, openAll: () -> Unit) {
    val apps = s.apps
    val reels = List(3) { rememberLazyListState(3000 + it * 7) }
    val scope = rememberCoroutineScope()
    // papan atas: jam di kiri, cuaca di kanan, deretan lampu di bawahnya
    Column(Modifier.fillMaxWidth().rise(0).clip(RoundedCornerShape(24.dp)).background(Purple)
        .clickable(onClick = s.openDetail).padding(horizontal = 20.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(rememberTime("HH:mm"), Modifier.weight(1f), OnAccent, 38.sp, fontFamily = ClockFont.family, fontWeight = FontWeight.Black, maxLines = 1)
            Sprite(0, s.wx, Modifier.size(38.dp))
            Text("${s.wx.temp}°", Modifier.padding(start = 8.dp), OnAccent, 26.sp, fontWeight = FontWeight.Black)
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.SpaceBetween) {
            val light = OnAccent
            repeat(13) { Box(Modifier.size(7.dp).clip(CircleShape).background(light.copy(alpha = if (it % 2 == 0) 1f else .4f))) }
        }
    }
    Box(Modifier.fillMaxWidth().height(264.dp), Alignment.Center) {
        Row(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp)) {
            reels.forEach { state ->
                LazyColumn(Modifier.weight(1f).fillMaxHeight().clip(Big).background(Tile), state,
                    flingBehavior = rememberSnapFlingBehavior(state)) {
                    if (apps.isNotEmpty()) items(6000) { i ->
                        val app = apps[i % apps.size]
                        Column(Modifier.fillMaxWidth().height(88.dp).clickable { s.launch(app.pkg) },
                            Arrangement.Center, Alignment.CenterHorizontally) {
                            Image(app.icon, app.label, Modifier.size(52.dp).clip(CircleShape))
                            Text(app.label, color = Dark, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
        // garis bayar; tidak menangkap sentuhan
        Box(Modifier.fillMaxWidth().height(88.dp).border(2.dp, Purple, RoundedCornerShape(18.dp)))
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        RoundKey(Ic.Grid, "Daftar", onClick = openAll)
        RoundKey(Ic.Shuffle, "Acak", 68, true) {
            reels.forEach { r -> scope.launch { r.animateScrollToItem(r.firstVisibleItemIndex + (8..24).random()) } }
        }
        RoundKey(Ic.Settings, "Atur", onClick = s.openSettings)
    }
}

/** Telepon putar: putar aplikasi sampai penahan di kanan, lalu lepas. */
@Composable
fun DialHome(s: MenuState, openAll: () -> Unit) {
    val apps = s.top(8)
    val angle = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var grabbed by remember { mutableIntStateOf(-1) }
    fun home(i: Int) = 60f + i * 36f
    StatusHeader(s)
    // Box pembungkus penting: tanpa ini lebar dipaksa selebar kartu dan piringan jadi oval
    BoxWithConstraints(Modifier.fillMaxWidth(), Alignment.Center) {
        val side = minOf(maxWidth, 300.dp)
        val k = side / 300.dp
        Box(Modifier.size(side).clip(CircleShape).background(Tile).pointerInput(apps) {
            val c = Offset(size.width / 2f, size.height / 2f)
            fun deg(o: Offset) = Math.toDegrees(atan2(o.y - c.y, o.x - c.x).toDouble()).toFloat()
            fun release() {
                val i = grabbed
                if (i >= 0 && angle.value >= (360f - home(i)) * .85f) s.launch(apps[i].pkg)
                grabbed = -1
                scope.launch { angle.animateTo(0f, spring(.8f, 60f)) }
            }
            detectDragGestures(
                onDragStart = { o ->
                    val d = deg(o)
                    grabbed = apps.indices.minByOrNull { abs((d - home(it) + 540) % 360 - 180) } ?: -1
                },
                onDragEnd = { release() }, onDragCancel = { release() },
            ) { change, _ ->
                change.consume()
                var d = deg(change.position) - deg(change.previousPosition)
                if (d > 180) d -= 360 else if (d < -180) d += 360
                if (grabbed >= 0) scope.launch { angle.snapTo((angle.value + d).coerceIn(0f, 360f - home(grabbed))) }
            }
        }, Alignment.Center) {
            apps.forEachIndexed { i, app ->
                // lubang jari di bawah tiap ikon
                Box(polar(home(i), 110f * k).size(58.dp * k).clip(CircleShape).background(Picked))
                Image(app.icon, app.label, polar(home(i) + angle.value, 110f * k).size(46.dp * k).clip(CircleShape)
                    .clickable { s.launch(app.pkg) })
            }
            Box(polar(0f, 143f * k).size(18.dp, 8.dp).clip(CircleShape).background(Purple))
            Column(Modifier.size(132.dp * k).clip(CircleShape).background(Purple).clickable(onClick = openAll).padding(12.dp),
                Arrangement.Center, Alignment.CenterHorizontally) {
                val app = apps.getOrNull(grabbed)
                if (app == null) Icon(Ic.Grid, null, Modifier.size(28.dp), OnAccent)
                else Image(app.icon, null, Modifier.size(36.dp).clip(CircleShape))
                Text(app?.label ?: "Semua", Modifier.padding(top = 4.dp), OnAccent, 13.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
        RoundKey(Ic.Cloud, "Cuaca", onClick = s.openDetail)
        RoundKey(Ic.Settings, "Atur", onClick = s.openSettings)
    }
}

/** Piano: tiap tuts satu aplikasi, tuts hitam untuk menu. */
@Composable
fun PianoHome(s: MenuState, openAll: () -> Unit) {
    val apps = s.top(5)
    StatusHeader(s)
    MiniMusic(Modifier.fillMaxWidth().rise(1))
    // bingkai memberi jarak dari sudut kartu; radius tuts luar mengikuti radius bingkai
    Box(Modifier.fillMaxWidth().padding(horizontal = 4.dp).clip(RoundedCornerShape(22.dp))
        .background(Color(0xFF1C1A22)).padding(8.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(260.dp)) {
            val key = maxWidth / 5
            Row(Modifier.fillMaxSize()) {
                apps.forEachIndexed { i, app ->
                    var down by remember { mutableStateOf(false) }
                    val dip by animateDpAsState(if (down) 10.dp else 0.dp, spring(.4f, 500f),
                        finishedListener = { if (down) { down = false; s.launch(app.pkg) } }, label = "tuts")
                    Column(Modifier.width(key).fillMaxHeight().padding(horizontal = 1.5.dp)
                        .padding(top = dip.coerceAtLeast(0.dp))
                        .clip(RoundedCornerShape(6.dp, 6.dp, if (i == 4) 14.dp else 10.dp, if (i == 0) 14.dp else 10.dp))
                        .background(if (down) Picked else Color(0xFFF7F5FA))
                        .clickable { down = true }.padding(bottom = 14.dp), Arrangement.Bottom, Alignment.CenterHorizontally) {
                        Image(app.icon, app.label, Modifier.size(minOf(key - 14.dp, 44.dp)).clip(CircleShape))
                        Text(app.label, Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp), Color(0xFF1C1A22), 10.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            // tuts hitam tepat di sela tuts putih ke-1|2, 2|3, dan 4|5
            val menu = listOf(
                Triple(1, "Semua" to Ic.Grid, openAll),
                Triple(2, "Cuaca" to Ic.Cloud, s.openDetail),
                Triple(4, "Atur" to Ic.Settings, s.openSettings),
            )
            val wide = key * .72f
            menu.forEach { (at, look, go) ->
                Column(Modifier.offset(x = key * at.toFloat() - wide / 2).size(wide, 148.dp)
                    .clip(RoundedCornerShape(0.dp, 0.dp, 12.dp, 12.dp)).background(Color(0xFF1C1A22))
                    .clickable(onClick = go).padding(bottom = 12.dp), Arrangement.Bottom, Alignment.CenterHorizontally) {
                    Icon(look.second, null, Modifier.size(20.dp), Color.White)
                    Text(look.first, Modifier.padding(top = 4.dp), Color.White, 10.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun PopHome(s: MenuState, sheet: Color, openAll: () -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(top = 76.dp).clip(RoundedCornerShape(40.dp)).themeBg(sheet).glassEdge(RoundedCornerShape(40.dp)).tap {}.padding(Gap),
            verticalArrangement = Arrangement.spacedBy(Gap),
        ) {
            // ruang untuk bagian widget yang menimpa kartu
            Spacer(Modifier.height(70.dp))
            Column(Modifier.padding(horizontal = 10.dp).rise(2, From.Left)) {
                Text("Halo, ${StartLayout.userName}", color = Dark, fontSize = 24.sp, lineHeight = 30.sp,
                    fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(rememberTime("EEEE, d MMMM"), color = Purple, fontSize = 13.sp)
            }
            if (MusicStyle.enabled) Box(Modifier.fillMaxWidth().rise(3)) { MusicPlayer() }
            DockRow(s)
            Row(Modifier.fillMaxWidth().height(52.dp).rise(6), Arrangement.spacedBy(8.dp)) {
                MorphButton(Ic.Grid, "Semua aplikasi", Modifier.weight(1f).fillMaxHeight(), true, "Semua aplikasi", openAll)
                MorphButton(Ic.Settings, "Pengaturan", Modifier.width(64.dp).fillMaxHeight(), false, onClick = s.openSettings)
            }
        }
        ChosenClock(s, Modifier.align(Alignment.TopStart).padding(start = 8.dp).size(146.dp)
            .rise(1, From.Pop).graphicsLayer { rotationZ = -6f })
        ChosenWeather(s, Modifier.align(Alignment.TopEnd).padding(top = 30.dp, end = 8.dp).size(118.dp)
            .rise(2, From.Pop).graphicsLayer { rotationZ = 8f })
    }
}

@Composable
fun IslandHome(s: MenuState, openAll: () -> Unit) {
    val music = rememberNowPlaying()
    // piringan berputar hanya saat musik diputar
    val spin = remember { Animatable(0f) }
    LaunchedEffect(music.playing) {
        if (music.playing) while (true) {
            spin.animateTo(spin.value + 360f, tween(8000, easing = LinearEasing))
        }
    }

    Row(Modifier.fillMaxWidth().height(188.dp), Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier.weight(1.3f).fillMaxHeight().rise(0, From.Left)
                .clip(RoundedCornerShape(80.dp, 80.dp, 24.dp, 80.dp)).background(Purple),
            Arrangement.Center, Alignment.CenterHorizontally,
        ) {
            Text(rememberTime("HH"), color = OnAccent, fontSize = 68.sp, lineHeight = 66.sp, fontFamily = ClockFont.family, fontWeight = FontWeight.Black)
            Text(rememberTime("mm"), color = OnAccent.copy(alpha = .65f), fontSize = 68.sp, lineHeight = 66.sp, fontFamily = ClockFont.family, fontWeight = FontWeight.Black)
            Text(rememberTime("EEE, d MMM"), color = OnAccent, fontSize = 12.sp)
        }
        Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.SpaceBetween) {
            Column(
                Modifier.fillMaxWidth().height(122.dp).rise(1, From.Right)
                    .clip(RoundedCornerShape(50)).background(Tile).clickable(onClick = s.openDetail),
                Arrangement.Center, Alignment.CenterHorizontally,
            ) {
                Sprite(0, s.wx, Modifier.size(50.dp))
                Text("${s.wx.temp}°", color = Dark, fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.Black)
                Text(s.wx.desc, color = Dark, fontSize = 11.sp, maxLines = 1)
            }
            MorphButton(Ic.Settings, "Pengaturan", Modifier.fillMaxWidth().height(54.dp).rise(2, From.Right), false, onClick = s.openSettings)
        }
    }
    if (MusicStyle.enabled) {
        // piringan lebih besar dari kapsulnya sehingga menonjol ke atas dan bawah
        Box(Modifier.fillMaxWidth().height(112.dp).rise(3), Alignment.CenterStart) {
            Row(
                Modifier.fillMaxWidth().padding(start = 48.dp).height(86.dp).clip(RoundedCornerShape(12.dp, 43.dp, 43.dp, 12.dp))
                    .background(Tile).padding(start = 72.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(music.title, color = Dark, fontSize = 14.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(music.artist, color = Dark, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row {
                        listOf(
                            Triple(R.drawable.ic_prev, "Sebelumnya", music.prev),
                            Triple(if (music.playing) R.drawable.ic_pause else R.drawable.ic_play, "Putar atau jeda", music.play),
                            Triple(R.drawable.ic_next, "Berikutnya", music.next),
                        ).forEach { (icon, label, click) ->
                            Box(Modifier.size(38.dp, 32.dp).clip(CircleShape).clickable(onClick = click), Alignment.Center) {
                                Icon(painterResource(icon), label, Modifier.size(18.dp), Purple)
                            }
                        }
                    }
                }
                PlayerListButton()
            }
            Box(
                Modifier.size(112.dp).graphicsLayer { rotationZ = spin.value % 360f }.clip(CircleShape).background(Color(0xFF1C1A22)),
                Alignment.Center,
            ) {
                val art = music.art
                Box(Modifier.size(72.dp).clip(CircleShape).background(Picked), Alignment.Center) {
                    if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Icon(Ic.Music, null, Modifier.size(30.dp), Purple)
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth().height(78.dp), Arrangement.SpaceEvenly) {
        s.top(5).forEachIndexed { i, app ->
            AppDot(app, s, 54, Modifier.padding(top = if (i % 2 == 0) 0.dp else 20.dp).rise(4 + i, From.Pop))
        }
    }
    Box(Modifier.fillMaxWidth().padding(bottom = 4.dp), Alignment.Center) {
        MorphButton(Ic.Grid, "Semua aplikasi", Modifier.width(220.dp).height(52.dp).rise(7), true, "Semua aplikasi", openAll)
    }
}

@Composable
fun InboxHome(s: MenuState, openAll: () -> Unit) {
    val all = NotifListener.items
    Column(Modifier.fillMaxWidth().rise(0)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            // tab map berisi jumlah notifikasi
            Row(
                Modifier.clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)).background(Picked)
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Ic.Bell, null, Modifier.size(20.dp), Purple)
                Text("Kotak surat · ${all.size}", Modifier.padding(start = 8.dp), Dark, 14.sp, fontWeight = FontWeight.Black)
            }
            Spacer(Modifier.weight(1f))
            Text(rememberTime("HH:mm"), Modifier.padding(end = 8.dp, bottom = 2.dp), Purple, 36.sp,
                fontFamily = ClockFont.family, fontWeight = FontWeight.Black, maxLines = 1)
        }
        Column(
            Modifier.fillMaxWidth().heightIn(min = 150.dp).clip(RoundedCornerShape(0.dp, 28.dp, 28.dp, 28.dp))
                .background(Picked).padding(8.dp),
            Arrangement.spacedBy(6.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
        ) {
            if (all.isEmpty()) {
                Icon(Ic.Check, null, Modifier.size(36.dp), Purple)
                Text("Belum ada notifikasi", color = Dark, fontSize = 13.sp)
            } else {
                all.take(3).forEach { key(it.key) { InlineNotif(it) } }
                if (all.size > 3) Text("+${all.size - 3} lainnya", color = Dark, fontSize = 12.sp)
            }
        }
    }
    Row(Modifier.fillMaxWidth().rise(2), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Row(
            Modifier.height(60.dp).clip(RoundedCornerShape(20.dp)).background(Tile).clickable(onClick = s.openDetail)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Sprite(0, s.wx, Modifier.size(32.dp))
            Text("${s.wx.temp}°", Modifier.padding(start = 6.dp), Dark, 20.sp, fontWeight = FontWeight.Black)
        }
        MiniMusic(Modifier.weight(1f))
    }
    DockRow(s)
    Footer(s, openAll)
}

@Composable
fun TicketHome(s: MenuState, sheet: Color, openAll: () -> Unit) {
    var cut by remember { mutableIntStateOf(0) }
    val ink = Dark
    Column(Modifier.fillMaxWidth().rise(0).clip(TicketShape(cut.toFloat())).themeBg(sheet).glassEdge(TicketShape(cut.toFloat())).tap {}) {
        // bagian atas: jam berangkat menuju cuaca
        Column(Modifier.fillMaxWidth().onSizeChanged { cut = it.height }.padding(start = 22.dp, end = 22.dp, top = 18.dp, bottom = 18.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(rememberTime("HH:mm"), color = ink, fontSize = 36.sp, lineHeight = 40.sp, fontFamily = ClockFont.family, fontWeight = FontWeight.Black)
                    Text(rememberTime("EEE, d MMM"), color = ink, fontSize = 12.sp)
                }
                Box(Modifier.weight(1f), Alignment.Center) { Sprite(0, s.wx, Modifier.size(44.dp)) }
                Column(Modifier.widthIn(max = 100.dp).clickable(onClick = s.openDetail), horizontalAlignment = Alignment.End) {
                    Text("${s.wx.temp}°", color = Purple, fontSize = 36.sp, lineHeight = 40.sp, fontWeight = FontWeight.Black)
                    Text(s.wx.city, color = ink, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text("PENUMPANG  ${StartLayout.userName.uppercase()}", Modifier.padding(top = 10.dp), Purple, 11.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        // garis sobek sejajar dengan takik
        Canvas(Modifier.fillMaxWidth().height(2.dp).padding(horizontal = 22.dp)) {
            drawLine(ink.copy(alpha = .35f), Offset(0f, 0f), Offset(size.width, 0f), 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())))
        }
        Column(Modifier.fillMaxWidth().padding(Gap).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(Gap)) {
            MusicPlayer()
            // aplikasi sebagai nomor kursi
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                s.top(5).forEachIndexed { i, app ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        AppDot(app, s, 48)
                        Text("${i + 1}A", Modifier.padding(top = 3.dp), ink, 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            // kode batang membuka semua aplikasi
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(Tile).clickable(onClick = openAll)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Canvas(Modifier.fillMaxWidth().height(26.dp)) {
                        var x = 0f
                        var i = 0
                        while (x < size.width) {
                            val w = (1 + i * 7 % 3) * 1.5.dp.toPx()
                            drawRect(ink, Offset(x, 0f), Size(minOf(w, size.width - x), size.height))
                            x += w + (1 + i * 5 % 2) * 2.dp.toPx()
                            i++
                        }
                    }
                    Text("SEMUA APLIKASI", Modifier.padding(top = 4.dp), ink, 10.sp, fontWeight = FontWeight.Bold)
                }
                MorphButton(Ic.Settings, "Pengaturan", Modifier.size(58.dp), true, onClick = s.openSettings)
            }
        }
    }
}

/** Tombol bawah untuk layout Kubah. */
@Composable
private fun FloatKeys(s: MenuState, openAll: () -> Unit) =
    Row(Modifier.fillMaxWidth().height(52.dp).rise(5), Arrangement.spacedBy(8.dp)) {
        MorphButton(Ic.Grid, "Semua aplikasi", Modifier.weight(1f).fillMaxHeight(), true, "Semua aplikasi", openAll)
        MorphButton(Ic.Settings, "Pengaturan", Modifier.width(64.dp).fillMaxHeight(), false, onClick = s.openSettings)
    }

/** 39: Kubah. Jam menembus puncak, geser untuk memutar lengkungan aplikasi. */
@Composable
fun DomeHome(s: MenuState, sheet: Color, openAll: () -> Unit) {
    val apps = s.top(8)
    val rot = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val picked = apps.getOrNull(Math.floorMod((-rot.value / 45f).roundToInt(), 8))
    Box(Modifier.fillMaxWidth(), Alignment.TopCenter) {
        Column(Modifier.fillMaxWidth().padding(top = 56.dp)
            .clip(RoundedCornerShape(180.dp, 180.dp, 32.dp, 32.dp)).themeBg(sheet).glassEdge(RoundedCornerShape(180.dp, 180.dp, 32.dp, 32.dp)).tap {}.padding(Gap),
            verticalArrangement = Arrangement.spacedBy(Gap)) {
            Spacer(Modifier.height(52.dp))
            BoxWithConstraints(Modifier.fillMaxWidth().height(184.dp).pointerInput(Unit) {
                fun snap() { scope.launch { rot.animateTo((rot.value / 45f).roundToInt() * 45f, spring(.6f, 300f)) } }
                detectHorizontalDragGestures(onDragEnd = { snap() }, onDragCancel = { snap() }) { change, d ->
                    change.consume()
                    scope.launch { rot.snapTo(rot.value + d / 3f) }
                }
            }) {
                val r = minOf(maxWidth / 2 - 30.dp, 128.dp)
                apps.forEachIndexed { i, app ->
                    val a = (i * 45f + rot.value + 90f).mod(360f)
                    if (a <= 180.5f || a >= 359.5f) {
                        val t = Math.toRadians(a + 180.0)
                        val size = if (app == picked) 56.dp else 44.dp
                        Image(app.icon, app.label, Modifier
                            .offset(maxWidth / 2 + r * cos(t).toFloat() - size / 2, 156.dp + r * sin(t).toFloat() - size / 2)
                            .size(size).clip(CircleShape).clickable { s.launch(app.pkg) })
                    }
                }
                Column(Modifier.align(Alignment.BottomCenter).width(150.dp).clip(CircleShape).background(Picked)
                    .clickable { picked?.let { s.launch(it.pkg) } }.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(picked?.label ?: "Geser", color = Dark, fontSize = 14.sp, fontWeight = FontWeight.Black,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Geser untuk memutar", color = Purple, fontSize = 10.sp)
                }
            }
            MiniMusic(Modifier.fillMaxWidth().rise(2))
            Row(Modifier.fillMaxWidth().height(104.dp), Arrangement.spacedBy(Gap), Alignment.CenterVertically) {
                ChosenWeather(s, Modifier.size(104.dp).rise(3, From.Left))
                Box(Modifier.weight(1f)) { FloatKeys(s, openAll) }
            }
        }
        ChosenClock(s, Modifier.size(112.dp).rise(1, From.Pop))
    }
}

/** 40: Tali tarik. Aplikasi menggantung dari kartu; tarik ke bawah lalu lepas. */
@Composable
fun StringHome(s: MenuState, sheet: Color, openAll: () -> Unit) {
    val apps = s.top(4)
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(top = 48.dp).height(132.dp)
                .clip(RoundedCornerShape(48.dp, 48.dp, 20.dp, 20.dp)).themeBg(sheet).glassEdge(RoundedCornerShape(48.dp, 48.dp, 20.dp, 20.dp)).tap {}
                .padding(start = 24.dp, end = 128.dp), Arrangement.Center) {
                Text(rememberTime("HH:mm"), color = Purple, fontSize = 40.sp, lineHeight = 44.sp, fontFamily = ClockFont.family, fontWeight = FontWeight.Black)
                Text("Tarik tali untuk membuka", color = Dark, fontSize = 12.sp, maxLines = 2)
            }
            ChosenWeather(s, Modifier.align(Alignment.TopEnd).padding(end = 8.dp).size(112.dp)
                .rise(1, From.Pop).graphicsLayer { rotationZ = 6f })
        }
        Row(Modifier.fillMaxWidth().height(232.dp)) {
            apps.forEachIndexed { i, app ->
                val pull = remember { Animatable(0f) }
                val length = listOf(36, 84, 56, 100)[i].dp
                Column(Modifier.weight(1f).pointerInput(app.pkg) {
                    val max = 64.dp.toPx()
                    fun release() {
                        if (pull.value > max * .7f) s.launch(app.pkg)
                        scope.launch { pull.animateTo(0f, spring(.3f, 250f)) }
                    }
                    detectVerticalDragGestures(onDragEnd = { release() }, onDragCancel = { release() }) { change, d ->
                        change.consume()
                        scope.launch { pull.snapTo((pull.value + d).coerceIn(0f, max)) }
                    }
                }, horizontalAlignment = Alignment.CenterHorizontally) {
                    val extra = with(LocalDensity.current) { pull.value.coerceAtLeast(0f).toDp() }
                    Box(Modifier.width(3.dp).height(length + extra).background(Purple))
                    Box(Modifier.size(62.dp).clip(CircleShape).background(Tile).clickable { s.launch(app.pkg) }, Alignment.Center) {
                        Image(app.icon, app.label, Modifier.size(44.dp).clip(CircleShape))
                    }
                }
            }
        }
        StartFooter(s, sheet, openAll)
    }
}

private val FlowerShape = GenericShape { size, _ ->
    for (i in 0..120) {
        val t = i / 120f * 2 * PI.toFloat()
        val r = size.width / 2 * (.92f + .08f * cos(8 * t))
        val x = size.width / 2 + r * cos(t)
        val y = size.height / 2 + r * sin(t)
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** 41: Bunga mekar. Ketuk tengah, aplikasi mekar menembus kelopak. */
@Composable
fun BloomHome(s: MenuState, sheet: Color, openAll: () -> Unit) {
    val apps = s.top(8)
    var open by remember { mutableStateOf(false) }
    val bloom by animateFloatAsState(if (open) 1f else 0f, spring(.55f, 260f), label = "mekar")
    Box(Modifier.fillMaxWidth().height(328.dp), Alignment.Center) {
        Box(Modifier.size(260.dp).graphicsLayer { rotationZ = bloom * 45f }.clip(FlowerShape).background(Picked).tap {})
        Box(Modifier.size(150.dp).graphicsLayer { alpha = (1f - bloom).coerceIn(0f, 1f) }) {
            ChosenClock(s, Modifier.fillMaxSize())
        }
        if (bloom > .02f) apps.forEachIndexed { i, app ->
            val t = Math.toRadians(i * 45.0 - 90)
            val r = 128.dp * bloom
            Box(Modifier.offset(r * cos(t).toFloat(), r * sin(t).toFloat()).size(50.dp)
                .graphicsLayer { scaleX = bloom; scaleY = bloom }.clip(CircleShape).background(Tile)
                .clickable { s.launch(app.pkg) }, Alignment.Center) {
                Image(app.icon, app.label, Modifier.size(36.dp).clip(CircleShape))
            }
        }
        // tombol mekar: di bawah jam saat kuncup, pindah ke tengah saat mekar
        Box(Modifier.offset(y = 92.dp * (1f - bloom)).size(56.dp).clip(CircleShape).background(Purple)
            .clickable { open = !open }, Alignment.Center) {
            Icon(Ic.Grid, if (open) "Kuncupkan" else "Mekarkan", Modifier.size(26.dp), OnAccent)
        }
    }
    TileDeck(s, openAll)
}

/** 42: Tuas geser. Tuas lebih besar dari lintasannya; geser lalu lepas. */
@Composable
fun LeverHome(s: MenuState, sheet: Color, openAll: () -> Unit) {
    val apps = s.top(5)
    var at by remember { mutableFloatStateOf(.5f) }
    var held by remember { mutableStateOf(false) }
    val index = (at * apps.size).toInt().coerceIn(0, (apps.size - 1).coerceAtLeast(0))
    val app = apps.getOrNull(index)
    Row(Modifier.fillMaxWidth().height(148.dp), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        ChosenClock(s, Modifier.size(140.dp).rise(0, From.Left).graphicsLayer { rotationZ = -5f })
        ChosenWeather(s, Modifier.size(128.dp).rise(1, From.Pop).graphicsLayer { rotationZ = 7f })
    }
    Box(Modifier.fillMaxWidth(), Alignment.Center) {
        Text(if (held) app?.label ?: "" else "Geser tuas, lepas untuk membuka",
            Modifier.clip(CircleShape).background(Picked).padding(horizontal = 16.dp, vertical = 8.dp),
            Dark, 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
    BoxWithConstraints(Modifier.fillMaxWidth().height(108.dp).rise(2), Alignment.CenterStart) {
        val slot = maxWidth / apps.size.coerceAtLeast(1)
        Box(Modifier.fillMaxWidth().height(72.dp).clip(CircleShape).background(Picked))
        Row(Modifier.fillMaxWidth()) {
            apps.forEach { Box(Modifier.width(slot), Alignment.Center) { Image(it.icon, it.label, Modifier.size(36.dp).clip(CircleShape)) } }
        }
        val x by animateDpAsState(slot * index.toFloat() + slot / 2 - 46.dp, spring(.6f, 500f), label = "tuas")
        Box(Modifier.offset(x = x).size(92.dp).clip(CircleShape).background(Purple), Alignment.Center) {
            if (app != null) Image(app.icon, app.label, Modifier.size(56.dp).clip(CircleShape))
        }
        // lapisan sentuh paling atas untuk ketuk dan geser
        Box(Modifier.fillMaxSize().pointerInput(apps) {
            detectTapGestures { o ->
                apps.getOrNull((o.x / size.width * apps.size).toInt())?.let { s.launch(it.pkg) }
            }
        }.pointerInput(apps) {
            detectHorizontalDragGestures(
                onDragStart = { held = true; at = it.x / size.width },
                onDragEnd = {
                    held = false
                    apps.getOrNull((at * apps.size).toInt().coerceIn(0, apps.lastIndex.coerceAtLeast(0)))?.let { s.launch(it.pkg) }
                },
                onDragCancel = { held = false },
            ) { change, _ -> change.consume(); at = (change.position.x / size.width).coerceIn(0f, 1f) }
        })
    }
    MiniMusic(Modifier.fillMaxWidth().rise(3))
    ListCard(s, openAll)
}

private val MachineShape = GenericShape { size, _ ->
    moveTo(size.width * .14f, 0f)
    lineTo(size.width * .86f, 0f)
    lineTo(size.width, size.height)
    lineTo(0f, size.height)
    close()
}

/** 43: Mesin kapsul. Putar kenop, satu aplikasi acak jatuh ke baki. */
@Composable
fun CapsuleHome(s: MenuState, sheet: Color, openAll: () -> Unit) {
    val apps = s.top(9)
    val turn = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var prize by remember { mutableStateOf<App?>(null) }
    Box(Modifier.fillMaxWidth().height(346.dp), Alignment.TopCenter) {
        Box(Modifier.size(240.dp).clip(CircleShape).themeBg(sheet).glassEdge(CircleShape).tap {}) {
            apps.forEachIndexed { i, app ->
                val t = i * 2.4f
                val r = 22f * sqrt(i.toFloat())
                Image(app.icon, app.label, Modifier.offset((102 + r * cos(t)).dp, (76 + r * sin(t)).dp)
                    .size(36.dp).graphicsLayer { rotationZ = turn.value + i * 37f }.clip(CircleShape)
                    .clickable { s.launch(app.pkg) })
            }
        }
        Box(Modifier.padding(top = 196.dp).fillMaxWidth().height(150.dp).clip(MachineShape).background(Purple).tap {})
        Box(Modifier.padding(top = 176.dp).size(84.dp).graphicsLayer { rotationZ = turn.value }
            .clip(CircleShape).background(Picked).clickable(enabled = !turn.isRunning) {
                scope.launch {
                    prize = null
                    turn.animateTo(turn.value + 360f, tween(700))
                    prize = apps.randomOrNull()
                }
            }, Alignment.Center) {
            Box(Modifier.size(56.dp, 16.dp).clip(CircleShape).background(Purple))
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp).width(210.dp).height(56.dp)
            .clip(CircleShape).background(Tile).clickable { prize?.let { s.launch(it.pkg) } }.padding(horizontal = 10.dp),
            Arrangement.Center, Alignment.CenterVertically) {
            val won = prize
            if (won != null) Image(won.icon, null, Modifier.size(40.dp).clip(CircleShape))
            Text(won?.let { "Buka ${it.label}" } ?: "Putar kenopnya", Modifier.padding(start = 10.dp), Dark, 13.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        ChosenClock(s, Modifier.align(Alignment.TopStart).size(96.dp).rise(1, From.Pop).graphicsLayer { rotationZ = -8f })
        ChosenWeather(s, Modifier.align(Alignment.TopEnd).size(96.dp).rise(2, From.Pop).graphicsLayer { rotationZ = 8f })
    }
    SplitCard(s, sheet, openAll)
}

// ---------- bagian bawah berbentuk kartu, tiap layout berbeda ----------

/** Tali tarik: musik di atas, lalu footer ala start menu Windows (akun, semua aplikasi, pengaturan). */
@Composable
private fun StartFooter(s: MenuState, sheet: Color, openAll: () -> Unit) =
    Column(Modifier.fillMaxWidth().rise(3).clip(Big).themeBg(sheet).glassEdge(Big).tap {}.padding(Gap), Arrangement.spacedBy(Gap)) {
        MiniMusic(Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Tile).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(Purple), Alignment.Center) {
                Text(StartLayout.userName.take(1).uppercase(), color = OnAccent, fontSize = 16.sp, fontWeight = FontWeight.Black)
            }
            Text(StartLayout.userName, Modifier.weight(1f).padding(horizontal = 10.dp), Dark, 13.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Semua aplikasi  ›", Modifier.clip(RoundedCornerShape(10.dp)).background(Picked).clickable(onClick = openAll)
                .padding(horizontal = 12.dp, vertical = 9.dp), Dark, 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Box(Modifier.padding(start = 6.dp).size(36.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = s.openSettings),
                Alignment.Center) { Icon(Ic.Settings, "Pengaturan", Modifier.size(20.dp), Dark) }
        }
    }

/** Bunga mekar: kartu pemutar di kiri, dua ubin di kanan. Tanpa musik, ubinnya berjajar. */
@Composable
private fun TileDeck(s: MenuState, openAll: () -> Unit) {
    @Composable
    fun Square(icon: ImageVector, text: String, modifier: Modifier, bg: Color, ink: Color, click: () -> Unit) =
        Row(modifier.clip(RoundedCornerShape(18.dp)).background(bg).clickable(onClick = click).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(20.dp), ink)
            Text(text, Modifier.padding(start = 8.dp), ink, 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    if (!MusicStyle.enabled) {
        Row(Modifier.fillMaxWidth().height(56.dp).rise(3), Arrangement.spacedBy(Gap)) {
            Square(Ic.Grid, "Semua aplikasi", Modifier.weight(1f).fillMaxHeight(), Purple, OnAccent, openAll)
            Square(Ic.Settings, "Pengaturan", Modifier.weight(1f).fillMaxHeight(), Tile, Dark, s.openSettings)
        }
        return
    }
    val m = rememberNowPlaying()
    Row(Modifier.fillMaxWidth().height(126.dp).rise(3), Arrangement.spacedBy(Gap)) {
        Column(Modifier.weight(1.2f).fillMaxHeight().clip(Big).background(Tile).padding(12.dp), Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(Picked), Alignment.Center) {
                    val art = m.art
                    if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Icon(Ic.Music, null, Modifier.size(22.dp), Purple)
                }
                Column(Modifier.padding(start = 8.dp)) {
                    Text(m.title, color = Dark, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(m.artist, color = Dark, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                listOf(
                    Triple(R.drawable.ic_prev, "Sebelumnya", m.prev),
                    Triple(if (m.playing) R.drawable.ic_pause else R.drawable.ic_play, "Putar atau jeda", m.play),
                    Triple(R.drawable.ic_next, "Berikutnya", m.next),
                ).forEach { (icon, label, click) ->
                    Box(Modifier.size(36.dp).clip(CircleShape).clickable(onClick = click), Alignment.Center) {
                        Icon(painterResource(icon), label, Modifier.size(18.dp), Purple)
                    }
                }
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(Gap)) {
            Square(Ic.Grid, "Semua aplikasi", Modifier.fillMaxWidth().weight(1f), Purple, OnAccent, openAll)
            Square(Ic.Settings, "Pengaturan", Modifier.fillMaxWidth().weight(1f), Tile, Dark, s.openSettings)
        }
    }
}

/** Tuas geser: satu kartu berisi dua baris daftar seperti menu Windows. */
@Composable
private fun ListCard(s: MenuState, openAll: () -> Unit) =
    Column(Modifier.fillMaxWidth().rise(4).clip(RoundedCornerShape(18.dp)).background(Tile)) {
        listOf(
            Triple(Ic.Grid, "Semua aplikasi", openAll),
            Triple(Ic.Settings, "Pengaturan", s.openSettings),
        ).forEachIndexed { i, (icon, text, click) ->
            if (i > 0) Box(Modifier.fillMaxWidth().padding(start = 50.dp).height(1.dp).background(Dark.copy(alpha = .12f)))
            Row(Modifier.fillMaxWidth().clickable(onClick = click).padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, Modifier.size(20.dp), Purple)
                Text(text, Modifier.weight(1f).padding(start = 14.dp), Dark, 13.sp, fontWeight = FontWeight.Bold)
                Icon(Ic.Next, null, Modifier.size(16.dp), Dark)
            }
        }
    }

/** Mesin kapsul: satu panel, musik lalu bilah terbelah dua di bawahnya. */
@Composable
private fun SplitCard(s: MenuState, sheet: Color, openAll: () -> Unit) =
    Column(Modifier.fillMaxWidth().rise(3).clip(RoundedCornerShape(20.dp)).themeBg(sheet).glassEdge(RoundedCornerShape(20.dp)).tap {}) {
        if (MusicStyle.enabled) MiniMusic(Modifier.fillMaxWidth().padding(start = Gap, end = Gap, top = Gap))
        Row(Modifier.fillMaxWidth().height(62.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(
                Triple(Ic.Grid, "Semua aplikasi", openAll),
                Triple(Ic.Settings, "Pengaturan", s.openSettings),
            ).forEachIndexed { i, (icon, text, click) ->
                if (i > 0) Box(Modifier.width(1.dp).height(28.dp).background(Dark.copy(alpha = .18f)))
                Column(Modifier.weight(1f).fillMaxHeight().clickable(onClick = click), Arrangement.Center, Alignment.CenterHorizontally) {
                    Icon(icon, null, Modifier.size(20.dp), Purple)
                    Text(text, Modifier.padding(top = 3.dp), Dark, 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }

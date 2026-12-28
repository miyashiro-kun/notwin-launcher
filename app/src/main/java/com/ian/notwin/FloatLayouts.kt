package com.ian.notwin

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

private fun MenuState.picks(n: Int) = (pins + recent + apps).distinctBy { it.pkg }.take(n)

// ---------- 34: Jendela timbul, jam dan cuaca keluar dari tepi atas kartu ----------

@Composable
fun PopHome(s: MenuState, sheet: Color, openAll: () -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(top = 76.dp).clip(RoundedCornerShape(40.dp)).background(sheet).tap {}.padding(Gap),
            verticalArrangement = Arrangement.spacedBy(Gap),
        ) {
            // ruang untuk bagian widget yang menimpa kartu
            Spacer(Modifier.height(70.dp))
            Column(Modifier.padding(horizontal = 10.dp).rise(2, From.Left)) {
                Text("Halo, ${StartLayout.userName}", color = Dark, fontSize = 24.sp, lineHeight = 30.sp,
                    fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(rememberTime("EEEE, d MMMM"), color = Purple, fontSize = 13.sp)
            }
            Box(Modifier.fillMaxWidth().rise(3)) { MusicPlayer() }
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

// ---------- 35: Pulau melayang, tanpa kartu sama sekali ----------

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
            Text(rememberTime("HH"), color = OnAccent, fontSize = 68.sp, lineHeight = 66.sp, fontWeight = FontWeight.Black)
            Text(rememberTime("mm"), color = OnAccent.copy(alpha = .65f), fontSize = 68.sp, lineHeight = 66.sp, fontWeight = FontWeight.Black)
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
    Row(Modifier.fillMaxWidth().height(78.dp), Arrangement.SpaceEvenly) {
        s.picks(5).forEachIndexed { i, app ->
            AppDot(app, s, 54, Modifier.padding(top = if (i % 2 == 0) 0.dp else 20.dp).rise(4 + i, From.Pop))
        }
    }
    Box(Modifier.fillMaxWidth().padding(bottom = 4.dp), Alignment.Center) {
        MorphButton(Ic.Grid, "Semua aplikasi", Modifier.width(220.dp).height(52.dp).rise(7), true, "Semua aplikasi", openAll)
    }
}

// ---------- 36: Kotak surat, notifikasi ada di dalam start menu ----------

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
                fontWeight = FontWeight.Black, maxLines = 1)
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

// ---------- 37: Tiket, kartu dengan takik dan garis sobek ----------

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

@Composable
fun TicketHome(s: MenuState, sheet: Color, openAll: () -> Unit) {
    var cut by remember { mutableIntStateOf(0) }
    val ink = Dark
    Column(Modifier.fillMaxWidth().rise(0).clip(TicketShape(cut.toFloat())).background(sheet).tap {}) {
        // bagian atas: jam berangkat menuju cuaca
        Column(Modifier.fillMaxWidth().onSizeChanged { cut = it.height }.padding(start = 22.dp, end = 22.dp, top = 18.dp, bottom = 18.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(rememberTime("HH:mm"), color = ink, fontSize = 36.sp, lineHeight = 40.sp, fontWeight = FontWeight.Black)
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
                s.picks(5).forEachIndexed { i, app ->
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

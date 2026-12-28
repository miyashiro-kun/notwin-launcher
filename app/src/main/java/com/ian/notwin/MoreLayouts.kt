package com.ian.notwin

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch
import kotlin.math.*

private fun MenuState.list(n: Int) = (pins + recent + apps).distinctBy { it.pkg }.take(n)

private fun polar(deg: Float, r: Float) =
    Modifier.offset((r * cos(Math.toRadians(deg.toDouble()))).toFloat().dp, (r * sin(Math.toRadians(deg.toDouble()))).toFloat().dp)

/** Kartu jam dan cuaca, dipakai sebagai kepala Radar dan Telepon putar. */
@Composable
private fun StatusHeader(s: MenuState) =
    Row(Modifier.fillMaxWidth().height(84.dp).rise(0), Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(24.dp, 12.dp, 12.dp, 24.dp)).background(Tile)
            .padding(horizontal = 18.dp), Arrangement.Center) {
            Text(rememberTime("HH:mm"), color = Purple, fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Black, maxLines = 1)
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

/** Radar: sapuan berputar, aplikasi yang tersapu menyala. */
@Composable
fun RadarHome(s: MenuState, openAll: () -> Unit) {
    val apps = s.list(9)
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
            Text(rememberTime("HH:mm"), Modifier.weight(1f), OnAccent, 38.sp, fontWeight = FontWeight.Black, maxLines = 1)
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
    val apps = s.list(8)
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
    val apps = s.list(5)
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

/** Pemutar satu baris. */
@Composable
fun MiniMusic(modifier: Modifier = Modifier) {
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

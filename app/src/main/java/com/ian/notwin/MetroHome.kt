package com.ian.notwin

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import android.content.Intent
import android.provider.AlarmClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

// Layout "Metro": grid 4 kolom bergaya Windows, tile sudut tajam dengan live tile yang membalik.

// tema Neo dan Clay butuh jarak lebih lega untuk bayangannya
private val TileGap get() = if (chunky) 8.dp else 4.dp

/** Tile siku seperti Windows; di tema Neo dan Clay mengikuti sudut temanya. */
fun metroShape(): Shape = if (chunky) RoundedCornerShape(12.dp) else RectangleShape

/** Variasi warna tile dari satu aksen, seperti Windows. */
private fun tone(dim: Float = 0f) = lerp(Theme.accent, Color.Black, dim)
private val OnTile get() = if (tone().let { .299f * it.red + .587f * it.green + .114f * it.blue } > .62f) Color.Black else Color.White

/** Tile dasar: mengecil saat ditekan; kalau [faces] lebih dari satu, isinya membalik bergantian. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MetroTile(
    modifier: Modifier, color: Color, faces: Int = 1, offset: Int = 0,
    onClick: () -> Unit, onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.(Int) -> Unit,
) {
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .95f else 1f, label = "tekan")
    var face by remember { mutableIntStateOf(0) }
    val turn = remember { Animatable(0f) }
    val covered = LocalCovered.current
    LaunchedEffect(faces, covered) {
        turn.snapTo(0f)
        if (faces < 2 || covered) return@LaunchedEffect
        delay(offset * 700L)
        while (true) {
            delay(4500)
            turn.animateTo(90f, tween(220))
            face = (face + 1) % faces
            turn.snapTo(-90f)
            turn.animateTo(0f, tween(260))
        }
    }
    Box(
        modifier.graphicsLayer {
            scaleX = scale; scaleY = scale
            rotationX = turn.value
            cameraDistance = 16 * density
        }.slab(metroShape(), color)
            .combinedClickable(press, null, onClick = onClick, onLongClick = onLongClick),
    ) { content(face % faces) }
}

@Composable
private fun BoxScope.MetroCaption(text: String) =
    Text(text, Modifier.align(Alignment.BottomStart).padding(8.dp), OnTile, 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
private fun MetroLine(text: String, size: Int, weight: FontWeight = FontWeight.Normal) =
    Text(text, color = OnTile, fontSize = size.sp, lineHeight = (size + 5).sp, fontWeight = weight, maxLines = 1,
        overflow = TextOverflow.Ellipsis)

@Composable
private fun MetroClock(modifier: Modifier) {
    val ctx = LocalContext.current
    val now = rememberNow()
    val millis = now.time
    val (events, granted) = rememberTodayEvents(millis)
    var asked by remember { mutableIntStateOf(0) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { asked++ }
    MetroTile(modifier, tone(), faces = 2, onClick = {
        runCatching { ctx.startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }) { face ->
        Column(Modifier.align(Alignment.CenterStart).padding(horizontal = 16.dp)) {
            val big = if (events.isEmpty()) 64 else 54
            Text(now.fmt(if (face == 0) "HH:mm" else "d"), color = OnTile, fontSize = big.sp, lineHeight = (big + 6).sp,
                fontWeight = FontWeight.Light, fontFamily = if (face == 0) ClockFont.family else null, maxLines = 1, softWrap = false)
            MetroLine(now.fmt(if (face == 0) "EEEE, d MMMM" else "EEEE, MMMM yyyy"), 15)
            events.firstOrNull()?.let {
                MetroLine(if (events.size > 1 && face == 0) "• $it  +${events.size - 1}" else "• $it", 14, FontWeight.SemiBold)
            }
            if (face == 1) events.getOrNull(1)?.let { MetroLine("• $it", 14, FontWeight.SemiBold) }
        }
        // versi Lite tidak meminta izin kalender
        if (BuildConfig.FLAVOR == "full" && !granted) Text(
            "Tampilkan acara",
            Modifier.align(Alignment.TopEnd).padding(6.dp).background(Color.Black.copy(alpha = .45f))
                .clickable { request.launch(android.Manifest.permission.READ_CALENDAR) }
                .padding(horizontal = 8.dp, vertical = 4.dp),
            Color.White, 11.sp,
        )
        MetroCaption("Jam")
    }
}

@Composable
private fun MetroWeather(s: MenuState, modifier: Modifier) {
    val w = s.wx
    MetroTile(modifier, tone(.18f), faces = if (w.temps.size >= 4) 3 else 2, offset = 2, onClick = s.openDetail) { face ->
        when (face) {
            0 -> Row(Modifier.align(Alignment.Center).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Sprite(6, w, Modifier.size(64.dp))
                Text("${w.temp}°", Modifier.padding(horizontal = 12.dp), OnTile, 52.sp, fontWeight = FontWeight.Light)
                Column(Modifier.weight(1f)) {
                    MetroLine(w.desc, 15, FontWeight.SemiBold)
                    MetroLine("↑${w.high}°  ↓${w.low}°", 13)
                }
            }
            1 -> Column(Modifier.align(Alignment.CenterStart).padding(horizontal = 16.dp)) {
                MetroLine("Terasa ${w.feels}°", 22)
                MetroLine("Kelembapan ${w.humidity}%", 13)
                MetroLine("Angin ${w.wind} ${w.dir}", 13)
                MetroLine("Peluang hujan ${w.rain}%", 13)
            }
            else -> Row(Modifier.fillMaxWidth().align(Alignment.Center).padding(horizontal = 12.dp), Arrangement.SpaceBetween) {
                val hour = rememberNow().fmt("H").toInt()
                w.temps.take(5).forEachIndexed { i, t ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        MetroLine(if (i == 0) "Kini" else "%02d".format((hour + i) % 24), 12)
                        // jam pertama mengikuti kondisi saat ini, sisanya ramalan per jam
                        val at = if (i == 0) w else w.copy(code = w.codes.getOrElse(i) { w.code }, day = w.days.getOrElse(i) { w.day })
                        Sprite(6, at, Modifier.padding(vertical = 4.dp).size(30.dp))
                        MetroLine("${t.roundToInt()}°", 22, FontWeight.Light)
                    }
                }
            }
        }
        MetroCaption(w.city)
    }
}

@Composable
private fun MetroMusic(modifier: Modifier) {
    val m = rememberNowPlaying()
    MetroTile(modifier, tone(.35f), onClick = m.open) {
        m.art?.let {
            Image(it, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = .55f)))
        }
        val ink = if (m.art != null) Color.White else OnTile
        Column(Modifier.fillMaxSize().padding(12.dp), Arrangement.SpaceBetween) {
            Column {
                Text(m.title, color = ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(m.artist, color = ink, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(Modifier.fillMaxWidth(), Arrangement.End) {
                listOf(
                    Triple(R.drawable.ic_prev, "Sebelumnya", m.prev),
                    Triple(if (m.playing) R.drawable.ic_pause else R.drawable.ic_play, if (m.playing) "Jeda" else "Putar", m.play),
                    Triple(R.drawable.ic_next, "Berikutnya", m.next),
                ).forEach { (icon, label, act) ->
                    Box(Modifier.size(44.dp).clickable(onClick = act), Alignment.Center) {
                        Icon(androidx.compose.ui.res.painterResource(icon), label, Modifier.size(26.dp), ink)
                    }
                }
            }
        }
    }
}

@Composable
private fun MetroApp(app: App?, s: MenuState, modifier: Modifier, size: Dp, small: Boolean = false, offset: Int = 0) {
    if (app == null) {
        Spacer(modifier)
        return
    }
    var menu by remember { mutableStateOf(false) }
    // hanya tile sedang yang hidup: sisi belakangnya menampilkan nama dan kategori
    val gallery = remember(app.pkg) { isGallery(app) }
    MetroTile(modifier, tone(if (small) .12f else 0f), faces = if (small || gallery) 1 else 2, offset = offset,
        onClick = { s.launch(app.pkg) }, onLongClick = { menu = true }) { face ->
        if (gallery) PhotoFace(app, small, size)
        else if (face == 0) {
            Image(app.icon, app.label, Modifier.align(Alignment.Center).size(size).appIcon())
            if (!small) MetroCaption(app.label)
        } else Column(Modifier.align(Alignment.CenterStart).padding(10.dp)) {
            MetroLine(app.label, 18, FontWeight.Light)
            MetroLine(app.category, 12)
        }
        AppMenu(app, menu, app in s.pins, { s.togglePin(app) }) { menu = false }
    }
}

/** Empat tile kecil yang mengisi ruang satu tile sedang. */
@Composable
private fun MetroQuad(apps: List<App?>, s: MenuState, unit: Dp) =
    Column(verticalArrangement = Arrangement.spacedBy(TileGap)) {
        for (row in 0..1) Row(horizontalArrangement = Arrangement.spacedBy(TileGap)) {
            for (col in 0..1) MetroApp(apps.getOrNull(row * 2 + col), s, Modifier.size(unit), unit * .5f, small = true)
        }
    }

@Composable
fun MetroHome(s: MenuState, openAll: () -> Unit) {
    var editing by remember { mutableStateOf(false) }
    val apps = s.featured(13)
    val text = Dark
    Column(Modifier.fillMaxWidth().metroSwipe(toLeft = true, action = openAll)
        .padding(12.dp), Arrangement.spacedBy(TileGap)) {
        Text("Start", Modifier.padding(bottom = 10.dp), text, 36.sp, fontWeight = FontWeight.Light)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val unit = (maxWidth - TileGap * 3) / 4
            val medium = unit * 2 + TileGap
            val icon = unit * .75f
            val wide = Modifier.fillMaxWidth().height(medium)
            val square = Modifier.size(medium)
            @Composable
            fun TileRow(content: @Composable () -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(TileGap)) { content() }
            Column(verticalArrangement = Arrangement.spacedBy(TileGap)) {
                MetroClock(wide.rise(0))
                MetroWeather(s, wide.rise(1))
                TileRow {
                    MetroApp(apps.getOrNull(0), s, square, icon)
                    MetroQuad(apps.drop(1).take(4), s, unit)
                }
                if (MusicStyle.enabled) MetroMusic(wide.rise(2))
                TileRow {
                    MetroQuad(apps.drop(5).take(4), s, unit)
                    MetroApp(apps.getOrNull(9), s, square, icon, offset = 1)
                }
                MetroApp(apps.getOrNull(10), s, wide, icon, offset = 3)
                TileRow {
                    MetroApp(apps.getOrNull(11), s, square, icon, offset = 4)
                    MetroApp(apps.getOrNull(12), s, square, icon, offset = 5)
                }
            }
        }
        // kartu akun + pengaturan di kiri, semua aplikasi di kanan
        Row(Modifier.fillMaxWidth().padding(top = 10.dp).height(56.dp), Arrangement.spacedBy(TileGap)) {
            Row(Modifier.weight(1f).fillMaxHeight().slab(metroShape(), Tile).clickable(onClick = s.openSettings)
                .padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(36) { editing = true }
                Column(Modifier.padding(start = 10.dp)) {
                    Text(StartLayout.userName, color = text, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Pengaturan", color = text.copy(alpha = .75f), fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1)
                }
            }
            Box(Modifier.weight(1f).fillMaxHeight().slab(metroShape(), Tile).clickable(onClick = openAll), Alignment.Center) {
                Text("Semua aplikasi  →", color = text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
    if (editing) PinEditor(s) { editing = false }
}
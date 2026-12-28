package com.ian.notwin

import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.lazy.rememberLazyListState
import android.content.ComponentName
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.SystemClock
import android.service.media.MediaBrowserService
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay

private const val Namida = "com.msob7y.namida"

object PlayerPanel { var open by mutableStateOf(false) }

@Composable
fun PlayerListButton(modifier: Modifier = Modifier) =
    Box(modifier.size(32.dp).clip(Round).background(Picked).clickable { PlayerPanel.open = true }, Alignment.Center) {
        Icon(Ic.ListView, "Player dan playlist", Modifier.size(18.dp), Dark)
    }

/** Layanan media milik pemutar yang sedang aktif, kalau tidak ada memakai Namida. */
private fun browserService(c: Context): ComponentName? =
    listOfNotNull(mediaController(c)?.packageName, Namida).distinct().firstNotNullOfOrNull { pkg ->
        c.packageManager.queryIntentServices(Intent(MediaBrowserService.SERVICE_INTERFACE).setPackage(pkg), 0)
            .firstOrNull()?.serviceInfo?.let { ComponentName(it.packageName, it.name) }
    }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PlayerSheet() {
    val ctx = LocalContext.current
    val service = remember { browserService(ctx) }
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var browser by remember { mutableStateOf<MediaBrowser?>(null) }
    var failed by remember { mutableStateOf(service == null) }

    DisposableEffect(service) {
        var b: MediaBrowser? = null
        if (service != null) {
            b = MediaBrowser(ctx, service, object : MediaBrowser.ConnectionCallback() {
                override fun onConnected() {
                    controller = MediaController(ctx, b!!.sessionToken); browser = b
                }
                override fun onConnectionFailed() { failed = true }
                override fun onConnectionSuspended() { browser = null; controller = null }
            }, null)
            runCatching { b.connect() }.onFailure { failed = true }
        }
        onDispose { b?.disconnect() }
    }

    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(500); tick++ } }
    // dibaca ulang tiap tick
    val mc = remember(tick, controller) { controller ?: mediaController(ctx) }
    val state = remember(tick, mc) { mc?.playbackState }
    val meta = remember(tick, mc) { mc?.metadata }
    val playing = state?.state == PlaybackState.STATE_PLAYING
    val duration = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
    val position = state?.let {
        it.position + if (playing) ((SystemClock.elapsedRealtime() - it.lastPositionUpdateTime) * it.playbackSpeed).toLong() else 0L
    } ?: 0L
    val controls = mc?.transportControls
    fun custom(name: String) { controls?.sendCustomAction(name, Bundle()) }

    fun clock(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)
    val accent = MaterialTheme.colorScheme
    Dialog({ PlayerPanel.open = false }, DialogProperties(usePlatformDefaultWidth = false)) {
        val enter = remember { Animatable(0f) }
        LaunchedEffect(Unit) { enter.animateTo(1f, spring(.75f, 300f)) }
        Column(
            Modifier.fillMaxWidth(.95f).fillMaxHeight(.94f)
                .graphicsLayer { translationY = (1f - enter.value) * 300.dp.toPx(); alpha = enter.value.coerceIn(0f, 1f) }
                .clip(RoundedCornerShape(36.dp)).background(PageBg)
                .background(Brush.verticalGradient(listOf(Theme.accent.copy(alpha = .28f), Color.Transparent), endY = 800f))
                .padding(14.dp),
            Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally,
        ) {
            val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            val art = remember(title, mc) { mc?.art() }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Sedang diputar", Modifier.weight(1f).padding(start = 8.dp), Dark, style = MaterialTheme.typography.titleMedium)
                RoundControl(PlayerIcons.Down, "Tutup", 40, Tile, Dark) { PlayerPanel.open = false }
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Tile).padding(16.dp),
                Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val spin = remember { Animatable(0f) }
                    LaunchedEffect(playing) { while (playing) spin.animateTo(spin.value + 30f, tween(1000, easing = LinearEasing)) }
                    Box(Modifier.size(128.dp).graphicsLayer { rotationZ = spin.value }.clip(RoundedCornerShape(50)).background(accent.primaryContainer), Alignment.Center) {
                        if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        else Icon(Ic.Music, null, Modifier.size(48.dp), accent.onPrimaryContainer)
                    }
                    Column(Modifier.weight(1f).padding(start = 16.dp), Arrangement.spacedBy(4.dp)) {
                        Text(title ?: "Belum ada lagu", Modifier.basicMarquee(), Dark, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, maxLines = 1)
                        Text(meta?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(), color = Purple, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                WaveSeekBar(if (duration > 0) position.toFloat() / duration else 0f, playing, Purple) {
                    if (duration > 0) controls?.seekTo((it * duration).toLong())
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Text(clock(position.coerceIn(0L, maxOf(duration, 0L))), color = Dark.copy(alpha = .7f), fontSize = 12.sp)
                    Text(clock(duration), color = Dark.copy(alpha = .7f), fontSize = 12.sp)
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    RoundControl(PlayerIcons.Shuffle, "Acak", 44, Color.Transparent, Dark) { custom("namida_widget_shuffle") }
                    RoundControl(PlayerIcons.Previous, "Sebelumnya", 54, Picked, Dark) { controls?.skipToPrevious() }
                    val playCorner by animateDpAsState(if (playing) 24.dp else 36.dp, spring(.6f, 300f), label = "putar")
                    Box(Modifier.size(84.dp, 68.dp).clip(RoundedCornerShape(playCorner.coerceAtLeast(0.dp))).background(accent.primary)
                        .clickable { if (playing) controls?.pause() else controls?.play() }, Alignment.Center) {
                        Icon(if (playing) PlayerIcons.Pause else PlayerIcons.Play, "Putar atau jeda", Modifier.size(34.dp), accent.onPrimary)
                    }
                    RoundControl(PlayerIcons.Next, "Berikutnya", 54, Picked, Dark) { controls?.skipToNext() }
                    RoundControl(PlayerIcons.Repeat, "Ulang", 44, Color.Transparent, Dark) { custom("namida_widget_repeat") }
                }
            }
            val queue = mc?.queue.orEmpty()
            val activeAt = queue.indexOfFirst { it.queueId == state?.activeQueueItemId }
            val listState = rememberLazyListState()
            LaunchedEffect(activeAt) { if (activeAt >= 0) listState.animateScrollToItem(activeAt) }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.Bottom) {
                Text("Antrean", Modifier.weight(1f), Dark, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
                if (queue.isNotEmpty()) Text("${queue.size} lagu", color = Purple, style = MaterialTheme.typography.labelLarge)
            }
            if (queue.isEmpty()) Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.Center, Alignment.CenterHorizontally) {
                Icon(Ic.Queue, null, Modifier.size(48.dp), Purple)
                Text("Antrean masih kosong", Modifier.padding(12.dp), Dark)
                Button({ ctx.packageManager.getLaunchIntentForPackage(service?.packageName ?: Namida)?.let(ctx::startActivity) }) { Text("Buka Namida") }
            } else LazyColumn(Modifier.weight(1f).fillMaxWidth(), listState, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                itemsIndexed(queue) { i, q ->
                    val on = i == activeAt
                    val top by animateDpAsState(if (on || i == 0) 32.dp else 8.dp, spring(.6f, 300f), label = "atas")
                    val bottom by animateDpAsState(if (on || i == queue.lastIndex) 32.dp else 8.dp, spring(.6f, 300f), label = "bawah")
                    val ink = if (on) accent.onPrimary else Dark
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = if (on) 5.dp else 0.dp)
                            .clip(RoundedCornerShape(top.coerceAtLeast(0.dp), top.coerceAtLeast(0.dp), bottom.coerceAtLeast(0.dp), bottom.coerceAtLeast(0.dp)))
                            .background(if (on) accent.primary else Tile)
                            .clickable { controls?.skipToQueueItem(q.queueId) }
                            .padding(horizontal = 16.dp, vertical = if (on) 18.dp else 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.width(36.dp)) {
                            if (on) Icon(PlayerIcons.Bars, "Sedang diputar", tint = ink)
                            else Text("${i + 1}", color = Purple, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(q.description.title?.toString().orEmpty(), color = ink, fontSize = if (on) 17.sp else 14.sp,
                                fontWeight = if (on) FontWeight.Bold else null, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(q.description.subtitle?.toString().orEmpty(), color = ink.copy(alpha = .65f), fontSize = 12.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RoundControl(icon: ImageVector, label: String, size: Int, bg: Color, ink: Color, onClick: () -> Unit) =
    Box(Modifier.size(size.dp).clip(Round).background(bg).clickable(onClick = onClick), Alignment.Center) {
        Icon(icon, label, Modifier.size((size * .48f).dp), ink)
    }

/** Ikon kontrol bersudut tumpul, khusus panel pemutar. */
private object PlayerIcons {
    private fun icon(path: String, filled: Boolean) = ImageVector.Builder("player", 24.dp, 24.dp, 24f, 24f).addPath(
        PathParser().parsePathString(path).toNodes(),
        fill = if (filled) SolidColor(Color.Black) else null,
        stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
    ).build()

    val Play = icon("M8 5L19 12L8 19Z", true)
    val Pause = icon("M7 5h2v14H7zM15 5h2v14h-2z", true)
    val Previous = icon("M18 6L9 12L18 18ZM5 6V18", true)
    val Next = icon("M6 6L15 12L6 18ZM19 6V18", true)
    val Shuffle = icon("M3 7h3c5 0 7 10 12 10h3M3 17h3c2 0 3.500 -1.500 4.700 -3.300M13.300 10.300C14.500 8.500 16 7 18 7h3M18 4l3 3l-3 3M18 14l3 3l-3 3", false)
    val Repeat = icon("M4 11V10a3 3 0 0 1 3-3h13M17 4l3 3l-3 3M20 13v1a3 3 0 0 1-3 3H4M7 20l-3-3l3-3", false)
    val Down = icon("M6 9l6 6l6-6", false)
    val Bars = icon("M6 10v4M12 5v14M18 8v8", false)
}

@Composable
fun PlayerListPill(modifier: Modifier = Modifier) =
    Row(modifier.clip(Round).background(Picked).clickable { PlayerPanel.open = true }.padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Ic.Queue, null, Modifier.size(16.dp), Dark)
        Text("Antrean", Modifier.padding(start = 8.dp), Dark, fontSize = 12.sp)
    }

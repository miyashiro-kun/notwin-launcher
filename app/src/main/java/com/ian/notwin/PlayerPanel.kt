package com.ian.notwin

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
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

    // jejak folder yang sedang dibuka; kosong berarti akar
    val path = remember { mutableStateListOf<Pair<String, String>>() }
    var entries by remember { mutableStateOf<List<MediaBrowser.MediaItem>?>(null) }
    var queueTab by remember { mutableStateOf(false) }
    DisposableEffect(browser, path.lastOrNull()?.first) {
        val b = browser
        val id = path.lastOrNull()?.first ?: b?.root
        entries = null
        val callback = object : MediaBrowser.SubscriptionCallback() {
            override fun onChildrenLoaded(parentId: String, children: MutableList<MediaBrowser.MediaItem>) { entries = children }
            override fun onError(parentId: String) { entries = emptyList() }
        }
        if (b != null && id != null) b.subscribe(id, callback)
        onDispose { if (b != null && id != null && b.isConnected) b.unsubscribe(id) }
    }

    fun clock(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)
    val accent = MaterialTheme.colorScheme
    Dialog({ PlayerPanel.open = false }, DialogProperties(usePlatformDefaultWidth = false)) {
        val enter = remember { Animatable(0f) }
        LaunchedEffect(Unit) { enter.animateTo(1f, spring(.7f, 300f)) }
        Column(
            Modifier.fillMaxWidth(.96f).fillMaxHeight(.94f)
                .graphicsLayer { translationY = (1f - enter.value) * 300.dp.toPx(); alpha = enter.value.coerceIn(0f, 1f) }
                .clip(RoundedCornerShape(36.dp)).background(PageBg)
                .background(Brush.verticalGradient(listOf(Theme.accent.copy(alpha = .38f), Color.Transparent), endY = 900f))
                .padding(16.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
        ) {
            val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            val art = remember(title, mc) { mc?.art() }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Sedang diputar", Modifier.weight(1f), Dark, style = MaterialTheme.typography.titleMedium)
                FilledTonalIconButton({ PlayerPanel.open = false }) { Icon(Ic.Close, "Tutup", Modifier.size(20.dp)) }
            }
            // sampul membulat jadi lingkaran saat jeda, melebar saat diputar
            val corner by animateDpAsState(if (playing) 32.dp else 90.dp, spring(.6f, 200f), label = "sudut")
            val side by animateDpAsState(if (playing) 180.dp else 148.dp, spring(.5f, 200f), label = "sampul")
            Box(Modifier.height(188.dp), Alignment.Center) {
                Box(Modifier.size(side).clip(RoundedCornerShape(corner.coerceAtLeast(0.dp))).background(accent.primaryContainer), Alignment.Center) {
                    if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Icon(Ic.Music, null, Modifier.size(64.dp), accent.onPrimaryContainer)
                }
            }
            Text(title ?: "Belum ada lagu", Modifier.basicMarquee(), Dark, style = MaterialTheme.typography.headlineSmall, maxLines = 1)
            Text(meta?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(), color = Purple, maxLines = 1)
            WaveSeekBar(if (duration > 0) position.toFloat() / duration else 0f, playing, Purple) {
                if (duration > 0) controls?.seekTo((it * duration).toLong())
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text(clock(position.coerceIn(0L, maxOf(duration, 0L))), color = Dark, fontSize = 12.sp)
                Text(clock(duration), color = Dark, fontSize = 12.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ custom("namida_widget_shuffle") }) { Icon(Ic.Shuffle, "Acak", Modifier.size(22.dp), Dark) }
                FilledTonalIconButton({ controls?.skipToPrevious() }, Modifier.size(52.dp)) { Icon(painterResource(R.drawable.ic_prev), "Sebelumnya", Modifier.size(24.dp)) }
                FilledIconButton({ if (playing) controls?.pause() else controls?.play() }, Modifier.size(96.dp, 68.dp),
                    shape = RoundedCornerShape(if (playing) 22.dp else 34.dp)) {
                    Icon(painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play), "Putar atau jeda", Modifier.size(32.dp))
                }
                FilledTonalIconButton({ controls?.skipToNext() }, Modifier.size(52.dp)) { Icon(painterResource(R.drawable.ic_next), "Berikutnya", Modifier.size(24.dp)) }
                IconButton({ custom("namida_widget_repeat") }) { Icon(Ic.Repeat, "Ulang", Modifier.size(22.dp), Dark) }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                val liked = meta?.getRating(MediaMetadata.METADATA_KEY_USER_RATING)?.hasHeart() == true
                FilterChip(liked, { custom("favourite") }, { Text(if (liked) "Disukai" else "Suka") },
                    leadingIcon = { Icon(if (liked) Ic.HeartFull else Ic.Heart, null, Modifier.size(18.dp)) })
                state?.customActions.orEmpty().filter { it.action !in listOf("favourite", "shuffle", "repeatMode") }.forEach { c ->
                    AssistChip({ controls?.sendCustomAction(c, c.extras) }, { Text(c.name.toString()) })
                }
            }
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf("Perpustakaan", "Antrean").forEachIndexed { i, name ->
                    SegmentedButton(queueTab == (i == 1), { queueTab = i == 1 }, SegmentedButtonDefaults.itemShape(i, 2)) { Text(name) }
                }
            }
            if (!queueTab && path.isNotEmpty()) AssistChip({ path.removeAt(path.lastIndex) }, { Text("‹ ${path.last().second}") })

            @Composable
            fun Line(title: String, sub: String, active: Boolean, folder: Boolean, click: () -> Unit) = ListItem(
                headlineContent = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.clip(RoundedCornerShape(if (active) 32.dp else 16.dp)).clickable(onClick = click),
                supportingContent = if (sub.isEmpty()) null else { { Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                leadingContent = {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(if (folder) 14.dp else 22.dp))
                        .background(if (active) accent.primary else accent.primaryContainer), Alignment.Center) {
                        Icon(if (folder) Ic.Queue else Ic.Music, null, Modifier.size(22.dp),
                            if (active) accent.onPrimary else accent.onPrimaryContainer)
                    }
                },
                trailingContent = if (folder) { { Icon(Ic.Next, null, Modifier.size(18.dp)) } } else null,
                colors = ListItemDefaults.colors(containerColor = if (active) Picked else Tile,
                    headlineColor = Dark, supportingColor = Purple, trailingIconColor = Dark),
            )

            // lagu yang sedang diputar langsung dibawa ke paling atas
            val listState = rememberLazyListState()
            val activeAt = if (queueTab) mc?.queue.orEmpty().indexOfFirst { it.queueId == state?.activeQueueItemId }
                else entries.orEmpty().indexOfFirst { it.mediaId == meta?.getString(MediaMetadata.METADATA_KEY_MEDIA_ID) }
            var shownTab by remember { mutableStateOf<Boolean?>(null) }
            LaunchedEffect(queueTab, activeAt) {
                if (activeAt < 0) { if (shownTab != queueTab) listState.scrollToItem(0); return@LaunchedEffect }
                if (shownTab == queueTab) listState.animateScrollToItem(activeAt) else listState.scrollToItem(activeAt)
                shownTab = queueTab
            }

            LazyColumn(Modifier.weight(1f).fillMaxWidth(), listState, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (queueTab) {
                    val queue = mc?.queue.orEmpty()
                    if (queue.isEmpty()) item { Line("Antrean tidak dikirim di sini", "Buka lewat Perpustakaan", false, true) { queueTab = false; path.clear() } }
                    items(queue) { q ->
                        Line(q.description.title?.toString().orEmpty(), q.description.subtitle?.toString().orEmpty(),
                            q.queueId == state?.activeQueueItemId, false) { controls?.skipToQueueItem(q.queueId) }
                    }
                } else {
                    val list = entries
                    if (list.isNullOrEmpty()) item {
                        Line(if (failed) "Tidak bisa tersambung" else if (list == null) "Memuat..." else "Daftar kosong",
                            "Ketuk untuk membuka Namida", false, false) {
                            ctx.packageManager.getLaunchIntentForPackage(service?.packageName ?: Namida)?.let(ctx::startActivity)
                        }
                    }
                    items(list.orEmpty()) { m ->
                        val d = m.description
                        val id = m.mediaId.orEmpty()
                        Line(d.title?.toString().orEmpty(), if (m.isBrowsable) "" else d.subtitle?.toString().orEmpty(),
                            id == meta?.getString(MediaMetadata.METADATA_KEY_MEDIA_ID), m.isBrowsable) {
                            if (m.isBrowsable) path.add(id to d.title?.toString().orEmpty())
                            else controls?.playFromMediaId(id, Bundle())
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlayerListPill(modifier: Modifier = Modifier) =
    Row(modifier.clip(Round).background(Picked).clickable { PlayerPanel.open = true }.padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Ic.Queue, null, Modifier.size(16.dp), Dark)
        Text("Playlist & antrean", Modifier.padding(start = 8.dp), Dark, fontSize = 12.sp)
    }

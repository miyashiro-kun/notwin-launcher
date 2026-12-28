package com.ian.notwin

import android.content.ComponentName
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

    Dialog({ PlayerPanel.open = false }, DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth(.95f).fillMaxHeight(.9f).clip(RoundedCornerShape(32.dp))
                .background(PageBg).padding(16.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
        ) {
            val art = remember(meta?.getString(MediaMetadata.METADATA_KEY_TITLE), mc) { mc?.art() }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (art != null) Image(art, null, Modifier.size(72.dp).clip(RoundedCornerShape(16.dp)))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(meta?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Belum ada lagu", color = Dark, fontSize = 16.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(meta?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(), color = Purple, fontSize = 13.sp, maxLines = 1)
                }
                IconButton({ PlayerPanel.open = false }) { Icon(Ic.Close, "Tutup", Modifier.size(22.dp), Dark) }
            }
            WaveSeekBar(if (duration > 0) position.toFloat() / duration else 0f, playing, Purple) {
                if (duration > 0) controls?.seekTo((it * duration).toLong())
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton({ custom("namida_widget_shuffle") }) { Text("Acak") }
                listOf<Triple<Int, String, () -> Unit>>(
                    Triple(R.drawable.ic_prev, "Sebelumnya", { controls?.skipToPrevious() }),
                    Triple(if (playing) R.drawable.ic_pause else R.drawable.ic_play, "Putar atau jeda", { if (playing) controls?.pause() else controls?.play() }),
                    Triple(R.drawable.ic_next, "Berikutnya", { controls?.skipToNext() }),
                ).forEach { (icon, label, click) ->
                    IconButton(click) { Icon(painterResource(icon), label, Modifier.size(26.dp), Dark) }
                }
                TextButton({ custom("namida_widget_repeat") }) { Text("Ulang") }
            }
            // suka, plus semua tombol tambahan yang dipasang di notifikasi pemutar
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                val liked = meta?.getRating(MediaMetadata.METADATA_KEY_USER_RATING)?.hasHeart() == true
                AssistChip({ custom("favourite") }, { Text(if (liked) "Disukai" else "Suka") })
                state?.customActions.orEmpty().filter { it.action !in listOf("favourite", "shuffle", "repeatMode") }.forEach { c ->
                    AssistChip({ controls?.sendCustomAction(c, c.extras) }, { Text(c.name.toString()) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!queueTab, { queueTab = false }, { Text("Perpustakaan") })
                FilterChip(queueTab, { queueTab = true }, { Text("Antrean") })
                if (!queueTab && path.isNotEmpty()) AssistChip({ path.removeAt(path.lastIndex) }, { Text("Kembali") })
            }

            @Composable
            fun Line(title: String, sub: String, active: Boolean, click: () -> Unit) = Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (active) Picked else Tile)
                    .clickable(onClick = click).padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(title, color = Dark, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (sub.isNotEmpty()) Text(sub, color = Purple, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (queueTab) {
                    val queue = mc?.queue.orEmpty()
                    if (queue.isEmpty()) item { Line("Antrean tidak dikirim di sini", "Buka lewat tab Perpustakaan", false) { queueTab = false; path.clear() } }
                    items(queue) { q ->
                        Line(q.description.title?.toString().orEmpty(), q.description.subtitle?.toString().orEmpty(),
                            q.queueId == state?.activeQueueItemId) { controls?.skipToQueueItem(q.queueId) }
                    }
                } else {
                    val list = entries
                    if (list.isNullOrEmpty()) item {
                        Line(if (failed) "Tidak bisa tersambung ke pemutar" else if (list == null) "Memuat..." else "Daftar kosong",
                            "Ketuk untuk membuka Namida", false) {
                            ctx.packageManager.getLaunchIntentForPackage(service?.packageName ?: Namida)?.let(ctx::startActivity)
                        }
                    }
                    items(list.orEmpty()) { m ->
                        val d = m.description
                        val id = m.mediaId.orEmpty()
                        Line(d.title?.toString().orEmpty(), if (m.isBrowsable) "Buka daftar" else d.subtitle?.toString().orEmpty(),
                            id == meta?.getString(MediaMetadata.METADATA_KEY_MEDIA_ID)) {
                            if (m.isBrowsable) path.add(id to d.title?.toString().orEmpty())
                            else controls?.playFromMediaId(id, Bundle())
                        }
                    }
                }
            }
        }
    }
}

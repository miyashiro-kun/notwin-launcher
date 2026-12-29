package com.ian.notwin

import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.lazy.rememberLazyListState
import android.content.ComponentName
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.util.lerp
import androidx.compose.ui.graphics.ImageBitmap
import android.os.Looper
import android.os.Handler
import android.media.session.MediaSession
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

/** Widget asal: posisi, ukuran, dan gayanya saat tombol Antrean diketuk. */
class Hero(val key: Any, val position: Offset, val size: IntSize, val style: Int)

object PlayerPanel {
    private var shown by mutableStateOf(false)
    var hero by mutableStateOf<Hero?>(null)
    var open: Boolean
        get() = shown
        set(value) { shown = value; if (!value) hero = null }
}

/** Tiap nilai punya state sendiri, jadi hanya bagian yang berubah yang digambar ulang. */
private class PanelState {
    var mc by mutableStateOf<MediaController?>(null)
    var title by mutableStateOf<String?>(null)
    var artist by mutableStateOf("")
    var art by mutableStateOf<ImageBitmap?>(null)
    var duration by mutableLongStateOf(0L)
    var position by mutableLongStateOf(0L)
    var playing by mutableStateOf(false)
    var activeId by mutableLongStateOf(-1L)
    var queue by mutableStateOf<List<QueueRow>?>(null)
    /** Daftar lagu dari MediaBrowser, dipakai kalau sesi tidak membawa antrean (Namida). */
    var browsed by mutableStateOf<List<MediaBrowser.MediaItem>>(emptyList())
    var fromBrowser = false

    fun skip(id: Long) {
        val controls = mc?.transportControls ?: return
        if (!fromBrowser) controls.skipToQueueItem(id)
        else browsed.getOrNull(id.toInt())?.mediaId?.let { controls.playFromMediaId(it, null) }
    }
}

/** Semua panggilan ke aplikasi musik dilakukan di luar main thread; sampul dan antrean hanya dibaca saat berubah. */
@Composable
private fun rememberPanelState(connected: MediaController?): PanelState {
    val ctx = LocalContext.current
    val s = remember { PanelState() }
    LaunchedEffect(connected) {
        var watched: MediaController? = null
        var metaStale = true
        var queueStale = true
        val callback = object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadata?) { metaStale = true }
            override fun onQueueChanged(queue: MutableList<MediaSession.QueueItem>?) { queueStale = true }
        }
        try {
            while (true) {
                // sesi aktif didahulukan; sambungan MediaBrowser hanya cadangan kalau tidak ada sesi yang terbaca
                val mc = io { mediaController(ctx) } ?: connected
                if (watched == null || mc?.sessionToken != watched?.sessionToken) {
                    watched?.unregisterCallback(callback)
                    watched = mc
                    mc?.registerCallback(callback, Handler(Looper.getMainLooper()))
                    metaStale = true
                    queueStale = true
                    s.mc = mc
                }
                val current = watched
                if (metaStale) {
                    metaStale = false
                    val meta = io { current?.metadata }
                    s.title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
                    s.artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
                    s.duration = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
                    s.art = io { current?.art() }
                }
                // selama masih kosong dibaca ulang, kalau-kalau pemberitahuan onQueueChanged terlewat
                if (queueStale || s.fromBrowser || s.queue.isNullOrEmpty()) {
                    queueStale = false
                    s.queue = io {
                        // sesi aktif yang tidak membawa antrean dicadangkan dengan sesi dari MediaBrowser (milik pemutar yang sama)
                        val items = current?.queue.orEmpty().ifEmpty {
                            connected?.takeIf { it.packageName == current?.packageName }?.queue.orEmpty()
                        }
                        s.fromBrowser = items.isEmpty() && s.browsed.isNotEmpty()
                        if (s.fromBrowser) s.browsed.mapIndexed { i, m ->
                            QueueRow(i.toLong(), m.description.title?.toString().orEmpty(), m.description.subtitle?.toString().orEmpty())
                        } else items.map {
                            QueueRow(it.queueId, it.description.title?.toString().orEmpty(), it.description.subtitle?.toString().orEmpty())
                        }
                    }
                }
                val state = io { current?.playbackState }
                s.playing = state?.state == PlaybackState.STATE_PLAYING
                // baris dari MediaBrowser tidak punya queueId, lagu aktif dicocokkan lewat judul
                s.activeId = if (s.fromBrowser) s.queue.orEmpty().indexOfFirst { it.title == s.title }.toLong()
                    else state?.activeQueueItemId ?: -1L
                s.position = state?.let {
                    it.position + if (s.playing) ((SystemClock.elapsedRealtime() - it.lastPositionUpdateTime) * it.playbackSpeed).toLong() else 0L
                } ?: 0L
                delay(500)
            }
        } finally {
            watched?.unregisterCallback(callback)
        }
    }
    return s
}

private fun panelClock(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)

/** Dipisah supaya pergantian posisi lagu tidak menggambar ulang seluruh panel. */
@Composable
private fun SheetProgress(s: PanelState) {
    val duration = s.duration
    val position = s.position
    WaveSeekBar(if (duration > 0) position.toFloat() / duration else 0f, s.playing, Purple) {
        if (duration > 0) s.mc?.transportControls?.seekTo((it * duration).toLong())
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Text(panelClock(position.coerceIn(0L, maxOf(duration, 0L))), color = Dark.copy(alpha = .7f), fontSize = 12.sp)
        Text(panelClock(duration), color = Dark.copy(alpha = .7f), fontSize = 12.sp)
    }
}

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

/** Data panel: sambungan ke pemutar dan isi antrean, dipakai dialog maupun panel widget. */
@Composable
private fun rememberSheet(): Pair<PanelState, ComponentName?> {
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

    val sheet = rememberPanelState(controller)

    DisposableEffect(browser) {
        val b = browser
        val opened = mutableListOf<String>()
        fun load(parent: String, depth: Int) {
            opened += parent
            b?.subscribe(parent, object : MediaBrowser.SubscriptionCallback() {
                override fun onChildrenLoaded(parentId: String, children: MutableList<MediaBrowser.MediaItem>) {
                    val songs = children.filter { it.isPlayable }
                    if (songs.isNotEmpty()) sheet.browsed = songs
                    // Namida versi baru menaruh antrean di dalam folder pertama
                    else if (depth == 0) children.firstOrNull { it.isBrowsable }?.mediaId?.let { load(it, 1) }
                }
            })
        }
        if (b != null) load(b.root, 0)
        onDispose { if (b?.isConnected == true) opened.forEach { b.unsubscribe(it) } }
    }
    return sheet to service
}

/** Widget dari start menu meluncur dan membesar ke atas (portrait) atau ke kiri (landscape), antrean muncul di bawah/kanannya. Satu window, tanpa Dialog. */
@Composable
private fun HeroPanel(hero: Hero) {
    val (sheet, service) = rememberSheet()
    val move = remember { Animatable(0f) }
    var ready by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(closing) {
        move.animateTo(if (closing) 0f else 1f, tween(380, easing = FastOutSlowInEasing))
        if (closing) PlayerPanel.open = false else ready = true
    }
    BackHandler { closing = true }

    Box(Modifier.fillMaxSize()
        // sentuhan tidak tembus ke start menu di belakang
        .pointerInput(Unit) { detectTapGestures { } }
        .drawBehind { drawRect(PageBg.copy(alpha = move.value.coerceIn(0f, 1f))) }) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().onGloballyPositioned { origin = it.positionInRoot() }) {
            val density = LocalDensity.current
            val pad = with(density) { 12.dp.toPx() }
            val w = hero.size.width.toFloat().coerceAtLeast(1f)
            val h = hero.size.height.toFloat().coerceAtLeast(1f)
            val isLandscape = constraints.maxWidth > constraints.maxHeight

            val scale: Float
            val targetX: Float
            val targetY: Float
            val queuePadding: PaddingValues

            if (isLandscape) {
                // Pakai ukuran asli widget (1f), dan hanya perkecil jika lebih besar dari area aman layar
                val maxW = (constraints.maxWidth - 3 * pad) * 0.55f
                val maxH = constraints.maxHeight - 2 * pad
                scale = minOf(1f, maxW / w, maxH / h)
                targetX = pad
                targetY = (constraints.maxHeight - h * scale) / 2f

                // Sisa lebar layar di sebelah kanan widget otomatis menjadi area antrean
                val queueStart = with(density) { (pad * 2 + w * scale).toDp() }
                queuePadding = PaddingValues(start = queueStart, top = 8.dp, end = 12.dp, bottom = 8.dp)
            } else {
                // selebar layar, tapi tidak lebih dari separuh tinggi supaya antrean tetap terlihat
                scale = minOf((constraints.maxWidth - 2 * pad) / w, constraints.maxHeight * .48f / h)
                targetX = (constraints.maxWidth - w * scale) / 2f
                targetY = pad

                val queueTop = with(density) { (pad * 2 + h * scale).toDp() }
                queuePadding = PaddingValues(top = queueTop, start = 12.dp, end = 12.dp, bottom = 8.dp)
            }

            Box(Modifier.fillMaxSize().padding(queuePadding)
                .graphicsLayer {
                    alpha = move.value.coerceIn(0f, 1f)
                    if (isLandscape) translationX = (1f - move.value) * 80.dp.toPx()
                    else translationY = (1f - move.value) * 80.dp.toPx()
                }) {
                val queue = sheet.queue
                androidx.compose.animation.Crossfade(ready && queue != null, animationSpec = tween(220), label = "antrean") {
                    if (it) QueueList(sheet, queue.orEmpty(), service) else QueueLoading()
                }
            }
            // ukuran asli widget dipertahankan, hanya diskalakan, jadi isinya tidak disusun ulang
            Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                .graphicsLayer {
                    val t = move.value
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = lerp(hero.position.x - origin.x, targetX, t)
                    translationY = lerp(hero.position.y - origin.y, targetY, t)
                    scaleX = lerp(1f, scale, t)
                    scaleY = scaleX
                }
                .size(with(density) { w.toDp() }, with(density) { h.toDp() })) {
                HeroWidget(hero.style)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PlayerSheet() {
    PlayerPanel.hero?.let { HeroPanel(it); return }
    val (sheet, service) = rememberSheet()
    val playing = sheet.playing
    val controls = sheet.mc?.transportControls
    fun custom(name: String) { controls?.sendCustomAction(name, Bundle()) }

    val accent = MaterialTheme.colorScheme
    Dialog({ PlayerPanel.open = false }, DialogProperties(usePlatformDefaultWidth = false)) {
        val enter = remember { Animatable(0f) }
        // antrean baru disusun setelah pop up selesai bergerak
        var ready by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            withFrameNanos { }  // susunan pertama jangan ikut memakan waktu animasi
            enter.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
            ready = true
        }
        Column(
            Modifier.fillMaxWidth(.95f).fillMaxHeight(.94f)
                .graphicsLayer { translationY = (1f - enter.value) * 300.dp.toPx(); alpha = enter.value.coerceIn(0f, 1f) }
                .clip(RoundedCornerShape(36.dp)).background(PageBg)
                .background(Brush.verticalGradient(listOf(Theme.accent.copy(alpha = .28f), Color.Transparent), endY = 800f))
                .padding(14.dp),
            Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally,
        ) {
            val title = sheet.title
            val art = sheet.art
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
                        Text(sheet.artist, color = Purple, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                SheetProgress(sheet)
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
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val queue = sheet.queue
                androidx.compose.animation.Crossfade(ready && queue != null, animationSpec = tween(220), label = "antrean") {
                    if (it) QueueList(sheet, queue.orEmpty(), service) else QueueLoading()
                }
            }
        }
    }
}

@Composable
private fun QueueList(s: PanelState, queue: List<QueueRow>, service: ComponentName?) = Column(
    Modifier.fillMaxSize(), Arrangement.spacedBy(10.dp),
) {
    val ctx = LocalContext.current
    val accent = MaterialTheme.colorScheme
    val activeAt = queue.indexOfFirst { it.id == s.activeId }
    // langsung mulai di lagu yang diputar, tanpa animasi gulir saat muncul
    val listState = rememberLazyListState(activeAt.coerceAtLeast(0))
    LaunchedEffect(activeAt) { if (activeAt >= 0 && QueueStyle.selected == 0) listState.animateScrollToItem(activeAt) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.Bottom) {
        Text("Antrean", Modifier.weight(1f), Dark, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
        if (queue.isNotEmpty()) Text("${queue.size} lagu", color = Purple, style = MaterialTheme.typography.labelLarge)
    }
    if (queue.isEmpty()) Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.Center, Alignment.CenterHorizontally) {
        Icon(Ic.Queue, null, Modifier.size(48.dp), Purple)
        Text("Antrean masih kosong", Modifier.padding(12.dp), Dark)
        // diagnosa sementara: dari aplikasi mana antrean dibaca
        Text("Sumber: ${s.mc?.packageName ?: "tidak ada sesi"} | judul: ${if (s.title != null) "terbaca" else "kosong"}",
            Modifier.padding(bottom = 8.dp), Purple, fontSize = 12.sp)
        Button({ ctx.packageManager.getLaunchIntentForPackage(service?.packageName ?: Namida)?.let(ctx::startActivity) }) { Text("Buka Namida") }
    } else if (QueueStyle.selected != 0) {
        val area = Modifier.weight(1f).fillMaxWidth()
        val skip: (Long) -> Unit = { s.skip(it) }
        when (QueueStyle.selected) {
            1 -> TimelineQueue(queue, activeAt, area, skip)
            2 -> TicketQueue(queue, activeAt, area, skip)
            3 -> MosaicQueue(queue, activeAt, area, skip)
            4 -> CassetteQueue(queue, activeAt, area, skip)
            5 -> CompactQueue(queue, activeAt, area, skip)
            6 -> VinylQueue(queue, activeAt, area, skip)
            7 -> FocusQueue(queue, activeAt, area, skip)
            8 -> ZigzagQueue(queue, activeAt, area, skip)
            9 -> StaircaseQueue(queue, activeAt, area, skip)
            10 -> BookQueue(queue, activeAt, area, skip)
            else -> WaveQueue(queue, activeAt, area, skip)
        }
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
                    .clickable { s.skip(q.id) }
                    .padding(horizontal = 16.dp, vertical = if (on) 18.dp else 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(36.dp)) {
                    if (on) Icon(PlayerIcons.Bars, "Sedang diputar", tint = ink)
                    else Text("${i + 1}", color = Purple, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                }
                Column(Modifier.weight(1f)) {
                    Text(q.title, color = ink, fontSize = if (on) 17.sp else 14.sp,
                        fontWeight = if (on) FontWeight.Bold else null, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(q.subtitle, color = ink.copy(alpha = .65f), fontSize = 12.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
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
internal object PlayerIcons {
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
fun PlayerListPill(modifier: Modifier = Modifier, onClick: () -> Unit = { PlayerPanel.open = true }) =
    Row(modifier.clip(Round).background(Picked).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Ic.Queue, null, Modifier.size(16.dp), Dark)
        Text("Antrean", Modifier.padding(start = 8.dp), Dark, fontSize = 12.sp)
    }

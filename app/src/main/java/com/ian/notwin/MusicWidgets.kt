package com.ian.notwin

import android.content.*
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.Rating
import android.media.session.MediaSession
import android.os.Handler
import android.os.Looper
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.*

val MusicStyles = listOf(
    "Klasik", "Antrean bawah", "Sampul penuh", "Slider & info", "Strip album", "Panel antrean",
    "Seekbar gelombang", "Visualizer gelap", "Latar ambient", "Multi aksi", "Ringkas 3 tingkat", "Spektrum",
    "Piringan hitam", "Kaset", "Radio retro", "Orbit", "Tiket konser",
    "Lanskap suara", "Tumpukan sampul", "Jeli", "Perahu",
    "Osiloskop", "Sinar laser",
    "Aurora", "Pita sutra", "Cairan", "Tali gitar",
)

object MusicStyle {
    var selected by mutableIntStateOf(0)
    var followAccent by mutableStateOf(false)
    /** false = semua widget musik disembunyikan dari start menu */
    var enabled by mutableStateOf(true)
    fun load(p: SharedPreferences) {
        selected = p.getInt("musicStyle", 0).coerceIn(MusicStyles.indices)
        followAccent = p.getBoolean("musicAccent", false)
        enabled = p.getBoolean("musicWidget", true)
    }
}

private class Next(val id: Long, val title: String, val sub: String, val art: ImageBitmap?)

private data class Track(
    val mc: MediaController?, val title: String, val artist: String, val album: String, val art: ImageBitmap?,
    val playing: Boolean, val position: Long, val duration: Long, val next: List<Next>,
    val liked: Boolean, val output: String, val volume: Float,
) {
    val progress get() = if (duration > 0) position.toFloat() / duration else 0f
}

private fun outputName(audio: AudioManager): String {
    val devices = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }?.let { return it.productName.toString() }
    val wired = listOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET)
    return if (devices.any { it.type in wired }) "Earphone kabel" else "Speaker HP"
}

private class Meta(
    val title: String, val artist: String, val album: String, val art: ImageBitmap?, val duration: Long, val liked: Boolean,
)

/**
 * Pembaca sesi media. Metadata (berisi gambar sampul) dan antrean hanya diambil saat pemutar
 * memberi tahu ada perubahan. Semua fungsinya dipanggil di luar main thread.
 */
private class TrackReader(private val ctx: Context) {
    private val audio = ctx.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var mc: MediaController? = null
    private var meta: Meta? = null
    private var next = emptyList<Next>()
    private var queueAt = -1L
    @Volatile private var metaStale = true
    @Volatile private var queueStale = true

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) { metaStale = true }
        override fun onQueueChanged(queue: MutableList<MediaSession.QueueItem>?) { queueStale = true }
    }

    private fun follow(found: MediaController?) {
        if (found?.sessionToken == mc?.sessionToken) return
        close()
        mc = found
        found?.registerCallback(callback, handler)
        metaStale = true
        queueStale = true
    }

    fun close() { runCatching { mc?.unregisterCallback(callback) }; mc = null }

    fun read(): Track {
        follow(mediaController(ctx))
        val c = mc
        val state = c?.playbackState
        if (metaStale) {
            metaStale = false
            val data = c?.metadata
            meta = data?.let {
                Meta(
                    it.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty(),
                    it.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(),
                    it.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty(),
                    (it.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: it.getBitmap(MediaMetadata.METADATA_KEY_ART)
                        ?: it.description.iconBitmap)?.asImageBitmap(),
                    it.getLong(MediaMetadata.METADATA_KEY_DURATION),
                    it.getRating(MediaMetadata.METADATA_KEY_USER_RATING)?.hasHeart() == true,
                )
            }
        }
        val active = state?.activeQueueItemId ?: -1L
        if (queueStale || active != queueAt) {
            queueStale = false
            queueAt = active
            val queue = c?.queue.orEmpty()
            val at = queue.indexOfFirst { it.queueId == active }
            next = if (at < 0) emptyList() else queue.drop(at + 1).take(2).map {
                val d = it.description
                Next(it.queueId, d.title?.toString().orEmpty(), d.subtitle?.toString().orEmpty(), d.iconBitmap?.asImageBitmap())
            }
        }
        val playing = if (c != null) state?.state == PlaybackState.STATE_PLAYING else audio.isMusicActive
        val duration = meta?.duration ?: 0L
        val position = state?.let {
            val moved = if (playing) ((SystemClock.elapsedRealtime() - it.lastPositionUpdateTime) * it.playbackSpeed).toLong() else 0L
            (it.position + moved).coerceIn(0L, maxOf(duration, 0L))
        } ?: 0L
        return Track(
            c,
            meta?.title?.ifEmpty { null } ?: if (playing) "Musik diputar" else "Tidak ada musik",
            meta?.artist.orEmpty(), meta?.album.orEmpty(), meta?.art, playing, position, duration, next,
            meta?.liked == true, outputName(audio),
            audio.getStreamVolume(AudioManager.STREAM_MUSIC) / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1).toFloat(),
        )
    }
}

/** Keadaan terakhir, supaya widget tidak berkedip kosong saat start menu dibuka lagi. */
private var lastTrack = Track(null, "Tidak ada musik", "", "", null, false, 0L, 0L, emptyList(), false, "Speaker HP", 0f)

/** Diperiksa tiap setengah detik di latar; widget hanya digambar ulang kalau ada yang berubah. */
@Composable
private fun rememberTrack(): Track {
    val ctx = LocalContext.current
    val live = isLive()
    val track by produceState(lastTrack, live) {
        if (!live) return@produceState
        val reader = TrackReader(ctx.applicationContext)
        try {
            while (true) {
                io { runCatching { reader.read() }.getOrNull() }?.let { value = it; lastTrack = it }
                delay(500)
            }
        } finally {
            reader.close()
        }
    }
    return track
}

/** Aksi yang dipakai semua gaya. Acak, ulang, dan suka bergantung pada aplikasi musiknya. */
private class Actions(val ctx: Context, val t: Track) {
    private val audio = ctx.getSystemService(AudioManager::class.java)
    private fun key(code: Int) {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }
    fun prev() = key(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    fun play() = key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    fun next() = key(KeyEvent.KEYCODE_MEDIA_NEXT)
    fun seek(f: Float) { if (t.duration > 0) t.mc?.transportControls?.seekTo((f * t.duration).toLong()) }
    fun skipTo(id: Long) { t.mc?.transportControls?.skipToQueueItem(id) }
    fun volume(f: Float) = audio.setStreamVolume(AudioManager.STREAM_MUSIC,
        (f * audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).roundToInt(), 0)

    private fun custom(words: String) = t.mc?.playbackState?.customActions?.firstOrNull {
        Regex(words, RegexOption.IGNORE_CASE).containsMatchIn("${it.action} ${it.name}")
    }
    private fun unsupported() = Toast.makeText(ctx, "Aplikasi musik ini tidak menyediakan tombol itu", Toast.LENGTH_SHORT).show()
    private fun send(words: String) {
        val action = custom(words) ?: return unsupported()
        t.mc?.transportControls?.sendCustomAction(action, action.extras)
    }
    fun shuffle() = send("shuffle")
    fun repeat() = send("repeat")
    fun like() {
        if (t.mc?.ratingType == Rating.RATING_HEART) t.mc!!.transportControls.setRating(Rating.newHeartRating(!t.liked))
        else send("like|favou?rite|heart|love|thumb.?up")
    }
    fun share() {
        if (t.mc == null) return
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, listOf(t.title, t.artist).filter { it.isNotEmpty() }.joinToString(" - "))
        ctx.startActivity(Intent.createChooser(send, "Bagikan lagu").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    fun output() { runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)) } }
    fun volumePanel() {
        if (Build.VERSION.SDK_INT >= 29) runCatching { ctx.startActivity(Intent(android.provider.Settings.Panel.ACTION_VOLUME)) }
        else audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
    }
    /** Tanpa akses notifikasi judul lagu tidak terbaca; ketuk sampul untuk memberi izin. */
    fun openPlayerAccess() {
        if (t.mc != null) { PlayerPanel.open = true; return }
        val declared = runCatching { ctx.packageManager.getServiceInfo(ComponentName(ctx, NotifListener::class.java), 0) }.isSuccess
        if (declared) ctx.startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        else Toast.makeText(ctx, "Ini APK lite. Pasang APK full untuk info lagu", Toast.LENGTH_LONG).show()
    }
}

private class Pal(val bg: Color, val strip: Color, val ink: Color, val accent: Color) {
    val sub get() = ink.copy(alpha = .65f)
    val onAccent get() = if (accent.luminance() > .45f) Color.Black else Color.White
}

private fun palette(style: Int): Pal {
    fun p(bg: Long, strip: Long, accent: Long, ink: Long = 0xFF231F24) = Pal(Color(bg), Color(strip), Color(ink), Color(accent))
    if (style == 8) return Pal(Color(0xFF6E6478), Color.Transparent, Color.White, Color.White)
    if (MusicStyle.followAccent) {
        val a = Theme.accent
        return if (style == 7 || style == 11 || style == 12 || style == 15 || style == 17 || style == 21 || style == 22 || style == 23 || style == 26)
            Pal(lerp(Color.Black, a, .25f), lerp(Color.Black, a, .45f), Color.White, lerp(Color.White, a, .35f))
        else Pal(lerp(Tile, a, .12f), lerp(Tile, a, .24f), if (Theme.dark) Color(0xFFE9E6EF) else Color(0xFF1C1B20), a)
    }
    return when (style) {
        1 -> p(0xFFFCEFEA, 0xFFF4DDD8, 0xFF9C4A45)
        2 -> p(0xFFEEE6F6, 0xFFE0D4EE, 0xFF6B5B8E)
        3 -> p(0xFFE2EBDD, 0xFFD0DDCA, 0xFF4E6B4C)
        4 -> p(0xFFFCEDEA, 0xFFF2DAD7, 0xFF8A4A52)
        5 -> p(0xFFFBF0D9, 0xFFF3E2BE, 0xFF6B4E2E)
        6 -> p(0xFFE3E6EE, 0xFFD3D8E5, 0xFF4A5570)
        7 -> p(0xFF241E30, 0xFF3A3248, 0xFFC3A6F0, 0xFFFFFFFF)
        9 -> p(0xFFF9E1E1, 0xFFF0CDCD, 0xFF9C4A50)
        11 -> p(0xFF15131C, 0xFF2A2636, 0xFF8FE3D0, 0xFFFFFFFF)
        12 -> p(0xFF2B211E, 0xFF45352F, 0xFFF0B27A, 0xFFFFF4EA)
        13 -> p(0xFFECE4D4, 0xFFFFF9EC, 0xFFC2502F)
        14 -> p(0xFFD9B48C, 0xFFFBEFD5, 0xFFA83A2C, 0xFF35231A)
        15 -> p(0xFF10142B, 0xFF262C4F, 0xFF9DB4FF, 0xFFFFFFFF)
        16 -> p(0xFFFFF3DC, 0xFFF5DFB4, 0xFFB23A5B, 0xFF33222A)
        17 -> p(0xFF0D0F14, 0xFF222733, 0xFFFF8A5B, 0xFFF4F1EC)
        18 -> p(0xFFEFE9FF, 0xFFDCD2FA, 0xFF5B3FD6, 0xFF211A3A)
        19 -> p(0xFFE9F7D9, 0xFFD3ECB8, 0xFF3F7D2E, 0xFF1F2A17)
        20 -> p(0xFFFFE9D6, 0xFFFFF8F0, 0xFF1F7A99, 0xFF2A2430)
        21 -> p(0xFF0B1714, 0xFF162C26, 0xFF42F5A7, 0xFFE6FFF4)
        22 -> p(0xFF120C1F, 0xFF251A3B, 0xFFFF4DA6, 0xFFF7EFFF)
        23 -> p(0xFF0A1420, 0xFF16283B, 0xFF5CF2C7, 0xFFEAFBF7)
        24 -> p(0xFFFFF1F6, 0xFFFFDCE8, 0xFFD93B7A, 0xFF331826)
        25 -> p(0xFFE8F6FF, 0xFFCDE9FC, 0xFF0077C2, 0xFF102433)
        26 -> p(0xFF1B1410, 0xFF30231C, 0xFFFFB454, 0xFFFFF4E6)
        else -> p(0xFFE3F1F0, 0xFFCFE4E3, 0xFF3F7375)
    }
}

@Composable
fun MusicPlayer(style: Int = MusicStyle.selected) {
    if (!MusicStyle.enabled) return
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val key = remember { Any() }
        var place by remember { mutableStateOf<LayoutCoordinates?>(null) }
        // disembunyikan selagi salinannya tampil di panel antrean
        Box(Modifier.onGloballyPositioned { place = it }.graphicsLayer { alpha = if (PlayerPanel.hero?.key === key) 0f else 1f }) {
            MusicFace(style)
        }
        // di bawah widget supaya tidak menutupi tombol pemutar
        PlayerListPill(Modifier.padding(top = 6.dp)) {
            place?.takeIf { it.isAttached }?.let { PlayerPanel.hero = Hero(key, it.positionInRoot(), it.size, style) }
            PlayerPanel.open = true
        }
    }
}

@Composable
fun HeroWidget(style: Int) = MusicFace(style)

@Composable
private fun MusicFace(style: Int) {
    val track = rememberTrack()
    if (style == 0) { ClassicPlayer(track); return }
    val p = palette(style)
    val a = Actions(LocalContext.current, track)
    // dirancang pada 300 x 198 lalu diskalakan mengikuti lebar
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(300f / 198f)) {
        CompositionLocalProvider(LocalDensity provides Density(constraints.maxWidth / 300f, 1f)) {
            val shape = if (style == 16) TicketShape else RoundedCornerShape(24.dp)
            Box(Modifier.fillMaxSize().clip(shape).background(p.bg)) {
                when (style) {
                    1 -> QueueStrip(track, a, p)
                    2 -> FullArt(track, a, p)
                    3 -> SliderInfo(track, a, p)
                    4 -> AlbumStrip(track, a, p)
                    5 -> QueuePanel(track, a, p)
                    6 -> Wavy(track, a, p)
                    7 -> Visualizer(track, a, p)
                    8 -> Ambient(track, a, p)
                    9 -> MultiAction(track, a, p)
                    11 -> SpectrumStyle(track, a, p)
                    12 -> Vinyl(track, a, p)
                    13 -> Cassette(track, a, p)
                    14 -> RetroRadio(track, a, p)
                    15 -> Orbit(track, a, p)
                    16 -> Ticket(track, a, p)
                    17 -> Ridges(track, a, p)
                    18 -> CoverStack(track, a, p)
                    19 -> Jelly(track, a, p)
                    20 -> Boat(track, a, p)
                    21 -> Oscilloscope(track, a, p)
                    22 -> LaserBeams(track, a, p)
                    23 -> Aurora(track, a, p)
                    24 -> SilkRibbon(track, a, p)
                    25 -> LiquidWave(track, a, p)
                    26 -> GuitarStrings(track, a, p)
                    else -> Compact(track, a, p)
                }
            }
        }
    }
}

// ---------- potongan yang dipakai bersama ----------

@Composable
private fun Art(art: ImageBitmap?, modifier: Modifier, corner: Int = 10, onClick: () -> Unit = {}) =
    Cover(art, modifier.clip(RoundedCornerShape(corner.dp)).clickable(onClick = onClick))

/** Sampul tanpa aksi ketuk, untuk widget yang mengatur gesturnya sendiri. */
@Composable
private fun Cover(art: ImageBitmap?, modifier: Modifier) {
    Box(modifier) {
        if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Canvas(Modifier.fillMaxSize()) {
            // sampul pengganti: langit berlapis
            drawRect(Brush.verticalGradient(listOf(Color(0xFF5C7FA8), Color(0xFFF6B79B))))
            listOf(0xFFF9D3B4, 0xFFE58F8C, 0xFF8E6C97, 0xFF4F5A82).forEachIndexed { i, c ->
                val y = size.height * (.42f + i * .15f)
                val wave = Path().apply {
                    moveTo(0f, y)
                    cubicTo(size.width * .25f, y - size.height * .18f, size.width * .5f, y + size.height * .14f, size.width, y - size.height * .08f)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(wave, Color(c))
            }
        }
    }
}

@Composable
private fun Line(text: String, size: Int, color: Color, modifier: Modifier = Modifier, bold: Boolean = false) =
    Text(text, modifier, color, size.sp, fontWeight = if (bold) FontWeight.SemiBold else null,
        lineHeight = (size + 4).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
private fun Titles(t: Track, p: Pal, modifier: Modifier, size: Int = 15) = Column(modifier) {
    Line(t.title, size, p.ink, Modifier.basicMarquee(), bold = true)
    Line(t.artist.ifEmpty { "Artis tidak diketahui" }, size - 4, p.sub)
}

@Composable
private fun Btn(painter: Painter, label: String, tint: Color, size: Int = 34, icon: Int = 20, onClick: () -> Unit) =
    Box(Modifier.size(size.dp).clip(Round).clickable(onClick = onClick), Alignment.Center) {
        Icon(painter, label, Modifier.size(icon.dp), tint)
    }

@Composable
private fun Btn(vector: ImageVector, label: String, tint: Color, size: Int = 34, icon: Int = 20, onClick: () -> Unit) =
    Btn(rememberVectorPainter(vector), label, tint, size, icon, onClick)

@Composable
private fun Prev(a: Actions, p: Pal, size: Int = 34) =
    Btn(painterResource(R.drawable.ic_prev), "Sebelumnya", p.ink, size, onClick = a::prev)

@Composable
private fun NextBtn(a: Actions, p: Pal, size: Int = 34) =
    Btn(painterResource(R.drawable.ic_next), "Berikutnya", p.ink, size, onClick = a::next)

@Composable
private fun playPainter(t: Track) = painterResource(if (t.playing) R.drawable.ic_pause else R.drawable.ic_play)

/** Tombol putar/jeda; [filled] memberi lingkaran berwarna aksen. */
@Composable
private fun Play(t: Track, a: Actions, p: Pal, size: Int = 48, filled: Boolean = true) =
    Box(Modifier.size(size.dp).clip(Round).background(if (filled) p.accent else Color.Transparent).clickable(onClick = a::play), Alignment.Center) {
        Icon(playPainter(t), if (t.playing) "Jeda" else "Putar", Modifier.size((size / 2).dp), if (filled) p.onAccent else p.ink)
    }

@Composable
private fun FiveControls(t: Track, a: Actions, p: Pal, modifier: Modifier = Modifier) =
    Row(modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Btn(Ic.Shuffle, "Acak", p.ink, onClick = a::shuffle)
        Prev(a, p)
        Play(t, a, p)
        NextBtn(a, p)
        Btn(Ic.Repeat, "Ulang", p.ink, onClick = a::repeat)
    }

private fun clock(ms: Long) = "%d:%02d".format(ms / 60_000, ms / 1000 % 60)

@Composable
private fun Seek(t: Track, a: Actions, p: Pal, wavy: Boolean = false, color: Color = p.accent) = Column(Modifier.fillMaxWidth()) {
    WaveSeekBar(t.progress, t.playing && wavy, color, onSeek = a::seek)
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), Arrangement.SpaceBetween) {
        Line(clock(t.position), 10, p.sub)
        Line(clock(t.duration), 10, p.sub)
    }
}

@Composable
private fun OutputChip(t: Track, a: Actions, p: Pal, icon: ImageVector) =
    Row(
        Modifier.widthIn(max = 170.dp).clip(Round).background(p.strip).clickable(onClick = a::output).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(14.dp), p.ink)
        Line(t.output, 10, p.ink, Modifier.padding(start = 6.dp))
    }

private fun nextText(t: Track) = t.next.firstOrNull()?.let { "Berikutnya: ${it.title}" } ?: "Antrean tidak tersedia"

// ---------- 10 gaya ----------

@Composable
private fun QueueStrip(t: Track, a: Actions, p: Pal) = Column(Modifier.fillMaxSize()) {
    Column(Modifier.weight(1f).padding(horizontal = 16.dp), Arrangement.SpaceEvenly) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Art(t.art, Modifier.size(52.dp), onClick = a::openPlayerAccess)
            Titles(t, p, Modifier.padding(start = 14.dp), 17)
        }
        FiveControls(t, a, p)
    }
    Row(Modifier.fillMaxWidth().height(46.dp).background(p.strip).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Line(nextText(t), 11, p.ink, Modifier.weight(1f))
        Icon(Ic.Equalizer, null, Modifier.size(18.dp), p.accent)
    }
}

@Composable
private fun FullArt(t: Track, a: Actions, p: Pal) = Row(Modifier.fillMaxSize().padding(14.dp)) {
    Art(t.art, Modifier.width(132.dp).fillMaxHeight(), 14, a::openPlayerAccess)
    Column(Modifier.weight(1f).fillMaxHeight().padding(start = 12.dp), Arrangement.SpaceBetween) {
        Titles(t, p, Modifier)
        Seek(t, a, p)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
            Btn(Ic.Rewind, "Sebelumnya", p.ink, icon = 24, onClick = a::prev)
            Play(t, a, p, 40, filled = false)
            Btn(Ic.Forward, "Berikutnya", p.ink, icon = 24, onClick = a::next)
        }
        Row(Modifier.fillMaxWidth(), Arrangement.End) {
            Btn(Ic.ThumbUp, "Suka", p.accent, 30, onClick = a::like)
            Btn(Ic.Cast, "Keluaran audio", p.accent, 30, onClick = a::output)
        }
    }
}

@Composable
private fun SliderInfo(t: Track, a: Actions, p: Pal) =
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp), Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Art(t.art, Modifier.size(44.dp), onClick = a::openPlayerAccess)
            Titles(t, p, Modifier.weight(1f).padding(horizontal = 12.dp))
            Btn(if (t.liked) Ic.HeartFull else Ic.Heart, "Suka", p.accent, onClick = a::like)
        }
        Seek(t, a, p)
        FiveControls(t, a, p)
        Box(Modifier.align(Alignment.CenterHorizontally)) { OutputChip(t, a, p, Ic.Cast) }
    }

@Composable
private fun AlbumStrip(t: Track, a: Actions, p: Pal) = Column(Modifier.fillMaxSize()) {
    Row(Modifier.weight(1f).padding(14.dp)) {
        Art(t.art, Modifier.aspectRatio(1f).fillMaxHeight(), 12, a::openPlayerAccess)
        Column(Modifier.padding(start = 14.dp).fillMaxHeight(), Arrangement.Center) {
            Titles(t, p, Modifier)
            Row(Modifier.padding(top = 10.dp)) {
                Play(t, a, p, 40, filled = false)
                NextBtn(a, p, 40)
            }
        }
    }
    Row(Modifier.fillMaxWidth().height(46.dp).background(p.strip).padding(start = 16.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        // Android tidak meneruskan lirik dari pemutar, jadi yang tampil nama album
        Line(if (t.album.isEmpty()) nextText(t) else "Album: ${t.album}", 11, p.ink, Modifier.weight(1f))
        Btn(Ic.Queue, "Lagu berikutnya", p.accent, onClick = a::next)
    }
}

@Composable
private fun QueuePanel(t: Track, a: Actions, p: Pal) = Row(Modifier.fillMaxSize()) {
    Column(Modifier.weight(1.1f).fillMaxHeight().padding(10.dp), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
        Art(t.art, Modifier.size(82.dp), 12, a::openPlayerAccess)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Line(t.title, 14, p.ink, Modifier.basicMarquee(), bold = true)
            Line(t.artist, 11, p.sub)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Prev(a, p)
            Play(t, a, p, 38, filled = false)
            NextBtn(a, p)
        }
    }
    Column(Modifier.weight(1f).fillMaxHeight().background(p.strip).padding(12.dp)) {
        Line("Berikutnya", 12, p.ink, bold = true)
        if (t.next.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            Text("Antrean tidak tersedia", color = p.sub, fontSize = 11.sp, lineHeight = 15.sp)
        }
        t.next.forEachIndexed { i, n ->
            if (i > 0) HorizontalDivider(color = p.ink.copy(alpha = .1f))
            Row(Modifier.fillMaxWidth().weight(1f).clickable { a.skipTo(n.id) }, verticalAlignment = Alignment.CenterVertically) {
                Art(n.art, Modifier.size(40.dp), 8) { a.skipTo(n.id) }
                Column(Modifier.padding(start = 8.dp)) {
                    Line("${i + 1}. ${n.title}", 11, p.ink)
                    Line(n.sub, 10, p.sub)
                }
            }
        }
        if (t.next.size == 1) Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun Wavy(t: Track, a: Actions, p: Pal) = Column(Modifier.fillMaxSize().padding(14.dp), Arrangement.SpaceBetween) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Art(t.art, Modifier.size(50.dp), onClick = a::openPlayerAccess)
        Titles(t, p, Modifier.padding(start = 14.dp), 16)
    }
    Seek(t, a, p, wavy = true)
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Btn(Ic.Shuffle, "Acak", p.ink, onClick = a::shuffle)
        Prev(a, p)
        Play(t, a, p)
        NextBtn(a, p)
        Btn(Ic.Volume, "Volume", p.ink, onClick = a::volumePanel)
    }
}

@Composable
private fun Visualizer(t: Track, a: Actions, p: Pal) = Column(Modifier.fillMaxSize().padding(14.dp), Arrangement.SpaceBetween) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Art(t.art, Modifier.size(52.dp), onClick = a::openPlayerAccess)
        Titles(t, p, Modifier.padding(start = 14.dp), 16)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Prev(a, p, 40)
        Play(t, a, p, 44, filled = false)
        NextBtn(a, p, 40)
        AudioBars(t.playing, p.accent, Modifier.weight(1f).height(52.dp).padding(start = 10.dp))
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutputChip(t, a, p, Ic.Headphones)
        Spacer(Modifier.weight(1f))
        Btn(Ic.Volume, "Volume", p.ink, onClick = a::volumePanel)
    }
}

@Composable
private fun Ambient(t: Track, a: Actions, p: Pal) = Box(Modifier.fillMaxSize()) {
    // sampul diperkecil ekstrem lalu direntangkan: efek buram di semua versi Android
    val blur = remember(t.art) {
        t.art?.let { android.graphics.Bitmap.createScaledBitmap(it.asAndroidBitmap(), 6, 6, true).asImageBitmap() }
    }
    if (blur != null) Image(blur, null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
    else Box(Modifier.matchParentSize().background(Brush.linearGradient(listOf(Color(0xFF6E8F9C), Color(0xFFD59A8E), Color(0xFF665A86)))))
    Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = .28f)))
    Column(Modifier.fillMaxSize().padding(14.dp), Arrangement.SpaceBetween) {
        Row {
            Art(t.art, Modifier.size(118.dp), 14, a::openPlayerAccess)
            Column(Modifier.padding(start = 14.dp).height(118.dp), Arrangement.Center) {
                Titles(t, p, Modifier, 16)
                Row(Modifier.padding(top = 12.dp)) {
                    Prev(a, p, 40)
                    Play(t, a, p, 40, filled = false)
                    NextBtn(a, p, 40)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { WaveSeekBar(t.progress, false, Color.White, onSeek = a::seek) }
            Btn(Ic.Cast, "Keluaran audio", p.ink, onClick = a::output)
        }
    }
}

@Composable
private fun MultiAction(t: Track, a: Actions, p: Pal) =
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp), Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Art(t.art, Modifier.size(44.dp), onClick = a::openPlayerAccess)
            Titles(t, p, Modifier.weight(1f).padding(horizontal = 10.dp))
            Btn(if (t.liked) Ic.HeartFull else Ic.Heart, "Suka", p.accent, 32, onClick = a::like)
            Btn(Ic.Share, "Bagikan", p.accent, 32, onClick = a::share)
        }
        Seek(t, a, p)
        FiveControls(t, a, p)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutputChip(t, a, p, Ic.Cast)
            Spacer(Modifier.weight(1f))
            Btn(Ic.Volume, "Volume", p.accent, 28, 18, a::volumePanel)
            WaveSeekBar(t.volume, false, p.accent, Modifier.width(72.dp), onSeek = a::volume)
        }
    }

@Composable
private fun Compact(t: Track, a: Actions, p: Pal) = Column(Modifier.fillMaxSize()) {
    val rule = p.ink.copy(alpha = .1f)
    Row(Modifier.fillMaxWidth().height(66.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Art(t.art, Modifier.size(44.dp), onClick = a::openPlayerAccess)
        Titles(t, p, Modifier.weight(1f).padding(horizontal = 10.dp), 14)
        Prev(a, p, 30)
        Play(t, a, p, 34, filled = false)
        NextBtn(a, p, 30)
    }
    HorizontalDivider(color = rule)
    Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp), Alignment.Center) { Seek(t, a, p, wavy = true) }
    HorizontalDivider(color = rule)
    Row(Modifier.fillMaxWidth().height(62.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).clickable(onClick = a::output)) {
            Line(nextText(t), 10, p.ink)
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Ic.Cast, null, Modifier.size(12.dp), p.accent)
                Line(t.output, 10, p.sub, Modifier.padding(start = 4.dp))
            }
        }
        Btn(Ic.Volume, "Volume", p.accent, 28, 18, a::volumePanel)
        WaveSeekBar(t.volume, false, p.accent, Modifier.width(64.dp), onSeek = a::volume)
        Btn(Ic.Cast, "Keluaran audio", p.accent, 30, onClick = a::output)
    }
}

// ---------- gaya lama ----------

@Composable
private fun ClassicPlayer(t: Track) {
    val a = Actions(LocalContext.current, t)
    Row(Modifier.fillMaxWidth().height(140.dp).clip(Soft).background(Tile).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(90.dp).clip(Soft).background(Brush.linearGradient(listOf(Color(0xFF4FD1FF), Color(0xFF4B3FD1))))
            .clickable(onClick = a::openPlayerAccess), Alignment.Center) {
            if (t.art != null) Image(t.art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Icon(painterResource(R.drawable.ic_music), null, Modifier.size(48.dp), Color.White)
        }
        Column(Modifier.weight(1f).padding(start = 16.dp, end = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(t.title, color = Purple, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.basicMarquee())
            if (t.artist.isNotEmpty()) Text(t.artist, color = Dark, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (t.duration > 0) WaveSeekBar(t.progress, t.playing, onSeek = a::seek)
            Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(10.dp)) {
                @Composable
                fun Control(icon: Int, click: () -> Unit) = Box(
                    Modifier.size(44.dp, 36.dp).clip(Round).background(Purple).clickable(onClick = click), Alignment.Center,
                ) { Icon(painterResource(icon), null, Modifier.size(20.dp), OnAccent) }
                Control(R.drawable.ic_prev, a::prev)
                Control(if (t.playing) R.drawable.ic_pause else R.drawable.ic_play, a::play)
                Control(R.drawable.ic_next, a::next)
            }
        }
    }
}

// ---------- halaman pilihan ----------

@Composable
fun MusicStyleScreen(prefs: SharedPreferences, close: () -> Unit) {
    BackHandler(onBack = close)
    Surface(Modifier.fillMaxSize().themeBg(PageBg), color = if (Theme.gradient) Color.Transparent else PageBg,
        contentColor = MaterialTheme.colorScheme.onSurface) {
        LazyVerticalGrid(
            GridCells.Fixed(2), Modifier.safeDrawingPadding().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                fun follow(on: Boolean) { MusicStyle.followAccent = on; prefs.edit().putBoolean("musicAccent", on).apply() }
                fun show(on: Boolean) { MusicStyle.enabled = on; prefs.edit().putBoolean("musicWidget", on).apply() }
                Column {
                    TopBar(close)
                    PageTitle("Widget musik", "Ketuk gaya yang ingin dipakai")
                    Row(Modifier.fillMaxWidth().clip(Big).background(Tile).clickable { show(!MusicStyle.enabled) }.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Tampilkan widget musik")
                            Text("Kalau mati, widget musik hilang dari start menu", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(MusicStyle.enabled, ::show)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth().clip(Big).background(Tile).clickable { follow(!MusicStyle.followAccent) }.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Ikuti warna aksen")
                            Text("Kalau mati, tiap gaya memakai warnanya sendiri", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(MusicStyle.followAccent, ::follow)
                    }
                }
            }
            items(MusicStyles.size) { i ->
                StyleCard(MusicStyles[i], MusicStyle.selected == i, {
                    MusicStyle.selected = i; prefs.edit().putInt("musicStyle", i).apply()
                }) {
                    // warna latar mengikuti gayanya supaya tetap bisa dibedakan
                    Skeleton(300f, 198f, musicBones(i), background = if (i == 0) Picked else palette(i).bg)
                }
            }
        }
    }
}

/** Pemutar milik layout start menu. Gaya yang dipilih di Widget musik tetap dipakai di slot besar. */
@Composable
fun LayoutPlayer(variant: Int, modifier: Modifier) {
    if (!MusicStyle.enabled) return
    if (variant != 0 && MusicStyle.selected != 0) { Box(modifier) { MusicPlayer() }; return }
    // slot kecil (varian 0): panel dibuka lewat sampul
    if (variant == 0) LayoutFace(variant, modifier)
    else Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        LayoutFace(variant, Modifier.fillMaxWidth())
        PlayerListPill(Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun LayoutFace(variant: Int, modifier: Modifier) {
    val t = rememberTrack()
    val a = Actions(LocalContext.current, t)
    val ink = if (Theme.dark) Color(0xFFE9E6EF) else Color(0xFF1C1B20)
    val p = Pal(Tile, Picked, ink, Theme.accent)
    if (variant == 0) {
        Row(modifier.clip(Big).background(Tile).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Art(t.art, Modifier.size(62.dp).rise(3, From.Pop), 14, a::openPlayerAccess)
            Column(Modifier.weight(1f).padding(start = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Line(t.title, 13, p.ink, Modifier.basicMarquee(), bold = true)
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Prev(a, p, 28)
                    Play(t, a, p, 34)
                    NextBtn(a, p, 28)
                }
            }
        }
        return
    }
    val compact = variant == 4
    Box(modifier.height(if (compact) 116.dp else 140.dp).clip(Big).background(Tile)) {
        // layout tab: sampul juga menjadi latar samar
        if (variant == 3 && t.art != null) {
            val blur = remember(t.art) {
                android.graphics.Bitmap.createScaledBitmap(t.art.asAndroidBitmap(), 8, 8, true).asImageBitmap()
            }
            Image(blur, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop, alpha = .35f)
        }
        Row(Modifier.fillMaxSize().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Art(t.art, Modifier.size(if (compact) 72.dp else 96.dp).rise(3, From.Pop), 18, a::openPlayerAccess)
            Column(Modifier.weight(1f).padding(start = 10.dp).rise(5, From.Right), Arrangement.Center, Alignment.CenterHorizontally) {
                Line(t.title, if (compact) 13 else 16, p.accent, Modifier.basicMarquee(), bold = true)
                Line(t.artist, if (compact) 10 else 12, p.sub)
                WaveSeekBar(t.progress, t.playing, p.accent, onSeek = a::seek)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    @Composable
                    fun Control(painter: Painter, label: String, filled: Boolean, click: () -> Unit) = Box(
                        Modifier.size(if (compact) 32.dp else 50.dp, if (compact) 30.dp else 40.dp).clip(Round)
                            .background(if (filled) p.accent else if (compact) Picked else Color.Transparent)
                            .clickable(onClick = click),
                        Alignment.Center,
                    ) { Icon(painter, label, Modifier.size(if (compact) 14.dp else 20.dp), if (filled) p.onAccent else p.ink) }
                    val solid = variant == 1 || variant == 3
                    Control(painterResource(R.drawable.ic_prev), "Sebelumnya", solid, a::prev)
                    Control(playPainter(t), if (t.playing) "Jeda" else "Putar", !compact, a::play)
                    Control(painterResource(R.drawable.ic_next), "Berikutnya", solid, a::next)
                }
            }
        }
    }
}

/** Ringkasan lagu untuk layout di luar berkas ini. */
class NowPlaying(
    val title: String, val artist: String, val art: ImageBitmap?, val playing: Boolean,
    val prev: () -> Unit, val play: () -> Unit, val next: () -> Unit, val open: () -> Unit,
)

@Composable
fun rememberNowPlaying(): NowPlaying {
    val t = rememberTrack()
    val a = Actions(LocalContext.current, t)
    return NowPlaying(t.title, t.artist, t.art, t.playing, a::prev, a::play, a::next, a::openPlayerAccess)
}

/** Gaya "Spektrum": visualizer selebar widget. */
@Composable
private fun SpectrumStyle(t: Track, a: Actions, p: Pal) = Column(Modifier.fillMaxSize().padding(14.dp), Arrangement.SpaceBetween) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Art(t.art, Modifier.size(44.dp), onClick = a::openPlayerAccess)
        Titles(t, p, Modifier.padding(start = 12.dp))
    }
    AudioBars(t.playing, p.accent, Modifier.fillMaxWidth().height(70.dp), BarsBottom)
    Row(Modifier.fillMaxWidth(), Arrangement.Center, Alignment.CenterVertically) {
        Prev(a, p, 40)
        Play(t, a, p, 44)
        NextBtn(a, p, 40)
    }
}

// ---------- potongan untuk gaya bertema benda ----------

/** Sudut putaran yang hanya maju saat lagu diputar, jadi berhenti di posisi terakhir saat jeda. */
@Composable
private fun rememberSpin(playing: Boolean, degreesPerSecond: Float): FloatState {
    val angle = remember { mutableFloatStateOf(0f) }
    val run = playing && isLive()
    LaunchedEffect(run) {
        if (!run) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) withFrameNanos { now ->
            angle.floatValue = (angle.floatValue + (now - last) / 1e9f * degreesPerSecond) % 360f
            last = now
        }
    }
    return angle
}

/** Bidang yang bisa diketuk atau digeser mendatar untuk seek; [draw] menerima posisi 0..1. */
@Composable
private fun Scrubber(t: Track, a: Actions, modifier: Modifier, draw: DrawScope.(Float) -> Unit) {
    val actions by rememberUpdatedState(a)
    var held by remember { mutableStateOf<Float?>(null) }
    Canvas(
        modifier
            .pointerInput(Unit) { detectTapGestures { actions.seek((it.x / size.width).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { held = (it.x / size.width).coerceIn(0f, 1f) },
                    onDragEnd = { held?.let { actions.seek(it) }; held = null },
                    onDragCancel = { held = null },
                ) { change, _ -> held = (change.position.x / size.width).coerceIn(0f, 1f) }
            },
    ) { draw((held ?: t.progress).coerceIn(0f, 1f)) }
}

// ---------- piringan hitam ----------

@Composable
private fun Vinyl(t: Track, a: Actions, p: Pal) = Box(Modifier.fillMaxSize()) {
    val spin = rememberSpin(t.playing, 80f)
    // lengan jarum: di luar piringan saat jeda, bergerak ke tengah mengikuti lagu
    val arm by animateFloatAsState(if (t.playing) 6f + 22f * t.progress else -6f, tween(700), label = "lengan")
    Box(Modifier.offset(12.dp, 12.dp).size(174.dp), Alignment.Center) {
        Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = spin.floatValue }, Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(Color(0xFF0E0D10))
                for (i in 0..8) drawCircle(Color.White.copy(alpha = .07f), size.minDimension / 2 - (6 + i * 5).dp.toPx(), style = Stroke(1.dp.toPx()))
            }
            Art(t.art, Modifier.size(74.dp), 100, a::openPlayerAccess)
        }
        // kilau tidak ikut berputar, seperti pantulan lampu
        Canvas(Modifier.fillMaxSize()) {
            listOf(200f, 20f).forEach {
                drawArc(Color.White.copy(alpha = .09f), it, 40f, false, Offset(22.dp.toPx(), 22.dp.toPx()),
                    Size(size.width - 44.dp.toPx(), size.height - 44.dp.toPx()), style = Stroke(30.dp.toPx()))
            }
            drawCircle(p.bg, 4.dp.toPx())
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val pivot = Offset(184.dp.toPx(), 22.dp.toPx())
        rotate(arm, pivot) {
            val tip = pivot + Offset(0f, 92.dp.toPx())
            drawLine(Color(0xFFCFCBD3), pivot, tip, 4.dp.toPx(), StrokeCap.Round)
            drawLine(p.accent, tip - Offset(0f, 14.dp.toPx()), tip, 9.dp.toPx(), StrokeCap.Round)
        }
        drawCircle(Color(0xFFCFCBD3), 10.dp.toPx(), pivot)
        drawCircle(Color(0xFF55515C), 4.dp.toPx(), pivot)
    }
    Column(
        Modifier.align(Alignment.CenterEnd).width(100.dp).fillMaxHeight().padding(end = 10.dp, top = 16.dp, bottom = 10.dp),
        Arrangement.SpaceBetween, Alignment.CenterHorizontally,
    ) {
        Titles(t, p, Modifier.fillMaxWidth(), 14)
        Play(t, a, p, 50)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Prev(a, p)
            NextBtn(a, p)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Btn(if (t.liked) Ic.HeartFull else Ic.Heart, "Suka", p.accent, 30, 18, a::like)
            Btn(Ic.Cast, "Keluaran audio", p.accent, 30, 18, a::output)
        }
    }
}

// ---------- kaset ----------

@Composable
private fun Cassette(t: Track, a: Actions, p: Pal) = Box(Modifier.fillMaxSize()) {
    val spin = rememberSpin(t.playing, 140f)
    val shell = lerp(p.accent, Color.Black, .6f)
    Box(Modifier.offset(14.dp, 10.dp).size(272.dp, 138.dp).clip(RoundedCornerShape(14.dp)).background(shell))
    Row(
        Modifier.offset(28.dp, 18.dp).size(244.dp, 48.dp).clip(RoundedCornerShape(8.dp)).background(p.strip).padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Art(t.art, Modifier.size(36.dp), 6, a::openPlayerAccess)
        Titles(t, p, Modifier.weight(1f).padding(horizontal = 8.dp), 13)
        Text("A", color = p.accent, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
    }
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        fun x(v: Float) = v.dp.toPx()
        drawRoundRect(Color.Black.copy(alpha = .55f), Offset(x(52f), x(72f)), Size(x(196f), x(56f)), CornerRadius(x(28f)))
        // gulungan pita berpindah dari kiri ke kanan seiring lagu berjalan
        listOf(92f to 1f - t.progress, 208f to t.progress).forEach { (cx, amount) ->
            val c = Offset(x(cx), x(100f))
            drawCircle(Color(0xFF4A2E22), x(15f + 11f * amount.coerceIn(0f, 1f)), c)
            drawCircle(Color(0xFFF4F1EA), x(13f), c)
            drawCircle(shell, x(4f), c)
        }
        val foot = Path().apply {
            moveTo(x(78f), x(148f)); lineTo(x(90f), x(132f)); lineTo(x(210f), x(132f)); lineTo(x(222f), x(148f)); close()
        }
        drawPath(foot, Color.White.copy(alpha = .14f))
        listOf(108f, 134f, 166f, 192f).forEach { drawCircle(Color.Black.copy(alpha = .6f), x(3f), Offset(x(it), x(141f))) }
        listOf(22f to 18f, 278f to 18f, 22f to 140f, 278f to 140f).forEach { (sx, sy) ->
            drawCircle(Color.White.copy(alpha = .45f), x(2.5f), Offset(x(sx), x(sy)))
        }
    }
    listOf(92.dp, 208.dp).forEach { cx ->
        Canvas(Modifier.offset(cx - 13.dp, 87.dp).size(26.dp).graphicsLayer { rotationZ = spin.floatValue }) {
            repeat(6) { i ->
                rotate(i * 60f) { drawLine(shell, center + Offset(0f, 5.dp.toPx()), center + Offset(0f, 12.dp.toPx()), 3.dp.toPx()) }
            }
        }
    }
    // tombol piano seperti di tape deck
    Row(Modifier.offset(14.dp, 156.dp).size(272.dp, 32.dp), Arrangement.spacedBy(4.dp)) {
        @Composable
        fun Key(painter: Painter, label: String, main: Boolean, click: () -> Unit) = Box(
            Modifier.weight(if (main) 1.6f else 1f).fillMaxHeight().clip(RoundedCornerShape(6.dp))
                .background(if (main) p.accent else p.strip).clickable(onClick = click),
            Alignment.Center,
        ) { Icon(painter, label, Modifier.size(17.dp), if (main) p.onAccent else p.ink) }
        Key(rememberVectorPainter(Ic.Shuffle), "Acak", false, a::shuffle)
        Key(painterResource(R.drawable.ic_prev), "Sebelumnya", false, a::prev)
        Key(playPainter(t), if (t.playing) "Jeda" else "Putar", true, a::play)
        Key(painterResource(R.drawable.ic_next), "Berikutnya", false, a::next)
        Key(rememberVectorPainter(Ic.Repeat), "Ulang", false, a::repeat)
    }
}

// ---------- radio retro ----------

@Composable
private fun RetroRadio(t: Track, a: Actions, p: Pal) =
    Column(Modifier.fillMaxSize().padding(14.dp), Arrangement.SpaceBetween) {
        // skala tuner: jarum merah adalah posisi lagu, geser untuk mencari
        Box(Modifier.fillMaxWidth().height(66.dp).clip(RoundedCornerShape(12.dp)).background(p.strip)) {
            Scrubber(t, a, Modifier.fillMaxSize()) { at ->
                val pad = 12.dp.toPx()
                val width = size.width - pad * 2
                for (i in 0..40) {
                    val x = pad + width * i / 40
                    drawLine(p.ink.copy(alpha = .55f), Offset(x, 26.dp.toPx()),
                        Offset(x, (if (i % 10 == 0) 46 else if (i % 5 == 0) 40 else 34).dp.toPx()), 1.dp.toPx())
                }
                val x = pad + width * at
                drawLine(p.accent, Offset(x, 16.dp.toPx()), Offset(x, 52.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
                drawCircle(p.accent, 4.dp.toPx(), Offset(x, 16.dp.toPx()))
            }
            Line(t.output, 9, p.sub, Modifier.align(Alignment.TopCenter).padding(top = 2.dp))
            Line(clock(t.position), 10, p.ink, Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 2.dp))
            Line(clock(t.duration), 10, p.ink, Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 2.dp))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // kisi speaker dengan sampul di tengahnya
            Box(Modifier.size(88.dp).clip(Round).background(p.ink), Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val step = 8.dp.toPx()
                    for (i in 0..11) for (j in 0..11)
                        drawCircle(p.bg.copy(alpha = .4f), 1.8.dp.toPx(), Offset(i * step, j * step))
                }
                Art(t.art, Modifier.size(50.dp), 100, a::openPlayerAccess)
            }
            Column(Modifier.weight(1f).padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Line(t.title, 14, p.ink, Modifier.basicMarquee(), bold = true)
                Line(t.artist, 10, p.sub)
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Prev(a, p, 32)
                    Play(t, a, p, 42)
                    NextBtn(a, p, 32)
                }
            }
            VolumeKnob(t, a, p)
        }
    }

/** Kenop putar: geser naik atau turun untuk mengatur volume. */
@Composable
private fun VolumeKnob(t: Track, a: Actions, p: Pal) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    val actions by rememberUpdatedState(a)
    val volume by rememberUpdatedState(t.volume)
    var held by remember { mutableStateOf<Float?>(null) }
    Canvas(
        Modifier.size(56.dp).pointerInput(Unit) {
            detectVerticalDragGestures(
                onDragStart = { held = volume },
                onDragEnd = { held = null },
                onDragCancel = { held = null },
            ) { _, dy ->
                val next = ((held ?: volume) - dy / (size.height * 2f)).coerceIn(0f, 1f)
                held = next
                actions.volume(next)
            }
        },
    ) {
        val level = held ?: t.volume
        drawArc(p.ink.copy(alpha = .25f), 135f, 270f, false, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        drawArc(p.accent, 135f, 270f * level, false, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        drawCircle(p.ink, size.minDimension * .34f)
        rotate(-135f + 270f * level) {
            drawLine(p.strip, center - Offset(0f, 7.dp.toPx()), center - Offset(0f, 16.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
        }
    }
    Line("VOL", 9, p.ink, Modifier.padding(top = 3.dp), bold = true)
}

// ---------- orbit ----------

@Composable
private fun Orbit(t: Track, a: Actions, p: Pal) = Box(Modifier.fillMaxSize()) {
    val spin = rememberSpin(t.playing, 24f)
    val actions by rememberUpdatedState(a)
    var held by remember { mutableStateOf<Float?>(null) }
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        repeat(45) { i ->
            drawCircle(Color.White.copy(alpha = .12f + i % 4 * .09f), (.6f + i % 3 * .4f).dp.toPx(),
                Offset((i * 73 % 300).dp.toPx(), (i * 47 % 198).dp.toPx()))
        }
    }
    Box(
        Modifier.offset(10.dp, 14.dp).size(170.dp).pointerInput(Unit) {
            // sudut dari arah jam 12, searah jarum jam
            fun turn(o: Offset) = ((atan2(o.x - size.width / 2f, size.height / 2f - o.y) / (2 * PI.toFloat())) + 1f) % 1f
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                // hanya cincin luar; bagian tengah milik sampul
                if ((down.position - Offset(size.width / 2f, size.height / 2f)).getDistance() < size.width * .34f) return@awaitEachGesture
                down.consume()
                held = turn(down.position)
                val finished = drag(down.id) { it.consume(); held = turn(it.position) }
                if (finished) held?.let { actions.seek(it) }
                held = null
            }
        },
        Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = 74.dp.toPx()
            val at = (held ?: t.progress).coerceIn(0f, 1f)
            drawCircle(p.strip, r, style = Stroke(3.dp.toPx()))
            drawArc(p.accent, -90f, 360f * at, false, center - Offset(r, r), Size(r * 2, r * 2),
                style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
            val angle = at * 2 * PI.toFloat() - PI.toFloat() / 2
            val planet = center + Offset(cos(angle), sin(angle)) * r
            drawCircle(p.accent.copy(alpha = .3f), 11.dp.toPx(), planet)
            drawCircle(p.accent, 6.dp.toPx(), planet)
        }
        // bulan kecil mengitari selama lagu diputar
        Canvas(Modifier.fillMaxSize().graphicsLayer { rotationZ = spin.floatValue }) {
            drawCircle(Color.White.copy(alpha = .8f), 3.dp.toPx(), center - Offset(0f, 65.dp.toPx()))
        }
        Art(t.art, Modifier.size(114.dp), 100, a::openPlayerAccess)
    }
    Column(
        Modifier.align(Alignment.CenterEnd).width(118.dp).fillMaxHeight().padding(end = 10.dp, top = 22.dp, bottom = 16.dp),
        Arrangement.SpaceBetween, Alignment.CenterHorizontally,
    ) {
        Titles(t, p, Modifier.fillMaxWidth())
        Line("${clock(t.position)} / ${clock(t.duration)}", 10, p.sub)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Prev(a, p, 30)
            Play(t, a, p, 46)
            NextBtn(a, p, 30)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn(if (t.liked) Ic.HeartFull else Ic.Heart, "Suka", p.accent, 30, 18, a::like)
            Btn(Ic.Share, "Bagikan", p.accent, 30, 18, a::share)
            Btn(Ic.Volume, "Volume", p.accent, 30, 18, a::volumePanel)
        }
    }
}

// ---------- tiket konser ----------

private const val TearY = 136f / 198f

/** Kartu dengan dua takik setengah lingkaran di garis sobek. */
private val TicketShape = GenericShape { size, _ ->
    val corner = size.width * 16f / 300f
    val notch = size.width * 11f / 300f
    val card = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(corner))) }
    val holes = Path().apply {
        addOval(Rect(Offset(0f, size.height * TearY), notch))
        addOval(Rect(Offset(size.width, size.height * TearY), notch))
    }
    addPath(Path.combine(PathOperation.Difference, card, holes))
}

@Composable
private fun Ticket(t: Track, a: Actions, p: Pal) = Column(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxWidth().height(136.dp).padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 6.dp), Arrangement.SpaceBetween) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Line(if (t.playing) "SEDANG TAMPIL" else "JEDA SEJENAK", 10, p.accent, Modifier.weight(1f), bold = true)
            Line(t.output, 9, p.sub, Modifier.widthIn(max = 120.dp).clickable(onClick = a::output))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Art(t.art, Modifier.size(62.dp), 8, a::openPlayerAccess)
            Titles(t, p, Modifier.padding(start = 12.dp), 18)
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Btn(if (t.liked) Ic.HeartFull else Ic.Heart, "Suka", p.accent, 30, 18, a::like)
            Prev(a, p, 32)
            Play(t, a, p, 36)
            NextBtn(a, p, 32)
            Btn(Ic.Share, "Bagikan", p.accent, 30, 18, a::share)
        }
    }
    Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 24.dp)) {
        Canvas(Modifier.fillMaxWidth().height(2.dp)) {
            var x = 0f
            while (x < size.width) {
                drawLine(p.ink.copy(alpha = .3f), Offset(x, 0f), Offset(x + 5.dp.toPx(), 0f), 1.5.dp.toPx())
                x += 10.dp.toPx()
            }
        }
        // barcode unik per judul, sekaligus seekbar
        val seed = t.title.hashCode()
        Scrubber(t, a, Modifier.fillMaxWidth().padding(top = 9.dp).height(30.dp)) { at ->
            val unit = size.width / 190f
            var x = 0f
            var i = 0
            while (x < size.width) {
                val wide = (1 + ((seed ushr (i % 27)) + i * 7 and 3)) * unit
                val w = minOf(wide, size.width - x)
                drawRect(if (x / size.width < at) p.accent else p.ink.copy(alpha = .25f), Offset(x, 0f), Size(w, size.height))
                x += wide + (1 + i % 3) * unit
                i++
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), Arrangement.SpaceBetween) {
            Line(clock(t.position), 9, p.sub)
            Line(clock(t.duration), 9, p.sub)
        }
    }
}

// ---------- lanskap suara ----------

private const val Ridge = 7
private const val Points = 48

private class RidgeHistory {
    val rows = Array(Ridge) { FloatArray(Points) }
    var shiftedAt = 0L
}

/**
 * Visualizer berupa deretan punggung bukit: baris depan adalah suara saat ini, lalu menjauh ke belakang.
 * Sentuh untuk menaikkan bukit di bawah jari, geser atau ketuk untuk mencari posisi lagu.
 */
@Composable
private fun Ridges(t: Track, a: Actions, p: Pal) = Box(Modifier.fillMaxSize()) {
    val spectrum = rememberSpectrum(t.playing)
    val history = remember { RidgeHistory() }
    val actions by rememberUpdatedState(a)
    var finger by remember { mutableStateOf<Float?>(null) }
    var lastFinger by remember { mutableFloatStateOf(.5f) }
    val press by animateFloatAsState(if (finger != null) 1f else 0f, spring(.45f, 300f), label = "bukit")

    Canvas(
        Modifier.offset(0.dp, 52.dp).size(300.dp, 112.dp).pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                fun at(x: Float) = (x / size.width).coerceIn(0f, 1f)
                down.consume()
                finger = at(down.position.x)
                lastFinger = at(down.position.x)
                val finished = drag(down.id) { it.consume(); finger = at(it.position.x); lastFinger = at(it.position.x) }
                if (finished) finger?.let { actions.seek(it) }
                finger = null
            }
        },
    ) {
        val now = spectrum.frame.longValue
        // tiap 80 ms baris mundur satu langkah
        if (now - history.shiftedAt > 80_000_000L) {
            history.shiftedAt = now
            // mulai dari yang paling belakang supaya data tidak tertimpa sebelum disalin
            for (r in Ridge - 1 downTo 1) history.rows[r - 1].copyInto(history.rows[r])
        }
        for (i in 0 until Points) {
            // bass di tengah, treble ke pinggir
            val d = abs(i - (Points - 1) / 2f) / (Points / 2f)
            val envelope = (1f - d * d).coerceAtLeast(0f)
            history.rows[0][i] = spectrum.level[(d * 26).toInt().coerceIn(0, 31)] * envelope
        }
        val gap = 11.dp.toPx()
        for (r in Ridge - 1 downTo 0) {
            val depth = r / (Ridge - 1f)
            val inset = 34.dp.toPx() * depth + 6.dp.toPx()
            val base = size.height - 10.dp.toPx() - r * gap
            val width = size.width - inset * 2
            val line = Path()
            val fill = Path().apply { moveTo(inset, base + gap) }
            for (i in 0 until Points) {
                val u = i / (Points - 1f)
                val x = inset + width * u
                val near = exp(-((x / size.width - lastFinger) / .07f).pow(2))
                val y = base - history.rows[r][i] * 34.dp.toPx() * (1f - depth * .45f) - near * press * 26.dp.toPx() * (1f - depth)
                if (i == 0) line.moveTo(x, y) else line.lineTo(x, y)
                fill.lineTo(x, y)
            }
            fill.lineTo(inset + width, base + gap)
            fill.close()
            // isi warna latar menutupi baris di belakangnya
            drawPath(fill, p.bg)
            drawPath(line, p.ink.copy(alpha = .85f - depth * .6f), style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round))
            // baris depan sekaligus penanda posisi lagu
            if (r == 0) clipRect(right = size.width * (finger ?: t.progress).coerceIn(0f, 1f)) {
                drawPath(line, p.accent, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Art(t.art, Modifier.size(40.dp), 10, a::openPlayerAccess)
        Titles(t, p, Modifier.weight(1f).padding(horizontal = 10.dp), 14)
        Play(t, a, p, 40)
    }
    Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Line(clock(t.position), 10, p.sub, Modifier.width(36.dp))
        Spacer(Modifier.weight(1f))
        Prev(a, p, 32)
        if (spectrum.granted) Line(t.output, 10, p.sub, Modifier.widthIn(max = 110.dp).padding(horizontal = 8.dp).clickable(onClick = a::output))
        else Line("Ketuk: ikuti suara", 10, p.accent, Modifier.padding(horizontal = 8.dp).clickable(onClick = spectrum.ask))
        NextBtn(a, p, 32)
        Spacer(Modifier.weight(1f))
        Line(clock(t.duration), 10, p.sub, Modifier.width(36.dp))
    }
}

// ---------- tumpukan sampul ----------

/** Geser sampul: kiri lagu berikutnya, kanan sebelumnya. Ketuk putar, ketuk dua kali suka, tahan buka daftar. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CoverStack(t: Track, a: Actions, p: Pal) = Box(Modifier.fillMaxSize()) {
    val scope = rememberCoroutineScope()
    val actions by rememberUpdatedState(a)
    val x = remember { Animatable(0f) }
    val heart = remember { Animatable(0f) }
    val scale by animateFloatAsState(if (t.playing) 1f else .92f, spring(.4f, 300f), label = "sampul")
    val corner by animateDpAsState(if (t.playing) 16.dp else 26.dp, spring(.5f, 300f), label = "tombol")

    // dua kartu di belakang: lagu antrean, miring makin jauh saat sampul depan digeser
    for (i in 1 downTo 0) {
        val n = t.next.getOrNull(i)
        Cover(
            n?.art,
            Modifier.offset(22.dp, 24.dp).size(136.dp).graphicsLayer {
                val pull = (abs(x.value) / size.width).coerceIn(0f, 1f)
                rotationZ = (i + 1) * 6f * (1f - pull * .6f)
                translationX = (i + 1) * 7.dp.toPx() * (1f - pull)
                val s = .96f - i * .06f + pull * .04f
                scaleX = s; scaleY = s
                alpha = if (n == null) .35f else .75f - i * .2f
            }.clip(RoundedCornerShape(22.dp)),
        )
    }
    Box(
        Modifier.offset(22.dp, 24.dp).size(136.dp)
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            val dir = sign(x.value)
                            if (abs(x.value) > size.width * .3f) {
                                x.animateTo(dir * size.width * 1.4f, tween(160))
                                if (dir < 0) actions.next() else actions.prev()
                                x.snapTo(-dir * size.width * .5f)
                            }
                            x.animateTo(0f, spring(.55f, 300f))
                        }
                    },
                    onDragCancel = { scope.launch { x.animateTo(0f) } },
                ) { change, d -> change.consume(); scope.launch { x.snapTo(x.value + d) } }
            }
            .combinedClickable(
                onClick = a::play,
                onLongClick = a::openPlayerAccess,
                onDoubleClick = {
                    a.like()
                    scope.launch { heart.snapTo(0f); heart.animateTo(1f, tween(700)) }
                },
            ),
        Alignment.Center,
    ) {
        Cover(t.art, Modifier.fillMaxSize().graphicsLayer {
            translationX = x.value
            rotationZ = x.value / size.width * 18f
            scaleX = scale; scaleY = scale
        }.clip(RoundedCornerShape(22.dp)))
        Icon(Ic.HeartFull, null, Modifier.size(64.dp).graphicsLayer {
            val v = heart.value
            alpha = if (v <= 0f || v >= 1f) 0f else 1f - v * v
            scaleX = .4f + v; scaleY = scaleX
        }, Color.White)
    }
    Line("Geser · ketuk · ketuk 2x", 9, p.sub, Modifier.offset(30.dp, 176.dp))
    Column(
        Modifier.align(Alignment.CenterEnd).width(116.dp).fillMaxHeight().padding(end = 10.dp, top = 18.dp, bottom = 14.dp),
        Arrangement.SpaceBetween, Alignment.CenterHorizontally,
    ) {
        Titles(t, p, Modifier.fillMaxWidth())
        Column {
            WaveSeekBar(t.progress, t.playing, p.accent, onSeek = a::seek)
            Line("${clock(t.position)} / ${clock(t.duration)}", 10, p.sub)
        }
        Box(
            Modifier.size(96.dp, 52.dp).clip(RoundedCornerShape(corner.coerceAtLeast(0.dp))).background(p.accent).clickable(onClick = a::play),
            Alignment.Center,
        ) { Icon(playPainter(t), if (t.playing) "Jeda" else "Putar", Modifier.size(26.dp), p.onAccent) }
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Prev(a, p, 38)
            NextBtn(a, p, 38)
        }
    }
}

// ---------- jeli ----------

/**
 * Gumpalan kenyal yang bisa ditarik: kiri/kanan lalu lepas untuk ganti lagu, atas/bawah untuk volume.
 * Ketuk untuk putar atau jeda; saat dilepas ia memantul kembali.
 */
@Composable
private fun Jelly(t: Track, a: Actions, p: Pal) = Box(Modifier.fillMaxSize()) {
    val scope = rememberCoroutineScope()
    val actions by rememberUpdatedState(a)
    val volume by rememberUpdatedState(t.volume)
    val spin = rememberSpin(t.playing, 120f)
    val energy by animateFloatAsState(if (t.playing) 1f else .25f, spring(.5f, 120f), label = "energi")
    val pull = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    var level by remember { mutableStateOf<Float?>(null) }
    var side by remember { mutableIntStateOf(0) }

    Canvas(Modifier.fillMaxSize()) {
        val phase = spin.floatValue * PI.toFloat() / 180f
        val drag = pull.value
        val length = drag.getDistance()
        val toward = atan2(drag.y, drag.x)
        val origin = Offset(150.dp.toPx(), 100.dp.toPx())
        fun blob(radius: Float, shift: Float) = Path().apply {
            for (i in 0..72) {
                val angle = i / 72f * 2 * PI.toFloat()
                val wobble = (sin(angle * 3 + phase * 2 + shift) * 4f + sin(angle * 5 - phase * 3 + shift) * 2.5f).dp.toPx() * energy
                // bagian yang menghadap arah tarikan memanjang
                val stretch = max(0f, cos(angle - toward)).pow(4) * length
                val r = radius + wobble + stretch
                val x = origin.x + cos(angle) * r
                val y = origin.y + sin(angle) * r
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        drawPath(blob(58.dp.toPx(), 2f), p.accent.copy(alpha = .25f))
        drawPath(blob(48.dp.toPx(), 0f), p.accent)
    }
    Box(
        Modifier.offset(116.dp, 66.dp).size(68.dp)
            .pointerInput(Unit) { detectTapGestures(onTap = { actions.play() }, onLongPress = { actions.openPlayerAccess() }) }
            .pointerInput(Unit) {
                var total = Offset.Zero
                var vertical: Boolean? = null
                var from = 0f
                fun release() {
                    level = null
                    side = 0
                    scope.launch { pull.animateTo(Offset.Zero, spring(.3f, 350f)) }
                }
                detectDragGestures(
                    onDragStart = { total = Offset.Zero; vertical = null; from = volume },
                    onDragEnd = {
                        if (side > 0) actions.next() else if (side < 0) actions.prev()
                        release()
                    },
                    onDragCancel = { release() },
                ) { change, amount ->
                    change.consume()
                    total += amount
                    val up = vertical ?: (abs(total.y) > abs(total.x)).also { vertical = it }
                    val limit = 56.dp.toPx()
                    if (up) {
                        val next = (from - total.y / 120.dp.toPx()).coerceIn(0f, 1f)
                        level = next
                        actions.volume(next)
                    } else side = if (total.x > limit * .8f) 1 else if (total.x < -limit * .8f) -1 else 0
                    val target = if (up) Offset(0f, total.y.coerceIn(-limit * .6f, limit * .6f))
                    else Offset(total.x.coerceIn(-limit, limit), 0f)
                    scope.launch { pull.snapTo(target) }
                }
            },
        Alignment.Center,
    ) {
        Box(
            Modifier.fillMaxSize().graphicsLayer { translationX = pull.value.x; translationY = pull.value.y }.clip(Round),
            Alignment.Center,
        ) {
            Cover(t.art, Modifier.fillMaxSize())
            Box(Modifier.size(32.dp).clip(Round).background(Color.Black.copy(alpha = .45f)), Alignment.Center) {
                Icon(playPainter(t), if (t.playing) "Jeda" else "Putar", Modifier.size(17.dp), Color.White)
            }
        }
    }
    Titles(t, p, Modifier.padding(start = 16.dp, end = 60.dp, top = 8.dp), 14)
    Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) {
        Btn(if (t.liked) Ic.HeartFull else Ic.Heart, "Suka", p.accent, onClick = a::like)
    }
    Box(Modifier.offset(12.dp, 82.dp).size(if (side < 0) 46.dp else 36.dp).clip(Round).background(if (side < 0) p.accent else p.strip), Alignment.Center) {
        Btn(painterResource(R.drawable.ic_prev), "Sebelumnya", if (side < 0) p.onAccent else p.ink, onClick = a::prev)
    }
    Box(Modifier.offset(if (side > 0) 242.dp else 252.dp, 82.dp).size(if (side > 0) 46.dp else 36.dp).clip(Round).background(if (side > 0) p.accent else p.strip), Alignment.Center) {
        Btn(painterResource(R.drawable.ic_next), "Berikutnya", if (side > 0) p.onAccent else p.ink, onClick = a::next)
    }
    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Line(level?.let { "Volume ${(it * 100).roundToInt()}%" } ?: "Tarik: ganti lagu / volume", 9, p.sub)
        WaveSeekBar(t.progress, false, p.accent, onSeek = a::seek)
    }
}

// ---------- perahu ----------

/**
 * Tinggi air adalah volume dan posisi perahu adalah posisi lagu. Geser mendatar untuk seek,
 * geser tegak untuk volume. Ombak membesar saat lagu diputar.
 */
@Composable
private fun Boat(t: Track, a: Actions, p: Pal) = Box(Modifier.fillMaxSize()) {
    val actions by rememberUpdatedState(a)
    val volume by rememberUpdatedState(t.volume)
    val spin = rememberSpin(t.playing, 110f)
    val swell by animateFloatAsState(if (t.playing) 1f else .2f, spring(.6f, 60f), label = "ombak")
    var seek by remember { mutableStateOf<Float?>(null) }
    var level by remember { mutableStateOf<Float?>(null) }
    val shownLevel by animateFloatAsState(level ?: t.volume, spring(.45f, 200f), label = "air")

    Canvas(
        Modifier.fillMaxSize().pointerInput(Unit) {
            var total = Offset.Zero
            var vertical: Boolean? = null
            var from = 0f
            fun at(x: Float) = ((x / size.width - .08f) / .84f).coerceIn(0f, 1f)
            detectDragGestures(
                onDragStart = { total = Offset.Zero; vertical = null; from = volume },
                onDragEnd = { seek?.let { actions.seek(it) }; seek = null; level = null },
                onDragCancel = { seek = null; level = null },
            ) { change, amount ->
                change.consume()
                total += amount
                val up = vertical ?: (abs(total.y) > abs(total.x)).also { vertical = it }
                if (up) {
                    val next = (from - total.y / (size.height * .6f)).coerceIn(0f, 1f)
                    level = next
                    actions.volume(next)
                } else seek = at(change.position.x)
            }
        },
    ) {
        val phase = spin.floatValue * PI.toFloat() / 180f
        val water = (150f - 70f * shownLevel).dp.toPx()
        fun surface(x: Float, shift: Float) =
            water + sin(x / size.width * 3f * PI.toFloat() + phase * 2 + shift) * 7.dp.toPx() * swell
        fun sea(shift: Float, drop: Float) = Path().apply {
            moveTo(0f, surface(0f, shift) + drop)
            for (i in 1..40) (size.width * i / 40).let { lineTo(it, surface(it, shift) + drop) }
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawCircle(Color(0xFFFFB65C), 16.dp.toPx(), Offset(262.dp.toPx(), 40.dp.toPx()))
        drawPath(sea(2.2f, -5.dp.toPx()), p.accent.copy(alpha = .4f))

        val x = size.width * (.08f + .84f * (seek ?: t.progress).coerceIn(0f, 1f))
        val y = surface(x, 0f)
        val tilt = atan2(surface(x + 8f, 0f) - surface(x - 8f, 0f), 16f) * 180f / PI.toFloat()
        rotate(tilt, Offset(x, y)) {
            fun d(v: Float) = v.dp.toPx()
            drawLine(p.ink, Offset(x, y - d(30f)), Offset(x, y - d(4f)), d(2f))
            drawPath(Path().apply { moveTo(x + d(2f), y - d(30f)); lineTo(x + d(17f), y - d(10f)); lineTo(x + d(2f), y - d(10f)); close() }, Color(0xFFE4576B))
            drawPath(Path().apply { moveTo(x - d(18f), y - d(6f)); lineTo(x + d(18f), y - d(6f)); lineTo(x + d(10f), y + d(6f)); lineTo(x - d(10f), y + d(6f)); close() }, p.ink)
        }
        drawPath(sea(0f, 0f), p.accent)
    }
    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 62.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Art(t.art, Modifier.size(44.dp), 12, a::openPlayerAccess)
        Titles(t, p, Modifier.padding(start = 10.dp))
    }
    Line(level?.let { "Volume ${(it * 100).roundToInt()}%" } ?: "${clock(seek?.let { (it * t.duration).toLong() } ?: t.position)} / ${clock(t.duration)}",
        10, p.sub, Modifier.offset(14.dp, 58.dp))
    Row(
        Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp).clip(Round).background(p.strip).padding(horizontal = 8.dp, vertical = 3.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        Btn(Ic.Shuffle, "Acak", p.ink, 30, 18, a::shuffle)
        Prev(a, p, 32)
        Play(t, a, p, 36)
        NextBtn(a, p, 32)
        Btn(if (t.liked) Ic.HeartFull else Ic.Heart, "Suka", p.accent, 30, 18, a::like)
    }
}

// ---------- osiloskop ----------

/**
 * Layar CRT dengan garis lurus dan jejak cahaya seperti radar di belakang posisi lagu.
 * Geser atau ketuk langsung di area layar untuk mencari posisi lagu.
 */
@Composable
private fun Oscilloscope(t: Track, a: Actions, p: Pal) = Column(
    Modifier.fillMaxSize().padding(14.dp),
    Arrangement.SpaceBetween,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Art(t.art, Modifier.size(40.dp), 10, a::openPlayerAccess)
        Titles(t, p, Modifier.weight(1f).padding(horizontal = 10.dp), 14)
        Btn(if (t.liked) Ic.HeartFull else Ic.Heart, "Suka", p.accent, 30, 18, a::like)
    }

    Box(Modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(14.dp)).background(p.strip)) {
        Scrubber(t, a, Modifier.fillMaxSize()) { at ->
            val midY = size.height / 2f

            // kisi tipis ala layar CRT
            for (i in 1..3) {
                val y = size.height * i / 4f
                drawLine(p.ink.copy(alpha = .08f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
            for (i in 1..7) {
                val x = size.width * i / 8f
                drawLine(p.ink.copy(alpha = .08f), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
            }

            val cx = size.width * at
            // jejak cahaya ala sapuan radar: memudar ke kiri dari posisi lagu
            val tail = 90.dp.toPx()
            fun fade(alpha: Float) = Brush.horizontalGradient(
                listOf(p.accent.copy(alpha = 0f), p.accent.copy(alpha = alpha)), startX = cx - tail, endX = cx,
            )
            val from = (cx - tail).coerceAtLeast(0f)
            drawRect(fade(.3f), Offset(from, 0f), Size(cx - from, size.height))

            // garis lurus selebar bingkai, menyala di bagian jejak
            drawLine(p.ink.copy(alpha = .28f), Offset(0f, midY), Offset(size.width, midY), 2.dp.toPx())
            if (cx > from) drawLine(fade(1f), Offset(from, midY), Offset(cx, midY), 3.dp.toPx(), StrokeCap.Round)
            drawRoundRect(p.accent, Offset(cx - 2.dp.toPx(), midY - 12.dp.toPx()), Size(4.dp.toPx(), 24.dp.toPx()), CornerRadius(2.dp.toPx()))
        }
        Line(clock(t.position), 9, p.sub, Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 4.dp))
        Line(clock(t.duration), 9, p.sub, Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 4.dp))
    }

    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Btn(Ic.Shuffle, "Acak", p.ink, 30, 18, a::shuffle)
        Prev(a, p, 34)
        Play(t, a, p, 42)
        NextBtn(a, p, 34)
        Btn(Ic.Repeat, "Ulang", p.ink, 30, 18, a::repeat)
    }
}

// ---------- sinar laser ----------

/**
 * Visualizer berupa 5 berkas sinar laser panggung yang menyapu dari bawah-tengah
 * mengikuti level spektrum. Ketuk "Ketuk: suara" bila izin audio belum aktif.
 */
@Composable
private fun LaserBeams(t: Track, a: Actions, p: Pal) = Box(Modifier.fillMaxSize()) {
    val spectrum = rememberSpectrum(t.playing)
    val spin = rememberSpin(t.playing, 65f)
    val sway by animateFloatAsState(if (t.playing) 1f else .15f, spring(.45f, 160f), label = "laser")

    Canvas(Modifier.fillMaxSize()) {
        val origin = Offset(size.width / 2f, size.height + 12.dp.toPx())
        val phase = spin.floatValue * PI.toFloat() / 180f
        val beamColors = listOf(
            p.accent,
            lerp(p.accent, Color(0xFF42E8FF), .45f),
            Color.White,
            lerp(p.accent, Color(0xFFB16CFF), .45f),
            p.accent,
        )

        // pendaran lampu dasar di titik asal sinar
        drawCircle(
            Brush.radialGradient(listOf(p.accent.copy(alpha = .38f * sway), Color.Transparent), origin, 130.dp.toPx()),
            130.dp.toPx(),
            origin,
        )

        // 5 kipas berkas sinar
        val baseAngles = listOf(-48f, -24f, 0f, 24f, 48f)
        baseAngles.forEachIndexed { i, deg ->
            val level = spectrum.level[(i * 5 + 2).coerceIn(0, 31)]
            val sweep = sin(phase * (1.2f + i * .35f) + i * 1.1f) * (10f + level * 14f) * sway
            val rad = (deg + sweep - 90f) * PI.toFloat() / 180f
            val length = size.height * 1.35f
            val spread = (0.04f + level * 0.10f) * sway

            val pLeft = origin + Offset(cos(rad - spread), sin(rad - spread)) * length
            val pRight = origin + Offset(cos(rad + spread), sin(rad + spread)) * length
            val beam = Path().apply {
                moveTo(origin.x, origin.y)
                lineTo(pLeft.x, pLeft.y)
                lineTo(pRight.x, pRight.y)
                close()
            }
            val color = beamColors[i]
            drawPath(
                beam,
                Brush.linearGradient(
                    listOf(color.copy(alpha = .34f + level * .28f), color.copy(alpha = .03f)),
                    origin,
                    origin + Offset(cos(rad), sin(rad)) * length,
                ),
            )
            // inti sinar tipis
            drawLine(
                color.copy(alpha = .45f + level * .45f),
                origin,
                origin + Offset(cos(rad), sin(rad)) * length,
                (1.2f + level * 1.6f).dp.toPx(),
            )
        }
    }

    Column(Modifier.fillMaxSize().padding(14.dp), Arrangement.SpaceBetween) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Art(t.art, Modifier.size(46.dp), 12, a::openPlayerAccess)
            Titles(t, p, Modifier.weight(1f).padding(horizontal = 12.dp), 15)
            Btn(if (t.liked) Ic.HeartFull else Ic.Heart, "Suka", p.accent, 30, 18, a::like)
        }

        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (!spectrum.granted) {
                Line("Ketuk: ikuti suara", 9, p.accent, Modifier.padding(bottom = 4.dp).clickable(onClick = spectrum.ask))
            }
            Row(
                Modifier.clip(Round).background(p.strip.copy(alpha = .85f)).padding(horizontal = 8.dp, vertical = 4.dp),
                Arrangement.spacedBy(8.dp),
                Alignment.CenterVertically,
            ) {
                Btn(Ic.Shuffle, "Acak", p.ink, 28, 16, a::shuffle)
                Prev(a, p, 32)
                Play(t, a, p, 40)
                NextBtn(a, p, 32)
                Btn(Ic.Repeat, "Ulang", p.ink, 28, 16, a::repeat)
            }
            Spacer(Modifier.height(6.dp))
            WaveSeekBar(t.progress, t.playing, p.accent, onSeek = a::seek)
        }
    }
}

// ---------- aurora ----------

/**
 * Tirai cahaya aurora berlapis dengan kurva Bezier yang meliuk mengikuti spektrum.
 * Geser atau ketuk langsung di area latar untuk seek.
 */
@Composable
private fun Aurora(t: Track, a: Actions, p: Pal) = Box(Modifier.fillMaxSize()) {
    val spectrum = rememberSpectrum(t.playing)
    val spin = rememberSpin(t.playing, 42f)
    val flow by animateFloatAsState(if (t.playing) 1f else .22f, spring(.45f, 120f), label = "aurora")

    Scrubber(t, a, Modifier.fillMaxSize()) { at ->
        val phase = spin.floatValue * PI.toFloat() / 180f
        val colors = listOf(
            p.accent,
            lerp(p.accent, Color(0xFF56CCF2), .55f),
            lerp(p.accent, Color(0xFFB388FF), .65f),
        )
        colors.forEachIndexed { layer, c ->
            val energy = spectrum.level[(layer * 8 + 3).coerceIn(0, 31)]
            val baseY = size.height * (.44f + layer * .14f)
            val amp = (18f + energy * 34f).dp.toPx() * flow
            val path = Path().apply {
                moveTo(0f, size.height)
                lineTo(0f, baseY + sin(phase + layer) * amp * .5f)
                val c1x = size.width * .28f
                val c1y = baseY - cos(phase * 1.4f + layer * 1.7f) * amp
                val c2x = size.width * .68f
                val c2y = baseY + sin(phase * 1.1f + layer * 2.3f) * amp
                cubicTo(c1x, c1y, c2x, c2y, size.width, baseY - sin(phase + layer) * amp * .4f)
                lineTo(size.width, size.height)
                close()
            }
            drawPath(
                path,
                Brush.verticalGradient(
                    listOf(c.copy(alpha = .42f - layer * .07f), Color.Transparent),
                    startY = baseY - amp,
                    endY = size.height,
                ),
            )
            // garis tepi cahaya halus
            val edge = Path().apply {
                moveTo(0f, baseY + sin(phase + layer) * amp * .5f)
                cubicTo(
                    size.width * .28f, baseY - cos(phase * 1.4f + layer * 1.7f) * amp,
                    size.width * .68f, baseY + sin(phase * 1.1f + layer * 2.3f) * amp,
                    size.width, baseY - sin(phase + layer) * amp * .4f,
                )
            }
            drawPath(edge, c.copy(alpha = .55f - layer * .1f), style = Stroke(2.dp.toPx()))
        }
        // garis progres tipis di paling bawah
        drawLine(p.ink.copy(alpha = .18f), Offset(0f, size.height - 2.dp.toPx()), Offset(size.width, size.height - 2.dp.toPx()), 4.dp.toPx())
        drawLine(p.accent, Offset(0f, size.height - 2.dp.toPx()), Offset(size.width * at, size.height - 2.dp.toPx()), 4.dp.toPx())
    }

    Column(Modifier.fillMaxSize().padding(14.dp), Arrangement.SpaceBetween) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Art(t.art, Modifier.size(46.dp), 12, a::openPlayerAccess)
            Titles(t, p, Modifier.weight(1f).padding(horizontal = 12.dp), 15)
            Btn(if (t.liked) Ic.HeartFull else Ic.Heart, "Suka", p.accent, 30, 18, a::like)
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Line("${clock(t.position)} / ${clock(t.duration)}", 10, p.sub)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Prev(a, p, 34)
                Play(t, a, p, 44)
                NextBtn(a, p, 34)
            }
            if (spectrum.granted) Btn(Ic.Share, "Bagikan", p.ink, 30, 18, a::share)
            else Line("Suara", 10, p.accent, Modifier.clickable(onClick = spectrum.ask))
        }
    }
}

// ---------- pita sutra ----------

/**
 * 3 pita sutra mengalir yang saling melilit dengan animasi fluid.
 * Tombol putar berubah bentuk dan memantul secara ekspresif saat lagu berjalan.
 */
@Composable
private fun SilkRibbon(t: Track, a: Actions, p: Pal) = Box(Modifier.fillMaxSize()) {
    val spectrum = rememberSpectrum(t.playing)
    val spin = rememberSpin(t.playing, 95f)
    val energy by animateFloatAsState(if (t.playing) 1f else .2f, spring(.4f, 180f), label = "pita")
    val pillW by animateDpAsState(if (t.playing) 76.dp else 52.dp, spring(.45f, 280f), label = "lebar")
    val pillR by animateDpAsState(if (t.playing) 14.dp else 26.dp, spring(.5f, 280f), label = "sudut")

    Canvas(Modifier.fillMaxSize()) {
        val phase = spin.floatValue * PI.toFloat() / 180f
        val midY = size.height * .52f
        val palettes = listOf(
            p.accent.copy(alpha = .75f),
            lerp(p.accent, Color(0xFFFF8F6B), .55f).copy(alpha = .65f),
            lerp(p.accent, Color(0xFF7B61FF), .5f).copy(alpha = .5f),
        )
        palettes.forEachIndexed { i, color ->
            val level = spectrum.level[(i * 6 + 1).coerceIn(0, 31)]
            val ribbon = Path()
            val steps = 48
            for (s in 0..steps) {
                val u = s / steps.toFloat()
                val x = u * size.width
                val env = sin(u * PI.toFloat())
                val wave = sin(u * (5f + i * 1.4f) + phase * (1.5f + i * .4f) + i * 1.8f)
                val y = midY + wave * (14f + level * 26f).dp.toPx() * energy * env
                if (s == 0) ribbon.moveTo(x, y) else ribbon.lineTo(x, y)
            }
            drawPath(ribbon, color, style = Stroke((9f - i * 2f + level * 8f).dp.toPx(), cap = StrokeCap.Round))
        }
    }

    Column(Modifier.fillMaxSize().padding(14.dp), Arrangement.SpaceBetween) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Art(t.art, Modifier.size(44.dp), 12, a::openPlayerAccess)
            Titles(t, p, Modifier.weight(1f).padding(horizontal = 10.dp), 15)
            Btn(if (t.liked) Ic.HeartFull else Ic.Heart, "Suka", p.accent, 30, 18, a::like)
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            WaveSeekBar(t.progress, t.playing, p.accent, onSeek = a::seek)
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Btn(Ic.Shuffle, "Acak", p.ink, 30, 18, a::shuffle)
                Prev(a, p, 34)
                Box(
                    Modifier.size(pillW, 42.dp).clip(RoundedCornerShape(pillR)).background(p.accent).clickable(onClick = a::play),
                    Alignment.Center,
                ) { Icon(playPainter(t), if (t.playing) "Jeda" else "Putar", Modifier.size(22.dp), p.onAccent) }
                NextBtn(a, p, 34)
                Btn(Ic.Repeat, "Ulang", p.ink, 30, 18, a::repeat)
            }
        }
    }
}

// ---------- cairan ----------

/**
 * Efek cairan naik-turun mengikuti progres lagu dengan 2 lapisan ombak dan gelembung mengapung.
 * Geser mendatar di mana saja pada area cairan untuk seek.
 */
@Composable
private fun LiquidWave(t: Track, a: Actions, p: Pal) = Box(Modifier.fillMaxSize()) {
    val spin = rememberSpin(t.playing, 130f)
    val swell by animateFloatAsState(if (t.playing) 1f else .22f, spring(.45f, 150f), label = "cairan")
    var held by remember { mutableStateOf<Float?>(null) }
    val shownProgress by animateFloatAsState(held ?: t.progress, spring(.45f, 180f), label = "isi")
    val actions by rememberUpdatedState(a)

    Canvas(
        Modifier.fillMaxSize().pointerInput(Unit) {
            detectTapGestures { actions.seek((it.x / size.width).coerceIn(0f, 1f)) }
        }.pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragStart = { held = (it.x / size.width).coerceIn(0f, 1f) },
                onDragEnd = { held?.let { actions.seek(it) }; held = null },
                onDragCancel = { held = null },
            ) { change, _ -> held = (change.position.x / size.width).coerceIn(0f, 1f) }
        },
    ) {
        val phase = spin.floatValue * PI.toFloat() / 180f
        val topY = size.height * (0.86f - 0.68f * shownProgress.coerceIn(0f, 1f))

        fun liquidPath(shift: Float, ampDp: Float) = Path().apply {
            moveTo(0f, size.height)
            for (i in 0..40) {
                val u = i / 40f
                val x = u * size.width
                val y = topY + sin(u * 2.5f * PI.toFloat() + phase * 2f + shift) * ampDp.dp.toPx() * swell
                lineTo(x, y)
            }
            lineTo(size.width, size.height)
            close()
        }

        drawPath(liquidPath(2.4f, 8f), p.accent.copy(alpha = .32f))
        drawPath(liquidPath(0f, 6f), p.accent.copy(alpha = .68f))

        // gelembung lembut naik dari bawah
        repeat(8) { i ->
            val bx = size.width * ((i * 37 + 12) % 90 + 5) / 100f
            val rise = ((spin.floatValue / 360f + i * 0.13f) % 1f)
            val by = size.height - rise * (size.height - topY).coerceAtLeast(10f)
            if (by > topY + 6.dp.toPx()) {
                drawCircle(Color.White.copy(alpha = .38f * (1f - rise)), (2.5f + (i % 3) * 1.5f).dp.toPx(), Offset(bx, by))
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(14.dp), Arrangement.SpaceBetween) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Art(t.art, Modifier.size(48.dp), 14, a::openPlayerAccess)
            Titles(t, p, Modifier.weight(1f).padding(horizontal = 12.dp), 15)
            Line("${(shownProgress * 100).roundToInt()}%", 12, p.accent, bold = true)
        }
        Row(
            Modifier.align(Alignment.CenterHorizontally).clip(Round).background(p.strip.copy(alpha = .85f))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically,
        ) {
            Prev(a, p, 34)
            Play(t, a, p, 44)
            NextBtn(a, p, 34)
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Line(clock(t.position), 10, p.ink, bold = true)
            Line(clock(t.duration), 10, p.ink, bold = true)
        }
    }
}

// ---------- tali gitar ----------

/**
 * 6 senar elastis yang bergetar saat musik diputar.
 * Geser jari melintasi senar untuk memetik dengan pantulan pegas.
 */
@Composable
private fun GuitarStrings(t: Track, a: Actions, p: Pal) = Column(
    Modifier.fillMaxSize().padding(14.dp),
    Arrangement.SpaceBetween,
) {
    val spectrum = rememberSpectrum(t.playing)
    val spin = rememberSpin(t.playing, 220f)
    var pluckY by remember { mutableStateOf<Float?>(null) }
    var pluckX by remember { mutableFloatStateOf(.5f) }
    val pluckForce by animateFloatAsState(if (pluckY != null) 1f else 0f, spring(.25f, 320f), label = "petik")

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Art(t.art, Modifier.size(40.dp), 10, a::openPlayerAccess)
        Titles(t, p, Modifier.weight(1f).padding(horizontal = 10.dp), 14)
        if (!spectrum.granted) Line("Ketuk: suara", 9, p.accent, Modifier.clickable(onClick = spectrum.ask))
        else Btn(if (t.liked) Ic.HeartFull else Ic.Heart, "Suka", p.accent, 30, 18, a::like)
    }

    Canvas(
        Modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(14.dp)).background(p.strip)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pluckX = (down.position.x / size.width).coerceIn(0f, 1f)
                    pluckY = down.position.y
                    drag(down.id) {
                        it.consume()
                        pluckX = (it.position.x / size.width).coerceIn(0f, 1f)
                        pluckY = it.position.y
                    }
                    pluckY = null
                }
            },
    ) {
        val phase = spin.floatValue * PI.toFloat() / 180f
        val count = 6
        repeat(count) { i ->
            val yBase = size.height * (i + 1) / (count + 1)
            val level = spectrum.level[(i * 4 + 1).coerceIn(0, 31)]
            val fingerDist = pluckY?.let { abs(it - yBase) } ?: 999f
            val pulled = if (fingerDist < 22.dp.toPx()) ((pluckY ?: yBase) - yBase) * pluckForce else 0f
            val vibrate = sin(phase * (2.5f + i * .7f) + i) * (if (t.playing) (2f + level * 14f).dp.toPx() else 0f)
            val strokeW = (1.1f + (count - i) * .35f).dp.toPx()

            val stringPath = Path().apply {
                moveTo(10.dp.toPx(), yBase)
                quadraticTo(
                    size.width * pluckX,
                    yBase + pulled + vibrate,
                    size.width - 10.dp.toPx(),
                    yBase,
                )
            }
            val color = if (i / count.toFloat() <= t.progress) p.accent else p.ink.copy(alpha = .5f)
            drawPath(stringPath, color, style = Stroke(strokeW, cap = StrokeCap.Round))
        }
    }

    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Line(clock(t.position), 10, p.sub)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Prev(a, p, 34)
            Play(t, a, p, 42)
            NextBtn(a, p, 34)
        }
        Line(clock(t.duration), 10, p.sub)
    }
}

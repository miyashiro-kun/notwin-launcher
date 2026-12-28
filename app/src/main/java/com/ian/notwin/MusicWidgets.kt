package com.ian.notwin

import android.content.*
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.Rating
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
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
import kotlin.math.*

val MusicStyles = listOf(
    "Klasik", "Antrean bawah", "Sampul penuh", "Slider & info", "Strip album", "Panel antrean",
    "Seekbar gelombang", "Visualizer gelap", "Latar ambient", "Multi aksi", "Ringkas 3 tingkat", "Spektrum",
)

object MusicStyle {
    var selected by mutableIntStateOf(0)
    var followAccent by mutableStateOf(false)
    fun load(p: SharedPreferences) {
        selected = p.getInt("musicStyle", 0).coerceIn(MusicStyles.indices)
        followAccent = p.getBoolean("musicAccent", false)
    }
}

private class Next(val id: Long, val title: String, val sub: String, val art: ImageBitmap?)

private class Track(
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

/** Keadaan pemutar, dibaca ulang setiap setengah detik. */
@Composable
private fun rememberTrack(): Track {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(500); tick++ } }
    return remember(tick) {
        val mc = mediaController(ctx)
        val audio = ctx.getSystemService(AudioManager::class.java)
        val state = mc?.playbackState
        val playing = if (mc != null) state?.state == PlaybackState.STATE_PLAYING else audio.isMusicActive
        val duration = mc?.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val position = state?.let {
            val moved = if (playing) ((SystemClock.elapsedRealtime() - it.lastPositionUpdateTime) * it.playbackSpeed).toLong() else 0L
            (it.position + moved).coerceIn(0L, maxOf(duration, 0L))
        } ?: 0L
        val queue = mc?.queue.orEmpty()
        val at = queue.indexOfFirst { it.queueId == state?.activeQueueItemId }
        val next = if (at < 0) emptyList() else queue.drop(at + 1).take(2).map {
            val d = it.description
            Next(it.queueId, d.title?.toString().orEmpty(), d.subtitle?.toString().orEmpty(), d.iconBitmap?.asImageBitmap())
        }
        Track(
            mc,
            mc?.text(MediaMetadata.METADATA_KEY_TITLE)?.ifEmpty { null } ?: if (playing) "Musik diputar" else "Tidak ada musik",
            mc?.text(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(),
            mc?.text(MediaMetadata.METADATA_KEY_ALBUM).orEmpty(),
            mc?.art(), playing, position, duration, next,
            mc?.metadata?.getRating(MediaMetadata.METADATA_KEY_USER_RATING)?.hasHeart() == true,
            outputName(audio),
            audio.getStreamVolume(AudioManager.STREAM_MUSIC) / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1).toFloat(),
        )
    }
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
        return if (style == 7 || style == 11) Pal(lerp(Color.Black, a, .25f), lerp(Color.Black, a, .45f), Color.White, lerp(Color.White, a, .35f))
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
        else -> p(0xFFE3F1F0, 0xFFCFE4E3, 0xFF3F7375)
    }
}

@Composable
fun MusicPlayer(style: Int = MusicStyle.selected) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    MusicFace(style)
    // di bawah widget supaya tidak menutupi tombol pemutar
    PlayerListPill(Modifier.padding(top = 6.dp))
}

@Composable
private fun MusicFace(style: Int) {
    val track = rememberTrack()
    if (style == 0) { ClassicPlayer(track); return }
    val p = palette(style)
    val a = Actions(LocalContext.current, track)
    // dirancang pada 300 x 198 lalu diskalakan mengikuti lebar
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(300f / 198f)) {
        CompositionLocalProvider(LocalDensity provides Density(constraints.maxWidth / 300f, 1f)) {
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)).background(p.bg)) {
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
                    else -> Compact(track, a, p)
                }
            }
        }
    }
}

// ---------- potongan yang dipakai bersama ----------

@Composable
private fun Art(art: ImageBitmap?, modifier: Modifier, corner: Int = 10, onClick: () -> Unit = {}) {
    Box(modifier.clip(RoundedCornerShape(corner.dp)).clickable(onClick = onClick)) {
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
    WaveSeekBar(t.progress, t.playing && wavy, color, dot = true, onSeek = a::seek)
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
    val blur = remember(t.mc?.metadata?.description?.mediaId, t.title, t.art != null) {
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
            Box(Modifier.weight(1f)) { WaveSeekBar(t.progress, false, Color.White, dot = true, onSeek = a::seek) }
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
            WaveSeekBar(t.volume, false, p.accent, Modifier.width(72.dp), dot = true, onSeek = a::volume)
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
        WaveSeekBar(t.volume, false, p.accent, Modifier.width(64.dp), dot = true, onSeek = a::volume)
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
    Surface(Modifier.fillMaxSize(), color = PageBg) {
        LazyVerticalGrid(
            GridCells.Fixed(2), Modifier.safeDrawingPadding().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                fun follow(on: Boolean) { MusicStyle.followAccent = on; prefs.edit().putBoolean("musicAccent", on).apply() }
                Column {
                    TopBar(close)
                    PageTitle("Widget musik", "Ketuk gaya yang ingin dipakai")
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
            val blur = remember(t.title) {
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
    val prev: () -> Unit, val play: () -> Unit, val next: () -> Unit,
)

@Composable
fun rememberNowPlaying(): NowPlaying {
    val t = rememberTrack()
    val a = Actions(LocalContext.current, t)
    return NowPlaying(t.title, t.artist, t.art, t.playing, a::prev, a::play, a::next)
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

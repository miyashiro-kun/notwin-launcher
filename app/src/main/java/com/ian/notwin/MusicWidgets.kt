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
internal fun MusicFace(style: Int) {
    val track = rememberTrack()
    if (style == 0) { ClassicPlayer(track); return }
    val p = palette(style)
    val a = Actions(LocalContext.current, track)
    // dirancang pada 300 x 198 lalu diskalakan mengikuti lebar
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(300f / 198f)) {
        CompositionLocalProvider(LocalDensity provides Density(constraints.maxWidth / 300f, 1f)) {
            val shape = if (style == 16) MwTicketShape else RoundedCornerShape(24.dp)
            Box(Modifier.fillMaxSize().slab(shape, p.bg)) {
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
                    Row(Modifier.fillMaxWidth().slab(Big, Tile).clickable { show(!MusicStyle.enabled) }.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Tampilkan widget musik")
                            Text("Kalau mati, widget musik hilang dari start menu", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(MusicStyle.enabled, ::show)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth().slab(Big, Tile).clickable { follow(!MusicStyle.followAccent) }.padding(18.dp),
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
internal fun LayoutFace(variant: Int, modifier: Modifier) {
    val t = rememberTrack()
    val a = Actions(LocalContext.current, t)
    val ink = if (Theme.dark) Color(0xFFE9E6EF) else Color(0xFF1C1B20)
    val p = Pal(Tile, Picked, ink, Theme.accent)
    if (variant == 0) {
        Row(modifier.slab(Big, Tile).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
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
    Box(modifier.height(if (compact) 116.dp else 140.dp).slab(Big, Tile)) {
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
                        Modifier.size(if (compact) 32.dp else 50.dp, if (compact) 30.dp else 40.dp).slab(Round, if (filled) p.accent else if (compact) Picked else Color.Transparent)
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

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


// ---------- 10 gaya ----------

@Composable
internal fun QueueStrip(t: Track, a: Actions, p: Pal) = Column(Modifier.fillMaxSize()) {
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
internal fun FullArt(t: Track, a: Actions, p: Pal) = Row(Modifier.fillMaxSize().padding(14.dp)) {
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
internal fun SliderInfo(t: Track, a: Actions, p: Pal) =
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
internal fun AlbumStrip(t: Track, a: Actions, p: Pal) = Column(Modifier.fillMaxSize()) {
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
internal fun QueuePanel(t: Track, a: Actions, p: Pal) = Row(Modifier.fillMaxSize()) {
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
internal fun Wavy(t: Track, a: Actions, p: Pal) = Column(Modifier.fillMaxSize().padding(14.dp), Arrangement.SpaceBetween) {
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
internal fun Visualizer(t: Track, a: Actions, p: Pal) = Column(Modifier.fillMaxSize().padding(14.dp), Arrangement.SpaceBetween) {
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
internal fun Ambient(t: Track, a: Actions, p: Pal) = Box(Modifier.fillMaxSize()) {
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
internal fun MultiAction(t: Track, a: Actions, p: Pal) =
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
internal fun Compact(t: Track, a: Actions, p: Pal) = Column(Modifier.fillMaxSize()) {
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
internal fun ClassicPlayer(t: Track) {
    val a = Actions(LocalContext.current, t)
    Row(Modifier.fillMaxWidth().height(140.dp).slab(Soft, Tile).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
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
                    Modifier.size(44.dp, 36.dp).slab(Round, Purple).clickable(onClick = click), Alignment.Center,
                ) { Icon(painterResource(icon), null, Modifier.size(20.dp), OnAccent) }
                Control(R.drawable.ic_prev, a::prev)
                Control(if (t.playing) R.drawable.ic_pause else R.drawable.ic_play, a::play)
                Control(R.drawable.ic_next, a::next)
            }
        }
    }
}

/** Gaya "Spektrum": visualizer selebar widget. */
@Composable
internal fun SpectrumStyle(t: Track, a: Actions, p: Pal) = Column(Modifier.fillMaxSize().padding(14.dp), Arrangement.SpaceBetween) {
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

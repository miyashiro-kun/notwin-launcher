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


// ---------- potongan yang dipakai bersama ----------

@Composable
internal fun Art(art: ImageBitmap?, modifier: Modifier, corner: Int = 10, onClick: () -> Unit = {}) =
    Cover(art, modifier.clip(RoundedCornerShape(corner.dp)).clickable(onClick = onClick))

/** Sampul tanpa aksi ketuk, untuk widget yang mengatur gesturnya sendiri. */
@Composable
internal fun Cover(art: ImageBitmap?, modifier: Modifier) {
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
internal fun Line(text: String, size: Int, color: Color, modifier: Modifier = Modifier, bold: Boolean = false) =
    Text(text, modifier, color, size.sp, fontWeight = if (bold) FontWeight.SemiBold else null,
        lineHeight = (size + 4).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
internal fun Titles(t: Track, p: Pal, modifier: Modifier, size: Int = 15) = Column(modifier) {
    Line(t.title, size, p.ink, Modifier.basicMarquee(), bold = true)
    Line(t.artist.ifEmpty { "Artis tidak diketahui" }, size - 4, p.sub)
}

@Composable
internal fun Btn(painter: Painter, label: String, tint: Color, size: Int = 34, icon: Int = 20, onClick: () -> Unit) =
    Box(Modifier.size(size.dp).clip(Round).clickable(onClick = onClick), Alignment.Center) {
        Icon(painter, label, Modifier.size(icon.dp), tint)
    }

@Composable
internal fun Btn(vector: ImageVector, label: String, tint: Color, size: Int = 34, icon: Int = 20, onClick: () -> Unit) =
    Btn(rememberVectorPainter(vector), label, tint, size, icon, onClick)

@Composable
internal fun Prev(a: Actions, p: Pal, size: Int = 34) =
    Btn(painterResource(R.drawable.ic_prev), "Sebelumnya", p.ink, size, onClick = a::prev)

@Composable
internal fun NextBtn(a: Actions, p: Pal, size: Int = 34) =
    Btn(painterResource(R.drawable.ic_next), "Berikutnya", p.ink, size, onClick = a::next)

@Composable
internal fun playPainter(t: Track) = painterResource(if (t.playing) R.drawable.ic_pause else R.drawable.ic_play)

/** Tombol putar/jeda; [filled] memberi lingkaran berwarna aksen. */
@Composable
internal fun Play(t: Track, a: Actions, p: Pal, size: Int = 48, filled: Boolean = true) =
    Box(Modifier.size(size.dp).slab(Round, if (filled) p.accent else Color.Transparent).clickable(onClick = a::play), Alignment.Center) {
        Icon(playPainter(t), if (t.playing) "Jeda" else "Putar", Modifier.size((size / 2).dp), if (filled) p.onAccent else p.ink)
    }

@Composable
internal fun FiveControls(t: Track, a: Actions, p: Pal, modifier: Modifier = Modifier) =
    Row(modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Btn(Ic.Shuffle, "Acak", p.ink, onClick = a::shuffle)
        Prev(a, p)
        Play(t, a, p)
        NextBtn(a, p)
        Btn(Ic.Repeat, "Ulang", p.ink, onClick = a::repeat)
    }

internal fun clock(ms: Long) = "%d:%02d".format(ms / 60_000, ms / 1000 % 60)

@Composable
internal fun Seek(t: Track, a: Actions, p: Pal, wavy: Boolean = false, color: Color = p.accent) = Column(Modifier.fillMaxWidth()) {
    WaveSeekBar(t.progress, t.playing && wavy, color, onSeek = a::seek)
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), Arrangement.SpaceBetween) {
        Line(clock(t.position), 10, p.sub)
        Line(clock(t.duration), 10, p.sub)
    }
}

@Composable
internal fun OutputChip(t: Track, a: Actions, p: Pal, icon: ImageVector) =
    Row(
        Modifier.widthIn(max = 170.dp).slab(Round, p.strip).clickable(onClick = a::output).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(14.dp), p.ink)
        Line(t.output, 10, p.ink, Modifier.padding(start = 6.dp))
    }

internal fun nextText(t: Track) = t.next.firstOrNull()?.let { "Berikutnya: ${it.title}" } ?: "Antrean tidak tersedia"

// ---------- potongan untuk gaya bertema benda ----------

/** Sudut putaran yang hanya maju saat lagu diputar, jadi berhenti di posisi terakhir saat jeda. */
@Composable
internal fun rememberSpin(playing: Boolean, degreesPerSecond: Float): FloatState {
    val angle = remember { mutableFloatStateOf(0f) }
    val run = playing && isLive() && !PowerSaver.on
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
internal fun Scrubber(t: Track, a: Actions, modifier: Modifier, draw: DrawScope.(Float) -> Unit) {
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

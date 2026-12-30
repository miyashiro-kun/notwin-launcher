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


// ---------- lanskap suara ----------

internal const val Ridge = 7
internal const val Points = 48

internal class RidgeHistory {
    val rows = Array(Ridge) { FloatArray(Points) }
    var shiftedAt = 0L
}

/**
 * Visualizer berupa deretan punggung bukit: baris depan adalah suara saat ini, lalu menjauh ke belakang.
 * Sentuh untuk menaikkan bukit di bawah jari, geser atau ketuk untuk mencari posisi lagu.
 */
@Composable
internal fun Ridges(t: Track, a: Actions, p: Pal) = Box(Modifier.fillMaxSize()) {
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
internal fun CoverStack(t: Track, a: Actions, p: Pal) = Box(Modifier.fillMaxSize()) {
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
            Modifier.size(96.dp, 52.dp).slab(RoundedCornerShape(corner.coerceAtLeast(0.dp)), p.accent).clickable(onClick = a::play),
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
internal fun Jelly(t: Track, a: Actions, p: Pal) = Box(Modifier.fillMaxSize()) {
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
    Box(Modifier.offset(12.dp, 82.dp).size(if (side < 0) 46.dp else 36.dp).slab(Round, if (side < 0) p.accent else p.strip), Alignment.Center) {
        Btn(painterResource(R.drawable.ic_prev), "Sebelumnya", if (side < 0) p.onAccent else p.ink, onClick = a::prev)
    }
    Box(Modifier.offset(if (side > 0) 242.dp else 252.dp, 82.dp).size(if (side > 0) 46.dp else 36.dp).slab(Round, if (side > 0) p.accent else p.strip), Alignment.Center) {
        Btn(painterResource(R.drawable.ic_next), "Berikutnya", if (side > 0) p.onAccent else p.ink, onClick = a::next)
    }
    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Line(level?.let { "Volume ${(it * 100).roundToInt()}%" } ?: "Tarik: ganti lagu / volume", 9, p.sub)
        WaveSeekBar(t.progress, false, p.accent, onSeek = a::seek)
    }
}

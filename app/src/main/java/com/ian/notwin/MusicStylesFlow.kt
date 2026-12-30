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


// ---------- aurora ----------

/**
 * Tirai cahaya aurora berlapis dengan kurva Bezier yang meliuk mengikuti spektrum.
 * Geser atau ketuk langsung di area latar untuk seek.
 */
@Composable
internal fun Aurora(t: Track, a: Actions, p: Pal) = Box(Modifier.fillMaxSize()) {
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
internal fun SilkRibbon(t: Track, a: Actions, p: Pal) = Box(Modifier.fillMaxSize()) {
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
                    Modifier.size(pillW, 42.dp).slab(RoundedCornerShape(pillR), p.accent).clickable(onClick = a::play),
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
internal fun LiquidWave(t: Track, a: Actions, p: Pal) = Box(Modifier.fillMaxSize()) {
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
internal fun GuitarStrings(t: Track, a: Actions, p: Pal) = Column(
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
        Modifier.fillMaxWidth().height(84.dp).slab(RoundedCornerShape(14.dp), p.strip)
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

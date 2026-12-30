package com.ian.notwin

import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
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


// ---------- perahu ----------

/**
 * Tinggi air adalah volume dan posisi perahu adalah posisi lagu. Geser mendatar untuk seek,
 * geser tegak untuk volume. Ombak membesar saat lagu diputar.
 */
@Composable
internal fun Boat(t: Track, a: Actions, p: Pal) = Box(Modifier.fillMaxSize()) {
    val actions by rememberUpdatedState(a)
    val volume by rememberUpdatedState(t.volume)
    val spin = rememberSpin(t.playing, 110f)
    val swell by animateFloatAsState(if (t.playing) 1f else .2f, spring(.6f, 60f), label = "ombak")
    var seek by remember { mutableStateOf<Float?>(null) }
    var level by remember { mutableStateOf<Float?>(null) }
    val shownLevel by animateFloatAsState(level ?: t.volume, spring(.45f, 200f), label = "air")
    // posisi tujuan setelah seek ditahan sampai laporan pemutar stabil di sana. Sebagian pemutar
    // sempat melaporkan 0 atau posisi lama saat buffering, itu yang membuat perahu berkedip.
    var pending by remember { mutableStateOf<Float?>(null) }
    var since by remember { mutableLongStateOf(0L) }
    val now by rememberUpdatedState(t)
    fun held(f: Float) = f + if (now.playing && now.duration > 0) (SystemClock.elapsedRealtime() - since).toFloat() / now.duration else 0f
    LaunchedEffect(t.title) { if (SystemClock.elapsedRealtime() - since > 1000) pending = null }
    LaunchedEffect(pending, since) {
        val goal = pending ?: return@LaunchedEffect
        var stable = 0
        while (stable < 4 && SystemClock.elapsedRealtime() - since < 5000) {
            delay(250)
            val close = now.duration > 0 && abs(now.progress - held(goal)) * now.duration < 3000
            stable = if (close) stable + 1 else 0
        }
        pending = null
    }
    val target = (seek ?: pending?.let(::held) ?: t.progress).coerceIn(0f, 1f)
    // posisi tampil = tujuan + sisa jarak. Lompatan (ganti lagu, kembali ke 00:00) meluruhkan
    // sisa jarak dengan ease, tanpa terpotong pembaruan posisi tiap setengah detik.
    val latest by rememberUpdatedState(target)
    val dragging by rememberUpdatedState(seek != null)
    val gap = remember { Animatable(0f) }
    var base by remember { mutableFloatStateOf(target) }
    LaunchedEffect(Unit) {
        snapshotFlow { latest to dragging }.collect { (goal, drag) ->
            val shown = base + gap.value
            val jump = abs(goal - base) > .02f
            base = goal
            if (drag) gap.snapTo(0f)
            else if (jump) {
                gap.snapTo(shown - goal)
                launch { gap.animateTo(0f, tween(900, easing = FastOutSlowInEasing)) }
            }
        }
    }

    Canvas(
        Modifier.fillMaxSize().pointerInput(Unit) {
            var total = Offset.Zero
            var vertical: Boolean? = null
            var from = 0f
            fun at(x: Float) = ((x / size.width - .08f) / .84f).coerceIn(0f, 1f)
            detectDragGestures(
                onDragStart = { total = Offset.Zero; vertical = null; from = volume },
                onDragEnd = { seek?.let { actions.seek(it); since = SystemClock.elapsedRealtime(); pending = it }; seek = null; level = null },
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

        val x = size.width * (.08f + .84f * (base + gap.value).coerceIn(0f, 1f))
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
    Line(level?.let { "Volume ${(it * 100).roundToInt()}%" } ?: "${clock((seek ?: pending?.let(::held))?.coerceIn(0f, 1f)?.let { (it * t.duration).toLong() } ?: t.position)} / ${clock(t.duration)}",
        10, p.sub, Modifier.offset(14.dp, 58.dp))
    Row(
        Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp).slab(Round, p.strip).padding(horizontal = 8.dp, vertical = 3.dp),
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
internal fun Oscilloscope(t: Track, a: Actions, p: Pal) = Column(
    Modifier.fillMaxSize().padding(14.dp),
    Arrangement.SpaceBetween,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Art(t.art, Modifier.size(40.dp), 10, a::openPlayerAccess)
        Titles(t, p, Modifier.weight(1f).padding(horizontal = 10.dp), 14)
        Btn(if (t.liked) Ic.HeartFull else Ic.Heart, "Suka", p.accent, 30, 18, a::like)
    }

    Box(Modifier.fillMaxWidth().height(84.dp).slab(RoundedCornerShape(14.dp), p.strip)) {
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
internal fun LaserBeams(t: Track, a: Actions, p: Pal) = Box(Modifier.fillMaxSize()) {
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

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


// ---------- piringan hitam ----------

@Composable
internal fun Vinyl(t: Track, a: Actions, p: Pal) = Box(Modifier.fillMaxSize()) {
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
internal fun Cassette(t: Track, a: Actions, p: Pal) = Box(Modifier.fillMaxSize()) {
    val spin = rememberSpin(t.playing, 140f)
    val shell = lerp(p.accent, Color.Black, .6f)
    Box(Modifier.offset(14.dp, 10.dp).size(272.dp, 138.dp).slab(RoundedCornerShape(14.dp), shell))
    Row(
        Modifier.offset(28.dp, 18.dp).size(244.dp, 48.dp).slab(RoundedCornerShape(8.dp), p.strip).padding(6.dp),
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
            Modifier.weight(if (main) 1.6f else 1f).fillMaxHeight().slab(RoundedCornerShape(6.dp), if (main) p.accent else p.strip).clickable(onClick = click),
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
internal fun RetroRadio(t: Track, a: Actions, p: Pal) =
    Column(Modifier.fillMaxSize().padding(14.dp), Arrangement.SpaceBetween) {
        // skala tuner: jarum merah adalah posisi lagu, geser untuk mencari
        Box(Modifier.fillMaxWidth().height(66.dp).slab(RoundedCornerShape(12.dp), p.strip)) {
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
            Box(Modifier.size(88.dp).slab(Round, p.ink), Alignment.Center) {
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
internal fun VolumeKnob(t: Track, a: Actions, p: Pal) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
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
internal fun Orbit(t: Track, a: Actions, p: Pal) = Box(Modifier.fillMaxSize()) {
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

internal const val TearY = 136f / 198f

/** Kartu dengan dua takik setengah lingkaran di garis sobek. */
internal val MwTicketShape = GenericShape { size, _ ->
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
internal fun Ticket(t: Track, a: Actions, p: Pal) = Column(Modifier.fillMaxSize()) {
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

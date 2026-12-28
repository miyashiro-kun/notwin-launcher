package com.ian.notwin

import android.Manifest
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*

const val BarsMirror = 0
const val BarsBottom = 1
const val BarsRing = 2
const val BarsWave = 3

private const val Bands = 32

/** Satu penangkap keluaran audio dipakai bersama semua widget. */
private object Spectrum {
    val level = FloatArray(Bands)
    @Volatile var loudAt = 0L
    private var capture: Visualizer? = null
    private var users = 0

    fun acquire(): Boolean {
        users++
        if (capture != null) return true
        var made: Visualizer? = null
        return runCatching {
            val v = Visualizer(0).also { made = it }
            v.enabled = false
            v.captureSize = 1024.coerceIn(Visualizer.getCaptureSizeRange()[0], Visualizer.getCaptureSizeRange()[1])
            v.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                override fun onWaveFormDataCapture(v: Visualizer, data: ByteArray, rate: Int) {}
                override fun onFftDataCapture(v: Visualizer, data: ByteArray, rate: Int) = read(data)
            }, Visualizer.getMaxCaptureRate(), false, true)
            v.enabled = true
            capture = v
        }.onFailure { made?.release() }.isSuccess
    }

    fun release() {
        if (--users > 0) return
        users = 0
        capture?.let { runCatching { it.enabled = false; it.release() } }
        capture = null
    }

    /** FFT menjadi pita berjarak logaritmis: bass di kiri, treble di kanan. */
    private fun read(fft: ByteArray) {
        val bins = fft.size / 2 - 1
        if (bins < 2) return
        val top = bins * .6f
        var from = 1
        var peak = 0f
        for (i in 0 until Bands) {
            val to = max(from + 1, top.pow((i + 1f) / Bands).toInt()).coerceAtMost(bins)
            var m = 0f
            for (k in from until to) m = max(m, hypot(fft[2 * k].toFloat(), fft[2 * k + 1].toFloat()))
            peak = max(peak, m)
            level[i] = (ln(1f + m * (1f + i / 12f)) / ln(160f)).coerceIn(0f, 1f)
            from = to.coerceAtMost(bins - 1)
        }
        if (peak > 4f) loudAt = android.os.SystemClock.uptimeMillis()
    }
}

/** Level 32 pita yang sudah dihaluskan. Baca [frame] saat menggambar supaya ikut bergerak. */
class SpectrumState(val level: FloatArray, val frame: LongState, val granted: Boolean, val ask: () -> Unit)

@Composable
fun rememberSpectrum(playing: Boolean): SpectrumState {
    val ctx = LocalContext.current
    var granted by remember {
        mutableStateOf(ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val focused = LocalWindowInfo.current.isWindowFocused
    var real by remember { mutableStateOf(false) }
    DisposableEffect(granted, focused) {
        val use = granted && focused
        if (use) real = Spectrum.acquire()
        onDispose { if (use) Spectrum.release() }
    }

    val shown = remember { FloatArray(Bands) }
    val frame = remember { mutableLongStateOf(0L) }
    val isPlaying by rememberUpdatedState(playing)
    val live = isLive()
    LaunchedEffect(live) {
        if (!live) return@LaunchedEffect
        var last = 0L
        var gain = 0f
        var phase = 0f
        val held = FloatArray(Bands)
        var idle = false
        while (true) {
            // bar sudah diam: cukup diperiksa sesekali, tanpa meminta frame terus
            if (idle) {
                kotlinx.coroutines.delay(250)
                last = 0L
            }
            withFrameNanos { now ->
                val dt = if (last == 0L) .016f else ((now - last) / 1e9f).coerceAtMost(.05f)
                last = now
                val heard = real && android.os.SystemClock.uptimeMillis() - Spectrum.loudAt < 250
                val on = isPlaying || heard
                // naik sekitar 0,4 detik, turun sekitar 0,6 detik
                gain += ((if (on) 1f else 0f) - gain) * (1f - exp(-dt * if (on) 7f else 4.5f))
                if (on) phase += dt * 6f
                var moving = false
                for (i in 0 until Bands) {
                    // saat jeda nilai terakhir ditahan, lalu dikecilkan oleh gain
                    if (on) held[i] = if (real) Spectrum.level[i]
                    else abs(sin(phase + i * .7f) * cos(phase * .6f + i * .31f))
                    val target = held[i] * gain
                    val speed = if (target > shown[i]) 24f else 9f
                    val next = shown[i] + (target - shown[i]) * (1f - exp(-dt * speed))
                    if (abs(next - shown[i]) > .0005f) moving = true
                    shown[i] = next
                }
                if (moving) frame.longValue = now
                idle = !on && !moving
            }
        }
    }

    return SpectrumState(shown, frame, granted) { ask.launch(Manifest.permission.RECORD_AUDIO) }
}

/**
 * Visualizer mengikuti suara yang sedang keluar. Saat berhenti bar mengecil jadi titik,
 * saat mulai membesar lagi. Tanpa izin audio geraknya hanya simulasi.
 */
@Composable
fun AudioBars(playing: Boolean, color: Color, modifier: Modifier, style: Int = BarsMirror) {
    val spectrum = rememberSpectrum(playing)
    val shown = spectrum.level
    val granted = spectrum.granted
    Box(if (granted) modifier else modifier.clickable(onClick = spectrum.ask), Alignment.BottomCenter) {
        Canvas(Modifier.matchParentSize()) {
            spectrum.frame.longValue // dibaca supaya digambar ulang tiap bingkai
            val step = size.width / Bands
            val w = step * .55f
            when (style) {
                BarsRing -> {
                    val r = size.minDimension / 2
                    val inner = r * .72f
                    for (i in 0 until Bands * 2) {
                        val v = shown[if (i < Bands) i else Bands * 2 - 1 - i]
                        val a = i * PI.toFloat() / Bands - PI.toFloat() / 2
                        val d = Offset(cos(a), sin(a))
                        drawLine(color, center + d * inner, center + d * (inner + 1f + (r - inner - 4f) * v), 3.dp.toPx(), StrokeCap.Round)
                    }
                }
                BarsWave -> repeat(3) { layer ->
                    val path = Path()
                    path.moveTo(0f, size.height / 2)
                    for (i in 0 until Bands) {
                        val side = if (i % 2 == 0) -1f else 1f
                        val y = size.height / 2 + side * shown[i] * size.height * (.46f - layer * .12f)
                        val x = step * (i + .5f)
                        path.quadraticTo(x - step / 2, y, x + step / 2, size.height / 2)
                    }
                    drawPath(path, color.copy(alpha = 1f - layer * .32f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                }
                else -> for (i in 0 until Bands) {
                    val h = w + (size.height - w * 2) * shown[i]
                    val x = step * (i + .5f)
                    val y1 = if (style == BarsBottom) size.height - w / 2 else (size.height + h) / 2
                    drawLine(color, Offset(x, y1 - h), Offset(x, y1), w, StrokeCap.Round)
                }
            }
        }
        if (!granted && style != BarsRing) Text("Ketuk agar mengikuti suara", color = color, fontSize = 9.sp)
    }
}

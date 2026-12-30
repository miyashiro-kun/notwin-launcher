package com.ian.notwin

import android.os.SystemClock
import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Waktu start menu dibuka; 0 berarti tanpa animasi masuk. */
val LocalBorn = compositionLocalOf { 0L }

@Composable
fun MenuScene(content: @Composable () -> Unit) {
    val born = remember { SystemClock.uptimeMillis() }
    CompositionLocalProvider(LocalBorn provides born, content = content)
}

enum class From { Below, Left, Right, Pop }

/** Komponen masuk sendiri dengan pegas, berurutan menurut [order]. */
fun Modifier.rise(order: Int, from: From = From.Below): Modifier = composed {
    val born = LocalBorn.current
    // item yang baru muncul karena digulir tidak dianimasikan ulang
    val a = remember { Animatable(if (SystemClock.uptimeMillis() - born < 700) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (a.value < 1f) { if (!PowerSaver.on) delay(90L + order * 45L); a.animateTo(1f, spring(.55f, 320f)) }
    }
    graphicsLayer {
        val away = 1f - a.value
        alpha = (a.value * 2f).coerceIn(0f, 1f)
        when (from) {
            From.Below -> { translationY = away * 36f * density; scaleX = 1f - away * .12f; scaleY = scaleX }
            From.Left -> { translationX = -away * 56f * density; rotationZ = -away * 6f }
            From.Right -> { translationX = away * 56f * density; rotationZ = away * 6f }
            From.Pop -> { scaleX = .4f + .6f * a.value; scaleY = scaleX; rotationZ = -away * 25f }
        }
    }
}

/**
 * Pengganti Column untuk isi start menu: tiap kartu masuk bergiliran, dan tingginya
 * bertambah seiring kartu datang sehingga kartu luar ikut melar.
 */
@Composable
fun StaggerColumn(spacing: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val clock = remember { Animatable(0f) }
    LaunchedEffect(Unit) { clock.animateTo(1200f, tween(1200, easing = LinearEasing)) }
    Layout(content, modifier) { measurables, c ->
        val items = measurables.map { it.measure(c.copy(minHeight = 0)) }
        val gap = spacing.roundToPx()
        fun progress(i: Int) = ((clock.value - minOf(i, 12) * 55f) / 420f).coerceIn(0f, 1f)
        var y = 0f
        val tops = items.mapIndexed { i, item ->
            val top = y
            val g = FastOutSlowInEasing.transform(progress(i))
            if (item.height > 0) y += (item.height + if (i < items.lastIndex) gap else 0) * g
            top
        }
        layout(c.maxWidth, y.roundToInt().coerceAtLeast(c.minHeight)) {
            items.forEachIndexed { i, item ->
                item.placeWithLayer(0, tops[i].roundToInt()) {
                    val p = progress(i)
                    val back = p - 1f
                    val over = 1f + 2.7f * back * back * back + 1.7f * back * back
                    alpha = (p * 2.5f).coerceIn(0f, 1f)
                    scaleX = .86f + .14f * over
                    scaleY = scaleX
                    translationY = (1f - over) * 48.dpToPx(density)
                    transformOrigin = TransformOrigin(.5f, 0f)
                }
            }
        }
    }
}

private fun Int.dpToPx(density: Float) = this * density

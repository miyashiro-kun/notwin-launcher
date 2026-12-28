package com.ian.notwin

import android.content.SharedPreferences
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.*

val MenuAnimNames = listOf(
    "Pegas" to "Melenting keluar dari tombol Start",
    "Luncur" to "Naik dari bawah layar",
    "Jin lampu" to "Ditiup dari tombol, disedot saat ditutup",
    "Flip 3D" to "Terangkat seperti tutup kotak",
    "Pintu" to "Berayun dari engsel kiri",
    "Kipas" to "Berputar dari sudut tombol Start",
    "Lingkaran" to "Terbuka melingkar dari tombol Start",
    "Tirai" to "Membelah dari tengah",
    "Jatuh" to "Turun dari atas lalu memantul",
    "Jeli" to "Kenyal, melar dan mengerut",
    "Gelombang" to "Terisi dari bawah seperti air",
    "Kisi-kisi" to "Terbuka bilah demi bilah dari atas",
    "Pusaran" to "Berputar membesar dari tengah",
    "Zoom" to "Mendarat dari depan layar",
)

object MenuAnim {
    var selected by mutableIntStateOf(0)
    fun load(p: SharedPreferences) { selected = p.getInt("menuAnim", 0).coerceIn(MenuAnimNames.indices) }
}

private val Bounce = Easing { t ->
    val n = 7.5625f
    val d = 2.75f
    when {
        t < 1 / d -> n * t * t
        t < 2 / d -> (t - 1.5f / d).let { n * it * it + .75f }
        t < 2.5f / d -> (t - 2.25f / d).let { n * it * it + .9375f }
        else -> (t - 2.625f / d).let { n * it * it + .984375f }
    }
}

private fun enterSpec(style: Int): AnimationSpec<Float> = when (style) {
    0 -> spring(.6f, 320f)
    1 -> spring(.75f, 280f)
    3, 4 -> spring(.55f, 180f)
    5 -> spring(.58f, 220f)
    6, 7 -> tween(520, easing = FastOutSlowInEasing)
    8 -> tween(750, easing = Bounce)
    9 -> tween(700, easing = LinearOutSlowInEasing)
    10 -> tween(650, easing = FastOutSlowInEasing)
    11 -> tween(600, easing = LinearOutSlowInEasing)
    12 -> spring(.7f, 200f)
    13 -> spring(.7f, 260f)
    else -> tween(460, easing = FastOutSlowInEasing)
}

private fun exitSpec(style: Int): AnimationSpec<Float> = tween(
    when (style) { 2, 6, 7 -> 340; 9, 10, 11 -> 380; else -> 280 },
    // ancang-ancang sedikit sebelum pergi
    easing = if (style == 0 || style == 5 || style == 8) CubicBezierEasing(.36f, -.4f, .66f, 0f) else FastOutLinearInEasing,
)

/** Lingkaran dari kiri bawah, atau celah yang melebar dari tengah. */
private class Reveal(val t: Float, val circle: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val p = t.coerceIn(0f, 1f)
        return if (circle) {
            val r = hypot(size.width, size.height) * p
            Outline.Rounded(RoundRect(Rect(-r, size.height - r, r, size.height + r), CornerRadius(r)))
        } else {
            val half = size.width / 2
            Outline.Rounded(RoundRect(Rect(half * (1 - p), 0f, half * (1 + p), size.height), CornerRadius((1 - p) * 120f)))
        }
    }
}

/** Permukaan air yang naik dari bawah; riaknya hilang saat penuh atau kosong. */
private class Wave(val t: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val p = t.coerceIn(0f, 1f)
        val amp = sin(p * PI.toFloat()) * 28f * density.density
        val level = size.height * (1f - p)
        fun y(i: Int) = level + amp * sin(i / 32f * 3f * PI.toFloat() + p * 7f)
        return Outline.Generic(Path().apply {
            moveTo(0f, y(0))
            for (i in 1..32) lineTo(size.width * i / 32f, y(i))
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        })
    }
}

/** Bilah mendatar yang melebar ke bawah, bergiliran dari atas. */
private class Blinds(val t: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val p = t.coerceIn(0f, 1f)
        val h = size.height / 7
        return Outline.Generic(Path().apply {
            repeat(7) { i ->
                val q = (p * 1.6f - i * .1f).coerceIn(0f, 1f)
                // lebih 1 px saat penuh supaya tidak ada garis di sambungan bilah
                if (q > 0f) addRect(Rect(0f, h * i, size.width, h * (i + q) + if (q == 1f) 1f else 0f))
            }
        })
    }
}

/** [t] 0 = tersembunyi, 1 = terbuka penuh. Pegas boleh melewati 1. */
private fun GraphicsLayerScope.menuTransform(style: Int, t: Float) {
    val fade = (t * 3f).coerceIn(0f, 1f)
    val away = 1f - t
    alpha = fade
    when (style) {
        0 -> {
            transformOrigin = TransformOrigin(0f, 1f)
            scaleX = .3f + .7f * t; scaleY = .3f + .7f * t
            translationY = away * size.height * .25f
        }
        1 -> { alpha = 1f; translationY = away * (size.height + 100.dp.toPx()) }
        2 -> {
            transformOrigin = TransformOrigin(.08f, 1f)
            val p = t.coerceIn(0f, 1f)
            scaleX = .08f + .92f * p * p * p
            scaleY = 1f - (1f - p) * (1f - p)
            translationY = (1f - p) * 60.dp.toPx()
        }
        3 -> {
            transformOrigin = TransformOrigin(.5f, 1f)
            cameraDistance = 16f * density
            rotationX = -90f * away
        }
        4 -> {
            transformOrigin = TransformOrigin(0f, .5f)
            cameraDistance = 20f * density
            rotationY = -90f * away
        }
        5 -> {
            transformOrigin = TransformOrigin(0f, 1f)
            rotationZ = -70f * away
            scaleX = .6f + .4f * t; scaleY = .6f + .4f * t
        }
        6 -> { alpha = if (t > 0f) 1f else 0f; shape = Reveal(t, true); clip = true }
        7 -> { shape = Reveal(t, false); clip = true; scaleY = .92f + .08f * t }
        8 -> { alpha = fade; translationY = -away * (size.height + 200.dp.toPx()) }
        9 -> {
            transformOrigin = TransformOrigin(.5f, 1f)
            val p = t.coerceIn(0f, 1f)
            val wobble = sin(p * 3f * PI.toFloat()) * (1f - p) * .28f
            scaleX = .4f + .6f * t + wobble
            scaleY = .4f + .6f * t - wobble
        }
        10 -> { alpha = if (t > 0f) 1f else 0f; shape = Wave(t); clip = true }
        11 -> { alpha = if (t > 0f) 1f else 0f; shape = Blinds(t); clip = true }
        12 -> {
            rotationZ = -180f * away
            scaleX = t.coerceAtLeast(0f); scaleY = scaleX
        }
        else -> {
            alpha = t.coerceIn(0f, 1f)
            scaleX = 1f + .3f * away; scaleY = scaleX
        }
    }
}

/** Menjalankan animasi masuk dan keluar, isi dibuang setelah animasi keluar selesai. */
@Composable
fun MenuAnimator(open: Boolean, style: Int, onSettled: (Boolean) -> Unit = {}, content: @Composable () -> Unit) {
    val progress = remember { Animatable(0f) }
    var present by remember { mutableStateOf(false) }
    val settled by rememberUpdatedState(onSettled)
    LaunchedEffect(open) {
        settled(false)
        if (open) {
            present = true
            progress.animateTo(1f, enterSpec(style))
            settled(true)
        } else {
            progress.animateTo(0f, exitSpec(style))
            present = false
        }
    }
    if (open || present) Box(Modifier.graphicsLayer { menuTransform(style, progress.value) }) { content() }
}

/** Ikon muncul berurutan, hanya sesaat setelah drawer tampil (bukan saat digulir). */
fun Modifier.popIn(index: Int, born: Long): Modifier = composed {
    val a = remember { Animatable(if (SystemClock.uptimeMillis() - born < 500) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (a.value < 1f) {
            delay(60L + minOf(index, 23) * 18L)
            a.animateTo(1f, spring(.55f, 420f))
        }
    }
    graphicsLayer {
        alpha = a.value.coerceIn(0f, 1f)
        scaleX = .5f + .5f * a.value; scaleY = .5f + .5f * a.value
        translationY = (1f - a.value) * 24.dp.toPx()
    }
}

@Composable
fun MenuAnimScreen(prefs: SharedPreferences, close: () -> Unit) {
    BackHandler(onBack = close)
    var replay by remember { mutableIntStateOf(0) }
    var shown by remember { mutableStateOf(false) }
    // pratinjau menutup dulu lalu membuka, supaya animasi keluar juga terlihat
    LaunchedEffect(replay) {
        if (shown) { shown = false; delay(550) }
        shown = true
    }
    Surface(Modifier.fillMaxSize(), color = PageBg) {
        Column(Modifier.safeDrawingPadding().padding(horizontal = 16.dp)) {
            TopBar(close)
            PageTitle("Animasi start menu", "Ketuk untuk mencoba dan memakai")
            Box(Modifier.fillMaxWidth().height(220.dp).padding(vertical = 8.dp).clip(Big).background(Picked)
                .clickable { replay++ }.padding(16.dp), Alignment.BottomStart) {
                MenuAnimator(shown, MenuAnim.selected) {
                    Column(Modifier.width(180.dp).height(170.dp).clip(Big).background(Tile).padding(16.dp),
                        Arrangement.spacedBy(14.dp)) {
                        repeat(3) {
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                                repeat(4) { Box(Modifier.size(28.dp).clip(Round).background(Purple)) }
                            }
                        }
                    }
                }
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(MenuAnimNames.size) { i ->
                    val on = MenuAnim.selected == i
                    ListItem(
                        headlineContent = { Text(MenuAnimNames[i].first) },
                        supportingContent = { Text(MenuAnimNames[i].second) },
                        trailingContent = { if (on) Icon(Ic.Done, "Dipilih", Modifier.size(20.dp), Purple) },
                        colors = ListItemDefaults.colors(containerColor = if (on) Picked else Tile),
                        modifier = Modifier.clip(Big).clickable {
                            MenuAnim.selected = i
                            prefs.edit().putInt("menuAnim", i).apply()
                            replay++
                        },
                    )
                }
            }
        }
    }
}

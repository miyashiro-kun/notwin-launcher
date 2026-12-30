package com.ian.notwin

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

/** Warna pastel dasar tema Clay. */
fun clayTint(accent: Float) = lerp(if (Theme.dark) Color(0xFF24212D) else Color.White, Theme.accent, accent)

// Tema Neo Brutalism: warna rata, garis tepi tebal, bayangan keras, sudut tegas.

/** Warna garis, bayangan, dan teks. */
val NeoInk get() = if (Theme.dark) Color(0xFFF4EFE3) else Color(0xFF111111)
/** Kertas dasar halaman. */
val NeoPaper get() = if (Theme.dark) Color(0xFF17161A) else Color(0xFFFFF6E3)

/** Sudut dibuat tegas di tema Neo; lingkaran, pil, dan bentuk khusus dibiarkan. */
fun neoShape(shape: Shape): Shape =
    if (shape !is RoundedCornerShape || shape == Round) shape
    else if (Theme.neo) RoundedCornerShape(8.dp)
    else if (Theme.clay) RoundedCornerShape(26.dp)
    else shape

/** true untuk tema yang tiap elemennya berdiri sebagai balok sendiri. */
val chunky get() = Theme.neo || Theme.clay

/** Pengganti clip + background; di tema Neo ditambah garis tebal dan bayangan keras. */
fun Modifier.slab(shape: Shape, color: Color): Modifier {
    if (Theme.clay) return clay(neoShape(shape), color)
    if (!Theme.neo) return clip(shape).background(color)
    val cut = neoShape(shape)
    val ink = NeoInk
    // elemen kecil (titik, garis progres) dibiarkan polos supaya tidak jadi gumpalan hitam
    val least = 28.dp
    return drawBehind {
        if (size.minDimension >= least.toPx()) translate(3.dp.toPx(), 3.dp.toPx()) {
            drawOutline(cut.createOutline(size, layoutDirection, this), ink)
        }
    }.clip(cut).background(color).drawWithContent {
        drawContent()
        // separuh garis terpotong clip, jadi tebal tampak 2.5dp
        if (size.minDimension >= least.toPx())
            drawOutline(cut.createOutline(size, layoutDirection, this), ink, style = Stroke(5.dp.toPx()))
    }
}

/** Tema Clay: permukaan empuk dengan bayangan lembut, kilau di kiri atas, dan teduh di kanan bawah. */
private fun Modifier.clay(cut: Shape, color: Color): Modifier {
    val dark = Theme.dark
    val least = 24.dp
    return drawBehind {
        if (size.minDimension < least.toPx()) return@drawBehind
        val outline = cut.createOutline(size, layoutDirection, this)
        // beberapa lapis tipis sebagai pengganti blur
        for (i in 1..4) translate(i * .8.dp.toPx(), i * 1.4.dp.toPx()) {
            drawOutline(outline, Color.Black.copy(alpha = if (dark) .1f else .05f))
        }
    }.clip(cut).background(color).drawWithContent {
        drawContent()
        if (size.minDimension < least.toPx()) return@drawWithContent
        val outline = cut.createOutline(size, layoutDirection, this)
        val light = Color.White.copy(alpha = if (dark) .07f else .3f)
        val shade = lerp(color, Color.Black, .5f).copy(alpha = .1f)
        for (width in listOf(4, 8)) {
            translate(2.5.dp.toPx(), 2.5.dp.toPx()) { drawOutline(outline, light, style = Stroke(width.dp.toPx())) }
            translate(-2.5.dp.toPx(), -2.5.dp.toPx()) { drawOutline(outline, shade, style = Stroke(width.dp.toPx())) }
        }
    }
}

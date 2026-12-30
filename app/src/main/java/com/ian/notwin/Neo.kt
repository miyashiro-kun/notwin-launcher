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
import androidx.compose.ui.unit.dp

// Tema Neo Brutalism: warna rata, garis tepi tebal, bayangan keras, sudut tegas.

/** Warna garis, bayangan, dan teks. */
val NeoInk get() = if (Theme.dark) Color(0xFFF4EFE3) else Color(0xFF111111)
/** Kertas dasar halaman. */
val NeoPaper get() = if (Theme.dark) Color(0xFF17161A) else Color(0xFFFFF6E3)

/** Sudut dibuat tegas di tema Neo; lingkaran, pil, dan bentuk khusus dibiarkan. */
fun neoShape(shape: Shape): Shape =
    if (Theme.neo && shape is RoundedCornerShape && shape != Round) RoundedCornerShape(8.dp) else shape

/** Pengganti clip + background; di tema Neo ditambah garis tebal dan bayangan keras. */
fun Modifier.slab(shape: Shape, color: Color): Modifier {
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

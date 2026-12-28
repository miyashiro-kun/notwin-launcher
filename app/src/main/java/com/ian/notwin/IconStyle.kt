package com.ian.notwin

import android.content.Context
import android.content.SharedPreferences
import android.graphics.*
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import android.os.Build
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.graphics.Color as UiColor

val ShapeNames = listOf("Sistem", "Bulat", "Squircle", "Kotak", "Tetesan")

object IconStyle {
    var enabled by mutableStateOf(false)
    var shape by mutableIntStateOf(0)
    var tinted by mutableStateOf(false)
    /** Berubah setiap kali tampilan ikon harus digambar ulang. */
    val key get() = IconPack.selected + "|" + if (!enabled) "off" else "$shape-$tinted-${if (tinted) "${Theme.accent.toArgb()}-${Theme.dark}" else ""}"
    fun load(p: SharedPreferences) {
        IconPack.selected = p.getString("iconPack", "")!!
        enabled = p.getBoolean("adaptive", false)
        shape = p.getInt("iconShape", 0)
        tinted = p.getBoolean("iconTint", false)
    }
}

/** Ikon sudah dipotong sesuai bentuk; kalau adaptive mati, tetap bulat seperti semula. */
fun Modifier.appIcon() = if (IconStyle.enabled || IconPack.selected.isNotEmpty()) this else clip(Round)

private fun mask(size: Float, shape: Int = IconStyle.shape): Path? {
    val all = RectF(0f, 0f, size, size)
    return when (shape) {
        1 -> Path().apply { addOval(all, Path.Direction.CW) }
        2 -> Path().apply {
            val m = size / 2
            moveTo(m, 0f)
            cubicTo(size * .9f, 0f, size, size * .1f, size, m)
            cubicTo(size, size * .9f, size * .9f, size, m, size)
            cubicTo(size * .1f, size, 0f, size * .9f, 0f, m)
            cubicTo(0f, size * .1f, size * .1f, 0f, m, 0f)
            close()
        }
        3 -> Path().apply { addRoundRect(all, size * .22f, size * .22f, Path.Direction.CW) }
        4 -> Path().apply {
            val r = size / 2
            val s = size * .12f
            addRoundRect(all, floatArrayOf(r, r, r, r, s, s, r, r), Path.Direction.CW)
        }
        else -> null
    }
}

/** Garis bentuk ikon untuk pratinjau; "Sistem" memakai mask bawaan perangkat. */
fun iconShapePath(size: Int, shape: Int): Path = mask(size.toFloat(), shape)
    ?: AdaptiveIconDrawable(ColorDrawable(Color.WHITE), ColorDrawable(Color.WHITE))
        .apply { setBounds(0, 0, size, size) }.iconMask

fun Drawable.styledIcon(c: Context, size: Int = 144): Bitmap {
    if (!IconStyle.enabled) return toBitmap(size, size)
    var icon = this as? AdaptiveIconDrawable
        ?: AdaptiveIconDrawable(ColorDrawable(Color.WHITE), InsetDrawable(this, .22f))
    if (IconStyle.tinted && Build.VERSION.SDK_INT >= 33) {
        icon.monochrome?.mutate()?.let { mono ->
            val a = Theme.accent
            val bg = if (Theme.dark) lerp(UiColor.Black, a, .4f) else lerp(UiColor.White, a, .25f)
            val fg = if (Theme.dark) lerp(UiColor.White, a, .2f) else lerp(a, UiColor.Black, .4f)
            mono.setTint(fg.toArgb())
            icon = AdaptiveIconDrawable(ColorDrawable(bg.toArgb()), mono)
        }
    }
    // lapisan adaptive icon 108dp, bagian yang terlihat 72dp
    val layers = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(layers)
    listOfNotNull(icon.background, icon.foreground).forEach {
        it.setBounds(-size / 4, -size / 4, size + size / 4, size + size / 4)
        it.draw(canvas)
    }
    icon.setBounds(0, 0, size, size)
    val path = mask(size.toFloat()) ?: icon.iconMask
    val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    Canvas(out).drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = BitmapShader(layers, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    })
    return out
}

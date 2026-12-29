package com.ian.notwin

import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/** Warna kaca: gelap bercampur aksen, tembus pandang. */
// kaca terang dibuat sedikit lebih pekat supaya teks gelap tetap terbaca di wallpaper apa pun
fun glassTint(accent: Float, alpha: Float) = lerp(if (Theme.dark) Color(0xFF15131C) else Color.White, Theme.accent, accent)
    .copy(alpha = if (Theme.dark) alpha else (alpha + .12f).coerceAtMost(.95f))

private fun deep(c: Color) = if (Theme.dark) lerp(c, Color.Black, .55f) else lerp(c, Color.White, .68f)
fun gradientBrush() = Brush.linearGradient(listOf(deep(Theme.accent), deep(Theme.accent2)))
/** Warna tengah gradient, untuk permukaan yang harus polos. */
fun gradientMid() = deep(lerp(Theme.accent, Theme.accent2, .5f))
/** Latar gradient di tema Gradient, warna polos di tema lain. */
fun Modifier.themeBg(color: Color) = if (Theme.gradient) background(gradientBrush()) else background(color)

// halaman penuh dibuat lebih pekat supaya teks tetap terbaca
val PageBg get() = if (Theme.gradient) gradientMid() else if (Theme.glass) glassTint(.1f, .86f) else if (Theme.dark) lerp(Color(0xFF121117), Theme.accent, .06f) else lerp(Color.White, Theme.accent, .06f)
val Tile get() = if (Theme.gradient) lerp(gradientMid(), Color.White, if (Theme.dark) .1f else .5f) else if (Theme.glass) glassTint(.22f, .5f) else if (Theme.dark) lerp(Color(0xFF201E27), Theme.accent, .1f) else Color.White
val Picked get() = lerp(Tile, Theme.accent, .18f)
val Big = RoundedCornerShape(24.dp)
/** Jarak antar permukaan: tepi layar, start menu, taskbar, dan antar kartu. */
val Gap = 10.dp

/**
 * Tepi kaca dengan refraksi tiruan: bevel tebal yang menangkap cahaya, sedikit pecahan warna (dispersi),
 * dan garis tepi tajam. Wallpaper di balik jendela tidak bisa dibaca, jadi pikselnya tidak benar-benar dibelokkan.
 */
fun Modifier.glassEdge(shape: Shape) = if (!Theme.glass) this else drawWithCache {
    val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
    fun light(a: Float) = Brush.linearGradient(
        0f to Color.White.copy(alpha = a), .3f to Color.White.copy(alpha = a * .15f),
        .7f to Color.White.copy(alpha = a * .1f), 1f to Color.White.copy(alpha = a * .7f),
        start = Offset.Zero, end = Offset(size.width, size.height),
    )
    val boost = if (Theme.dark) 1f else 1.8f
    val bevel = listOf(28.dp to .05f, 16.dp to .08f, 8.dp to .12f, 2.5.dp to .6f)
        .map { (w, a) -> light((a * boost).coerceAtMost(1f)) to Stroke(w.toPx()) }
    val shift = 2.dp.toPx()
    val fringe = Stroke(3.dp.toPx())
    onDrawWithContent {
        drawContent()
        clipPath(path) {
            translate(shift, shift) { drawPath(path, Color(0xFF4FE3FF).copy(alpha = .22f), style = fringe) }
            translate(-shift, -shift) { drawPath(path, Color(0xFFFF5FA8).copy(alpha = .22f), style = fringe) }
            bevel.forEach { (brush, stroke) -> drawPath(path, brush, style = stroke) }
        }
    }
}

@Composable
fun RoundAction(icon: ImageVector, label: String, onClick: () -> Unit) =
    Box(Modifier.size(44.dp).clip(Round).clickable(onClick = onClick), Alignment.Center) {
        Icon(icon, label, Modifier.size(22.dp), MaterialTheme.colorScheme.onSurface)
    }

/** true saat halaman tampil sebagai panel kanan pengaturan: tanpa tombol kembali sendiri. */
val LocalEmbedded = compositionLocalOf { false }

@Composable
fun TopBar(close: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    val embedded = LocalEmbedded.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (!embedded) RoundAction(Ic.Back, "Kembali", close)
        Spacer(Modifier.weight(1f))
        actions()
    }
}

/** Dialog layar penuh, kecuali di panel pengaturan yang isinya langsung ditanam. */
@Composable
fun FullDialog(close: () -> Unit, content: @Composable () -> Unit) {
    if (LocalEmbedded.current) content()
    else androidx.compose.ui.window.Dialog(close, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) { content() }
}

/** Kerangka halaman yang sama untuk semua sub-menu pengaturan. */
@Composable
fun PageTitle(title: String, note: String) = Column(Modifier.padding(start = 8.dp, top = 8.dp, bottom = 8.dp)) {
    Text(title, style = MaterialTheme.typography.headlineLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
    Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun PickCard(name: String, on: Boolean, modifier: Modifier, pick: () -> Unit, preview: @Composable () -> Unit) {
    val border by androidx.compose.animation.animateColorAsState(if (on) Theme.accent else Color.Transparent, label = "pilih")
    Column(
        modifier.clip(Big).background(if (on) Picked else Tile).border(2.dp, border, Big).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f), Alignment.Center) {
            preview()
            Box(Modifier.matchParentSize().clickable(onClick = pick))
        }
        Row(Modifier.padding(top = 10.dp).height(20.dp), verticalAlignment = Alignment.CenterVertically) {
            if (on) Icon(Ic.Done, "Dipilih", Modifier.padding(end = 6.dp).size(18.dp), Theme.accent)
            Text(name, style = MaterialTheme.typography.titleSmall)
        }
    }
}

/** Skema warna Material 3 lengkap yang diturunkan dari warna aksen. */
fun appColors(): ColorScheme {
    val on = if (Theme.dark) Color(0xFFE9E6EF) else Color(0xFF1C1B20)
    return (if (Theme.dark) darkColorScheme() else lightColorScheme()).copy(
        primary = Theme.accent, onPrimary = OnAccent,
        primaryContainer = lerp(Tile, Theme.accent, .24f), onPrimaryContainer = on,
        secondaryContainer = Picked, onSecondaryContainer = on,
        background = PageBg, onBackground = on, surface = PageBg, onSurface = on,
        surfaceVariant = Picked, onSurfaceVariant = on.copy(alpha = .7f),
        surfaceContainerLow = Tile,
        // menu dan dialog mengambang butuh latar lebih pekat
        surfaceContainer = if (Theme.glass) glassTint(.18f, .9f) else Tile,
        surfaceContainerHigh = if (Theme.glass) glassTint(.28f, .94f) else Picked, surfaceContainerHighest = Picked,
    )
}

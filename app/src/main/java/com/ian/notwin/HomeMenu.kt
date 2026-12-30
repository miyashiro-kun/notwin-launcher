package com.ian.notwin

import android.content.Intent
import android.content.SharedPreferences
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Tujuan yang bisa dibuka dari menu layar utama. */
class HomeMenuActions(
    val settings: () -> Unit, val theme: () -> Unit, val wallpaper: () -> Unit, val layouts: () -> Unit,
    val animations: () -> Unit, val startIcon: () -> Unit, val weather: () -> Unit, val clock: () -> Unit,
    val music: () -> Unit, val shortcut: () -> Unit,
)

/**
 * Context menu Material 3 di titik sentuh [at] (koordinat induknya), null berarti tertutup.
 * Menu membuka ke kanan bawah, dan berbalik arah kalau mepet tepi layar.
 */
@Composable
fun HomeMenu(at: Offset?, prefs: SharedPreferences, actions: HomeMenuActions, move: (Offset) -> Unit, dismiss: () -> Unit) {
    val visible = remember { MutableTransitionState(false) }
    visible.targetState = at != null
    // posisi terakhir disimpan supaya animasi tutup tetap di tempatnya
    val last = remember { arrayOf(Offset.Zero) }
    if (at != null) last[0] = at
    if (!visible.currentState && !visible.targetState) return
    val anchor = last[0]

    val transition = rememberTransition(visible, label = "homeMenu")
    val progress by transition.animateFloat(
        { if (targetState) spring(.7f, 500f) else tween(140) }, label = "progress",
    ) { if (it) 1f else 0f }
    val close by rememberUpdatedState(dismiss)
    val moveTo by rememberUpdatedState(move)

    BackHandler(at != null, dismiss)
    if (at != null) Box(Modifier.fillMaxSize().pointerInput(Unit) {
        detectTapGestures(onTap = { close() }, onLongPress = { moveTo(it) })
    })
    Layout({ MenuSurface(anchor, prefs, actions, dismiss) }, Modifier.fillMaxSize()) { measurables, c ->
        val margin = 8.dp.roundToPx()
        val menu = measurables[0].measure(
            Constraints(maxWidth = (c.maxWidth - margin * 2).coerceAtLeast(0), maxHeight = (c.maxHeight - margin * 2).coerceAtLeast(0)),
        )
        fun place(touch: Float, size: Int, room: Int): Int {
            val start = if (touch + size + margin <= room) touch else touch - size
            return start.roundToInt().coerceIn(margin, (room - size - margin).coerceAtLeast(margin))
        }
        val x = place(anchor.x, menu.width, c.maxWidth)
        val y = place(anchor.y, menu.height, c.maxHeight)
        layout(c.maxWidth, c.maxHeight) {
            menu.placeWithLayer(x, y) {
                // membesar dari titik sentuh
                transformOrigin = TransformOrigin(
                    ((anchor.x - x) / menu.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                    ((anchor.y - y) / menu.height.coerceAtLeast(1)).coerceIn(0f, 1f),
                )
                scaleX = .6f + .4f * progress
                scaleY = scaleX
                alpha = (progress * 1.5f).coerceIn(0f, 1f)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MenuSurface(anchor: Offset, prefs: SharedPreferences, actions: HomeMenuActions, dismiss: () -> Unit) {
    val ctx = LocalContext.current
    val colors = MaterialTheme.colorScheme
    // 0 utama, 1 wallpaper, 2 widget
    var page by remember(anchor) { mutableIntStateOf(0) }
    val isDefault = remember(anchor) {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        ctx.packageManager.resolveActivity(home, 0)?.activityInfo?.packageName == ctx.packageName
    }
    fun go(action: () -> Unit) { dismiss(); action() }
    fun system(intent: Intent) = go {
        if (runCatching { ctx.startActivity(intent) }.isFailure)
            Toast.makeText(ctx, tr("Tidak bisa dibuka"), Toast.LENGTH_SHORT).show()
    }

    Surface(
        shape = RoundedCornerShape(28.dp), color = colors.surfaceContainer, contentColor = colors.onSurface,
        tonalElevation = 3.dp, shadowElevation = 8.dp,
    ) {
        Column(Modifier.width(264.dp).animateContentSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
            BackHandler(page != 0) { page = 0 }
            when (page) {
                1 -> {
                    Header("Wallpaper") { page = 0 }
                    Item("Pilih dari galeri", Ic.Image) { go(actions.wallpaper) }
                    Item("Wallpaper sistem & live", Ic.Drop) {
                        system(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Pilih wallpaper"))
                    }
                }
                2 -> {
                    Header("Widget") { page = 0 }
                    fun place(kind: String, w: Int, h: Int) = go {
                        val spot = if (HomeStore.locked) null else HomeStore.spot(kind, "", w, h)
                        if (spot != null) HomeStore.add(spot)
                        else Toast.makeText(ctx, tr(if (HomeStore.locked) "Tata letak dikunci" else "Layar utama penuh"), Toast.LENGTH_SHORT).show()
                    }
                    Item("Tambah jam", Ic.Clock) { place("clock", 2, 2) }
                    Item("Tambah cuaca", Ic.Cloud) { place("weather", 3, 2) }
                    Item("Tambah musik", Ic.Music) { place("music", 5, 2) }
                    Item("Tambah widget aplikasi", Ic.Widgets) { go { SystemWidgets.picking = true } }
                    Item("Atur layar utama", Ic.Grid) { go { HomeStore.editor = true } }
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    Item("Cuaca", Ic.Cloud, WeatherStyles[WeatherStyle.selected]) { go(actions.weather) }
                    Item("Jam", Ic.Clock, ClockStyles[ClockStyle.selected]) { go(actions.clock) }
                    Item("Musik", Ic.Music, MusicStyles[MusicStyle.selected]) { go(actions.music) }
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    Item("Tombol shortcut", Ic.Bolt) { go(actions.shortcut) }
                }
                else -> {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                        Quick("Wallpaper", Ic.Image, Modifier.weight(1f)) { page = 1 }
                        Quick("Widget", Ic.Widgets, Modifier.weight(1f)) { page = 2 }
                        Quick("Setelan", Ic.Settings, Modifier.weight(1f)) { go(actions.settings) }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Item("Tema & ikon", Ic.Drop) { go(actions.theme) }
                    Item("Layout start menu", Ic.Category) { go(actions.layouts) }
                    Item("Animasi start menu", Ic.Bolt) { go(actions.animations) }
                    Item("Ikon Start", Ic.Grid) { go(actions.startIcon) }
                    if (!isDefault) Item("Jadikan launcher default", Ic.Home) { system(Intent(Settings.ACTION_HOME_SETTINGS)) }
                    val inset = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                    Segments(StyleNames.take(3), Theme.style, inset) { Theme.set(prefs, newStyle = it) }
                    Segments(StyleNames.drop(3), Theme.style - 3, inset) { Theme.set(prefs, newStyle = it + 3) }
                    Segments(BaseNames, Theme.base, inset) { Theme.set(prefs, newBase = it) }
                }
            }
        }
    }
}

@Composable
private fun Quick(label: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) =
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
            Box(Modifier.size(56.dp, 44.dp), Alignment.Center) {
                Icon(icon, null, Modifier.size(22.dp), MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
        Text(label, Modifier.padding(top = 6.dp), maxLines = 1, style = MaterialTheme.typography.labelMedium)
    }

@Composable
private fun Header(title: String, back: () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundAction(Ic.Back, "Kembali", back)
        Text(title, Modifier.padding(start = 4.dp), style = MaterialTheme.typography.titleMedium)
    }

@Composable
private fun Item(title: String, icon: ImageVector, note: String? = null, onClick: () -> Unit) =
    DropdownMenuItem(
        text = {
            Column {
                Text(title, maxLines = 1)
                if (note != null) Text(note, maxLines = 1, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        leadingIcon = { Icon(icon, null, Modifier.size(22.dp), Purple) },
        onClick = onClick,
    )

package com.ian.notwin

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Tujuan yang bisa dibuka dari menu layar utama. */
class HomeMenuActions(val settings: () -> Unit, val wallpaper: () -> Unit)

private enum class MenuPage { Main, Wallpaper, Widget }
private class MenuTile(val label: String, val icon: ImageVector, val onClick: () -> Unit)

/** Panel menu layar utama, muncul dari bawah (di atas taskbar) supaya mudah dijangkau jempol. */
@Composable
fun HomeMenu(show: Boolean, actions: HomeMenuActions, dismiss: () -> Unit) {
    var page by remember { mutableStateOf(MenuPage.Main) }
    // selalu mulai dari halaman utama saat dibuka lagi
    LaunchedEffect(show) { if (show) page = MenuPage.Main }
    val close by rememberUpdatedState(dismiss)
    BackHandler(show) { if (page == MenuPage.Main) close() else page = MenuPage.Main }

    Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
        // ketuk di luar panel untuk menutup
        if (show) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { close() } })
        AnimatedVisibility(
            show,
            enter = slideInVertically(spring(.8f, 500f)) { it / 2 } + fadeIn(tween(160)),
            exit = slideOutVertically(tween(160)) { it / 2 } + fadeOut(tween(140)),
        ) { MenuPanel(page, { page = it }, actions, dismiss) }
    }
}

@Composable
private fun MenuPanel(page: MenuPage, open: (MenuPage) -> Unit, actions: HomeMenuActions, dismiss: () -> Unit) {
    val ctx = LocalContext.current
    fun go(action: () -> Unit) { dismiss(); action() }
    fun toast(text: String) = Toast.makeText(ctx, tr(text), Toast.LENGTH_SHORT).show()
    fun place(kind: String, w: Int, h: Int) = go {
        val spot = if (HomeStore.locked) null else HomeStore.spot(kind, "", w.coerceAtMost(HomeStore.cols), h)
        if (spot != null) HomeStore.add(spot)
        else toast(if (HomeStore.locked) "Tata letak dikunci" else "Layar utama penuh")
    }
    val shape = neoShape(RoundedCornerShape(26.dp))

    Surface(
        Modifier.padding(horizontal = Gap).widthIn(max = 420.dp).fillMaxWidth()
            .clip(shape).themeBg(Tile).glassEdge(shape)
            // ketukan di area kosong panel tidak boleh menutupnya
            .pointerInput(Unit) { detectTapGestures {} },
        color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        AnimatedContent(page, Modifier.padding(12.dp), label = "halaman") { shown ->
            Column {
                if (shown != MenuPage.Main) Row(Modifier.padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoundAction(Ic.Back, "Kembali") { open(MenuPage.Main) }
                    Text(if (shown == MenuPage.Widget) "Widget" else "Wallpaper",
                        Modifier.padding(start = 4.dp), style = MaterialTheme.typography.titleMedium)
                }
                when (shown) {
                    MenuPage.Main -> Tiles(listOf(
                        MenuTile("Wallpaper", Ic.Image) { open(MenuPage.Wallpaper) },
                        MenuTile("Widget", Ic.Widgets) { open(MenuPage.Widget) },
                        MenuTile("Pengaturan", Ic.Settings) { go(actions.settings) },
                    ))
                    MenuPage.Wallpaper -> Tiles(listOf(
                        MenuTile("Galeri", Ic.Image) { go(actions.wallpaper) },
                        MenuTile("Sistem & live", Ic.Drop) {
                            go {
                                val chooser = Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), tr("Pilih wallpaper"))
                                if (runCatching { ctx.startActivity(chooser) }.isFailure) toast("Tidak bisa dibuka")
                            }
                        },
                    ))
                    MenuPage.Widget -> Tiles(listOf(
                        MenuTile("Jam", Ic.Clock) { place("clock", 2, 2) },
                        MenuTile("Cuaca", Ic.Cloud) { place("weather", 3, 2) },
                        MenuTile("Musik", Ic.Music) { place("music", 5, 2) },
                        MenuTile("Widget lain", Ic.Widgets) { go { SystemWidgets.picking = true } },
                        MenuTile("Ikon aplikasi", Ic.Category) {
                            go { if (HomeStore.locked) toast("Tata letak dikunci") else HomeStore.appPicking = true }
                        },
                        MenuTile("Layar utama", Ic.Grid) { go { HomeStore.editor = true } },
                    ))
                }
            }
        }
    }
}

/** Kisi tombol, tiga per baris. */
@Composable
private fun Tiles(tiles: List<MenuTile>) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    tiles.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth()) {
            row.forEach { tile ->
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).clickable(onClick = tile.onClick).padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(56.dp).slab(RoundedCornerShape(18.dp), lerp(Tile, Purple, .25f)), Alignment.Center) {
                        Icon(tile.icon, null, Modifier.size(26.dp), MaterialTheme.colorScheme.onSurface)
                    }
                    Text(tile.label, Modifier.padding(top = 8.dp), maxLines = 1, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

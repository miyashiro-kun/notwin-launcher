package com.ian.notwin

import android.content.*
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.ui.Alignment
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(prefs: SharedPreferences, changed: () -> Unit, openPersonalize: () -> Unit, openPicker: () -> Unit, openWeather: () -> Unit, openClock: () -> Unit, openStartIcon: () -> Unit, openMusic: () -> Unit, openLayouts: () -> Unit, openAnimations: () -> Unit, close: () -> Unit) {
    var about by remember { mutableStateOf(false) }
    if (about) { AboutScreen { about = false }; return }
    val ctx = LocalContext.current
    fun system(action: String) { ctx.startActivity(Intent(action)) }

    val scope = rememberCoroutineScope()
    fun toast(text: String) = Toast.makeText(ctx, text, Toast.LENGTH_SHORT).show()
    val askNotification = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        toast(if (granted) "Izin diberikan, ketuk Pair lagi" else "Izin notifikasi diperlukan")
    }
    val hasListener = remember {
        runCatching { ctx.packageManager.getServiceInfo(ComponentName(ctx, NotifListener::class.java), 0) }.isSuccess
    }

    // dibaca ulang setiap kali jendela kembali fokus (misalnya pulang dari Setelan Android)
    val focused = LocalWindowInfo.current.isWindowFocused
    val isDefault = remember(focused) {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        ctx.packageManager.resolveActivity(home, 0)?.activityInfo?.packageName == ctx.packageName
    }
    val floating = remember(focused, FloatStart.enabled) { FloatStart.enabled && Settings.canDrawOverlays(ctx) }
    val mode = if (Adb.rootMode) "Tidak dipakai, mode root aktif" else if (!Adb.paired) "Belum diatur" else if (Adb.usbMode) "Tersimpan: mode USB" else "Tersimpan: mode wireless"
    val shortcut = prefs.getString("shortcutName", null) ?: "Belum dipilih"
    val place = "${prefs.getString("lat", "-7.09")}, ${prefs.getString("lon", "110.92")}"
    val theme = listOf("Terang", "Gelap", "Adaptif")[Theme.mode]
    val shape = if (IconStyle.enabled) "ikon ${ShapeNames[IconStyle.shape].lowercase()}" else "ikon bawaan"
    fun pairWireless() {
        if (Build.VERSION.SDK_INT < 30) toast("Butuh Android 11 ke atas")
        else if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0)
            askNotification.launch("android.permission.POST_NOTIFICATIONS")
        else {
            ctx.startForegroundService(Intent(ctx, PairService::class.java))
            runCatching { system(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS) }.onFailure { toast("Aktifkan Opsi developer dulu") }
        }
    }
    val groups = listOf(
        "Tampilan" to listOf(
            Entry("Tema & ikon", "$theme, $shape", Ic.Drop, openPersonalize),
            Entry("Widget cuaca", "Gaya ${WeatherStyles[WeatherStyle.selected]}", Ic.Cloud, openWeather),
            Entry("Widget jam", "Gaya ${ClockStyles[ClockStyle.selected]}", Ic.Clock, openClock),
            Entry("Widget musik", if (MusicStyle.enabled) "Gaya ${MusicStyles[MusicStyle.selected]}" else "Nonaktif", Ic.Music, openMusic),
            Entry("Layout start menu", StartLayoutNames[StartLayout.selected], Ic.Category, openLayouts),
            Entry("Animasi start menu", MenuAnimNames[MenuAnim.selected].first, Ic.Bolt, openAnimations),
            Entry("Ikon Start", StartIcons[StartStyle.selected], Ic.Grid, openStartIcon),
        ),
        "Start menu" to listOf(
            Entry("Tombol shortcut", shortcut, Ic.Bolt, openPicker),
            Entry("Floating Start", if (floating) "Aktif, ketuk untuk mematikan" else "Tombol Start di atas aplikasi lain", Ic.Grid) {
                FloatStart.toggle(ctx)
            },
        ),
        "Izin" to listOfNotNull(
            Entry("Launcher default", if (isDefault) "Notwin sudah jadi home" else "Belum, ketuk untuk memilih", Ic.Home) {
                system(Settings.ACTION_HOME_SETTINGS)
            },
            Entry("Akses penggunaan", "Untuk daftar aplikasi di taskbar", Ic.Usage) {
                system(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            },
            if (hasListener) Entry("Akses notifikasi", "Untuk daftar notifikasi, judul dan cover lagu", Ic.Bell) {
                system(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            } else null,
        ),
        "Kill aplikasi (root atau ADB)" to listOf(
            Entry("Gunakan root", if (Adb.rootMode) "Aktif, tidak perlu ADB" else "Untuk HP yang sudah root", Ic.Bolt) {
                scope.launch {
                    toast(if (io { Adb.enableRoot() }) "Root aktif. Wireless debugging boleh dimatikan" else "Root tidak tersedia atau ditolak")
                }
            },
            Entry("Pairing wireless", mode, Ic.Wifi) { pairWireless() },
            Entry("Sambungkan lewat USB", "Jalankan 'adb tcpip 5555' di PC dulu", Ic.Usb) {
                toast("Menghubungkan, izinkan dialog debugging")
                scope.launch { toast(if (io { Adb.connectUsb() }) "ADB tersambung" else "Gagal. ${Adb.lastError}") }
            },
            Entry("Tes koneksi", "Pastikan tombol Kill siap dipakai", Ic.Check) {
                scope.launch {
                    val ok = io { Adb.paired && runCatching { Adb.connect() }.getOrDefault(false) }
                    toast(if (!ok) "Belum tersambung" else if (Adb.rootMode) "Root siap" else "ADB siap")
                }
            },
        ),
        "Aplikasi" to listOf(
            Entry("Tentang", Updater.release?.let { "Update ${it.name} tersedia" } ?: "Info aplikasi, update, dan profil pembuat", Ic.Info) { about = true },
        ),
    )

    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    BackHandler(onBack = close)
    Scaffold(
        Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection),
        containerColor = PageBg,
        topBar = {
            LargeTopAppBar(
                title = { Text("Pengaturan") },
                navigationIcon = { RoundAction(Ic.Back, "Kembali", close) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = PageBg, scrolledContainerColor = PageBg),
                scrollBehavior = scroll,
            )
        },
    ) { pad ->
        Column(Modifier.verticalScroll(rememberScrollState()).padding(pad).padding(horizontal = 16.dp)) {
            groups.forEachIndexed { g, (title, rows) ->
                Text(title, Modifier.padding(start = 8.dp, top = 20.dp, bottom = 10.dp), color = Purple,
                    style = MaterialTheme.typography.titleSmall)
                // pilihan visual tampil sebagai grid, sisanya sebagai daftar
                if (g == 0) rows.chunked(2).forEach { pair ->
                    Row(Modifier.padding(bottom = 8.dp).height(IntrinsicSize.Max), Arrangement.spacedBy(8.dp)) {
                        pair.forEach { EntryTile(it, Modifier.weight(1f).fillMaxHeight()) }
                    }
                } else Card(shape = Big, colors = CardDefaults.cardColors(containerColor = Tile)) {
                    rows.forEachIndexed { i, e ->
                        if (i > 0) HorizontalDivider(color = PageBg, thickness = 2.dp)
                        ListItem(
                            headlineContent = { Text(e.title) },
                            supportingContent = { Text(e.note) },
                            leadingContent = { Badge(e.icon) },
                            colors = ListItemDefaults.colors(containerColor = Tile),
                            modifier = Modifier.clickable(onClick = e.open),
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

private class Entry(val title: String, val note: String, val icon: ImageVector, val open: () -> Unit)

@Composable
private fun Badge(icon: ImageVector) =
    Box(Modifier.size(40.dp).clip(Round).background(MaterialTheme.colorScheme.primaryContainer), Alignment.Center) {
        Icon(icon, null, Modifier.size(22.dp), Purple)
    }

@Composable
private fun EntryTile(e: Entry, modifier: Modifier) =
    Card(e.open, modifier, shape = Big) {
        Column(Modifier.padding(16.dp)) {
            Badge(e.icon)
            Text(e.title, Modifier.padding(top = 20.dp), style = MaterialTheme.typography.titleMedium)
            Text(e.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

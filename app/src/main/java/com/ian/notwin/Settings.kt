package com.ian.notwin

import android.content.*
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.ui.Alignment
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.clipToBounds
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
fun SettingsScreen(prefs: SharedPreferences, apps: List<App>, changed: () -> Unit, openPersonalize: () -> Unit, openPicker: () -> Unit, openWeather: () -> Unit, openClock: () -> Unit, openStartIcon: () -> Unit, openMusic: () -> Unit, openQueue: () -> Unit, openLayouts: () -> Unit, openAnimations: () -> Unit, close: () -> Unit) {
    var about by remember { mutableStateOf(false) }
    var language by remember { mutableStateOf(false) }
    if (about) { AboutScreen { about = false }; return }
    val ctx = LocalContext.current
    fun system(action: String) { ctx.startActivity(Intent(action)) }

    val scope = rememberCoroutineScope()
    fun toast(text: String) = Toast.makeText(ctx, tr(text), Toast.LENGTH_SHORT).show()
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
    val canLock = remember(focused) { DoubleTapSleep.allowed(ctx) }
    val mode = if (Adb.rootMode) "Tidak dipakai, mode root aktif" else if (!Adb.paired) "Belum diatur" else if (Adb.usbMode) "Tersimpan: mode USB" else "Tersimpan: mode wireless"
    // naik setelah shortcut diganti di panel kanan, supaya keterangan di kiri ikut diperbarui
    var revision by remember { mutableIntStateOf(0) }
    val shortcut = revision.let { prefs.getString("shortcutName", null) } ?: "Belum dipilih"
    val place = "${prefs.getString("lat", "-7.09")}, ${prefs.getString("lon", "110.92")}"
    val theme = "${StyleNames[Theme.style]} · ${BaseNames[Theme.base]}"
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
            Entry("Tema & ikon", "$theme, $shape", Ic.Drop, Pane.Theme, openPersonalize),
            Entry("Widget cuaca", "Gaya ${WeatherStyles[WeatherStyle.selected]}", Ic.Cloud, Pane.Weather, openWeather),
            Entry("Widget jam", "Gaya ${ClockStyles[ClockStyle.selected]}", Ic.Clock, Pane.Clock, openClock),
            Entry("Widget musik", if (MusicStyle.enabled) "Gaya ${MusicStyles[MusicStyle.selected]}" else "Nonaktif", Ic.Music, Pane.Music, openMusic),
            Entry("Layout start menu", StartLayoutNames[StartLayout.selected], Ic.Category, Pane.Layout, openLayouts),
            Entry("Animasi start menu", MenuAnimNames[MenuAnim.selected].first, Ic.Bolt, Pane.Animation, openAnimations),
            Entry("Ikon Start", StartIcons[StartStyle.selected], Ic.Grid, Pane.StartIcon, openStartIcon),
            Entry("Antrean Musik", "Layout ${QueueStyles[QueueStyle.selected]}", Ic.Queue, Pane.Queue, openQueue),
        ),
        "Umum" to listOf(
            Entry("Matikan animasi", if (PowerSaver.on) "Aktif, launcher tanpa animasi" else "Hanya berlaku di launcher ini", Ic.Power, checked = PowerSaver.on) {
                PowerSaver.toggle(ctx)
            },
            // accordion MD3: pilihan bahasa membuka di bawah barisnya
            Entry("Bahasa", if (Lang.jv) "Basa Jawa" else "Bahasa Indonesia", Ic.Info, open = { language = !language }, trailing = {
                val turn by animateFloatAsState(if (language) 180f else 0f, label = "panah")
                Text("▾", Modifier.graphicsLayer { rotationZ = turn }, color = Purple)
            }, below = {
                AnimatedVisibility(language) {
                    Column(Modifier.selectableGroup().padding(start = 56.dp, bottom = 8.dp)) {
                        listOf(false to "Bahasa Indonesia", true to "Basa Jawa").forEach { (jawa, name) ->
                            Row(
                                Modifier.fillMaxWidth().height(48.dp)
                                    .selectable(Lang.jv == jawa, role = Role.RadioButton) { Lang.set(ctx, jawa); language = false }
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(Lang.jv == jawa, null)
                                Text(name, Modifier.padding(start = 12.dp))
                            }
                        }
                    }
                }
            }),
        ),
        "Start menu" to listOf(
            Entry("Tombol shortcut", shortcut, Ic.Bolt, Pane.Shortcut, openPicker),
            Entry("Floating Start", if (floating) "Aktif" else "Tombol Start di atas aplikasi lain", Ic.Grid, checked = floating) {
                FloatStart.toggle(ctx)
            },
            Entry(
                "Live blur di app lain",
                if (FloatStart.liveBlur) "Aktif saat tema Glass" else "Nonaktif, hanya pakai cadangan blur",
                Ic.Drop,
                checked = FloatStart.liveBlur,
            ) {
                FloatStart.toggleLiveBlur(ctx)
            },
        ),
        "Gestur" to listOf(
            Entry("Ketuk 2x untuk tidur", if (DoubleTapSleep.enabled) "Aktif" else "Nonaktif", Ic.Power, checked = DoubleTapSleep.enabled) {
                DoubleTapSleep.toggle(ctx)
            },
            Entry("Izin kunci layar", if (canLock) "Aksesibilitas aktif" else if (Adb.paired) "Memakai root/ADB" else "Belum diizinkan, ketuk untuk membuka", Ic.Check) {
                DoubleTapSleep.openPermission(ctx)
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
            Entry("Tentang", Updater.release?.let { "Update ${it.name} tersedia" } ?: "Info aplikasi, update, dan profil pembuat", Ic.Info, Pane.About) { about = true },
        ),
    )

    if (isWide()) {
        SettingsPanes(prefs, apps, groups, { revision++; changed() }, close)
        return
    }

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
                            trailingContent = e.trailing ?: e.checked?.let { on -> { Switch(on, { e.open() }) } },
                            colors = ListItemDefaults.colors(containerColor = Tile),
                            modifier = Modifier.clickable(onClick = e.open),
                        )
                        e.below?.invoke()
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** [pane] terisi kalau menu punya halaman sendiri; yang lain langsung dijalankan. */
private class Entry(val title: String, val note: String, val icon: ImageVector, val pane: Pane?, val checked: Boolean? = null, val open: () -> Unit) {
    var trailing: (@Composable () -> Unit)? = null
        private set
    var below: (@Composable () -> Unit)? = null
        private set
    constructor(title: String, note: String, icon: ImageVector, open: () -> Unit, trailing: @Composable () -> Unit, below: @Composable () -> Unit) :
        this(title, note, icon, null, null, open) { this.trailing = trailing; this.below = below }
    constructor(title: String, note: String, icon: ImageVector, checked: Boolean? = null, open: () -> Unit) : this(title, note, icon, null, checked, open)
    constructor(title: String, note: String, icon: ImageVector, pane: Pane, open: () -> Unit) : this(title, note, icon, pane, null, open)
}

private enum class Pane { Theme, Weather, Clock, Music, Layout, Animation, StartIcon, Shortcut, About, Location, Queue }

/** Pengaturan mendatar: daftar menu di kiri, isi menu terpilih di kanan. */
@Composable
private fun SettingsPanes(
    prefs: SharedPreferences, apps: List<App>, groups: List<Pair<String, List<Entry>>>, changed: () -> Unit, close: () -> Unit,
) {
    val ctx = LocalContext.current
    // pilihan terakhir hanya diingat sampai HP dinyalakan ulang; sesudahnya kembali ke Tema & ikon
    val boot = remember { Settings.Global.getInt(ctx.contentResolver, Settings.Global.BOOT_COUNT, 0) }
    var pane by remember {
        val saved = if (prefs.getInt("settingsBoot", -1) == boot) prefs.getInt("settingsPane", 0) else 0
        mutableStateOf(Pane.entries.getOrElse(saved) { Pane.Theme })
    }
    // lokasi cuaca adalah anak dari Widget cuaca
    val current = if (pane == Pane.Location) Pane.Weather else pane
    LaunchedEffect(current) { prefs.edit().putInt("settingsBoot", boot).putInt("settingsPane", current.ordinal).apply() }
    BackHandler(onBack = close)

    Row(Modifier.fillMaxSize().themeBg(PageBg).safeDrawingPadding()) {
        Column(Modifier.weight(.38f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundAction(Ic.Back, "Kembali", close)
                Text("Pengaturan", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.headlineSmall)
            }
            groups.forEach { (title, rows) ->
                Text(title, Modifier.padding(start = 8.dp, top = 16.dp, bottom = 8.dp), color = Purple,
                    style = MaterialTheme.typography.titleSmall)
                Card(shape = Big, colors = CardDefaults.cardColors(containerColor = Tile)) {
                    rows.forEachIndexed { i, e ->
                        if (i > 0) HorizontalDivider(color = PageBg, thickness = 2.dp)
                        ListItem(
                            headlineContent = { Text(e.title) },
                            supportingContent = { Text(e.note) },
                            leadingContent = { Badge(e.icon) },
                            trailingContent = e.trailing ?: e.checked?.let { on -> { Switch(on, { e.open() }) } },
                            colors = ListItemDefaults.colors(containerColor = if (e.pane == current) Picked else Tile),
                            modifier = Modifier.clickable { if (e.pane != null) pane = e.pane else e.open() },
                        )
                        e.below?.invoke()
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        Box(Modifier.weight(.62f).fillMaxHeight().clipToBounds()) {
            CompositionLocalProvider(LocalEmbedded provides true) {
                Crossfade(pane, animationSpec = tween(220), label = "panel") { shown ->
                    when (shown) {
                        Pane.Theme -> PersonalizeScreen(prefs, false, close)
                        Pane.Weather -> WeatherStyleScreen(prefs, { pane = Pane.Location }, close)
                        Pane.Location -> WeatherLocationScreen(prefs, changed) { pane = Pane.Weather }
                        Pane.Clock -> ClockStyleScreen(prefs, close)
                        Pane.Music -> MusicStyleScreen(prefs, close)
                        Pane.Queue -> QueueStyleScreen(prefs, close)
                        Pane.Layout -> StartLayoutScreen(prefs, close)
                        Pane.Animation -> MenuAnimScreen(prefs, close)
                        Pane.StartIcon -> StartIconScreen(prefs, close)
                        // close di sini hanya dipanggil setelah shortcut tersimpan
                        Pane.Shortcut -> ActivityPicker(apps, prefs, changed) {
                            Toast.makeText(ctx, tr("Shortcut disimpan"), Toast.LENGTH_SHORT).show()
                        }
                        Pane.About -> AboutScreen(close)
                    }
                }
            }
        }
    }
}

@Composable
private fun Badge(icon: ImageVector) =
    Box(Modifier.size(40.dp).slab(Round, MaterialTheme.colorScheme.primaryContainer), Alignment.Center) {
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

package com.ian.notwin

import android.content.*
import android.content.pm.LauncherApps
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.Bundle
import android.widget.Toast
import kotlinx.coroutines.launch
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    private var open by mutableStateOf(false)
    private var refresh by mutableIntStateOf(0)
    /** Naik hanya saat aplikasi dipasang, dihapus, atau diperbarui. */
    private var packages by mutableIntStateOf(0)
    private val packageWatcher = object : LauncherApps.Callback() {
        override fun onPackageAdded(packageName: String?, user: UserHandle?) { packages++ }
        override fun onPackageRemoved(packageName: String?, user: UserHandle?) { packages++ }
        override fun onPackageChanged(packageName: String?, user: UserHandle?) { packages++ }
        override fun onPackagesAvailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) { packages++ }
        override fun onPackagesUnavailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) { packages++ }
    }
    /** Titik sentuh context menu layar utama; null berarti tertutup. */
    private var homeMenu by mutableStateOf<Offset?>(null)

    /** Halaman yang diminta start menu melayang. */
    private var request by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Adb.init(this)
        val log = java.io.File(filesDir, "crash.txt")
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { log.writeText(error.stackTraceToString().take(4000)) }
            previous?.uncaughtException(thread, error)
        }
        if (log.exists()) {
            val text = log.readText()
            log.delete()
            android.app.AlertDialog.Builder(this).setTitle("Notwin sempat crash").setMessage(text)
                .setPositiveButton("Salin") { _, _ ->
                    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("crash", text))
                }.setNegativeButton("Tutup", null).show()
        }
        getSystemService(LauncherApps::class.java).registerCallback(packageWatcher, Handler(Looper.getMainLooper()))
        enableEdgeToEdge()
        if (savedInstanceState == null) request = intent.getStringExtra("page")
        Theme.load(getSharedPreferences("notwin", MODE_PRIVATE))
        ClockFont.load(this, getSharedPreferences("notwin", MODE_PRIVATE))
        IconStyle.load(getSharedPreferences("notwin", MODE_PRIVATE))
        WeatherStyle.load(getSharedPreferences("notwin", MODE_PRIVATE))
        ClockStyle.load(getSharedPreferences("notwin", MODE_PRIVATE))
        StartStyle.load(getSharedPreferences("notwin", MODE_PRIVATE))
        MusicStyle.load(getSharedPreferences("notwin", MODE_PRIVATE))
        StartLayout.load(getSharedPreferences("notwin", MODE_PRIVATE))
        MenuAnim.load(getSharedPreferences("notwin", MODE_PRIVATE))
        DoubleTapSleep.load(getSharedPreferences("notwin", MODE_PRIVATE))
        QueueStyle.load(getSharedPreferences("notwin", MODE_PRIVATE))
        HomeStore.load(getSharedPreferences("notwin", MODE_PRIVATE))
        setContent {
            LaunchedEffect(Unit) {
                while (true) {
                    Theme.hour = java.util.Calendar.getInstance()[java.util.Calendar.HOUR_OF_DAY]
                    kotlinx.coroutines.delay(30_000)
                }
            }
            val colors = appColors()
            MaterialTheme(colorScheme = colors) { Home(); UpdatePopup() }
        }
    }
    override fun onStart() { super.onStart(); Screen.enter(); SystemWidgets.start(this) }
    override fun onStop() { super.onStop(); Screen.leave(); SystemWidgets.stop(this) }
    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        SystemWidgets.result(this, requestCode, resultCode)
    }
    override fun onDestroy() {
        getSystemService(LauncherApps::class.java).unregisterCallback(packageWatcher)
        super.onDestroy()
    }
    override fun onResume() { super.onResume(); refresh++; FloatStart.sync(this); Updater.check(auto = true) }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); open = false; homeMenu = null; request = intent.getStringExtra("page") }

    private fun launch(pkg: String) {
        packageManager.getLaunchIntentForPackage(pkg)?.let { open = false; startActivity(it) }
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun Home() {
        val prefs = remember { getSharedPreferences("notwin", MODE_PRIVATE) }
        var query by remember { mutableStateOf("") }
        // tetap terbuka saat layar diputar
        var settings by rememberSaveable { mutableStateOf(false) }
        var focusSearch by remember { mutableIntStateOf(0) }
        val scope = rememberCoroutineScope()
        var picker by remember { mutableStateOf(false) }
        var personalize by remember { mutableStateOf(false) }
        var weather by remember { mutableStateOf(false) }
        var clock by remember { mutableStateOf(false) }
        var music by remember { mutableStateOf(false) }
        var layouts by remember { mutableStateOf(false) }
        var animations by remember { mutableStateOf(false) }
        var location by remember { mutableStateOf(false) }
        var startIcon by remember { mutableStateOf(false) }
        var queueStyle by remember { mutableStateOf(false) }
        var detail by remember { mutableStateOf(false) }
        var toWallpaper by remember { mutableStateOf(false) }
        val haptic = LocalHapticFeedback.current
        var version by remember { mutableIntStateOf(0) }
        val apps by produceState(emptyList<App>(), packages, IconStyle.key) {
            kotlinx.coroutines.delay(150) // tunggu geseran pemilih warna berhenti
            value = io { loadApps(this@MainActivity) }
        }
        val recent by produceState(emptyList<String>(), refresh) { value = io { recentPackages(this@MainActivity) } }
        val byPkg = apps.associateBy { it.pkg }

        BackHandler { open = false }
        LaunchedEffect(request) {
            when (request) {
                "settings" -> settings = true
                "picker" -> picker = true
                "detail" -> detail = true
                "layouts" -> layouts = true
            }
            request = null
        }
        // tema Glass: buramkan wallpaper saat start menu terbuka (Android 12+, jika perangkat mendukung)
        LaunchedEffect(open, Theme.glass, Theme.blur) {
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                val flag = android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                if (open && Theme.glass && Theme.blur > 0) {
                    window.addFlags(flag)
                    window.attributes = window.attributes.apply { blurBehindRadius = Theme.blur }
                } else window.clearFlags(flag)
            }
        }
        LaunchedEffect(open) { if (open) homeMenu = null else { query = ""; focusSearch = 0 } }

        val covered = settings || personalize || picker || weather || clock || music || layouts || animations ||
            location || startIcon || queueStyle || detail || (PlayerPanel.open && PlayerPanel.hero == null)
        CompositionLocalProvider(LocalCovered provides covered) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            val showHomeMenu = { at: Offset ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                homeMenu = at
            }
            Box(
                Modifier.weight(1f).fillMaxWidth().pointerInput(open, DoubleTapSleep.enabled) {
                    detectTapGestures(
                        onTap = { open = false },
                        // hanya dipasang saat aktif, supaya ketukan tunggal tidak ikut tertunda
                        onDoubleTap = { _: Offset -> DoubleTapSleep.sleep(this@MainActivity) }.takeIf { DoubleTapSleep.enabled && !open },
                        onLongPress = { if (!open) showHomeMenu(it) },
                    )
                },
                Alignment.BottomCenter,
            ) {
                // notifikasi menunggu animasi masuk start menu selesai
                if (!open) HomeGrid(apps, ::launch)
                var menuSettled by remember { mutableStateOf(false) }
                WithNotifs(open, menuSettled) {
                  MenuAnimator(open, MenuAnim.selected, { menuSettled = it }) {
                    StartMenu(apps, recent.mapNotNull { byPkg[it] }, prefs, version, query, { query = it }, focusSearch, ::launch, { picker = true }, { settings = true }, { version++ }, { detail = true }, { layouts = true })
                  }
                }
                HomeMenu(homeMenu, prefs, HomeMenuActions(
                    settings = { settings = true },
                    theme = { toWallpaper = false; personalize = true },
                    wallpaper = { toWallpaper = true; personalize = true },
                    layouts = { layouts = true }, animations = { animations = true }, startIcon = { startIcon = true },
                    weather = { weather = true }, clock = { clock = true }, music = { music = true },
                    shortcut = { picker = true },
                ), showHomeMenu) { homeMenu = null }
            }
            Row(
                Modifier.padding(Gap).fillMaxWidth().clip(neoShape(RoundedCornerShape(26.dp)))
                    .themeBg(Tile).glassEdge(neoShape(RoundedCornerShape(26.dp))).padding(8.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                val corner by animateDpAsState(if (open) 24.dp else 16.dp, spring(.4f, 400f), label = "start")
                Box(Modifier.size(48.dp).slab(RoundedCornerShape(corner.coerceAtLeast(0.dp)), Purple).clickable { open = !open }, Alignment.Center) {
                    StartGlyph(StartStyle.selected, OnAccent, Modifier.size(30.dp))
                }
                Row(
                    Modifier.width(108.dp).height(48.dp).slab(Round, lerp(Tile, Dark, .12f))
                        .clickable { open = true; focusSearch++ }.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Ic.Search, null, Modifier.size(20.dp), Dark)
                    Text("Cari", Modifier.padding(start = 10.dp), color = Dark)
                }
                LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(recent.mapNotNull { byPkg[it] }, key = { it.pkg }) { app ->
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            val tint = remember(app.icon) {
                                android.graphics.Bitmap.createScaledBitmap(app.icon.asAndroidBitmap(), 1, 1, true).getPixel(0, 0) or 0xFF000000.toInt()
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    Modifier.size(40.dp).slab(RoundedCornerShape(14.dp), lerp(Tile, Color(tint), .25f))
                                        .combinedClickable(onClick = { launch(app.pkg) }, onLongClick = { menu = true }),
                                    Alignment.Center,
                                ) { Image(app.icon, app.label, Modifier.size(28.dp).appIcon()) }
                            }
                            NiceMenu(app, menu, { menu = false }) {
                                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                                    MenuAction("Info", Ic.Info) { menu = false; appInfo(this@MainActivity, app.pkg) }
                                    MenuAction("Kill", Ic.Stop, tint = androidx.compose.ui.graphics.Color(0xFFD93025)) {
                                    menu = false
                                    scope.launch {
                                        if (io { forceStop(app.pkg) }) refresh++
                                        else {
                                            Toast.makeText(this@MainActivity, tr("Root atau ADB belum siap. Ketuk Paksa berhenti"), Toast.LENGTH_LONG).show()
                                            appInfo(this@MainActivity, app.pkg)
                                        }
                                    }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }
        Page(settings) {
            SettingsScreen(prefs, apps, { version++ }, { toWallpaper = false; personalize = true }, { settings = false; picker = true },
                { weather = true }, { clock = true }, { startIcon = true }, { music = true }, { queueStyle = true }, { layouts = true }, { animations = true }) { settings = false }
        }
        Page(startIcon) { StartIconScreen(prefs) { startIcon = false } }
        Page(queueStyle) { QueueStyleScreen(prefs) { queueStyle = false } }
        Page(detail) { WeatherDetailScreen(prefs) { detail = false } }
        Page(weather) { WeatherStyleScreen(prefs, { location = true }) { weather = false } }
        Page(clock) { ClockStyleScreen(prefs) { clock = false } }
        Page(music) { MusicStyleScreen(prefs) { music = false } }
        Page(layouts) { StartLayoutScreen(prefs) { layouts = false } }
        Page(animations) { MenuAnimScreen(prefs) { animations = false } }
        Page(location) { WeatherLocationScreen(prefs, { version++ }) { location = false } }
        Page(personalize) { PersonalizeScreen(prefs, toWallpaper) { personalize = false } }
        if (PlayerPanel.open) PlayerSheet()
        HomeEditor(apps)
        SystemWidgetPicker()
        Page(picker) { ActivityPicker(apps, prefs, { version++ }) { picker = false } }
    }
}

@Composable
private fun Page(visible: Boolean, content: @Composable () -> Unit) {
    val ease = androidx.compose.animation.core.FastOutSlowInEasing
    androidx.compose.animation.AnimatedVisibility(
        visible,
        enter = slideInHorizontally(tween(380, easing = ease)) { it / 3 } + fadeIn(tween(260)) + scaleIn(tween(380, easing = ease), .96f),
        exit = slideOutHorizontally(tween(260, easing = ease)) { it / 3 } + fadeOut(tween(200)) + scaleOut(tween(260), .96f),
    ) { content() }
}

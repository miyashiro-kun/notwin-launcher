package com.ian.notwin

import android.content.*
import android.os.Bundle
import android.widget.Toast
import kotlinx.coroutines.launch
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    private var open by mutableStateOf(false)
    private var refresh by mutableIntStateOf(0)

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
        enableEdgeToEdge()
        Theme.load(getSharedPreferences("notwin", MODE_PRIVATE))
        IconStyle.load(getSharedPreferences("notwin", MODE_PRIVATE))
        WeatherStyle.load(getSharedPreferences("notwin", MODE_PRIVATE))
        ClockStyle.load(getSharedPreferences("notwin", MODE_PRIVATE))
        setContent {
            LaunchedEffect(Unit) {
                while (true) {
                    Theme.hour = java.util.Calendar.getInstance()[java.util.Calendar.HOUR_OF_DAY]
                    kotlinx.coroutines.delay(30_000)
                }
            }
            val colors = if (Theme.dark) darkColorScheme(primary = Purple, onPrimary = OnAccent)
                else lightColorScheme(primary = Purple, onPrimary = OnAccent)
            MaterialTheme(colorScheme = colors) { Home() }
        }
    }
    override fun onResume() { super.onResume(); refresh++ }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); open = false }

    private fun launch(pkg: String) {
        packageManager.getLaunchIntentForPackage(pkg)?.let { open = false; startActivity(it) }
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun Home() {
        val prefs = remember { getSharedPreferences("notwin", MODE_PRIVATE) }
        var query by remember { mutableStateOf("") }
        var settings by remember { mutableStateOf(false) }
        var focusSearch by remember { mutableIntStateOf(0) }
        val scope = rememberCoroutineScope()
        var picker by remember { mutableStateOf(false) }
        var personalize by remember { mutableStateOf(false) }
        var weather by remember { mutableStateOf(false) }
        var clock by remember { mutableStateOf(false) }
        var location by remember { mutableStateOf(false) }
        var version by remember { mutableIntStateOf(0) }
        val apps by produceState(emptyList<App>(), refresh, IconStyle.key) {
            kotlinx.coroutines.delay(150) // tunggu geseran pemilih warna berhenti
            value = io { loadApps(this@MainActivity) }
        }
        val recent by produceState(emptyList<String>(), refresh) { value = io { recentPackages(this@MainActivity) } }
        val byPkg = apps.associateBy { it.pkg }

        BackHandler { open = false }
        LaunchedEffect(open) { if (!open) { query = ""; focusSearch = 0 } }

        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Box(Modifier.weight(1f).fillMaxWidth().tap { open = false }, Alignment.BottomCenter) {
                val origin = TransformOrigin(0f, 1f)
                androidx.compose.animation.AnimatedVisibility(
                    open,
                    enter = slideInVertically(tween(300)) { it / 2 } + scaleIn(tween(300), 0.85f, origin) + fadeIn(tween(200)),
                    exit = slideOutVertically(tween(220)) { it / 2 } + scaleOut(tween(220), 0.85f, origin) + fadeOut(tween(180)),
                ) {
                    StartMenu(apps, prefs, version, query, { query = it }, focusSearch, ::launch, { picker = true }, { settings = true }, { version++ })
                }
            }
            Row(
                Modifier.fillMaxWidth().background(Menu).padding(8.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                Pill("◯", Modifier.size(48.dp)) { open = !open }
                Pill("Cari", Modifier.width(120.dp).height(48.dp), icon = Ic.Search) { open = true; focusSearch++ }
                LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(recent.mapNotNull { byPkg[it] }, key = { it.pkg }) { app ->
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            Image(app.icon, app.label, Modifier.size(44.dp).appIcon()
                                .combinedClickable(onClick = { launch(app.pkg) }, onLongClick = { menu = true }))
                            NiceMenu(app, menu, { menu = false }) {
                                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                                    MenuAction("Info", Ic.Info) { menu = false; appInfo(this@MainActivity, app.pkg) }
                                    MenuAction("Kill", Ic.Stop, tint = androidx.compose.ui.graphics.Color(0xFFD93025)) {
                                    menu = false
                                    scope.launch {
                                        if (io { forceStop(app.pkg) }) refresh++
                                        else {
                                            Toast.makeText(this@MainActivity, "ADB belum tersambung. Ketuk Paksa berhenti", Toast.LENGTH_LONG).show()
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
        if (settings) SettingsScreen(prefs, { version++ }, { personalize = true }, { settings = false; picker = true }, { weather = true }, { clock = true }, { location = true }) { settings = false }
        if (location) WeatherLocationScreen(prefs, { version++ }) { location = false }
        if (clock) ClockStyleScreen(prefs) { clock = false }
        if (weather) WeatherStyleScreen(prefs) { weather = false }
        if (personalize) PersonalizeScreen(prefs) { personalize = false }
        if (picker) ActivityPicker(apps, prefs, { version++ }) { picker = false }
    }
}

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
import androidx.compose.animation.core.*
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

@Composable
fun SettingsScreen(prefs: SharedPreferences, changed: () -> Unit, openPersonalize: () -> Unit, openPicker: () -> Unit, openWeather: () -> Unit, openClock: () -> Unit, openLocation: () -> Unit, close: () -> Unit) {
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
    val mode = if (!Adb.paired) "Belum diatur" else if (Adb.usbMode) "Tersimpan: mode USB" else "Tersimpan: mode wireless"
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
            Entry("Tema & ikon", "$theme, $shape", Ic.Drop, 0xFF8B5CF6, openPersonalize),
            Entry("Widget cuaca", "Gaya ${WeatherStyles[WeatherStyle.selected]}", Ic.Cloud, 0xFF0EA5E9, openWeather),
            Entry("Widget jam", "Gaya ${ClockStyles[ClockStyle.selected]}", Ic.Clock, 0xFFF59E0B, openClock),
        ),
        "Start menu" to listOf(
            Entry("Lokasi cuaca", place, Ic.Place, 0xFFEF4444, openLocation),
            Entry("Tombol shortcut", shortcut, Ic.Bolt, 0xFF10B981, openPicker),
        ),
        "Izin" to listOfNotNull(
            Entry("Launcher default", if (isDefault) "Notwin sudah jadi home" else "Belum, ketuk untuk memilih", Ic.Home, 0xFF6366F1) {
                system(Settings.ACTION_HOME_SETTINGS)
            },
            Entry("Akses penggunaan", "Untuk daftar aplikasi di taskbar", Ic.Usage, 0xFF14B8A6) {
                system(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            },
            if (hasListener) Entry("Akses notifikasi", "Untuk judul dan cover lagu", Ic.Bell, 0xFFEC4899) {
                system(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            } else null,
        ),
        "Kill aplikasi lewat ADB" to listOf(
            Entry("Pairing wireless", mode, Ic.Wifi, 0xFF3B82F6) { pairWireless() },
            Entry("Sambungkan lewat USB", "Jalankan 'adb tcpip 5555' di PC dulu", Ic.Usb, 0xFF64748B) {
                toast("Menghubungkan, izinkan dialog debugging")
                scope.launch { toast(if (io { Adb.connectUsb() }) "ADB tersambung" else "Gagal. ${Adb.lastError}") }
            },
            Entry("Tes koneksi", "Pastikan tombol Kill siap dipakai", Ic.Check, 0xFF22C55E) {
                scope.launch {
                    val ok = io { Adb.paired && runCatching { Adb.connect() }.getOrDefault(false) }
                    toast(if (ok) "ADB siap" else "ADB belum tersambung")
                }
            },
        ),
    )

    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    BackHandler(onBack = close)
    Surface(Modifier.fillMaxSize(), color = PageBg) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            TopBar(close)
            Text("Pengaturan", Modifier.padding(start = 8.dp, top = 16.dp), style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold)
            groups.forEachIndexed { g, (title, rows) ->
                // kelompok muncul berurutan dari atas ke bawah
                val p by animateFloatAsState(if (shown) 1f else 0f, tween(380, delayMillis = 70 * g), label = "masuk")
                Column(Modifier.graphicsLayer { alpha = p; translationY = (1 - p) * 40.dp.toPx() }) {
                    Text(title, Modifier.padding(start = 12.dp, top = 22.dp, bottom = 8.dp), color = Purple,
                        style = MaterialTheme.typography.labelLarge)
                    Column(Modifier.clip(Big), Arrangement.spacedBy(3.dp)) { rows.forEach { EntryRow(it) } }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

private class Entry(val title: String, val note: String, val icon: ImageVector, val color: Long, val open: () -> Unit)

@Composable
private fun EntryRow(e: Entry) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .96f else 1f, spring(dampingRatio = .5f), label = "tekan")
    Row(
        Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }.clip(RoundedCornerShape(6.dp)).background(Tile)
            .clickable(touch, ripple(), onClick = e.open).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(15.dp)).background(Color(e.color)), Alignment.Center) {
            Icon(e.icon, null, Modifier.size(22.dp), Color.White)
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(e.title, style = MaterialTheme.typography.titleMedium)
            Text(e.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Ic.Next, null, Modifier.size(18.dp), MaterialTheme.colorScheme.outline)
    }
}

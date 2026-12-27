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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(prefs: SharedPreferences, changed: () -> Unit, openPersonalize: () -> Unit, openPicker: () -> Unit, openWeather: () -> Unit, openClock: () -> Unit, close: () -> Unit) {
    val ctx = LocalContext.current
    var lat by remember { mutableStateOf(prefs.getString("lat", "-7.09")!!) }
    var lon by remember { mutableStateOf(prefs.getString("lon", "110.92")!!) }
    fun save(key: String, value: String) { prefs.edit().putString(key, value).apply(); changed() }
    fun system(action: String) { ctx.startActivity(Intent(action)) }

    val scope = rememberCoroutineScope()
    fun toast(text: String) = Toast.makeText(ctx, text, Toast.LENGTH_SHORT).show()
    val askNotification = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        toast(if (granted) "Izin diberikan, ketuk Pair lagi" else "Izin notifikasi diperlukan")
    }
    val hasListener = remember {
        runCatching { ctx.packageManager.getServiceInfo(ComponentName(ctx, NotifListener::class.java), 0) }.isSuccess
    }

    @Composable
    fun Item(title: String, note: String, icon: ImageVector, onClick: () -> Unit) =
        Row(Modifier.fillMaxWidth().clip(Soft).clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(Round).background(Purple.copy(alpha = .16f)), Alignment.Center) {
                Icon(icon, null, Modifier.size(22.dp), Purple)
            }
            Column(Modifier.padding(start = 14.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(note, style = MaterialTheme.typography.bodySmall)
            }
        }

    BackHandler(onBack = close)
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(close) { Text("‹ Kembali") }
                Text("Pengaturan", style = MaterialTheme.typography.headlineSmall)
            }
            Item("Launcher default", "Jadikan Notwin sebagai home", Ic.Home) { system(Settings.ACTION_HOME_SETTINGS) }
            Item("Akses penggunaan", "Diperlukan untuk taskbar", Ic.Usage) { system(Settings.ACTION_USAGE_ACCESS_SETTINGS) }
            if (hasListener) Item("Akses notifikasi", "Judul, penyanyi, dan cover lagu", Ic.Bell) {
                system(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            }
            val mode = if (!Adb.paired) "belum diatur" else if (Adb.usbMode) "mode USB" else "mode wireless"
            Item("ADB: Wireless debugging", "Pairing dengan kode 6 digit ($mode)", Ic.Wifi) {
                if (Build.VERSION.SDK_INT < 30) toast("Butuh Android 11 ke atas")
                else if (Build.VERSION.SDK_INT >= 33 &&
                    ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0
                ) askNotification.launch("android.permission.POST_NOTIFICATIONS")
                else {
                    ctx.startForegroundService(Intent(ctx, PairService::class.java))
                    runCatching { system(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS) }
                        .onFailure { toast("Aktifkan Opsi developer dulu") }
                }
            }
            Item("ADB: USB (adb tcpip)", "Jalankan 'adb tcpip 5555' di PC, lalu ketuk ini", Ic.Usb) {
                toast("Menghubungkan, izinkan dialog debugging")
                scope.launch { toast(if (io { Adb.connectUsb() }) "ADB tersambung" else "Gagal. ${Adb.lastError}") }
            }
            Item("Tes koneksi ADB", "Cek apakah kill aplikasi siap", Ic.Check) {
                scope.launch {
                    val ok = io { Adb.paired && runCatching { Adb.connect() }.getOrDefault(false) }
                    toast(if (ok) "ADB siap" else "ADB belum tersambung")
                }
            }
            Item("Personalisasi", "Tema, warna, ikon, wallpaper lockscreen", Ic.Drop, openPersonalize)
            Item("Gaya cuaca", "Ganti tampilan widget cuaca di start menu", Ic.Place, openWeather)
            Item("Gaya jam", "Ganti tampilan widget jam di start menu", Ic.Clock, openClock)
            Item("Shortcut activity", "Tombol di atas Pengaturan", Ic.Bolt, openPicker)
            OutlinedTextField(lat, { lat = it; save("lat", it) }, Modifier.fillMaxWidth(), label = { Text("Latitude cuaca") }, leadingIcon = { Icon(Ic.Place, null, tint = Purple) })
            OutlinedTextField(lon, { lon = it; save("lon", it) }, Modifier.fillMaxWidth(), label = { Text("Longitude cuaca") }, leadingIcon = { Icon(Ic.Place, null, tint = Purple) })
        }
    }
}

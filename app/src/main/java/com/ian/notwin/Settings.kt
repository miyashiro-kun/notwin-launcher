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
import androidx.compose.runtime.saveable.rememberSaveable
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

    var tab by rememberSaveable { mutableIntStateOf(0) }
    val mode = if (!Adb.paired) "belum diatur" else if (Adb.usbMode) "mode USB" else "mode wireless"
    fun pairWireless() {
        if (Build.VERSION.SDK_INT < 30) toast("Butuh Android 11 ke atas")
        else if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0)
            askNotification.launch("android.permission.POST_NOTIFICATIONS")
        else {
            ctx.startForegroundService(Intent(ctx, PairService::class.java))
            runCatching { system(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS) }.onFailure { toast("Aktifkan Opsi developer dulu") }
        }
    }
    val look = listOf(
        Entry("Personalisasi", "Tema, warna aksen, bentuk ikon, dan wallpaper lockscreen", Ic.Drop, openPersonalize),
        Entry("Gaya cuaca", "Tampilan widget cuaca", Ic.Drop, openWeather),
        Entry("Gaya jam", "Tampilan widget jam", Ic.Clock, openClock),
        Entry("Lokasi cuaca", "Koordinat atau pilih di peta", Ic.Place, openLocation),
        Entry("Shortcut", "Tombol activity di start menu", Ic.Bolt, openPicker),
    )
    val systemItems = listOfNotNull(
        Entry("Launcher default", "Jadikan Notwin sebagai home", Ic.Home) { system(Settings.ACTION_HOME_SETTINGS) },
        Entry("Akses penggunaan", "Diperlukan untuk taskbar", Ic.Usage) { system(Settings.ACTION_USAGE_ACCESS_SETTINGS) },
        if (hasListener) Entry("Notifikasi", "Judul, penyanyi, dan cover lagu", Ic.Bell) {
            system(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        } else null,
        Entry("ADB wireless", "Pairing kode 6 digit ($mode)", Ic.Wifi) { pairWireless() },
        Entry("ADB USB", "Jalankan 'adb tcpip 5555' di PC dulu", Ic.Usb) {
            toast("Menghubungkan, izinkan dialog debugging")
            scope.launch { toast(if (io { Adb.connectUsb() }) "ADB tersambung" else "Gagal. ${Adb.lastError}") }
        },
        Entry("Tes ADB", "Cek apakah kill aplikasi siap", Ic.Check) {
            scope.launch {
                val ok = io { Adb.paired && runCatching { Adb.connect() }.getOrDefault(false) }
                toast(if (ok) "ADB siap" else "ADB belum tersambung")
            }
        },
    )

    BackHandler(onBack = close)
    Surface(Modifier.fillMaxSize(), color = PageBg) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(10.dp)) {
            TopBar(close)
            Text("Notwin", Modifier.padding(start = 8.dp, top = 24.dp), style = MaterialTheme.typography.headlineLarge)
            Row(Modifier.padding(vertical = 8.dp)) {
                listOf("Tampilan", "Sistem").forEachIndexed { i, name ->
                    Column(Modifier.weight(1f).clickable { tab = i }.padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(name, color = if (tab == i) Purple else MaterialTheme.colorScheme.onSurfaceVariant)
                        Box(Modifier.padding(top = 8.dp).size(72.dp, 3.dp).clip(Round).background(if (tab == i) Purple else Color.Transparent))
                    }
                }
            }
            val items = if (tab == 0) look else systemItems
            EntryCard(items.first(), Modifier.fillMaxWidth())
            items.drop(1).chunked(2).forEach { row ->
                Row(Modifier.height(IntrinsicSize.Max), Arrangement.spacedBy(10.dp)) {
                    row.forEach { EntryCard(it, Modifier.weight(1f).fillMaxHeight()) }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

private class Entry(val title: String, val note: String, val icon: ImageVector, val open: () -> Unit)

@Composable
private fun EntryCard(e: Entry, modifier: Modifier) =
    Column(modifier.clip(Big).background(Tile).clickable(onClick = e.open).padding(18.dp)) {
        Icon(e.icon, null, Modifier.size(22.dp), Purple)
        Text(e.title, Modifier.padding(top = 18.dp, bottom = 6.dp), style = MaterialTheme.typography.titleMedium)
        Text(e.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

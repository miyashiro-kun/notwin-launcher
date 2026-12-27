package com.ian.notwin

import android.content.*
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun SettingsDialog(apps: List<App>, prefs: SharedPreferences, changed: () -> Unit, openPicker: () -> Unit, close: () -> Unit) {
    val ctx = LocalContext.current
    var page by remember { mutableStateOf("main") }
    var pins by remember { mutableStateOf(prefs.getString("pins", "")!!.split(",").filter { it.isNotEmpty() }) }
    var lat by remember { mutableStateOf(prefs.getString("lat", "-7.09")!!) }
    var lon by remember { mutableStateOf(prefs.getString("lon", "110.92")!!) }
    fun save(key: String, value: String) { prefs.edit().putString(key, value).apply(); changed() }
    fun system(action: String) { ctx.startActivity(Intent(action)) }

    @Composable
    fun Item(text: String, onClick: () -> Unit) =
        Text(text, Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp))

    AlertDialog(
        onDismissRequest = close,
        confirmButton = { TextButton(close) { Text("Tutup") } },
        dismissButton = { if (page != "main") TextButton({ page = "main" }) { Text("Kembali") } },
        title = { Text("Pengaturan Notwin") },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                when (page) {
                    "main" -> item {
                        Item("Jadikan launcher default") { system(Settings.ACTION_HOME_SETTINGS) }
                        Item("Izin akses penggunaan (taskbar)") { system(Settings.ACTION_USAGE_ACCESS_SETTINGS) }
                        Item("Izin akses notifikasi (musik)") { system(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }
                        Item("Pilih 4 pinned app (${pins.size}/4)") { page = "pins" }
                        Item("Atur shortcut activity", openPicker)
                        OutlinedTextField(lat, { lat = it; save("lat", it) }, label = { Text("Latitude cuaca") })
                        OutlinedTextField(lon, { lon = it; save("lon", it) }, label = { Text("Longitude cuaca") })
                    }
                    else -> items(apps) { a ->
                        Item((if (a.pkg in pins) "☑  " else "☐  ") + a.label) {
                            pins = if (a.pkg in pins) pins - a.pkg else if (pins.size < 4) pins + a.pkg else pins
                            save("pins", pins.joinToString(","))
                        }
                    }
                }
            }
        },
    )
}

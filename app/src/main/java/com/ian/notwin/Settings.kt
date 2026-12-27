package com.ian.notwin

import android.content.*
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun SettingsDialog(prefs: SharedPreferences, changed: () -> Unit, openPicker: () -> Unit, close: () -> Unit) {
    val ctx = LocalContext.current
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
        title = { Text("Pengaturan Notwin") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Item("Jadikan launcher default") { system(Settings.ACTION_HOME_SETTINGS) }
                Item("Izin akses penggunaan (taskbar)") { system(Settings.ACTION_USAGE_ACCESS_SETTINGS) }
                Item("Atur shortcut activity", openPicker)
                OutlinedTextField(lat, { lat = it; save("lat", it) }, label = { Text("Latitude cuaca") })
                OutlinedTextField(lon, { lon = it; save("lon", it) }, label = { Text("Longitude cuaca") })
            }
        },
    )
}

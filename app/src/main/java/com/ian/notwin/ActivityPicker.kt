package com.ian.notwin

import androidx.compose.ui.graphics.Color
import android.content.*
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

fun startShortcut(ctx: Context, cn: ComponentName) {
    val intent = Intent().setComponent(cn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { ctx.startActivity(intent) }.isFailure)
        Toast.makeText(ctx, tr("Activity ini tidak bisa dibuka"), Toast.LENGTH_SHORT).show()
}

private val ActivityInfo.locked get() = !exported || !enabled || permission != null

@Composable
fun ActivityPicker(apps: List<App>, prefs: SharedPreferences, changed: () -> Unit, close: () -> Unit) {
    val ctx = LocalContext.current
    val pm = ctx.packageManager
    var query by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<ActivityInfo?>(null) }
    val activities by produceState(emptyList<ActivityInfo>(), expanded) {
        value = emptyList()
        value = io {
            runCatching { pm.getPackageInfo(expanded, PackageManager.GET_ACTIVITIES).activities?.toList() }
                .getOrNull().orEmpty()
        }
    }
    fun create(info: ActivityInfo, name: String) {
        prefs.edit().putString("activity", ComponentName(info.packageName, info.name).flattenToString())
            .putString("shortcutName", name).apply()
        changed()
        close()
    }

    FullDialog(close) {
        Surface(Modifier.fillMaxSize().themeBg(PageBg), color = if (Theme.gradient) Color.Transparent else PageBg,
        contentColor = MaterialTheme.colorScheme.onSurface) {
            Column(Modifier.padding(12.dp)) {
                TopBar(close)
                PageTitle("Tombol shortcut", "Pilih aplikasi, lalu activity-nya")
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(bottom = 8.dp), shape = Round,
                    label = { Text("Cari aplikasi") }, leadingIcon = { Icon(Ic.Search, null) }, singleLine = true)
                LazyColumn {
                    apps.filter { it.label.contains(query, true) }.forEach { app ->
                        item(key = app.pkg) {
                            Row(
                                Modifier.fillMaxWidth().clickable { expanded = if (expanded == app.pkg) "" else app.pkg }.padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Image(app.icon, null, Modifier.size(40.dp))
                                Text(app.label, Modifier.padding(start = 12.dp), fontSize = 18.sp)
                            }
                            HorizontalDivider()
                        }
                        if (expanded == app.pkg) items(activities) { info ->
                            var menu by remember { mutableStateOf(false) }
                            val label = remember(info) { info.loadLabel(pm).toString() }
                            val icon = remember(info, IconStyle.key) { info.loadIcon(pm).styledIcon(ctx).asImageBitmap() }
                            val cn = ComponentName(info.packageName, info.name)
                            fun allowed(action: () -> Unit) {
                                menu = false
                                if (info.locked) Toast.makeText(ctx, tr("Terkunci: tidak diizinkan dibuka app lain"), Toast.LENGTH_SHORT).show()
                                else action()
                            }
                            Row(
                                Modifier.fillMaxWidth().clickable { menu = true }.padding(start = 28.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Image(icon, null, Modifier.size(36.dp))
                                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                    Text((if (info.locked) "🔒 " else "") + label)
                                    Text(info.name, fontSize = 11.sp)
                                }
                                Box {
                                    TextButton({ menu = true }) { Text("⋮", fontSize = 22.sp) }
                                    DropdownMenu(menu, { menu = false }) {
                                        DropdownMenuItem({ Text("Buat shortcut") }, { allowed { create(info, label) } })
                                        DropdownMenuItem({ Text("Jalankan activity") }, { allowed { startShortcut(ctx, cn) } })
                                        DropdownMenuItem({ Text("Edit shortcut") }, { allowed { editing = info } })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editing?.let { info ->
        var name by remember(info) { mutableStateOf(info.loadLabel(pm).toString()) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Nama shortcut") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = { TextButton({ create(info, name.ifBlank { info.name }) }) { Text("Simpan") } },
            dismissButton = { TextButton({ editing = null }) { Text("Batal") } },
        )
    }
}

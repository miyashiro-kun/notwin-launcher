package com.ian.notwin

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().slab(Big, Tile).padding(18.dp), Arrangement.spacedBy(8.dp), content = content)

/** Tombol sesuai keadaan: cek, update sekarang, batal, pasang, hapus. */
@Composable
private fun UpdateActions() {
    val ctx = LocalContext.current
    val progress = Updater.progress
    val found = Updater.release
    val wide = Modifier.fillMaxWidth()
    if (progress != null) {
        LinearProgressIndicator({ progress }, wide.height(8.dp))
        Text("Mengunduh ${(progress * 100).toInt()}%", color = Dark, fontSize = 13.sp)
        OutlinedButton({ Updater.cancel() }, wide) { Text("Batal download") }
    } else if (Updater.ready) {
        Button({ Updater.install(ctx) }, wide) { Text("Pasang sekarang") }
        TextButton({ Updater.delete() }, wide) { Text("Hapus download") }
    } else if (found != null) {
        Button({ Updater.download() }, wide) { Text("Update sekarang (${"%.1f".format(found.size / 1048576f)} MB)") }
    }
    if (Updater.message.isNotEmpty()) Text(Updater.message, color = Purple, fontSize = 13.sp)
}

@Composable
private fun UpdatePanel() = Panel {
    val found = Updater.release
    var signing by remember { mutableStateOf(false) }
    var admin by remember { mutableStateOf(false) }
    Text(if (found != null) "Versi ${found.name} tersedia" else "Pembaruan aplikasi", color = Dark,
        style = MaterialTheme.typography.titleMedium)
    Text("Terpasang: ${BuildConfig.VERSION_NAME} (${BuildConfig.FLAVOR})", color = Dark.copy(alpha = .7f), fontSize = 13.sp)
    UpdateActions()
    if (Updater.progress == null) FilledTonalButton({ Updater.check() }, Modifier.fillMaxWidth(), !Updater.checking) {
        Text(if (Updater.checking) "Memeriksa…" else "Cek update")
    }
    if (Updater.progress == null) OutlinedButton(
        { if (admin) Updater.checkBeta() else signing = true }, Modifier.fillMaxWidth(), !Updater.checking,
    ) { Text("Cek versi beta") }
    if (signing) AdminSignatureDialog({ signing = false }) { signing = false; admin = true; Updater.checkBeta() }
}

@Composable
fun UpdatePopup() {
    val found = Updater.release ?: return
    if (!Updater.popup) return
    AlertDialog(
        onDismissRequest = { Updater.popup = false },
        title = { Text("Update ${found.name} tersedia") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                UpdateActions()
            }
        },
        confirmButton = { TextButton({ Updater.popup = false }) { Text("Nanti") } },
    )
}

@Composable
fun AboutScreen(close: () -> Unit) {
    val ctx = LocalContext.current
    BackHandler(onBack = close)
    LaunchedEffect(Unit) { Updater.check() }
    fun link(url: String) { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }
    Column(
        Modifier.fillMaxSize().themeBg(PageBg).verticalScroll(rememberScrollState()).systemBarsPadding().padding(16.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!LocalEmbedded.current) RoundAction(Ic.Back, "Kembali", close)
            Text("Tentang", Modifier.padding(start = 12.dp), Dark,
                style = MaterialTheme.typography.headlineSmall)
        }
        val icon = remember { ctx.packageManager.getApplicationIcon(ctx.packageName).toBitmap(192, 192).asImageBitmap() }
        val colors = MaterialTheme.colorScheme
        Column(Modifier.fillMaxWidth().clip(Big).background(Brush.linearGradient(listOf(colors.primary, colors.tertiary)))
            .padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(icon, null, Modifier.size(84.dp))
            Text("Notwin Launcher", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text("Versi ${BuildConfig.VERSION_NAME}", color = Color.White.copy(alpha = .85f))
        }
        Panel {
            Text("Tentang aplikasi", color = Dark, style = MaterialTheme.typography.titleMedium)
            Text("Launcher Android dengan start menu, beragam layout dan widget jam, cuaca serta musik, " +
                "daftar notifikasi, dan tema yang bisa disesuaikan.", color = Dark, fontSize = 14.sp)
        }
        UpdatePanel()
        Panel {
            Text("Profil pembuat", color = Dark, style = MaterialTheme.typography.titleMedium)
            listOf(
                Triple("TikTok", "@miyashiro_ia", "https://www.tiktok.com/@miyashiro_ia"),
                Triple("Instagram", "@miyashiro_ia", "https://www.instagram.com/miyashiro_ia/"),
                Triple("Saran & masukan", "Grup Telegram · t.me/notwinlauncher", "https://t.me/notwinlauncher"),
            )
                .forEach { (name, handle, url) ->
                    Row(Modifier.fillMaxWidth().clip(Round).background(PageBg).clickable { link(url) }.padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(name, color = Dark, fontWeight = FontWeight.SemiBold)
                            Text(handle, color = Purple, fontSize = 13.sp)
                        }
                        Icon(Ic.Next, null, Modifier.size(20.dp), Dark)
                    }
                }
        }
    }
}

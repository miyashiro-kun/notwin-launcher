package com.ian.notwin

import android.content.*
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Process
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

fun appInfo(c: Context, pkg: String) {
    c.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))
}

/** Force stop sungguhan hanya bisa dengan root. Panggil di Dispatchers.IO. */
fun rootForceStop(pkg: String): Boolean = runCatching {
    ProcessBuilder("su", "-c", "am force-stop $pkg").start().waitFor() == 0
}.getOrDefault(false)

@Composable
fun AppMenu(app: App, show: Boolean, pinned: Boolean, togglePin: () -> Unit, dismiss: () -> Unit) {
    val ctx = LocalContext.current
    val launcher = ctx.getSystemService(LauncherApps::class.java)
    // Shortcut bawaan app, hanya tersedia jika Notwin menjadi launcher default
    val shortcuts = remember(show) {
        if (!show) emptyList() else runCatching {
            val q = LauncherApps.ShortcutQuery().setPackage(app.pkg).setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC
            )
            launcher.getShortcuts(q, Process.myUserHandle())?.filter { it.isEnabled }?.take(5)
        }.getOrNull().orEmpty()
    }
    fun run(action: () -> Unit) {
        dismiss()
        if (runCatching(action).isFailure) Toast.makeText(ctx, tr("Tidak bisa dibuka"), Toast.LENGTH_SHORT).show()
    }
    NiceMenu(app, show, dismiss) {
        shortcuts.forEach { s ->
            val icon = remember(s.id) {
                runCatching {
                    launcher.getShortcutIconDrawable(s, ctx.resources.displayMetrics.densityDpi)?.toBitmap(72, 72)?.asImageBitmap()
                }.getOrNull()
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(Round).background(Card)
                    .clickable { run { launcher.startShortcut(s, null, null) } }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) Image(icon, null, Modifier.size(24.dp)) else Icon(Ic.Bolt, null, Modifier.size(24.dp), Purple)
                Text(s.shortLabel.toString(), Modifier.padding(start = 10.dp), color = Dark, fontSize = 14.sp, maxLines = 1)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.SpaceEvenly) {
            MenuAction("Info", Ic.Info) { run { appInfo(ctx, app.pkg) } }
            MenuAction(if (pinned) "Lepas" else "Pin", Ic.Pin, active = pinned) { run(togglePin) }
            MenuAction("Hapus", Ic.Trash, tint = Color(0xFFD93025)) {
                run { ctx.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.pkg}"))) }
            }
        }
    }
}

@Composable
fun NiceMenu(app: App, show: Boolean, dismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    DropdownMenu(show, dismiss, shape = RoundedCornerShape(28.dp), containerColor = Menu.copy(alpha = 1f), shadowElevation = 12.dp) {
        Column(Modifier.width(232.dp).padding(horizontal = 12.dp, vertical = 4.dp)) {
            Row(Modifier.padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(app.icon, null, Modifier.size(40.dp).appIcon())
                Text(app.label, Modifier.padding(start = 12.dp), color = Dark, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            content()
        }
    }
}

@Composable
fun MenuAction(label: String, icon: ImageVector, active: Boolean = false, tint: Color = Purple, onClick: () -> Unit) {
    Column(Modifier.clip(Soft).clickable(onClick = onClick).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(48.dp).clip(Round).background(if (active) Purple else tint.copy(alpha = .15f)), Alignment.Center) {
            Icon(icon, null, Modifier.size(22.dp), if (active) OnAccent else tint)
        }
        Text(label, Modifier.padding(top = 4.dp), color = Dark, fontSize = 12.sp)
    }
}

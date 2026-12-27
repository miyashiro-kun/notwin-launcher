package com.ian.notwin

import android.content.*
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Process
import android.provider.Settings
import android.widget.Toast
import androidx.compose.material3.*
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
    @Composable
    fun Item(text: String, action: () -> Unit) = DropdownMenuItem({ Text(text) }, {
        dismiss()
        if (runCatching(action).isFailure) Toast.makeText(ctx, "Tidak bisa dibuka", Toast.LENGTH_SHORT).show()
    })
    DropdownMenu(show, dismiss) {
        shortcuts.forEach { s -> Item(s.shortLabel.toString()) { launcher.startShortcut(s, null, null) } }
        if (shortcuts.isNotEmpty()) HorizontalDivider()
        Item("Info aplikasi") { appInfo(ctx, app.pkg) }
        Item(if (pinned) "Lepas pin" else "Pin aplikasi", togglePin)
        Item("Uninstall") { ctx.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.pkg}"))) }
    }
}

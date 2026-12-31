package com.ian.notwin

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import androidx.compose.runtime.*
import kotlinx.coroutines.*

/** Dipakai untuk mengunci layar dan menangkap layar untuk blur tema Glass (tidak disimpan). */
class SleepService : AccessibilityService() {
    override fun onServiceConnected() { instance = this }
    override fun onUnbind(intent: Intent?): Boolean { instance = null; return super.onUnbind(intent) }
    override fun onDestroy() { instance = null; super.onDestroy() }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    companion object {
        var instance: SleepService? = null
            private set
    }
}

/** Ketuk dua kali di home untuk mematikan layar. */
object DoubleTapSleep {
    var enabled by mutableStateOf(false)
        private set
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun load(prefs: SharedPreferences) { enabled = prefs.getBoolean("doubleTapSleep", false) }

    /** Apakah layanan aksesibilitas Notwin sudah diizinkan. */
    fun allowed(c: Context): Boolean {
        val me = ComponentName(c, SleepService::class.java)
        return Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?.split(':')?.any { ComponentName.unflattenFromString(it) == me } == true
    }

    fun openPermission(c: Context) {
        if (Build.VERSION.SDK_INT < 28) {
            Toast.makeText(c, tr("Butuh Android 9 ke atas, atau pakai root/ADB"), Toast.LENGTH_LONG).show()
            return
        }
        Toast.makeText(c, tr("Aktifkan \"Notwin: ketuk 2x untuk tidur\""), Toast.LENGTH_LONG).show()
        runCatching { c.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
    }

    fun toggle(c: Context) {
        enabled = !enabled
        c.getSharedPreferences("notwin", Context.MODE_PRIVATE).edit().putBoolean("doubleTapSleep", enabled).apply()
        if (enabled && !allowed(c) && !Adb.paired) openPermission(c)
    }

    /** Aksesibilitas didahulukan (sidik jari tetap bisa dipakai), lalu root/ADB. */
    fun sleep(c: Context) {
        val service = SleepService.instance
        if (Build.VERSION.SDK_INT >= 28 && service != null &&
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)) return
        scope.launch {
            val ok = io {
                Adb.shell("input keyevent 223")?.let { runCatching { it.inputStream.readBytes() }; it.destroy(); true } ?: false
            }
            if (!ok) openPermission(c)
        }
    }
}

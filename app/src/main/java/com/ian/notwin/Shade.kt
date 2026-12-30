package com.ian.notwin

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

/** Membuka panel notifikasi SystemUI. */
object Shade {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    // API tersembunyi, didahulukan karena tidak butuh pengaturan apa pun dari pengguna
    @SuppressLint("WrongConstant", "PrivateApi")
    fun open(c: Context) {
        val direct = runCatching {
            val service = c.getSystemService("statusbar")
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(service)
        }.isSuccess
        if (direct) return
        // cadangan kalau ROM memblokirnya: aksesibilitas, lalu root/ADB
        if (SleepService.instance?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS) == true) return
        scope.launch {
            val ok = io {
                Adb.shell("cmd statusbar expand-notifications")
                    ?.let { runCatching { it.inputStream.readBytes() }; it.destroy(); true } ?: false
            }
            if (!ok) Toast.makeText(c, tr("Panel notifikasi tidak bisa dibuka"), Toast.LENGTH_SHORT).show()
        }
    }
}

/** Geser ke bawah sejauh 48dp; sekali per geseran. Sentuhan yang sudah dipakai anak (misalnya widget gulir) diabaikan. */
fun Modifier.swipeDown(enabled: Boolean, action: () -> Unit) = if (!enabled) this else pointerInput(Unit) {
    var total = 0f
    var done = false
    detectVerticalDragGestures(onDragStart = { total = 0f; done = false }) { change, amount ->
        change.consume()
        total += amount
        if (!done && total > 48.dp.toPx()) { done = true; action() }
    }
}

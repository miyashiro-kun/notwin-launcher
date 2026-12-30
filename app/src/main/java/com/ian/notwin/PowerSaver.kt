package com.ian.notwin

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.WindowRecomposerFactory
import androidx.compose.ui.platform.WindowRecomposerPolicy
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer

/** Tanpa animasi (hanya di launcher ini, pengaturan HP tidak diubah): semua animasi Compose langsung selesai dan putaran berkelanjutan dihentikan. */
object PowerSaver : MotionDurationScale {
    var on by mutableStateOf(false)
        private set
    private var system = 1f
    override val scaleFactor get() = if (on) 0f else system

    @OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
    fun init(c: Context) {
        system = Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        on = c.getSharedPreferences("notwin", Context.MODE_PRIVATE).getBoolean("powerSaver", false)
        WindowRecomposerPolicy.setFactory(WindowRecomposerFactory { it.createLifecycleAwareWindowRecomposer(PowerSaver) })
    }

    fun toggle(c: Context) {
        on = !on
        c.getSharedPreferences("notwin", Context.MODE_PRIVATE).edit().putBoolean("powerSaver", on).apply()
    }
}

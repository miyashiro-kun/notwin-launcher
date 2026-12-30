package com.ian.notwin

import androidx.compose.runtime.*

object Screen {
    /** false selama launcher tidak tampil (aplikasi lain di depan). */
    var visible by mutableStateOf(true)
    private var count = 0
    /** true selama launcher atau start menu melayang tampil. */
    val shown get() = count > 0
    fun enter() { count++; visible = true; FloatService.refresh() }
    fun leave() { count = (count - 1).coerceAtLeast(0); visible = count > 0; FloatService.refresh() }
}

/** false untuk isi yang tertutup halaman lain, supaya animasi dan pembacaan datanya berhenti. */
val LocalCovered = compositionLocalOf { false }

@Composable
fun isLive() = Screen.visible && !LocalCovered.current

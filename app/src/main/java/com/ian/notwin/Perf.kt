package com.ian.notwin

import androidx.compose.runtime.*

object Screen {
    /** false selama launcher tidak tampil (aplikasi lain di depan). */
    var visible by mutableStateOf(true)
}

/** false untuk isi yang tertutup halaman lain, supaya animasi dan pembacaan datanya berhenti. */
val LocalCovered = compositionLocalOf { false }

@Composable
fun isLive() = Screen.visible && !LocalCovered.current

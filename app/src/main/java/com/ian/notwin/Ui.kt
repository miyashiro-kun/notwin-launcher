package com.ian.notwin

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

val PageBg get() = if (Theme.dark) lerp(Color(0xFF121117), Theme.accent, .06f) else lerp(Color.White, Theme.accent, .06f)
val Tile get() = if (Theme.dark) lerp(Color(0xFF201E27), Theme.accent, .1f) else Color.White
val Picked get() = lerp(Tile, Theme.accent, .18f)
val Big = RoundedCornerShape(24.dp)

@Composable
fun RoundAction(icon: ImageVector, label: String, onClick: () -> Unit) =
    Box(Modifier.size(44.dp).clip(Round).clickable(onClick = onClick), Alignment.Center) {
        Icon(icon, label, Modifier.size(22.dp), MaterialTheme.colorScheme.onSurface)
    }

@Composable
fun TopBar(close: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RoundAction(Ic.Back, "Kembali", close)
        Spacer(Modifier.weight(1f))
        actions()
    }

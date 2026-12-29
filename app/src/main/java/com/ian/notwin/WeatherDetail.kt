package com.ian.notwin

import androidx.compose.ui.graphics.Color
import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*

@Composable
fun WeatherDetailScreen(prefs: SharedPreferences, close: () -> Unit) {
    val w = rememberWx(prefs, 0)
    BackHandler(onBack = close)
    Surface(Modifier.fillMaxSize().themeBg(PageBg), color = if (Theme.gradient) Color.Transparent else PageBg,
        contentColor = MaterialTheme.colorScheme.onSurface) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
            TopBar(close)
            PageTitle(w.city, "${w.temp}°, ${w.desc.lowercase()}")
            WeatherTileNames.indices.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { WeatherTile(it, w, Modifier.weight(1f)) }
                }
            }
        }
    }
}

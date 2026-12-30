package com.ian.notwin

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract.Instances
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import java.util.Date
import java.util.TimeZone

class Agenda(val events: List<String>, val granted: Boolean, val ask: () -> Unit)

/** Judul acara pada hari [at] dari semua kalender yang ditampilkan (termasuk hari libur Google Calendar). */
private fun eventsOn(c: Context, at: Long): List<String> {
    // hari Julian menurut zona waktu HP, supaya acara seharian (disimpan UTC) tidak bergeser tanggal
    val day = (at + TimeZone.getDefault().getOffset(at)) / 86_400_000L + 2_440_588L
    val uri = Instances.CONTENT_BY_DAY_URI.buildUpon().appendPath("$day").appendPath("$day").build()
    val titles = LinkedHashSet<String>()
    runCatching {
        c.contentResolver.query(uri, arrayOf(Instances.TITLE), "${Instances.VISIBLE} = 1", null,
            "${Instances.ALL_DAY} DESC, ${Instances.BEGIN} ASC")?.use {
            while (it.moveToNext()) it.getString(0)?.takeIf(String::isNotBlank)?.let(titles::add)
        }
    }
    return titles.toList()
}

@Composable
fun rememberTodayEvents(now: Date): Agenda {
    val ctx = LocalContext.current
    val focused = LocalWindowInfo.current.isWindowFocused
    var asked by remember { mutableIntStateOf(0) }
    val granted = remember(focused, asked) {
        ctx.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { asked++ }
    // dibaca ulang tiap pergantian menit dan saat kembali ke launcher
    val events by produceState(emptyList<String>(), granted, focused, now.time / 60_000) {
        value = if (granted) io { eventsOn(ctx, now.time) } else emptyList()
    }
    return Agenda(events, granted) { request.launch(Manifest.permission.READ_CALENDAR) }
}

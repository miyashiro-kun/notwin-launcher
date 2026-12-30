package com.ian.notwin

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract.Instances
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import java.util.TimeZone

private fun canReadCalendar(c: Context) =
    c.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

/** Judul acara pada hari Julian [day] dari semua kalender yang tampil, termasuk hari libur Google. */
private fun eventsOn(c: Context, day: Long): List<String> {
    val uri = Instances.CONTENT_BY_DAY_URI.buildUpon()
    ContentUris.appendId(uri, day)
    ContentUris.appendId(uri, day)
    val titles = mutableListOf<String>()
    runCatching {
        c.contentResolver.query(uri.build(), arrayOf(Instances.TITLE), "${Instances.VISIBLE} = 1", null, "${Instances.BEGIN} ASC")
            ?.use { while (it.moveToNext()) it.getString(0)?.takeIf(String::isNotBlank)?.let(titles::add) }
    }
    return titles.distinct()
}

/** Acara hari ini dan status izin. Dibaca ulang saat ganti hari atau layar kembali fokus. */
@Composable
fun rememberTodayEvents(now: Long): Pair<List<String>, Boolean> {
    val ctx = LocalContext.current
    val focused = LocalWindowInfo.current.isWindowFocused
    val granted = remember(focused) { canReadCalendar(ctx) }
    val day = Math.floorDiv(now + TimeZone.getDefault().getOffset(now), 86_400_000L) + 2_440_588L
    val events by produceState(emptyList<String>(), day, granted, focused) {
        value = if (granted) io { eventsOn(ctx, day) } else emptyList()
    }
    return events to granted
}

package com.ian.notwin

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.*
import android.content.pm.ApplicationInfo
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

class NotifListener : NotificationListenerService()

data class App(val pkg: String, val label: String, val icon: ImageBitmap)

fun loadApps(c: Context): List<App> {
    val pm = c.packageManager
    val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(i, 0)
        .filter { it.activityInfo.packageName != c.packageName }
        .distinctBy { it.activityInfo.packageName }
        .map { App(it.activityInfo.packageName, it.loadLabel(pm).toString(), it.loadIcon(pm).styledIcon(c).asImageBitmap()) }
        .sortedBy { it.label.lowercase() }
}

/** Android tidak memberi akses ke daftar Recent, jadi dipakai riwayat penggunaan 12 jam terakhir. */
fun recentPackages(c: Context): List<String> {
    val usm = c.getSystemService(UsageStatsManager::class.java)
    val now = System.currentTimeMillis()
    val events = usm.queryEvents(now - 12 * 3_600_000L, now)
    val last = HashMap<String, Long>()
    val e = UsageEvents.Event()
    while (events.getNextEvent(e)) {
        if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED) last[e.packageName] = e.timeStamp
    }
    // app yang sudah dipaksa berhenti tidak ditampilkan lagi
    return last.entries.sortedByDescending { it.value }.map { it.key }.filter { pkg ->
        runCatching { c.packageManager.getApplicationInfo(pkg, 0).flags and ApplicationInfo.FLAG_STOPPED == 0 }.getOrDefault(false)
    }
}

fun mediaController(c: Context): MediaController? = runCatching {
    c.getSystemService(MediaSessionManager::class.java)
        .getActiveSessions(ComponentName(c, NotifListener::class.java))
        .let { list -> list.find { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: list.firstOrNull() }
}.getOrNull()

fun MediaController.text(key: String) = metadata?.getString(key).orEmpty()
fun MediaController.art() = (metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
    ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
    ?: metadata?.description?.iconBitmap)?.asImageBitmap()


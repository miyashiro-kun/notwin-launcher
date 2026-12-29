package com.ian.notwin

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.*
import android.app.Notification
import android.app.PendingIntent
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.*
import android.content.pm.ApplicationInfo
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

class NotifAction(val title: String, val intent: PendingIntent?, val inputs: Array<android.app.RemoteInput>?)

class Notif(
    val key: String, val pkg: String, val title: String, val text: String, val time: Long, val open: PendingIntent?,
    val auto: Boolean, val clearable: Boolean, val big: String, val lines: List<String>, val picture: ImageBitmap?,
    val large: android.graphics.drawable.Icon?, val actions: List<NotifAction>,
    val progress: Int, val progressMax: Int, val indeterminate: Boolean,
)

class NotifListener : NotificationListenerService() {
    companion object {
        var items by mutableStateOf(emptyList<Notif>())
        private var service: NotifListener? = null
        fun dismiss(key: String) { runCatching { service?.cancelNotification(key) } }
    }
    override fun onListenerConnected() { service = this; refresh() }
    override fun onListenerDisconnected() { service = null; items = emptyList() }
    override fun onNotificationPosted(sbn: StatusBarNotification?) = refresh()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()

    @Suppress("DEPRECATION")
    private fun toNotif(sbn: StatusBarNotification): Notif {
        val n = sbn.notification
        val e = n.extras
        fun str(key: String) = e.getCharSequence(key)?.toString().orEmpty()
        // percakapan (WhatsApp, Telegram, dll.) menyimpan tiap pesan terpisah
        val messages = e.getParcelableArray(Notification.EXTRA_MESSAGES)?.mapNotNull { m ->
            val b = m as? android.os.Bundle ?: return@mapNotNull null
            val body = b.getCharSequence("text") ?: return@mapNotNull null
            val who = b.getCharSequence("sender")
            if (who == null) body.toString() else "$who: $body"
        }.orEmpty()
        val lines = messages.takeLast(8).ifEmpty {
            e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.map { it.toString() }.orEmpty()
        }
        return Notif(
            sbn.key, sbn.packageName, str(Notification.EXTRA_TITLE), str(Notification.EXTRA_TEXT), sbn.postTime,
            n.contentIntent, n.flags and Notification.FLAG_AUTO_CANCEL != 0, sbn.isClearable,
            str(Notification.EXTRA_BIG_TEXT), lines,
            (e.getParcelable(Notification.EXTRA_PICTURE) as? android.graphics.Bitmap)?.asImageBitmap(),
            n.getLargeIcon(),
            n.actions.orEmpty().map { NotifAction(it.title?.toString().orEmpty(), it.actionIntent, it.remoteInputs) },
            e.getInt(Notification.EXTRA_PROGRESS), e.getInt(Notification.EXTRA_PROGRESS_MAX),
            e.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE),
        )
    }

    private fun refresh() {
        items = runCatching {
            activeNotifications.filter {
                val n = it.notification
                it.packageName != packageName && n.flags and Notification.FLAG_GROUP_SUMMARY == 0 &&
                    !it.isOngoing && !n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)
            }.map { toNotif(it) 
            }.filter { it.title.isNotEmpty() || it.text.isNotEmpty() }.sortedByDescending { it.time }
        }.getOrDefault(emptyList())
    }
}

data class App(val pkg: String, val label: String, val icon: ImageBitmap, val installed: Long, val category: String)

fun loadApps(c: Context): List<App> {
    val pm = c.packageManager
    val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(i, 0)
        .filter { it.activityInfo.packageName != c.packageName }
        .distinctBy { it.activityInfo.packageName }
        .map {
            val pkg = it.activityInfo.packageName
            val installed = runCatching { pm.getPackageInfo(pkg, 0).firstInstallTime }.getOrDefault(0L)
            val base = it.loadIcon(pm)
            val icon = IconPack.icon(c, ComponentName(pkg, it.activityInfo.name), base) ?: base.styledIcon(c)
            App(pkg, it.loadLabel(pm).toString(), icon.asImageBitmap(), installed,
                categoryOf(it.activityInfo.applicationInfo))
        }
        .sortedBy { it.label.lowercase() }
}

/** Urutan tampil pada drawer mode kategori. */
val AppCategories = listOf("Komunikasi & sosial", "Hiburan", "Game", "Foto", "Produktivitas", "Belanja & keuangan",
    "Perjalanan", "Berita", "Alat", "Lainnya")

private val categoryWords = listOf(
    "Komunikasi & sosial" to "whatsapp|telegram|messag|mms|dialer|contacts|facebook|instagram|twitter|discord|line\\.android|gmail|mail|zoom|meet|chat|snapchat|linkedin|reddit",
    "Hiburan" to "youtube|netflix|spotify|music|video|player|tiktok|musically|vidio|disney|twitch|radio",
    "Game" to "game|mobile\\.legends|freefire|tencent\\.ig|roblox|mojang|supercell",
    "Foto" to "camera|gallery|photo|canva|lightroom|snapseed",
    "Belanja & keuangan" to "shopee|tokopedia|lazada|bukalapak|blibli|bank|bca|bri\\.|bni|mandiri|dana|ovo|gopay|wallet|paypal|pay\\b",
    "Perjalanan" to "maps|gojek|grab|traveloka|tiket|waze|uber",
    "Berita" to "news|kompas|detik",
    "Produktivitas" to "docs|sheets|slides|office|drive|calendar|keep|note|notion|pdf|classroom|translate",
    "Alat" to "settings|calculator|clock|file|manager|chrome|browser|firefox|vending|tool|weather|recorder|security",
).map { (name, words) -> name to Regex(words) }

/** Kategori dari sistem kalau ada, selain itu ditebak dari nama paket. */
private fun categoryOf(info: ApplicationInfo): String = when (info.category) {
    ApplicationInfo.CATEGORY_GAME -> "Game"
    ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO -> "Hiburan"
    ApplicationInfo.CATEGORY_IMAGE -> "Foto"
    ApplicationInfo.CATEGORY_SOCIAL -> "Komunikasi & sosial"
    ApplicationInfo.CATEGORY_NEWS -> "Berita"
    ApplicationInfo.CATEGORY_MAPS -> "Perjalanan"
    ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Produktivitas"
    else -> categoryWords.firstOrNull { it.second.containsMatchIn(info.packageName.lowercase()) }?.first
        ?: if (info.flags and ApplicationInfo.FLAG_SYSTEM != 0) "Alat" else "Lainnya"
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


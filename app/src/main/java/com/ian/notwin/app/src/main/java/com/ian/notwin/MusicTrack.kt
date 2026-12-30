package com.ian.notwin

import android.content.*
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.Rating
import android.media.session.MediaSession
import android.os.Handler
import android.os.Looper
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.*


internal class Next(val id: Long, val title: String, val sub: String, val art: ImageBitmap?)

internal data class Track(
    val mc: MediaController?, val title: String, val artist: String, val album: String, val art: ImageBitmap?,
    val playing: Boolean, val position: Long, val duration: Long, val next: List<Next>,
    val liked: Boolean, val output: String, val volume: Float,
) {
    val progress get() = if (duration > 0) position.toFloat() / duration else 0f
}

internal fun outputName(audio: AudioManager): String {
    val devices = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }?.let { return it.productName.toString() }
    val wired = listOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET)
    return if (devices.any { it.type in wired }) "Earphone kabel" else "Speaker HP"
}

internal class Meta(
    val title: String, val artist: String, val album: String, val art: ImageBitmap?, val duration: Long, val liked: Boolean,
)

/**
 * Pembaca sesi media. Metadata (berisi gambar sampul) dan antrean hanya diambil saat pemutar
 * memberi tahu ada perubahan. Semua fungsinya dipanggil di luar main thread.
 */
internal class TrackReader(private val ctx: Context) {
    private val audio = ctx.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var mc: MediaController? = null
    private var meta: Meta? = null
    private var next = emptyList<Next>()
    private var queueAt = -1L
    @Volatile private var metaStale = true
    @Volatile private var queueStale = true

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) { metaStale = true }
        override fun onQueueChanged(queue: MutableList<MediaSession.QueueItem>?) { queueStale = true }
    }

    private fun follow(found: MediaController?) {
        if (found?.sessionToken == mc?.sessionToken) return
        close()
        mc = found
        found?.registerCallback(callback, handler)
        metaStale = true
        queueStale = true
    }

    fun close() { runCatching { mc?.unregisterCallback(callback) }; mc = null }

    fun read(): Track {
        follow(mediaController(ctx))
        val c = mc
        val state = c?.playbackState
        if (metaStale) {
            metaStale = false
            val data = c?.metadata
            meta = data?.let {
                Meta(
                    it.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty(),
                    it.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(),
                    it.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty(),
                    (it.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: it.getBitmap(MediaMetadata.METADATA_KEY_ART)
                        ?: it.description.iconBitmap)?.asImageBitmap(),
                    it.getLong(MediaMetadata.METADATA_KEY_DURATION),
                    it.getRating(MediaMetadata.METADATA_KEY_USER_RATING)?.hasHeart() == true,
                )
            }
        }
        val active = state?.activeQueueItemId ?: -1L
        if (queueStale || active != queueAt) {
            queueStale = false
            queueAt = active
            val queue = c?.queue.orEmpty()
            val at = queue.indexOfFirst { it.queueId == active }
            next = if (at < 0) emptyList() else queue.drop(at + 1).take(2).map {
                val d = it.description
                Next(it.queueId, d.title?.toString().orEmpty(), d.subtitle?.toString().orEmpty(), d.iconBitmap?.asImageBitmap())
            }
        }
        val playing = if (c != null) state?.state == PlaybackState.STATE_PLAYING else audio.isMusicActive
        val duration = meta?.duration ?: 0L
        val position = state?.let {
            val moved = if (playing) ((SystemClock.elapsedRealtime() - it.lastPositionUpdateTime) * it.playbackSpeed).toLong() else 0L
            (it.position + moved).coerceIn(0L, maxOf(duration, 0L))
        } ?: 0L
        return Track(
            c,
            meta?.title?.ifEmpty { null } ?: if (playing) "Musik diputar" else "Tidak ada musik",
            meta?.artist.orEmpty(), meta?.album.orEmpty(), meta?.art, playing, position, duration, next,
            meta?.liked == true, outputName(audio),
            audio.getStreamVolume(AudioManager.STREAM_MUSIC) / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1).toFloat(),
        )
    }
}

/** Keadaan terakhir, supaya widget tidak berkedip kosong saat start menu dibuka lagi. */
internal var lastTrack = Track(null, "Tidak ada musik", "", "", null, false, 0L, 0L, emptyList(), false, "Speaker HP", 0f)

/** Diperiksa tiap setengah detik di latar; widget hanya digambar ulang kalau ada yang berubah. */
@Composable
internal fun rememberTrack(): Track {
    val ctx = LocalContext.current
    val live = isLive()
    val track by produceState(lastTrack, live) {
        if (!live) return@produceState
        val reader = TrackReader(ctx.applicationContext)
        try {
            while (true) {
                io { runCatching { reader.read() }.getOrNull() }?.let { value = it; lastTrack = it }
                delay(500)
            }
        } finally {
            reader.close()
        }
    }
    return track
}

/** Aksi yang dipakai semua gaya. Acak, ulang, dan suka bergantung pada aplikasi musiknya. */
internal class Actions(val ctx: Context, val t: Track) {
    private val audio = ctx.getSystemService(AudioManager::class.java)
    private fun key(code: Int) {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }
    fun prev() = key(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    fun play() = key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    fun next() = key(KeyEvent.KEYCODE_MEDIA_NEXT)
    fun seek(f: Float) { if (t.duration > 0) t.mc?.transportControls?.seekTo((f * t.duration).toLong()) }
    fun skipTo(id: Long) { t.mc?.transportControls?.skipToQueueItem(id) }
    fun volume(f: Float) = audio.setStreamVolume(AudioManager.STREAM_MUSIC,
        (f * audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).roundToInt(), 0)

    private fun custom(words: String) = t.mc?.playbackState?.customActions?.firstOrNull {
        Regex(words, RegexOption.IGNORE_CASE).containsMatchIn("${it.action} ${it.name}")
    }
    private fun unsupported() = Toast.makeText(ctx, tr("Aplikasi musik ini tidak menyediakan tombol itu"), Toast.LENGTH_SHORT).show()
    private fun send(words: String) {
        val action = custom(words) ?: return unsupported()
        t.mc?.transportControls?.sendCustomAction(action, action.extras)
    }
    fun shuffle() = send("shuffle")
    fun repeat() = send("repeat")
    fun like() {
        if (t.mc?.ratingType == Rating.RATING_HEART) t.mc!!.transportControls.setRating(Rating.newHeartRating(!t.liked))
        else send("like|favou?rite|heart|love|thumb.?up")
    }
    fun share() {
        if (t.mc == null) return
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, listOf(t.title, t.artist).filter { it.isNotEmpty() }.joinToString(" - "))
        ctx.startActivity(Intent.createChooser(send, "Bagikan lagu").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    fun output() { runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)) } }
    fun volumePanel() {
        if (Build.VERSION.SDK_INT >= 29) runCatching { ctx.startActivity(Intent(android.provider.Settings.Panel.ACTION_VOLUME)) }
        else audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
    }
    /** Tanpa akses notifikasi judul lagu tidak terbaca; ketuk sampul untuk memberi izin. */
    fun openPlayerAccess() {
        if (t.mc != null) { PlayerPanel.open = true; return }
        val declared = runCatching { ctx.packageManager.getServiceInfo(ComponentName(ctx, NotifListener::class.java), 0) }.isSuccess
        if (declared) ctx.startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        else Toast.makeText(ctx, tr("Ini APK lite. Pasang APK full untuk info lagu"), Toast.LENGTH_LONG).show()
    }
}

internal class Pal(val bg: Color, val strip: Color, val ink: Color, val accent: Color) {
    val sub get() = ink.copy(alpha = .65f)
    val onAccent get() = if (accent.luminance() > .45f) Color.Black else Color.White
}

internal fun palette(style: Int): Pal {
    fun p(bg: Long, strip: Long, accent: Long, ink: Long = 0xFF231F24) = Pal(Color(bg), Color(strip), Color(ink), Color(accent))
    if (style == 8) return Pal(Color(0xFF6E6478), Color.Transparent, Color.White, Color.White)
    if (MusicStyle.followAccent) {
        val a = Theme.accent
        return if (style == 7 || style == 11 || style == 12 || style == 15 || style == 17 || style == 21 || style == 22 || style == 23 || style == 26)
            Pal(lerp(Color.Black, a, .25f), lerp(Color.Black, a, .45f), Color.White, lerp(Color.White, a, .35f))
        else Pal(lerp(Tile, a, .12f), lerp(Tile, a, .24f), if (Theme.dark) Color(0xFFE9E6EF) else Color(0xFF1C1B20), a)
    }
    return when (style) {
        1 -> p(0xFFFCEFEA, 0xFFF4DDD8, 0xFF9C4A45)
        2 -> p(0xFFEEE6F6, 0xFFE0D4EE, 0xFF6B5B8E)
        3 -> p(0xFFE2EBDD, 0xFFD0DDCA, 0xFF4E6B4C)
        4 -> p(0xFFFCEDEA, 0xFFF2DAD7, 0xFF8A4A52)
        5 -> p(0xFFFBF0D9, 0xFFF3E2BE, 0xFF6B4E2E)
        6 -> p(0xFFE3E6EE, 0xFFD3D8E5, 0xFF4A5570)
        7 -> p(0xFF241E30, 0xFF3A3248, 0xFFC3A6F0, 0xFFFFFFFF)
        9 -> p(0xFFF9E1E1, 0xFFF0CDCD, 0xFF9C4A50)
        11 -> p(0xFF15131C, 0xFF2A2636, 0xFF8FE3D0, 0xFFFFFFFF)
        12 -> p(0xFF2B211E, 0xFF45352F, 0xFFF0B27A, 0xFFFFF4EA)
        13 -> p(0xFFECE4D4, 0xFFFFF9EC, 0xFFC2502F)
        14 -> p(0xFFD9B48C, 0xFFFBEFD5, 0xFFA83A2C, 0xFF35231A)
        15 -> p(0xFF10142B, 0xFF262C4F, 0xFF9DB4FF, 0xFFFFFFFF)
        16 -> p(0xFFFFF3DC, 0xFFF5DFB4, 0xFFB23A5B, 0xFF33222A)
        17 -> p(0xFF0D0F14, 0xFF222733, 0xFFFF8A5B, 0xFFF4F1EC)
        18 -> p(0xFFEFE9FF, 0xFFDCD2FA, 0xFF5B3FD6, 0xFF211A3A)
        19 -> p(0xFFE9F7D9, 0xFFD3ECB8, 0xFF3F7D2E, 0xFF1F2A17)
        20 -> p(0xFFFFE9D6, 0xFFFFF8F0, 0xFF1F7A99, 0xFF2A2430)
        21 -> p(0xFF0B1714, 0xFF162C26, 0xFF42F5A7, 0xFFE6FFF4)
        22 -> p(0xFF120C1F, 0xFF251A3B, 0xFFFF4DA6, 0xFFF7EFFF)
        23 -> p(0xFF0A1420, 0xFF16283B, 0xFF5CF2C7, 0xFFEAFBF7)
        24 -> p(0xFFFFF1F6, 0xFFFFDCE8, 0xFFD93B7A, 0xFF331826)
        25 -> p(0xFFE8F6FF, 0xFFCDE9FC, 0xFF0077C2, 0xFF102433)
        26 -> p(0xFF1B1410, 0xFF30231C, 0xFFFFB454, 0xFFFFF4E6)
        else -> p(0xFFE3F1F0, 0xFFCFE4E3, 0xFF3F7375)
    }
}

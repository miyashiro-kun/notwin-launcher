package com.ian.notwin

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.nio.ByteBuffer

/**
 * Aliran layar beresolusi 1/8 yang terus siap, sehingga blur bisa dibuat seketika
 * saat menu dibuka. Frame hanya disimpan di memori.
 */
object LiveBlur {
    var active by mutableStateOf(false)
        private set
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private val handler by lazy { Handler(HandlerThread("live-blur").apply { start() }.looper) }
    private val lock = Any()
    private var frame: Bitmap? = null
    private var buffer: ByteBuffer? = null
    private var width = 0
    private var height = 0
    private var running = false

    /** Dipanggil dari FloatService setelah service berjenis mediaProjection. */
    fun start(ctx: Context, code: Int, data: Intent, stopped: () -> Unit) {
        release()
        val p = ctx.getSystemService(MediaProjectionManager::class.java).getMediaProjection(code, data) ?: return
        p.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                if (projection !== p) return
                release()
                stopped()
            }
        }, Handler(ctx.mainLooper))
        projection = p
        measure(ctx)
        // Android 14+: hanya boleh dibuat sekali per izin, jadi selanjutnya cukup ganti surface
        display = p.createVirtualDisplay("notwin-blur", width, height, ctx.resources.displayMetrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, null, null, handler)
        active = true
    }

    private fun measure(ctx: Context) {
        val m = android.util.DisplayMetrics()
        @Suppress("DEPRECATION")
        ctx.getSystemService(WindowManager::class.java).defaultDisplay.getRealMetrics(m)
        width = (m.widthPixels / GlassBlur.SCALE).coerceAtLeast(1)
        height = (m.heightPixels / GlassBlur.SCALE).coerceAtLeast(1)
    }

    /** Jalan selama tombol Start terlihat, berhenti selama menu atau launcher tampil. */
    fun run(on: Boolean) {
        val d = display ?: return
        if (on == running) return
        running = on
        if (on) attach(d) else detach(d)
    }

    fun resize(ctx: Context) {
        val d = display ?: return
        measure(ctx)
        d.resize(width, height, ctx.resources.displayMetrics.densityDpi)
        if (running) { detach(d); attach(d) }
    }

    private fun attach(d: VirtualDisplay) {
        val r = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
        r.setOnImageAvailableListener({ source ->
            runCatching {
                source.acquireLatestImage()?.use { image ->
                    val plane = image.planes[0]
                    val stride = plane.rowStride / plane.pixelStride
                    synchronized(lock) {
                        if (source !== reader) return@use
                        val size = plane.rowStride * image.height
                        val bytes = buffer?.takeIf { it.capacity() == size } ?: ByteBuffer.allocateDirect(size).also { buffer = it }
                        bytes.clear()
                        bytes.put(plane.buffer)
                        bytes.rewind()
                        val bitmap = frame?.takeIf { it.width == stride && it.height == image.height }
                            ?: Bitmap.createBitmap(stride, image.height, Bitmap.Config.ARGB_8888).also { frame = it }
                        bitmap.copyPixelsFromBuffer(bytes)
                    }
                }
            }
        }, handler)
        synchronized(lock) { reader = r; frame = null }
        d.surface = r.surface
    }

    private fun detach(d: VirtualDisplay) {
        d.surface = null
        synchronized(lock) { reader?.close(); reader = null; frame = null }
    }

    /** Frame terbaru yang sudah diburamkan. [hide] = posisi tombol Start (piksel layar). */
    fun snapshot(hide: Rect?): ImageBitmap? {
        val copy = synchronized(lock) {
            frame?.let { Bitmap.createBitmap(it, 0, 0, minOf(width, it.width), it.height).copy(Bitmap.Config.ARGB_8888, true) }
        } ?: return null
        if (hide != null) erase(copy, hide)
        return GlassBlur.blurred(copy).asImageBitmap()
    }

    /** Tombol selalu menempel di tepi: tutupi dengan warna di sebelah dalamnya. */
    private fun erase(b: Bitmap, r: Rect) {
        val s = GlassBlur.SCALE
        val left = (r.left / s - 1).coerceIn(0, b.width - 1)
        val right = (r.right / s + 1).coerceIn(0, b.width - 1)
        val from = if (left <= 1) (right + 1).coerceAtMost(b.width - 1) else (left - 1).coerceAtLeast(0)
        for (y in (r.top / s - 1).coerceAtLeast(0)..(r.bottom / s + 1).coerceAtMost(b.height - 1)) {
            val color = b.getPixel(from, y)
            for (x in left..right) b.setPixel(x, y, color)
        }
    }

    fun release() {
        val p = projection
        projection = null
        display?.let { detach(it); it.release() }
        display = null
        running = false
        active = false
        p?.stop()
    }
}

/** Activity tembus pandang untuk meminta izin rekam layar. */
class LiveBlurPermission : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ask = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data
            if (result.resultCode == Activity.RESULT_OK && data != null) startForegroundService(
                Intent(this, FloatService::class.java).setAction(FloatService.LIVE)
                    .putExtra("code", result.resultCode).putExtra("data", data),
            )
            finish()
        }
        if (savedInstanceState != null) return
        val manager = getSystemService(MediaProjectionManager::class.java)
        ask.launch(
            if (Build.VERSION.SDK_INT >= 34) manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
            else manager.createScreenCaptureIntent(),
        )
    }
}

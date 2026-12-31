package com.ian.notwin

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.util.Base64
import android.view.Display
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import android.app.WallpaperManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import android.view.ViewTreeObserver
import java.io.File

/** Blur buatan sendiri untuk perangkat tanpa blur antar-jendela. */
object GlassBlur {
    const val SCALE = 8 // wallpaper diperkecil dulu supaya blur ringan
    private const val COPY = "glass_wall"

    /** Wallpaper buram yang dipakai bersama oleh card Start dan taskbar. */
    var image by mutableStateOf<ImageBitmap?>(null)

    /** Izin baca wallpaper hanya bisa dipakai sampai Android 12L. */
    fun needsPermission(ctx: Context) = Build.VERSION.SDK_INT <= 32 &&
        ctx.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED

    /** Simpan salinan wallpaper home yang dipasang lewat Notwin (dipakai juga di Android 13). */
    fun keepCopy(ctx: Context, uri: Uri, id: Int) {
        runCatching {
            ctx.contentResolver.openInputStream(uri)!!.use { input ->
                File(ctx.filesDir, COPY).outputStream().use { input.copyTo(it) }
            }
            ctx.getSharedPreferences("notwin", Context.MODE_PRIVATE).edit().putInt("glassWallId", id).apply()
        }
    }

    fun load(ctx: Context, radius: Int): Bitmap? = runCatching {
        val wm = WallpaperManager.getInstance(ctx)
        if (wm.wallpaperInfo != null) return@runCatching null // live wallpaper tidak bisa dibaca
        val (w, h) = small(ctx)
        val source = source(ctx, wm, w, h) ?: return@runCatching null
        shrink(source, w, h, radius)
    }.getOrNull()

    private fun small(ctx: Context) = ctx.resources.displayMetrics.let {
        (it.widthPixels / SCALE).coerceAtLeast(1) to (it.heightPixels / SCALE).coerceAtLeast(1)
    }

    private fun shrink(source: Bitmap, w: Int, h: Int, radius: Int): Bitmap {
        // potong tengah mengikuti rasio layar, sekaligus perkecil
        val scale = maxOf(w.toFloat() / source.width, h.toFloat() / source.height)
        val cw = (w / scale).toInt().coerceIn(1, source.width)
        val ch = (h / scale).toInt().coerceIn(1, source.height)
        val left = (source.width - cw) / 2
        val top = (source.height - ch) / 2
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(source, Rect(left, top, left + cw, top + ch), Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
        blur(out, radius)
        return out
    }

    /** Isi layar (app lain) di belakang start menu melayang; null kalau kosong atau tidak bisa ditangkap. */
    var screen by mutableStateOf<ImageBitmap?>(null)

    /** true selama menu melayang memakai blur bawaan Android (realtime penuh). */
    var system by mutableStateOf(false)

    fun systemBlur(c: Context) = Build.VERSION.SDK_INT >= 31 &&
        c.getSystemService(android.view.WindowManager::class.java).isCrossWindowBlurEnabled

    fun blurred(bitmap: Bitmap) = bitmap.also {
        val radius = Theme.blur / SCALE
        if (radius > 0) blur(it, radius)
    }

    fun canCapture(c: Context) = Adb.paired || (Build.VERSION.SDK_INT >= 30 && DoubleTapSleep.allowed(c))

    /** Aksesibilitas (Android 11+) didahulukan, lalu screencap lewat ADB/root. */
    suspend fun capture(ctx: Context): ImageBitmap? {
        val shot = (if (Build.VERSION.SDK_INT >= 30) accessibilityShot() else null) ?: io { shellShot() }
        return shot?.let {
            io {
                val (w, h) = small(ctx)
                shrink(it, w, h, (Theme.blur / SCALE).coerceAtLeast(1)).asImageBitmap()
            }
        }
    }

    @androidx.annotation.RequiresApi(30)
    private suspend fun accessibilityShot(): Bitmap? {
        val service = SleepService.instance ?: return null
        return suspendCoroutine { done ->
            runCatching {
                service.takeScreenshot(Display.DEFAULT_DISPLAY, service.mainExecutor,
                    object : AccessibilityService.TakeScreenshotCallback {
                        override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                            val bitmap = runCatching {
                                result.hardwareBuffer.use { buffer ->
                                    Bitmap.wrapHardwareBuffer(buffer, result.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                                }
                            }.getOrNull()
                            done.resume(bitmap)
                        }
                        override fun onFailure(errorCode: Int) = done.resume(null)
                    })
            }.onFailure { done.resume(null) }
        }
    }

    private fun shellShot(): Bitmap? = runCatching {
        // base64 supaya data PNG tidak rusak saat lewat shell
        val process = Adb.shell("screencap -p | base64") ?: return@runCatching null
        val text = process.inputStream.readBytes()
        process.destroy()
        val png = Base64.decode(text, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(png, 0, png.size)
    }.getOrNull()

    @android.annotation.SuppressLint("MissingPermission")
    private fun source(ctx: Context, wm: WallpaperManager, w: Int, h: Int): Bitmap? {
        val file = File(ctx.filesDir, COPY)
        val savedId = ctx.getSharedPreferences("notwin", Context.MODE_PRIVATE).getInt("glassWallId", -1)
        // salinan hanya dipakai kalau wallpaper belum diganti dari luar
        if (file.exists() && savedId == wm.getWallpaperId(WallpaperManager.FLAG_SYSTEM)) {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, options)
            var sample = 1
            while (options.outWidth / (sample * 2) >= w && options.outHeight / (sample * 2) >= h) sample *= 2
            return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
        }
        if (Build.VERSION.SDK_INT > 32 || needsPermission(ctx)) return null
        return (wm.drawable as? BitmapDrawable)?.bitmap
    }

    /** Box blur 3 kali, hasilnya mendekati Gaussian. */
    private fun blur(bitmap: Bitmap, radius: Int) {
        val w = bitmap.width
        val h = bitmap.height
        val a = IntArray(w * h)
        val b = IntArray(w * h)
        bitmap.getPixels(a, 0, w, 0, 0, w, h)
        repeat(3) {
            pass(a, b, h, w, w, 1, radius) // mendatar
            pass(b, a, w, h, 1, w, radius) // tegak
        }
        bitmap.setPixels(a, 0, w, 0, 0, w, h)
    }

    private fun pass(src: IntArray, dst: IntArray, lines: Int, length: Int, lineStep: Int, step: Int, radius: Int) {
        val size = radius * 2 + 1
        for (line in 0 until lines) {
            val start = line * lineStep
            var r = 0
            var g = 0
            var b = 0
            for (i in -radius..radius) {
                val c = src[start + i.coerceIn(0, length - 1) * step]
                r += c shr 16 and 255; g += c shr 8 and 255; b += c and 255
            }
            for (i in 0 until length) {
                dst[start + i * step] = (255 shl 24) or (r / size shl 16) or (g / size shl 8) or (b / size)
                val add = src[start + (i + radius + 1).coerceAtMost(length - 1) * step]
                val drop = src[start + (i - radius).coerceAtLeast(0) * step]
                r += (add shr 16 and 255) - (drop shr 16 and 255)
                g += (add shr 8 and 255) - (drop shr 8 and 255)
                b += (add and 255) - (drop and 255)
            }
        }
    }
}

/** Memuat wallpaper buram; dimuat ulang saat menu dibuka atau pengaturan berubah. */
@Composable
fun GlassLoader(open: Boolean, refresh: Int) {
    val ctx = LocalContext.current
    val config = LocalConfiguration.current
    LaunchedEffect(open, refresh, config, Theme.glass, Theme.blur) {
        GlassBlur.image = if (Theme.glass && Theme.blur > 0)
            io { GlassBlur.load(ctx, (Theme.blur / GlassBlur.SCALE).coerceAtLeast(1))?.asImageBitmap() }
        else null
    }
}

/** Latar card: potongan wallpaper buram persis di belakang card, lalu warna kaca di atasnya. */
fun Modifier.glassSheet(color: Color): Modifier = composed {
    if (!Theme.glass) return@composed themeBg(color)
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var position by remember { mutableStateOf(Offset.Zero) }
    // cek posisi tiap frame yang digambar (animasi, geser, scroll); diam = tanpa beban
    val view = LocalView.current
    DisposableEffect(view) {
        val listener = ViewTreeObserver.OnPreDrawListener {
            coords?.takeIf { it.isAttached }?.let { position = it.positionInRoot() }
            true
        }
        view.viewTreeObserver.addOnPreDrawListener(listener)
        onDispose { view.viewTreeObserver.removeOnPreDrawListener(listener) }
    }
    onGloballyPositioned { coords = it; position = it.positionInRoot() }
        .drawBehind {
            if (GlassBlur.system) return@drawBehind
            val image = GlassBlur.screen ?: GlassBlur.image ?: return@drawBehind
            val root = coords?.takeIf { it.isAttached }?.findRootCoordinates()?.size ?: return@drawBehind
            val scale = maxOf(root.width.toFloat() / image.width, root.height.toFloat() / image.height)
            val w = (image.width * scale).roundToInt()
            val h = (image.height * scale).roundToInt()
            drawImage(
                image,
                dstOffset = IntOffset(
                    ((root.width - w) / 2 - position.x).roundToInt(),
                    ((root.height - h) / 2 - position.y).roundToInt(),
                ),
                dstSize = IntSize(w, h),
                filterQuality = FilterQuality.Low,
            )
        }
        .themeBg(color)
}

package com.ian.notwin

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.view.*
import android.view.animation.AccelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Muat semua pilihan tampilan; proses bisa hidup lagi tanpa MainActivity pernah dibuka. */
private fun loadStyles(c: Context) {
    val p = c.getSharedPreferences("notwin", Context.MODE_PRIVATE)
    Theme.load(p)
    ClockFont.load(c, p)
    Theme.hour = java.util.Calendar.getInstance()[java.util.Calendar.HOUR_OF_DAY]
    IconStyle.load(p); WeatherStyle.load(p); ClockStyle.load(p); StartStyle.load(p)
    MusicStyle.load(p); StartLayout.load(p); MenuAnim.load(p); QueueStyle.load(p)
}

object FloatStart {
    var enabled by mutableStateOf(false)
        private set
    var liveBlur by mutableStateOf(true)
        private set

    private fun prefs(c: Context) = c.getSharedPreferences("notwin", Context.MODE_PRIVATE)

    /** Jalankan atau hentikan layanan sesuai pilihan dan izin saat ini. */
    fun sync(c: Context) {
        val p = prefs(c)
        enabled = p.getBoolean("floatStart", false)
        liveBlur = p.getBoolean("floatLiveBlur", true)
        val service = Intent(c, FloatService::class.java)
        if (enabled && Settings.canDrawOverlays(c)) runCatching { c.startForegroundService(service) }
        else c.stopService(service)
    }

    fun toggle(c: Context) {
        val allowed = Settings.canDrawOverlays(c)
        val on = !(enabled && allowed)
        prefs(c).edit().putBoolean("floatStart", on).apply()
        sync(c)
        if (on && !allowed) {
            Toast.makeText(c, tr("Izinkan Notwin tampil di atas aplikasi lain"), Toast.LENGTH_LONG).show()
            runCatching {
                c.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${c.packageName}")))
            }
        } else if (on) Toast.makeText(c, tr("Tombol Start muncul saat kamu membuka aplikasi lain"), Toast.LENGTH_LONG).show()
    }

    fun toggleLiveBlur(c: Context) {
        val on = !liveBlur
        liveBlur = on
        prefs(c).edit().putBoolean("floatLiveBlur", on).apply()
        FloatService.refresh()
    }
}

/** Hasil muat terakhir, supaya menu melayang langsung terisi. */
private object AppCache {
    var apps: List<App> = emptyList()
    var recent: List<String> = emptyList()
}

/** ComposeView di luar Activity butuh pemilik lifecycle sendiri. */
private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry
    init {
        saved.performRestore(null)
        registry.currentState = Lifecycle.State.RESUMED
    }
    fun destroy() { registry.currentState = Lifecycle.State.DESTROYED }
}

class FloatService : Service() {
    private var bubble: View? = null
    private var face: View? = null
    private var appeared = false
    private val owner by lazy { OverlayOwner() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        loadStyles(this)
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("float", "Floating Start", NotificationManager.IMPORTANCE_MIN))
        foreground(false)
        instance = this
        if (Settings.canDrawOverlays(this)) addBubble() else stopSelf()
        // siapkan daftar app dan ikon sebelum tombol pertama kali ditekan
        scope.launch {
            AppCache.apps = io { loadApps(this@FloatService) }
            AppCache.recent = io { recentPackages(this@FloatService) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == LIVE) startLive(intent)
        update()
        return START_STICKY
    }

    private fun foreground(live: Boolean, lost: Boolean = false) {
        val note = Notification.Builder(this, "float")
            .setSmallIcon(R.drawable.ic_fg)
            .setContentTitle(if (lost) "Blur live berhenti, ketuk untuk aktifkan" else "Floating Start aktif")
            .setOngoing(true)
        if (lost) note.setContentIntent(PendingIntent.getActivity(this, 1,
            Intent(this, LiveBlurPermission::class.java), PendingIntent.FLAG_IMMUTABLE))
        if (Build.VERSION.SDK_INT >= 34) startForeground(7, note.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or
            (if (live) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION else 0))
        else startForeground(7, note.build())
    }

    private fun startLive(intent: Intent) {
        @Suppress("DEPRECATION")
        val data = intent.getParcelableExtra<Intent>("data") ?: return
        runCatching {
            foreground(true)
            LiveBlur.start(this, intent.getIntExtra("code", 0), data) { foreground(false, lost = true) }
        }.onFailure { Toast.makeText(this, "Blur live gagal dimulai", Toast.LENGTH_LONG).show() }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        LiveBlur.resize(this)
    }

    /** Posisi tombol di layar, untuk dihapus dari frame. */
    private fun bubbleBounds() = bubble?.takeIf { it.isShown }?.let {
        val at = IntArray(2)
        it.getLocationOnScreen(at)
        android.graphics.Rect(at[0], at[1], at[0] + it.width, at[1] + it.height)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun addBubble() {
        val window = getSystemService(WindowManager::class.java)
        val prefs = getSharedPreferences("notwin", MODE_PRIVATE)
        val density = resources.displayMetrics.density
        val size = (56 * density).toInt()
        val params = WindowManager.LayoutParams(
            size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }
        // tombol selalu menempel di tepi: floatX hanya menandai kiri (0) atau kanan
        fun place() {
            val screen = resources.displayMetrics
            params.x = if (prefs.getInt("floatX", 0) > 0) screen.widthPixels - size else 0
            params.y = prefs.getInt("floatY", screen.heightPixels / 2).coerceIn(0, screen.heightPixels - size)
        }
        place()
        val slop = ViewConfiguration.get(this).scaledTouchSlop

        // seluruh sentuhan ditangani di sini: ketuk membuka, geser memindahkan
        val root = object : FrameLayout(this) {
            private var downX = 0f
            private var downY = 0f
            private var startX = 0
            private var startY = 0
            private var dragging = false
            private var snap: ValueAnimator? = null

            /** Meluncur ke tepi: cepat di awal lalu melambat halus. */
            private fun glide(to: Int) {
                val self: View = this
                snap = ValueAnimator.ofInt(params.x, to).apply {
                    duration = if (PowerSaver.on) 0L else 420L
                    interpolator = PathInterpolator(.05f, .7f, .1f, 1f)
                    addUpdateListener {
                        params.x = it.animatedValue as Int
                        if (isAttachedToWindow) window.updateViewLayout(self, params)
                    }
                    start()
                }
            }

            /** Layar diputar: pindah ke tepi yang sama pada ukuran layar baru. */
            override fun onConfigurationChanged(newConfig: Configuration) {
                super.onConfigurationChanged(newConfig)
                snap?.cancel()
                place()
                if (isAttachedToWindow) window.updateViewLayout(this, params)
            }

            override fun onDetachedFromWindow() {
                snap?.cancel()
                super.onDetachedFromWindow()
            }
            override fun onInterceptTouchEvent(e: MotionEvent) = true
            override fun onTouchEvent(e: MotionEvent): Boolean {
                // sedang menghilang: jangan terima sentuhan baru
                if (!appeared && e.actionMasked == MotionEvent.ACTION_DOWN) return false
                val screen = resources.displayMetrics
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        snap?.cancel()  // bisa ditangkap lagi saat masih meluncur
                        downX = e.rawX; downY = e.rawY
                        startX = params.x; startY = params.y
                        dragging = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - downX
                        val dy = e.rawY - downY
                        if (dragging || kotlin.math.hypot(dx, dy) > slop) {
                            dragging = true
                            params.x = (startX + dx).toInt().coerceIn(0, screen.widthPixels - size)
                            params.y = (startY + dy).toInt().coerceIn(0, screen.heightPixels - size)
                            window.updateViewLayout(this, params)
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        // menempel ke tepi terdekat, juga kalau luncuran sebelumnya baru saja ditangkap
                        val middle = (screen.widthPixels - size) / 2
                        val edge = if (params.x < middle) 0 else screen.widthPixels - size
                        if (params.x != edge) glide(edge)
                        if (dragging) {
                            prefs.edit().putInt("floatX", edge).putInt("floatY", params.y).apply()
                        } else if (e.actionMasked == MotionEvent.ACTION_UP) openMenu()
                    }
                }
                return true
            }
        }
        root.setViewTreeLifecycleOwner(owner)
        root.setViewTreeSavedStateRegistryOwner(owner)
        root.contentDescription = "Start"
        val content = ComposeView(this).apply {
            // mulai dari keadaan tersembunyi, dimunculkan lewat update()
            alpha = 0f; scaleX = HIDDEN_SCALE; scaleY = HIDDEN_SCALE; rotation = HIDDEN_TURN
            setContent {
                MaterialTheme(colorScheme = appColors()) {
                    Box(Modifier.fillMaxSize().padding(4.dp).slab(RoundedCornerShape(18.dp), Purple), Alignment.Center) {
                        StartGlyph(StartStyle.selected, OnAccent, Modifier.size(30.dp))
                    }
                }
            }
        }
        root.addView(content)
        root.visibility = View.GONE
        runCatching { window.addView(root, params); bubble = root; face = content }.onFailure { stopSelf() }
        update()
    }

    private val scope = MainScope()
    private var opening = false

    /** Tema Glass: layar ditangkap dulu, sebelum menu menutupi app yang sedang dibuka. */
    private fun openMenu() {
        if (opening) return
        opening = true
        scope.launch {
            GlassBlur.screen = null
            val wanted = FloatStart.liveBlur && Theme.glass && Theme.blur > 0 && !GlassBlur.systemBlur(this@FloatService)
            if (wanted && LiveBlur.active) {
                // frame sudah siap: tanpa jeda dan tanpa screenshot
                GlassBlur.screen = LiveBlur.snapshot(bubbleBounds())
            }
            startActivity(Intent(this@FloatService, FloatMenuActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            opening = false
        }
    }

    /** Tombol disembunyikan selama launcher atau start menu melayang sedang tampil. */
    private fun update() {
        val root = bubble ?: return
        val icon = face ?: return
        val show = !Screen.shown
        LiveBlur.run(show && FloatStart.liveBlur && Theme.glass && Theme.blur > 0 && !GlassBlur.systemBlur(this))
        if (show == appeared) return
        appeared = show
        // dibatalkan dulu agar buka-tutup cepat berlanjut mulus dari posisi terakhir
        icon.animate().cancel()
        if (show) {
            root.visibility = View.VISIBLE
            icon.animate().alpha(1f).scaleX(1f).scaleY(1f).rotation(0f)
                .setStartDelay(if (PowerSaver.on) 0L else 60L).setDuration(if (PowerSaver.on) 0L else 320L).setInterpolator(OvershootInterpolator(1.6f))
                .withLayer()
        } else {
            icon.animate().alpha(0f).scaleX(HIDDEN_SCALE).scaleY(HIDDEN_SCALE).rotation(HIDDEN_TURN)
                .setStartDelay(0).setDuration(if (PowerSaver.on) 0L else 200L).setInterpolator(AccelerateInterpolator())
                .withLayer()
                // jendelanya baru dilepas dari layar setelah animasi selesai
                .withEndAction { root.visibility = View.GONE }
        }
    }

    override fun onDestroy() {
        bubble?.let { runCatching { getSystemService(WindowManager::class.java).removeView(it) } }
        bubble = null
        face = null
        appeared = false
        owner.destroy()
        LiveBlur.release()
        scope.cancel()
        instance = null
        super.onDestroy()
    }

    companion object {
        const val LIVE = "com.ian.notwin.LIVE_BLUR"
        private const val HIDDEN_SCALE = .3f
        private const val HIDDEN_TURN = -60f
        private var instance: FloatService? = null
        fun refresh() { instance?.update() }
    }
}

/** Activity tembus pandang: start menu dan taskbar tampil di atas aplikasi yang sedang dibuka. */
class FloatMenuActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadStyles(this)
        enableEdgeToEdge()
        // animasi jendela bawaan dimatikan, geraknya diatur sendiri di bawah
        window.setWindowAnimations(0)
        // blur oleh sistem bila didukung: realtime, tanpa tangkapan layar
        GlassBlur.system = FloatStart.liveBlur && Theme.glass && Theme.blur > 0 && GlassBlur.systemBlur(this)
        if (GlassBlur.system && Build.VERSION.SDK_INT >= 31) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply { blurBehindRadius = Theme.blur }
        }
        setContent { MaterialTheme(colorScheme = appColors()) { Content() } }
    }

    override fun onStart() { super.onStart(); Screen.enter() }
    @Suppress("DEPRECATION")
    override fun finish() { super.finish(); overridePendingTransition(0, 0) }
    override fun onStop() {
        super.onStop()
        PlayerPanel.open = false
        Screen.leave()
        if (!isChangingConfigurations) { GlassBlur.screen = null; GlassBlur.system = false; finish() }
    }

    private fun launch(pkg: String) {
        packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish() }
    }

    /** Halaman yang hanya ada di launcher dibuka lewat MainActivity. */
    private fun openPage(page: String) {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("page", page))
        finish()
    }

    @Composable
    private fun Content() {
        val prefs = remember { getSharedPreferences("notwin", MODE_PRIVATE) }
        var open by remember { mutableStateOf(false) }
        var query by remember { mutableStateOf("") }
        var focusSearch by remember { mutableIntStateOf(0) }
        var version by remember { mutableIntStateOf(0) }
        val scope = rememberCoroutineScope()
        val apps by produceState(AppCache.apps) { value = io { loadApps(this@FloatMenuActivity) }.also { AppCache.apps = it } }
        val recent by produceState(AppCache.recent) { value = io { recentPackages(this@FloatMenuActivity) }.also { AppCache.recent = it } }
        val byPkg = apps.associateBy { it.pkg }
        LaunchedEffect(Unit) { open = true }
        // 0 = taskbar di bawah layar, 1 = di tempatnya
        val rise by animateFloatAsState(
            if (open) 1f else 0f,
            if (open) tween(380, easing = CubicBezierEasing(.05f, .7f, .1f, 1f)) else tween(240, easing = FastOutLinearInEasing),
            label = "taskbar",
        )
        fun close() {
            scope.launch {
                open = false
                if (!PowerSaver.on) delay(260)
                finish()
            }
        }
        BackHandler { close() }
        GlassLoader(open, 0) // cadangan wallpaper buram kalau layar tidak bisa ditangkap

        CompositionLocalProvider(LocalCovered provides (PlayerPanel.open && PlayerPanel.hero == null)) {
            Column(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black.copy(alpha = .3f * rise)) }.safeDrawingPadding()) {
                Box(
                    Modifier.weight(1f).fillMaxWidth().pointerInput(Unit) { detectTapGestures { close() } },
                    Alignment.BottomCenter,
                ) {
                    var settled by remember { mutableStateOf(false) }
                    WithNotifs(open, settled) {
                        MenuAnimator(open, MenuAnim.selected, { settled = it }) {
                            StartMenu(
                                apps, recent.mapNotNull { byPkg[it] }, prefs, version, query, { query = it }, focusSearch, ::launch,
                                { openPage("picker") }, { openPage("settings") }, { version++ }, { openPage("detail") }, { openPage("layouts") },
                            )
                        }
                    }
                }
                Row(
                    // jarak ekstra supaya mulai benar-benar di luar layar, melewati bilah navigasi
                    Modifier.graphicsLayer { translationY = (1f - rise) * (size.height + 80.dp.toPx()) }
                        .padding(Gap).fillMaxWidth()
                        .then(
                            if (Theme.glass) Modifier.clip(RoundedCornerShape(26.dp)).glassSheet(Tile).glassEdge(RoundedCornerShape(26.dp))
                            else Modifier.slab(RoundedCornerShape(26.dp), Tile),
                        ).padding(8.dp),
                    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(48.dp).slab(RoundedCornerShape(24.dp), Purple).clickable { close() }, Alignment.Center) {
                        StartGlyph(StartStyle.selected, OnAccent, Modifier.size(30.dp))
                    }
                    Row(
                        Modifier.width(108.dp).height(48.dp).slab(Round, lerp(Tile, Dark, .12f))
                            .clickable { open = true; focusSearch++ }.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Ic.Search, null, Modifier.size(20.dp), Dark)
                        Text("Cari", Modifier.padding(start = 10.dp), color = Dark)
                    }
                    LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(recent.mapNotNull { byPkg[it] }, key = { it.pkg }) { app ->
                            Box(
                                Modifier.size(40.dp).slab(RoundedCornerShape(14.dp), Picked).clickable { launch(app.pkg) },
                                Alignment.Center,
                            ) { Image(app.icon, app.label, Modifier.size(28.dp).appIcon()) }
                        }
                    }
                }
            }
        }
        if (PlayerPanel.open) PlayerSheet()
    }
}

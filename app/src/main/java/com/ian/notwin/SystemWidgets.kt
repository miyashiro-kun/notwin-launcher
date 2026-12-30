package com.ian.notwin

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.foundation.Image
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.core.graphics.drawable.toBitmap
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.ceil

/** Widget Android milik aplikasi lain: pilih, minta izin, konfigurasi, tampilkan. */
object SystemWidgets {
    private const val BIND = 701
    private const val CONFIGURE = 702
    var picking by mutableStateOf(false)
    private var host: AppWidgetHost? = null
    private var pending = -1

    private fun host(c: Context) = host ?: AppWidgetHost(c.applicationContext, 1).also { host = it }
    fun start(c: Context) { runCatching { host(c).startListening() } }
    fun stop(c: Context) { runCatching { host(c).stopListening() } }
    fun view(c: Context, id: Int, info: AppWidgetProviderInfo) = host(c).createView(c, id, info)
    fun delete(id: Int) { runCatching { host?.deleteAppWidgetId(id) } }

    fun pick(a: Activity, info: AppWidgetProviderInfo) {
        picking = false
        pending = host(a).allocateAppWidgetId()
        if (AppWidgetManager.getInstance(a).bindAppWidgetIdIfAllowed(pending, info.profile, info.provider, null)) configure(a)
        else runCatching {
            a.startActivityForResult(Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pending)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider), BIND)
        }.onFailure { cancel(a, "Tidak bisa dibuka") }
    }

    private fun configure(a: Activity) {
        val info = AppWidgetManager.getInstance(a).getAppWidgetInfo(pending) ?: return cancel(a, "Widget gagal ditambahkan")
        if (info.configure == null) return place(a, info)
        runCatching { host(a).startAppWidgetConfigureActivityForResult(a, pending, 0, CONFIGURE, null) }
            .onFailure { cancel(a, "Widget gagal ditambahkan") }
    }

    private fun place(a: Activity, info: AppWidgetProviderInfo) {
        val density = a.resources.displayMetrics.density
        fun cells(px: Int, max: Int) = ceil(px / density / 72f).toInt().coerceIn(1, max)
        val id = pending.toString()
        val item = HomeStore.spot("sys", id, cells(info.minWidth, HomeStore.cols), cells(info.minHeight, HomeStore.rows))
            ?: HomeStore.spot("sys", id, 2, 2) ?: HomeStore.spot("sys", id, 1, 1)
            ?: return cancel(a, "Layar utama penuh")
        HomeStore.add(item)
        pending = -1
    }

    private fun cancel(c: Context, why: String?) {
        if (pending >= 0) delete(pending)
        pending = -1
        if (why != null) Toast.makeText(c, tr(why), Toast.LENGTH_SHORT).show()
    }

    fun result(a: Activity, request: Int, code: Int) {
        if ((request != BIND && request != CONFIGURE) || pending < 0) return
        if (code != Activity.RESULT_OK) return cancel(a, null)
        if (request == BIND) configure(a)
        else AppWidgetManager.getInstance(a).getAppWidgetInfo(pending)?.let { place(a, it) }
    }
}

@Composable
fun SystemWidgetBody(id: Int) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val w = maxWidth.value.toInt()
    val h = maxHeight.value.toInt()
    val context = LocalContext.current
    val manager = AppWidgetManager.getInstance(context)
    val info = remember(id) { manager.getAppWidgetInfo(id) }
    if (info == null) Text("Widget tidak tersedia")
    else AndroidView(
        factory = { SystemWidgets.view(context, id, info) },
        modifier = Modifier.fillMaxSize(),
        update = { @Suppress("DEPRECATION") it.updateAppWidgetSize(null, w, h, w, h) },
    )
}

@Composable
fun SystemWidgetPicker() {
    if (!SystemWidgets.picking) return
    val activity = LocalContext.current as Activity
    val pm = activity.packageManager
    // dikelompokkan per aplikasi, urut nama
    val groups = remember {
        AppWidgetManager.getInstance(activity).installedProviders.groupBy { it.provider.packageName }
            .map { (pkg, list) ->
                val name = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
                name to list
            }.sortedBy { it.first.lowercase() }
    }
    FullDialog({ SystemWidgets.picking = false }) {
        Surface(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.safeDrawingPadding().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item { TopBar({ SystemWidgets.picking = false }) }
                item { Text("Widget aplikasi", style = MaterialTheme.typography.headlineSmall) }
                groups.forEach { (app, list) ->
                    item { Text(app, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium) }
                    items(list) { info ->
                        Card(Modifier.fillMaxWidth()) {
                            Box {
                                Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Preview(info)
                                    Text(info.loadLabel(pm), Modifier.padding(top = 8.dp))
                                }
                                // lapisan di atas preview, supaya ketukan selalu memilih
                                Box(Modifier.matchParentSize().clickable { SystemWidgets.pick(activity, info) })
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Preview dari pembuat widget: layout (Android 12+), lalu gambar, terakhir ikon. */
@Composable
private fun Preview(info: AppWidgetProviderInfo) {
    val context = LocalContext.current
    val size = Modifier.fillMaxWidth().height(160.dp)
    val live = remember(info.provider) {
        if (Build.VERSION.SDK_INT >= 31 && info.previewLayout != 0) runCatching {
            RemoteViews(info.provider.packageName, info.previewLayout).apply(context.applicationContext, FrameLayout(context))
        }.getOrNull() else null
    }
    if (live != null) AndroidView({ FrameLayout(it).apply { addView(live) } }, size)
    else {
        val image = remember(info.provider) {
            runCatching {
                val dpi = context.resources.displayMetrics.densityDpi
                (info.loadPreviewImage(context, dpi) ?: info.loadIcon(context, dpi))?.toBitmap()?.asImageBitmap()
            }.getOrNull()
        }
        if (image != null) Image(image, null, size, contentScale = ContentScale.Fit)
    }
}

package com.ian.notwin

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.*
import android.graphics.drawable.Drawable
import android.util.Xml
import androidx.compose.runtime.*
import androidx.core.graphics.drawable.toBitmap
import org.xmlpull.v1.XmlPullParser

/** Icon pack format ADW/Nova (appfilter.xml), dipakai hampir semua pack di Play Store. */
object IconPack {
    /** Nama paket pack yang dipakai; kosong berarti ikon bawaan. */
    var selected by mutableStateOf("")

    private class Pack(
        val name: String, val stamp: Long, val res: Resources, val map: Map<String, String>,
        val backs: List<String>, val mask: String?, val upon: String?, val scale: Float,
    ) {
        @Suppress("DiscouragedApi", "DEPRECATION")
        fun drawable(item: String?): Drawable? {
            if (item == null) return null
            val id = res.getIdentifier(item, "drawable", name)
            return if (id == 0) null else runCatching { res.getDrawable(id, null) }.getOrNull()
        }
    }

    private var cache: Pack? = null
    private val themes = listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME", "com.gau.go.launcherex.theme")

    /** Pasangan (paket, nama) semua icon pack yang terpasang. */
    fun installed(c: Context): List<Pair<String, String>> {
        val pm = c.packageManager
        return themes.flatMap { pm.queryIntentActivities(Intent(it), 0) }
            .distinctBy { it.activityInfo.packageName }
            .map { it.activityInfo.packageName to it.activityInfo.applicationInfo.loadLabel(pm).toString() }
            .sortedBy { it.second.lowercase() }
    }

    @Synchronized
    private fun pack(c: Context): Pack? {
        val name = selected
        if (name.isEmpty()) return null
        val stamp = runCatching { c.packageManager.getPackageInfo(name, 0).lastUpdateTime }.getOrNull() ?: return null
        cache?.let { if (it.name == name && it.stamp == stamp) return it }
        return runCatching { read(c, name, stamp) }.getOrNull().also { cache = it }
    }

    @Suppress("DiscouragedApi")
    private fun read(c: Context, name: String, stamp: Long): Pack {
        val res = c.packageManager.getResourcesForApplication(name)
        val id = res.getIdentifier("appfilter", "xml", name)
        val stream = if (id == 0) res.assets.open("appfilter.xml") else null
        val parser: XmlPullParser = if (stream == null) res.getXml(id) else Xml.newPullParser().apply { setInput(stream, null) }
        val map = HashMap<String, String>()
        val backs = ArrayList<String>()
        var mask: String? = null
        var upon: String? = null
        var scale = 1f
        fun images() = (0 until parser.attributeCount)
            .filter { parser.getAttributeName(it).startsWith("img") }.map { parser.getAttributeValue(it) }
        try {
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType != XmlPullParser.START_TAG) continue
                when (parser.name) {
                    "item" -> {
                        val component = parser.getAttributeValue(null, "component")
                        val drawable = parser.getAttributeValue(null, "drawable")
                        if (component != null && drawable != null)
                            map[component.substringAfter('{').substringBefore('}')] = drawable
                    }
                    "iconback" -> backs += images()
                    "iconmask" -> mask = images().firstOrNull()
                    "iconupon" -> upon = images().firstOrNull()
                    "scale" -> scale = parser.getAttributeValue(null, "factor")?.toFloatOrNull() ?: 1f
                }
            }
        } finally {
            stream?.close()
        }
        return Pack(name, stamp, res, map, backs, mask, upon, scale)
    }

    /**
     * Ikon dari pack untuk [component]. Aplikasi yang tidak ada di pack memakai ikon asli ([base])
     * yang dibingkai gaya pack. null berarti tidak ada pack yang aktif.
     */
    fun icon(c: Context, component: ComponentName, base: Drawable, size: Int = 144): Bitmap? {
        val p = pack(c) ?: return null
        val full = "${component.packageName}/${component.className}"
        p.drawable(p.map[full])?.let { return it.toBitmap(size, size) }

        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val back = if (p.backs.isEmpty()) null else p.drawable(p.backs[(full.hashCode() and 0x7fffffff) % p.backs.size])
        val scale = if (back == null) 1f else p.scale.coerceIn(.3f, 1f)
        val inner = (size * scale).toInt().coerceAtLeast(1)
        val layer = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val art = Canvas(layer)
        art.drawBitmap(base.toBitmap(inner, inner), (size - inner) / 2f, (size - inner) / 2f, paint)
        p.drawable(p.mask)?.let {
            val cut = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
            art.drawBitmap(it.toBitmap(size, size), 0f, 0f, cut)
        }
        if (back == null && p.mask == null) {
            // pack tanpa bingkai: ikon asli dibulatkan supaya tetap serasi
            val circle = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(layer, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
            canvas.drawCircle(size / 2f, size / 2f, size / 2f, circle)
        } else {
            back?.let { canvas.drawBitmap(it.toBitmap(size, size), 0f, 0f, paint) }
            canvas.drawBitmap(layer, 0f, 0f, paint)
        }
        p.drawable(p.upon)?.let { canvas.drawBitmap(it.toBitmap(size, size), 0f, 0f, paint) }
        return out
    }

    /** Ikon sebuah paket untuk notifikasi: dari pack kalau aktif, selain itu gaya ikon biasa. */
    fun forPackage(c: Context, pkg: String): Bitmap? = runCatching {
        val base = c.packageManager.getApplicationIcon(pkg)
        val component = c.packageManager.getLaunchIntentForPackage(pkg)?.component
        component?.let { icon(c, it, base) } ?: base.styledIcon(c)
    }.getOrNull()
}

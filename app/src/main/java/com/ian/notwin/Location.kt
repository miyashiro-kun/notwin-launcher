package com.ian.notwin

import androidx.compose.ui.graphics.Color
import android.annotation.SuppressLint
import android.content.Context
import android.view.ViewGroup
import android.content.SharedPreferences
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/** Leaflet disertakan di assets, jadi hanya gambar petanya yang butuh internet. */
private fun mapHtml(c: Context, lat: Double, lon: Double): String {
    fun asset(name: String) = c.assets.open(name).bufferedReader().use { it.readText() }
    val page = """
<!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1,user-scalable=no">
<style>/*CSS*/
#m{position:fixed;top:0;right:0;bottom:0;left:0}
#e{position:fixed;left:8px;right:8px;top:8px;z-index:999;background:#fff;color:#b00;padding:8px;border-radius:12px;display:none;font:14px sans-serif}</style>
<div id="m"></div><div id="e">Peta gagal dimuat. Periksa koneksi internet.</div>
<script>/*JS*/</script>
<script>
var map=L.map('m').setView([$lat,$lon],11);
var tiles=L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',{maxZoom:19,attribution:'&copy; OpenStreetMap'}).addTo(map);
var e=document.getElementById('e');
tiles.on('tileerror',function(){e.style.display='block'});
tiles.on('tileload',function(){e.style.display='none'});
var mark=L.circleMarker([$lat,$lon],{radius:10,color:'#d93025',fillOpacity:.6}).addTo(map);
map.on('click',function(ev){var p=ev.latlng.wrap();mark.setLatLng(ev.latlng);Android.pick(p.lat,p.lng)});
window.addEventListener('resize',function(){map.invalidateSize()});
</script>
"""
    return page.replace("/*CSS*/", asset("leaflet.css")).replace("/*JS*/", asset("leaflet.js"))
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WeatherLocationScreen(prefs: SharedPreferences, changed: () -> Unit, close: () -> Unit) {
    val ctx = LocalContext.current
    var lat by remember { mutableStateOf(prefs.getString("lat", "-7.09")!!) }
    var lon by remember { mutableStateOf(prefs.getString("lon", "110.92")!!) }
    var useMap by remember { mutableStateOf(false) }
    fun number(s: String) = s.trim().replace(',', '.').toDoubleOrNull()
    val la = number(lat)?.takeIf { it in -90.0..90.0 }
    val lo = number(lon)?.takeIf { it in -180.0..180.0 }

    BackHandler(onBack = close)
    Surface(Modifier.fillMaxSize().themeBg(PageBg), color = if (Theme.gradient) Color.Transparent else PageBg,
        contentColor = MaterialTheme.colorScheme.onSurface) {
        val scroll = rememberScrollState()
        // isian koordinat bisa digulir di layar pendek; peta mengisi sisa tinggi
        Column(
            Modifier.safeDrawingPadding().imePadding().then(if (useMap) Modifier else Modifier.verticalScroll(scroll)).padding(16.dp),
            Arrangement.spacedBy(12.dp),
        ) {
            TopBar(close)
            PageTitle("Lokasi cuaca", "Ketik koordinat atau pilih di peta")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!useMap, { useMap = false }, { Text("Latitude & longitude") })
                FilterChip(useMap, { useMap = true }, { Text("Pilih di peta") })
            }
            if (useMap) {
                AndroidView(
                    factory = { c ->
                        WebView(c).apply {
                            // tanpa ini tinggi WebView mengikuti isi (0) dan peta tampak putih
                            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                            settings.javaScriptEnabled = true
                            settings.userAgentString += " Notwin/1.0"
                            webViewClient = WebViewClient()
                            addJavascriptInterface(object {
                                @JavascriptInterface
                                fun pick(a: Double, b: Double) {
                                    lat = "%.5f".format(java.util.Locale.US, a)
                                    lon = "%.5f".format(java.util.Locale.US, b)
                                }
                            }, "Android")
                            loadDataWithBaseURL("https://com.ian.notwin/", mapHtml(c, la ?: -7.09, lo ?: 110.92), "text/html", "utf-8", null)
                        }
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    onRelease = { it.destroy() },
                )
                Text("Ketuk peta untuk memilih: $lat, $lon")
            } else {
                val keys = KeyboardOptions(keyboardType = KeyboardType.Text)
                OutlinedTextField(lat, { lat = it }, Modifier.fillMaxWidth(), label = { Text("Latitude") },
                    isError = la == null, singleLine = true, keyboardOptions = keys)
                OutlinedTextField(lon, { lon = it }, Modifier.fillMaxWidth(), label = { Text("Longitude") },
                    isError = lo == null, singleLine = true, keyboardOptions = keys)
                Spacer(Modifier.weight(1f))
            }
            Button({
                prefs.edit().putString("lat", la.toString()).putString("lon", lo.toString()).apply()
                changed()
                Toast.makeText(ctx, tr("Lokasi disimpan"), Toast.LENGTH_SHORT).show()
                close()
            }, Modifier.fillMaxWidth(), enabled = la != null && lo != null) { Text("Simpan lokasi") }
        }
    }
}

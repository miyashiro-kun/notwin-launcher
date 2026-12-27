package com.ian.notwin

import android.annotation.SuppressLint
import android.content.SharedPreferences
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

private fun mapHtml(lat: Double, lon: Double) = """
<!doctype html><meta name="viewport" content="width=device-width,initial-scale=1,user-scalable=no">
<link rel="stylesheet" href="https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.9.4/leaflet.min.css">
<script src="https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.9.4/leaflet.min.js"></script>
<style>html,body,#m{height:100%;margin:0}</style><div id="m"></div>
<script>
var map=L.map('m').setView([$lat,$lon],11);
L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',{maxZoom:19,attribution:'&copy; OpenStreetMap'}).addTo(map);
var mark=L.circleMarker([$lat,$lon],{radius:10,color:'#d93025',fillOpacity:.6}).addTo(map);
map.on('click',function(e){var p=e.latlng.wrap();mark.setLatLng(e.latlng);Android.pick(p.lat,p.lng)});
</script>
"""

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
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().imePadding().padding(20.dp), Arrangement.spacedBy(12.dp)) {
            TextButton(close) { Text("‹ Kembali") }
            Text("Lokasi cuaca", style = MaterialTheme.typography.headlineMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!useMap, { useMap = false }, { Text("Latitude & longitude") })
                FilterChip(useMap, { useMap = true }, { Text("Pilih di peta") })
            }
            if (useMap) {
                AndroidView(
                    factory = { c ->
                        WebView(c).apply {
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
                            loadDataWithBaseURL("https://com.ian.notwin/", mapHtml(la ?: -7.09, lo ?: 110.92), "text/html", "utf-8", null)
                        }
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth().clip(Soft),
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
                Toast.makeText(ctx, "Lokasi disimpan", Toast.LENGTH_SHORT).show()
                close()
            }, Modifier.fillMaxWidth(), enabled = la != null && lo != null) { Text("Simpan lokasi") }
        }
    }
}

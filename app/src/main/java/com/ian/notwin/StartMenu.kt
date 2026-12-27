package com.ian.notwin

import android.content.*
import android.media.AudioManager
import android.view.KeyEvent
import android.widget.Toast
import android.media.MediaMetadata
import android.media.session.PlaybackState
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import java.util.Calendar
import kotlin.math.*

val Purple = Color(0xFF6A4C9C)
val Dark = Color(0xFF615670)
val Menu = Color(0xF2D8C8EE)
val Card = Color(0xB3F1EAFB)
val Round = RoundedCornerShape(50)
val Soft = RoundedCornerShape(24.dp)

suspend fun <T> io(block: () -> T) = withContext(Dispatchers.IO) { block() }
fun Modifier.tap(onTap: () -> Unit) = pointerInput(Unit) { detectTapGestures { onTap() } }

@Composable
fun Pill(text: String, modifier: Modifier, dark: Boolean = false, onClick: () -> Unit) {
    Box(modifier.clip(Round).background(if (dark) Dark else Card).clickable(onClick = onClick), Alignment.Center) {
        Text(text, color = if (dark) Color.White else Dark, maxLines = 1)
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
fun AppItem(app: App, onLongClick: () -> Unit, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(app.icon, null, Modifier.size(42.dp).clip(Round))
        Text(app.label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Dark)
    }
}

@Composable
fun StartMenu(
    apps: List<App>, prefs: SharedPreferences, version: Int, query: String, onQuery: (String) -> Unit,
    focusSearch: Boolean, launch: (String) -> Unit, openPicker: () -> Unit, openSettings: () -> Unit, changed: () -> Unit,
) {
    val ctx = LocalContext.current
    val focus = remember { FocusRequester() }
    var searching by remember { mutableStateOf(false) }
    LaunchedEffect(focusSearch) { if (focusSearch) focus.requestFocus() }
    val pins = remember(version, apps) {
        prefs.getString("pins", "")!!.split(",").mapNotNull { p -> apps.find { it.pkg == p } }
    }
    Column(
        Modifier.fillMaxSize().padding(10.dp).clip(RoundedCornerShape(32.dp)).background(Menu).tap {}.padding(12.dp),
        Arrangement.spacedBy(10.dp),
    ) {
        if (!searching && query.isEmpty()) {
            Row(Modifier.fillMaxWidth().height(130.dp), Arrangement.SpaceEvenly) {
                Weather(prefs, version)
                AnalogClock()
            }
            MusicPlayer()
            Row(Modifier.fillMaxWidth().height(116.dp), Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(10.dp)) {
                    val cn = remember(version) { ComponentName.unflattenFromString(prefs.getString("activity", "")!!) }
                    val name = remember(version) { prefs.getString("shortcutName", null) ?: "Buat shortcut" }
                    val icon = remember(cn) {
                        cn?.let { runCatching { ctx.packageManager.getActivityIcon(it).toBitmap(96, 96).asImageBitmap() }.getOrNull() }
                    }
                    Row(
                        Modifier.fillMaxWidth().weight(1f).clip(Round).background(Dark)
                            .clickable { if (cn == null) openPicker() else startShortcut(ctx, cn) }.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (icon != null) Image(icon, null, Modifier.size(28.dp).clip(Round)) else Text("🚀")
                        Text(name, Modifier.padding(start = 8.dp), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Pill("⚙  Pengaturan", Modifier.fillMaxWidth().weight(1f), onClick = openSettings)
                }
                Box(Modifier.weight(1f).fillMaxHeight().clip(Soft).background(Card), Alignment.Center) {
                    if (pins.isEmpty()) Text("Tahan app untuk pin", color = Dark, fontSize = 12.sp)
                    else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        pins.chunked(2).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                                row.forEach { a -> Image(a.icon, a.label, Modifier.size(46.dp).clip(Round).clickable { launch(a.pkg) }) }
                            }
                        }
                    }
                }
            }
        }
        Column(Modifier.weight(1f).clip(Soft).background(Card)) {
            LazyVerticalGrid(GridCells.Fixed(4), Modifier.weight(1f).padding(8.dp)) {
                items(apps.filter { it.label.contains(query, true) }, key = { it.pkg }) { app ->
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        AppItem(app, { menu = true }) { launch(app.pkg) }
                        AppMenu(app, menu, app in pins, {
                            val ids = pins.map { it.pkg }
                            if (app.pkg !in ids && ids.size >= 4)
                                Toast.makeText(ctx, "Maksimal 4 pin", Toast.LENGTH_SHORT).show()
                            else {
                                val next = if (app.pkg in ids) ids - app.pkg else ids + app.pkg
                                prefs.edit().putString("pins", next.joinToString(",")).apply()
                                changed()
                            }
                        }) { menu = false }
                    }
                }
            }
            TextField(
                query, onQuery,
                Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged { searching = it.isFocused },
                placeholder = { Text("🔍  Cari aplikasi") }, singleLine = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Purple, unfocusedContainerColor = Purple,
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White, cursorColor = Color.White,
                    focusedPlaceholderColor = Color.White, unfocusedPlaceholderColor = Color.White,
                ),
            )
        }
    }
}

@Composable
fun Weather(prefs: SharedPreferences, version: Int) {
    val data by produceState("--°" to "⛅", version) {
        io { fetchWeather(prefs.getString("lat", "-7.09")!!, prefs.getString("lon", "110.92")!!) }?.let { value = it }
    }
    Column(
        Modifier.size(130.dp).clip(RoundedCornerShape(50, 50, 25, 50)).background(Dark),
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        Text(data.first, color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Bold)
        Text(data.second, fontSize = 36.sp)
    }
}

@Composable
fun AnalogClock() {
    var now by remember { mutableStateOf(Calendar.getInstance()) }
    LaunchedEffect(Unit) { while (true) { now = Calendar.getInstance(); delay(1000) } }
    Canvas(Modifier.size(130.dp)) {
        val r = size.minDimension / 2
        drawCircle(Color.White, r)
        drawCircle(Color(0xFFE4D8F5), r * .9f)
        fun hand(turn: Float, len: Float, w: Float, color: Color) {
            val a = turn * 2 * PI.toFloat() - PI.toFloat() / 2
            drawLine(color, center, center + Offset(cos(a), sin(a)) * (r * len), w.dp.toPx(), StrokeCap.Round)
        }
        repeat(12) { i ->
            val a = i * PI.toFloat() / 6
            drawCircle(Dark, 2.dp.toPx(), center + Offset(cos(a), sin(a)) * (r * .78f))
        }
        val m = now[Calendar.MINUTE]
        hand((now[Calendar.HOUR] + m / 60f) / 12, .45f, 6f, Dark)
        hand(m / 60f, .68f, 4f, Purple)
        hand(now[Calendar.SECOND] / 60f, .72f, 1.5f, Color(0xFFE58A00))
    }
}

@Composable
fun MusicPlayer() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); tick++ } }
    val mc = remember(tick) { mediaController(ctx) }
    val audio = ctx.getSystemService(AudioManager::class.java)
    val playing = if (mc != null) mc.playbackState?.state == PlaybackState.STATE_PLAYING else audio.isMusicActive
    fun key(code: Int) {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }
    val duration = mc?.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
    val position = mc?.playbackState?.position ?: 0L
    Row(Modifier.fillMaxWidth().height(116.dp).clip(Soft).background(Card).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        val art = mc?.art()
        Box(Modifier.size(90.dp).clip(Soft).background(Brush.linearGradient(listOf(Color(0xFF4FD1FF), Color(0xFF4B3FD1)))), Alignment.Center) {
            if (mc == null) Box(Modifier.matchParentSize().clickable {
                val declared = runCatching {
                    ctx.packageManager.getServiceInfo(ComponentName(ctx, NotifListener::class.java), 0)
                }.isSuccess
                if (declared) ctx.startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                else Toast.makeText(ctx, "Ini APK lite. Pasang APK full untuk info lagu", Toast.LENGTH_LONG).show()
            })
            if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Icon(painterResource(R.drawable.ic_music), null, Modifier.size(48.dp), Color.White)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(mc?.text(MediaMetadata.METADATA_KEY_TITLE)?.ifEmpty { null } ?: if (playing) "Musik diputar" else "Tidak ada musik",
                color = Purple, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val artist = mc?.text(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
            if (artist.isNotEmpty()) Text(artist, color = Dark, fontSize = 12.sp, maxLines = 1)
            if (duration > 0) LinearProgressIndicator(
                progress = { (position.toFloat() / duration).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
            Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(10.dp)) {
                @Composable
                fun Control(icon: Int, code: Int) = Box(
                    Modifier.size(44.dp, 36.dp).clip(Round).background(Purple).clickable { key(code) }, Alignment.Center,
                ) { Icon(painterResource(icon), null, Modifier.size(20.dp), Color.White) }
                Control(R.drawable.ic_prev, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                Control(if (playing) R.drawable.ic_pause else R.drawable.ic_play, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                Control(R.drawable.ic_next, KeyEvent.KEYCODE_MEDIA_NEXT)
            }
        }
    }
}

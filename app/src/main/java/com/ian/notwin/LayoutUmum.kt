package com.ian.notwin

import androidx.compose.ui.text.font.FontFamily
import android.content.*
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Potongan yang dipakai lebih dari satu berkas layout.

@Composable
fun rememberNow(): Date {
    val now by produceState(Date()) { while (true) { value = Date(); delay(1000 - System.currentTimeMillis() % 1000) } }
    return now
}

fun Date.fmt(pattern: String) = SimpleDateFormat(pattern, Locale("id")).format(this)

@Composable
fun CardBox(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.clip(Big).background(Tile).padding(12.dp), content = content)

@Composable
fun MenuLabel(text: String, size: Int = 13, color: Color = Dark, modifier: Modifier = Modifier, bold: Boolean = false, font: FontFamily? = null) =
    Text(text, modifier, color, size.sp, fontFamily = font, fontWeight = if (bold) FontWeight.SemiBold else null,
        lineHeight = (size + 4).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
fun CircleBtn(icon: ImageVector, label: String, size: Int = 44, onClick: () -> Unit) =
    Box(Modifier.size(size.dp).clip(Round).background(Tile).clickable(onClick = onClick), Alignment.Center) {
        Icon(icon, label, Modifier.size((size / 2).dp), Dark)
    }

/** Mematikan layar dan membuka menu daya hanya bisa lewat ADB bawaan. */
@Composable
fun PowerButton(size: Int = 44, trigger: (@Composable (() -> Unit) -> Unit)? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var show by remember { mutableStateOf(false) }
    fun run(command: String) {
        show = false
        scope.launch {
            val ok = io {
                Adb.shell(command)?.let { runCatching { it.inputStream.readBytes() }; it.destroy(); true } ?: false
            }
            if (!ok) Toast.makeText(ctx, "Butuh root atau ADB. Atur di Pengaturan", Toast.LENGTH_SHORT).show()
        }
    }
    Box {
        if (trigger != null) trigger { show = true } else CircleBtn(Ic.Power, "Daya", size) { show = true }
        DropdownMenu(show, { show = false }, shape = RoundedCornerShape(20.dp)) {
            DropdownMenuItem({ Text("Matikan layar") }, { run("input keyevent 223") })
            DropdownMenuItem({ Text("Menu daya") }, { run("input keyevent --longpress 26") })
        }
    }
}

fun avatarFile(c: Context) = File(c.filesDir, "avatar.jpg")

@Composable
fun Avatar(size: Int, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val photo = remember(StartLayout.photoVersion) {
        runCatching {
            val file = avatarFile(ctx)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            val options = BitmapFactory.Options().apply { inSampleSize = maxOf(1, minOf(bounds.outWidth, bounds.outHeight) / 160) }
            BitmapFactory.decodeFile(file.path, options)?.asImageBitmap()
        }.getOrNull()
    }
    Box(Modifier.size(size.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer).clickable(onClick = onClick), Alignment.Center) {
        if (photo != null) Image(photo, "Profil", Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        else Icon(Ic.Person, "Profil", Modifier.size((size * .6f).dp), Purple)
    }
}

/** Ikon aplikasi di atas ubin, tahan untuk menu. */
@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun PinTile(app: App, s: MenuState, modifier: Modifier, card: Boolean = false) {
    var menu by remember { mutableStateOf(false) }
    Box(modifier.rise(2 + s.pins.indexOf(app).coerceAtLeast(0), From.Pop)) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (card) Tile else Color.Transparent)
                .combinedClickable(onClick = { s.launch(app.pkg) }, onLongClick = { menu = true })
                .padding(vertical = if (card) 12.dp else 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (card) Image(app.icon, null, Modifier.size(36.dp).appIcon())
            else Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(Picked), Alignment.Center) {
                Image(app.icon, null, Modifier.size(40.dp).appIcon())
            }
            MenuLabel(app.label, 11, modifier = Modifier.padding(top = 5.dp, start = 4.dp, end = 4.dp))
        }
        AppMenu(app, menu, app in s.pins, { s.togglePin(app) }) { menu = false }
    }
}

@Composable
fun PinGrid(list: List<App>, s: MenuState, columns: Int, card: Boolean = false) {
    if (list.isEmpty()) Box(Modifier.fillMaxWidth().height(64.dp), Alignment.Center) {
        MenuLabel("Tahan aplikasi atau ketuk edit untuk menyematkan", 12)
    }
    else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        list.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                row.forEach { PinTile(it, s, Modifier.weight(1f), card) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun PinEditor(s: MenuState, close: () -> Unit) = AlertDialog(
    onDismissRequest = close,
    confirmButton = { TextButton(close) { Text("Selesai") } },
    title = { Text("Sematkan aplikasi (${s.pins.size}/$MaxPins)") },
    text = {
        LazyColumn(Modifier.heightIn(max = 360.dp)) {
            items(s.apps, key = { it.pkg }) { app ->
                Row(Modifier.fillMaxWidth().clickable { s.togglePin(app) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(app.icon, null, Modifier.size(32.dp).appIcon())
                    MenuLabel(app.label, 14, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
                    Checkbox(app in s.pins, null)
                }
            }
        }
    },
)

@Composable
fun AllAppsButton(text: String, modifier: Modifier, filled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val ink = if (filled) colors.onPrimary else Dark
    Row(modifier.height(44.dp).clip(Round).background(if (filled) colors.primary else Tile).clickable(onClick = onClick).padding(horizontal = 16.dp),
        Arrangement.Center, Alignment.CenterVertically) {
        Icon(Ic.Grid, null, Modifier.size(18.dp), ink)
        MenuLabel(text, 13, ink, Modifier.padding(start = 8.dp), bold = true)
    }
}

/** Baris bawah: bentuknya berbeda tiap layout. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BottomBar(s: MenuState, text: String, filled: Boolean, openAll: () -> Unit) {
    val power: @Composable (Modifier) -> Unit = { m ->
        PowerButton { open -> Key(Ic.Power, "Daya", m, CircleShape, Tile, Dark, open) }
    }
    Box(Modifier.fillMaxWidth().rise(7)) {
        when (StartLayout.selected % 5) {
            // tombol melayang yang mekar
            0 -> {
                var open by remember { mutableStateOf(false) }
                val turn by animateFloatAsState(if (open) 135f else 0f, spring(.5f, 300f), label = "putar")
                Row(Modifier.fillMaxWidth().animateContentSize(), Arrangement.spacedBy(8.dp, Alignment.End), Alignment.CenterVertically) {
                    if (open) {
                        power(Modifier.size(48.dp))
                        Key(Ic.Settings, "Pengaturan", Modifier.size(48.dp), CircleShape, Tile, Dark, s.openSettings)
                        AllAppsButton("Semua", Modifier, filled, openAll)
                    }
                    Box(Modifier.size(58.dp).graphicsLayer { rotationZ = turn }.clip(RoundedCornerShape(20.dp)).background(Purple)
                        .clickable { open = !open }, Alignment.Center) { Text("+", color = OnAccent, fontSize = 30.sp) }
                }
            }
            // satu pil: ketuk untuk semua, geser kiri daya, geser kanan pengaturan
            1 -> PowerButton { showPower ->
                val x = remember { Animatable(0f) }
                val scope = rememberCoroutineScope()
                Box(Modifier.fillMaxWidth().height(56.dp).clip(Round).background(Tile), Alignment.Center) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), Arrangement.SpaceBetween) {
                        Icon(Ic.Settings, null, Modifier.size(20.dp), Purple)
                        Icon(Ic.Power, null, Modifier.size(20.dp), Purple)
                    }
                    Box(Modifier.graphicsLayer { translationX = x.value }.size(180.dp, 48.dp).clip(Round).background(Purple)
                        .clickable(onClick = openAll).pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragCancel = { scope.launch { x.animateTo(0f) } },
                                onDragEnd = {
                                    if (x.value > 50.dp.toPx()) s.openSettings() else if (x.value < -50.dp.toPx()) showPower()
                                    scope.launch { x.animateTo(0f, spring(.5f, 300f)) }
                                },
                            ) { c, d -> c.consume(); scope.launch { x.snapTo((x.value + d).coerceIn(-90.dp.toPx(), 90.dp.toPx())) } }
                        }, Alignment.Center) { Text("‹ Geser ›", color = OnAccent, fontWeight = FontWeight.Bold) }
                }
            }
            // blok asimetris
            2 -> Row(Modifier.fillMaxWidth().height(96.dp), Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(40.dp, 12.dp, 40.dp, 12.dp)).background(Purple)
                    .clickable(onClick = openAll), Arrangement.Center, Alignment.CenterHorizontally) {
                    Text("${s.apps.size}", color = OnAccent, fontSize = 32.sp, fontWeight = FontWeight.Black)
                    Text("aplikasi", color = OnAccent, fontSize = 12.sp)
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    power(Modifier.size(64.dp, 44.dp))
                    Key(Ic.Settings, "Pengaturan", Modifier.size(64.dp, 44.dp), RoundedCornerShape(14.dp), Picked, Dark, s.openSettings)
                }
            }
            // gagang: tarik ke atas atau ketuk; tahan untuk pengaturan
            3 -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clip(Big).combinedClickable(onClick = openAll, onLongClick = s.openSettings)
                    .pointerInput(Unit) { detectVerticalDragGestures { c, d -> if (d < -12f) { c.consume(); openAll() } } }
                    .padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(72.dp, 6.dp).clip(Round).background(Purple))
                    Text("Tarik · tahan untuk atur", Modifier.padding(top = 8.dp), Dark, 12.sp)
                }
                power(Modifier.size(40.dp))
            }
            // tumpukan gelembung bertumpang tindih
            else -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy((-10).dp), Alignment.CenterVertically) {
                Key(Ic.Grid, "Semua aplikasi", Modifier.size(72.dp), CircleShape, Purple, OnAccent, openAll)
                Key(Ic.Settings, "Pengaturan", Modifier.offset(y = 14.dp).size(52.dp), CircleShape, Picked, Dark, s.openSettings)
                power(Modifier.offset(y = (-8).dp).size(44.dp))
            }
        }
    }
}

fun MenuState.featured(n: Int) =
    (pins + apps.filter { a -> recent.any { it.pkg == a.pkg } } + apps).distinctBy { it.pkg }.take(n)

/** Ikon yang bisa diketuk, tahan untuk menu. */
@Composable
@OptIn(ExperimentalFoundationApi::class)
fun LiveIcon(app: App, s: MenuState, size: Int, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(30)) {
    var menu by remember { mutableStateOf(false) }
    Box(modifier.rise(2 + s.apps.indexOf(app) % 8, From.Pop).size(size.dp).clip(shape).background(Picked)
        .combinedClickable(onClick = { s.launch(app.pkg) }, onLongClick = { menu = true }), Alignment.Center) {
        Image(app.icon, app.label, Modifier.size((size * .68f).dp).then(if (shape == CircleShape) Modifier.clip(CircleShape) else Modifier.appIcon()))
        AppMenu(app, menu, app in s.pins, { s.togglePin(app) }) { menu = false }
    }
}

/** 0 ke 1 dengan pegas memantul, berurutan menurut [i]. */
@Composable
fun rememberPop(i: Int): Animatable<Float, AnimationVector1D> {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(i * 45L); a.animateTo(1f, spring(.45f, 220f)) }
    return a
}

@Composable
fun rememberLoop(millis: Int): State<Float> = rememberInfiniteTransition(label = "loop")
    .animateFloat(0f, 2 * Math.PI.toFloat(), infiniteRepeatable(tween(millis, easing = LinearEasing)), label = "fase")

@Composable
fun Key(icon: ImageVector, label: String, modifier: Modifier, shape: Shape, bg: Color, ink: Color, onClick: () -> Unit) =
    Box(modifier.clip(shape).background(bg).clickable(onClick = onClick), Alignment.Center) {
        Icon(icon, label, Modifier.size(22.dp), ink)
    }

fun greeting(hour: Int) = when (hour) {
    in 4..10 -> "Selamat pagi"
    in 11..14 -> "Selamat siang"
    in 15..17 -> "Selamat sore"
    else -> "Selamat malam"
}

@Composable
fun ChosenClock(s: MenuState, modifier: Modifier) =
    Square(130f, modifier) {
        if (ClockStyle.selected == 0) AnalogClock() else ClockCard(ClockStyle.selected, s.wx.city, Modifier.fillMaxSize())
    }

@Composable
fun ChosenWeather(s: MenuState, modifier: Modifier, onClick: () -> Unit = s.openDetail) {
    val style = WeatherStyle.selected
    Square(if (style == 0) 130f else 170f, modifier) {
        if (style == 0) ClassicWeather(s.wx) else WeatherCard(style, s.wx, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().clickable(onClickLabel = "Detail cuaca", onClick = onClick))
    }
}

@Composable
fun rememberTime(pattern: String): String = rememberNow().fmt(pattern)

/** Tombol yang bentuknya berubah dari pil menjadi kotak membulat saat ditekan. */
@Composable
fun MorphButton(
    icon: ImageVector, label: String, modifier: Modifier, filled: Boolean, text: String? = null, onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val corner by animateDpAsState(if (pressed) 14.dp else 32.dp, spring(.5f, 600f), label = "sudut")
    val colors = MaterialTheme.colorScheme
    val ink = if (filled) colors.onPrimary else colors.onSecondaryContainer
    Row(
        modifier.clip(RoundedCornerShape(corner.coerceAtLeast(0.dp)))
            .background(if (filled) colors.primary else colors.secondaryContainer)
            .clickable(source, LocalIndication.current, onClick = onClick),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        Icon(icon, label, Modifier.size(22.dp), ink)
        if (text != null) Text(text, Modifier.padding(start = 8.dp), ink, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppDot(app: App, s: MenuState, size: Int, modifier: Modifier = Modifier) {
    var menu by remember { mutableStateOf(false) }
    Box(modifier, Alignment.Center) {
        Box(
            Modifier.size(size.dp).clip(RoundedCornerShape((size / 3).dp)).background(Tile)
                .combinedClickable(onClick = { s.launch(app.pkg) }, onLongClick = { menu = true }),
            Alignment.Center,
        ) { Image(app.icon, app.label, Modifier.size((size * .68f).dp).appIcon()) }
        AppMenu(app, menu, app in s.pins, { s.togglePin(app) }) { menu = false }
    }
}

/** Pin, atau aplikasi terakhir kalau belum ada pin. */
/** Pin dulu, lalu yang terakhir dibuka, lalu sisanya. */
fun MenuState.top(n: Int) = (pins + recent + apps).distinctBy { it.pkg }.take(n)

@Composable
fun DockRow(s: MenuState) =
    Row(Modifier.fillMaxWidth().rise(5).clip(Round).background(Picked).padding(8.dp), Arrangement.SpaceEvenly) {
        s.top(5).forEach { AppDot(it, s, 46) }
    }

@Composable
fun Footer(s: MenuState, openAll: () -> Unit) = BottomBar(s, "Semua aplikasi", true, openAll)

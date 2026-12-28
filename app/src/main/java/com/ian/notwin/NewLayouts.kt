package com.ian.notwin

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.*

private fun MenuState.top(n: Int) = (pins + recent + apps).distinctBy { it.pkg }.take(n)

@Composable
private fun Header(s: MenuState) {
    val now by produceState(Date()) { while (true) { value = Date(); delay(1000) } }
    Row(Modifier.fillMaxWidth().rise(0).clip(CircleShape).background(Picked).clickable(onClick = s.openDetail)
        .padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(SimpleDateFormat("HH:mm", Locale("id")).format(now), Modifier.weight(1f), Dark, 28.sp, fontWeight = FontWeight.Black)
        Text("${s.wx.temp}° ${s.wx.city}", color = Purple, maxLines = 1)
    }
}

@Composable
private fun AppBall(app: App, size: Dp, modifier: Modifier = Modifier) =
    Box(modifier.size(size).clip(CircleShape).background(Tile), Alignment.Center) {
        Image(app.icon, app.label, Modifier.size(size * .68f).clip(CircleShape))
    }

/** Putar roda dengan jari; ikon di puncak terpilih, ketuk tengah untuk membuka. */
@Composable
fun WheelHome(s: MenuState, openAll: () -> Unit) {
    val apps = s.top(10)
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val angle = remember { Animatable(0f) }
    val step = 360f / apps.size.coerceAtLeast(1)
    val picked = if (apps.isEmpty()) 0 else Math.floorMod((-angle.value / step).roundToInt(), apps.size)
    LaunchedEffect(picked) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    Header(s)
    BoxWithConstraints(Modifier.fillMaxWidth().height(300.dp).pointerInput(apps.size) {
        val c = Offset(size.width / 2f, size.height / 2f)
        fun deg(o: Offset) = Math.toDegrees(atan2(o.y - c.y, o.x - c.x).toDouble()).toFloat()
        fun snap() { scope.launch { angle.animateTo((angle.value / step).roundToInt() * step, spring(.5f, 300f)) } }
        detectDragGestures(onDragEnd = { snap() }, onDragCancel = { snap() }) { change, _ ->
            change.consume()
            var d = deg(change.position) - deg(change.previousPosition)
            if (d > 180) d -= 360 else if (d < -180) d += 360
            scope.launch { angle.snapTo(angle.value + d) }
        }
    }, Alignment.Center) {
        val r = min(maxWidth.value, 300f) / 2 - 32
        apps.forEachIndexed { i, app ->
            val a = Math.toRadians((angle.value + i * step - 90).toDouble())
            AppBall(app, if (i == picked) 60.dp else 46.dp,
                Modifier.offset((r * cos(a)).toFloat().dp, (r * sin(a)).toFloat().dp).clip(CircleShape).clickable { s.launch(app.pkg) })
        }
        apps.getOrNull(picked)?.let { app ->
            Column(Modifier.size(128.dp).clip(CircleShape).background(Picked).clickable { s.launch(app.pkg) },
                Arrangement.Center, Alignment.CenterHorizontally) {
                Image(app.icon, null, Modifier.size(56.dp).clip(CircleShape))
                Text(app.label, Modifier.padding(horizontal = 12.dp), Dark, 13.sp, maxLines = 1)
            }
        }
    }
    BottomBar(s, "Semua", true, openAll)
}

/** Geser kartu ke kanan untuk membuka, ke kiri untuk melewati. */
@Composable
fun SwipeHome(s: MenuState, openAll: () -> Unit) {
    val apps = s.top(12)
    var index by remember { mutableIntStateOf(0) }
    val x = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    Header(s)
    Box(Modifier.fillMaxWidth().height(300.dp), Alignment.Center) {
        for (depth in 2 downTo 0) {
            if (apps.isEmpty()) break
            val app = apps[(index + depth) % apps.size]
            key(app.pkg) {
                Column(
                    Modifier.size(220.dp, 260.dp).graphicsLayer {
                        if (depth == 0) { translationX = x.value; rotationZ = x.value / 30f }
                        else { translationY = -depth * 16.dp.toPx(); scaleX = 1f - depth * .08f; scaleY = scaleX }
                    }.clip(Big).background(if (depth == 0) Picked else Tile)
                        .then(if (depth > 0) Modifier else Modifier.clickable { s.launch(app.pkg) }.pointerInput(app.pkg, apps.size) {
                            detectHorizontalDragGestures(
                                onDragCancel = { scope.launch { x.animateTo(0f) } },
                                onDragEnd = {
                                    scope.launch {
                                        val limit = size.width * .35f
                                        if (x.value > limit) s.launch(app.pkg)
                                        else if (x.value < -limit) { x.animateTo(-size.width * 2f, tween(180)); index++; x.snapTo(0f) }
                                        x.animateTo(0f, spring(.5f, 300f))
                                    }
                                },
                            ) { change, dx -> change.consume(); scope.launch { x.snapTo(x.value + dx) } }
                        }),
                    Arrangement.Center, Alignment.CenterHorizontally,
                ) {
                    Image(app.icon, app.label, Modifier.size(112.dp).clip(CircleShape))
                    Text(app.label, Modifier.padding(16.dp), Dark, 22.sp, fontWeight = FontWeight.Black, maxLines = 1)
                    Text(if (x.value > 60) "Lepas untuk membuka" else if (x.value < -60) "Lewati" else "Geser atau ketuk", color = Purple, fontSize = 12.sp)
                }
            }
        }
    }
    BottomBar(s, "Semua", true, openAll)
}

/** Usap kisi ikon; ikon di bawah jari membesar, lepas untuk membuka. */
@Composable
fun LensHome(s: MenuState, openAll: () -> Unit) {
    val apps = s.top(20)
    var touch by remember { mutableStateOf<Offset?>(null) }
    var target by remember { mutableIntStateOf(-1) }
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    LaunchedEffect(target) { if (target >= 0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    Header(s)
    Text(apps.getOrNull(target)?.label ?: "Usap, lalu lepas untuk membuka", Modifier.fillMaxWidth().padding(start = 8.dp), Dark,
        20.sp, fontWeight = FontWeight.Black, maxLines = 1)
    BoxWithConstraints(Modifier.fillMaxWidth().height(340.dp).pointerInput(apps) {
        fun at(o: Offset) = ((o.y / (size.height / 5f)).toInt().coerceIn(0, 4) * 4 + (o.x / (size.width / 4f)).toInt().coerceIn(0, 3))
        fun end() { touch = null; target = -1 }
        detectDragGestures(
            onDragStart = { touch = it; target = at(it) },
            onDragEnd = { apps.getOrNull(target)?.let { s.launch(it.pkg) }; end() },
            onDragCancel = { end() },
        ) { change, _ -> change.consume(); touch = change.position; target = at(change.position) }
    }) {
        val w = maxWidth / 4
        apps.forEachIndexed { i, app ->
            val center = with(density) { Offset((w * (i % 4) + w / 2).toPx(), (68.dp * (i / 4) + 34.dp).toPx()) }
            val near = touch?.let { (1f - (it - center).getDistance() / with(density) { 110.dp.toPx() }).coerceAtLeast(0f) } ?: 0f
            val grow by animateFloatAsState(1f + near * .7f, spring(.6f, 600f), label = "lensa")
            Box(Modifier.offset(w * (i % 4), 68.dp * (i / 4)).size(w, 68.dp)
                .graphicsLayer { scaleX = grow; scaleY = grow }.clickable { s.launch(app.pkg) }, Alignment.Center) {
                AppBall(app, 48.dp)
            }
        }
    }
    BottomBar(s, "Semua", true, openAll)
}

/** Tarik bola ke arah aplikasi lalu lepas untuk meluncurkannya. */
@Composable
fun SlingHome(s: MenuState, openAll: () -> Unit) {
    val apps = s.top(6)
    var pull by remember { mutableStateOf(Offset.Zero) }
    var held by remember { mutableStateOf(false) }
    val shown by animateOffsetAsState(pull, if (held) snap() else spring(.35f, 300f), label = "tarik")
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    fun aim(): Int = if (apps.isEmpty() || pull.getDistance() < with(density) { 48.dp.toPx() }) -1
        else Math.floorMod(((Math.toDegrees(atan2(pull.y, pull.x).toDouble()) + 90) / (360.0 / apps.size)).roundToInt(), apps.size)
    val target = aim()
    LaunchedEffect(target) { if (target >= 0) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    Header(s)
    Box(Modifier.fillMaxWidth().height(300.dp), Alignment.Center) {
        apps.forEachIndexed { i, app ->
            val a = Math.toRadians(i * 360.0 / apps.size - 90)
            val size by animateDpAsState(if (i == target) 76.dp else 54.dp, spring(.5f, 400f), label = "sasaran")
            AppBall(app, size.coerceAtLeast(0.dp), Modifier.offset((116 * cos(a)).toFloat().dp, (116 * sin(a)).toFloat().dp)
                .clip(CircleShape).clickable { s.launch(app.pkg) })
        }
        Box(Modifier.graphicsLayer { translationX = shown.x; translationY = shown.y }.size(84.dp).clip(CircleShape).background(Purple)
            .pointerInput(apps) {
                fun release() { held = false; pull = Offset.Zero }
                detectDragGestures(
                    onDragStart = { held = true },
                    onDragEnd = { apps.getOrNull(aim())?.let { s.launch(it.pkg) }; release() },
                    onDragCancel = { release() },
                ) { change, d ->
                    change.consume()
                    val next = pull + d
                    val max = 100.dp.toPx()
                    pull = if (next.getDistance() > max) next * (max / next.getDistance()) else next
                }
            }, Alignment.Center) {
            Text(apps.getOrNull(target)?.label ?: "Tarik", Modifier.padding(6.dp), OnAccent, 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
    BottomBar(s, "Semua", true, openAll)
}

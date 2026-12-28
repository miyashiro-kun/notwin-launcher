package com.ian.notwin

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch
import kotlin.math.*

private fun MenuState.list(n: Int) = (pins + recent + apps).distinctBy { it.pkg }.take(n)

@Composable
private fun Chip(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Text(text, modifier.clip(CircleShape).background(Picked).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 11.dp),
        Dark, 13.sp, fontWeight = FontWeight.Bold)

private fun polar(deg: Float, r: Float) =
    Modifier.offset((r * cos(Math.toRadians(deg.toDouble()))).toFloat().dp, (r * sin(Math.toRadians(deg.toDouble()))).toFloat().dp)

/** Radar: sapuan berputar, aplikasi yang tersapu menyala. */
@Composable
fun RadarHome(s: MenuState, openAll: () -> Unit) {
    val apps = s.list(9)
    val sweep by rememberInfiniteTransition(label = "radar").animateFloat(0f, 360f,
        infiniteRepeatable(tween(4000, easing = LinearEasing)), label = "sapu")
    val color = Purple
    Text("${s.wx.temp}° ${s.wx.city}", Modifier.clickable(onClick = s.openDetail), Dark, 20.sp, fontWeight = FontWeight.Black)
    Box(Modifier.fillMaxWidth().height(310.dp).drawBehind {
        for (i in 1..3) drawCircle(color.copy(alpha = .3f), i * 50.dp.toPx(), style = Stroke(1.5.dp.toPx()))
        rotate(sweep) { drawCircle(Brush.sweepGradient(listOf(Color.Transparent, color.copy(alpha = .45f))), 150.dp.toPx()) }
    }, Alignment.Center) {
        apps.forEachIndexed { i, app ->
            val a = i * 137f % 360
            val r = 55f + i * 41 % 90
            val age = (sweep - a + 360) % 360
            Image(app.icon, app.label, polar(a, r).size(42.dp)
                .graphicsLayer { alpha = 1f - age / 600f; scaleX = if (age < 40) 1.3f else 1f; scaleY = scaleX }
                .clip(CircleShape).clickable { s.launch(app.pkg) })
        }
        Chip("Semua", onClick = openAll)
    }
    Row(Modifier.fillMaxWidth(), Arrangement.Center) { Chip("Atur radar & launcher", onClick = s.openSettings) }
}

/** Mesin slot: tiga gulungan aplikasi, tuas mengacak. */
@Composable
fun SlotHome(s: MenuState, openAll: () -> Unit) {
    val apps = s.apps
    val reels = List(3) { rememberLazyListState(3000 + it * 7) }
    val scope = rememberCoroutineScope()
    Text("Putar keberuntunganmu", color = Dark, fontSize = 20.sp, fontWeight = FontWeight.Black)
    Row(Modifier.fillMaxWidth().height(264.dp), Arrangement.spacedBy(8.dp)) {
        reels.forEach { state ->
            LazyColumn(Modifier.weight(1f).clip(Big).background(Tile), state, flingBehavior = rememberSnapFlingBehavior(state)) {
                if (apps.isNotEmpty()) items(6000) { i ->
                    val app = apps[i % apps.size]
                    Column(Modifier.fillMaxWidth().height(88.dp).clickable { s.launch(app.pkg) },
                        Arrangement.Center, Alignment.CenterHorizontally) {
                        Image(app.icon, app.label, Modifier.size(52.dp).clip(CircleShape))
                        Text(app.label, color = Dark, fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Chip("Daftar", onClick = openAll)
        Chip("🎰 Acak") {
            reels.forEach { r -> scope.launch { r.animateScrollToItem(r.firstVisibleItemIndex + (8..24).random()) } }
        }
        Chip("Atur", onClick = s.openSettings)
    }
}

/** Telepon putar: putar aplikasi sampai penahan di kanan, lalu lepas. */
@Composable
fun DialHome(s: MenuState, openAll: () -> Unit) {
    val apps = s.list(8)
    val angle = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var grabbed by remember { mutableIntStateOf(-1) }
    fun home(i: Int) = 60f + i * 36f
    Text(apps.getOrNull(grabbed)?.label ?: "Putar sampai penahan", color = Dark, fontSize = 20.sp, fontWeight = FontWeight.Black, maxLines = 1)
    Box(Modifier.size(300.dp).clip(CircleShape).background(Tile).pointerInput(apps) {
        val c = Offset(size.width / 2f, size.height / 2f)
        fun deg(o: Offset) = Math.toDegrees(atan2(o.y - c.y, o.x - c.x).toDouble()).toFloat()
        fun release() {
            val i = grabbed
            if (i >= 0 && angle.value >= (360f - home(i)) * .85f) s.launch(apps[i].pkg)
            grabbed = -1
            scope.launch { angle.animateTo(0f, spring(.8f, 60f)) }
        }
        detectDragGestures(
            onDragStart = { o ->
                val d = deg(o)
                grabbed = apps.indices.minByOrNull { abs((d - home(it) + 540) % 360 - 180) } ?: -1
            },
            onDragEnd = { release() }, onDragCancel = { release() },
        ) { change, _ ->
            change.consume()
            var d = deg(change.position) - deg(change.previousPosition)
            if (d > 180) d -= 360 else if (d < -180) d += 360
            if (grabbed >= 0) scope.launch { angle.snapTo((angle.value + d).coerceIn(0f, 360f - home(grabbed))) }
        }
    }, Alignment.Center) {
        apps.forEachIndexed { i, app ->
            Image(app.icon, app.label, polar(home(i) + angle.value, 110f).size(48.dp).clip(CircleShape).clickable { s.launch(app.pkg) })
        }
        Box(polar(0f, 140f).size(20.dp, 8.dp).clip(CircleShape).background(Purple))
        Chip("Semua", onClick = openAll)
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Chip("${s.wx.temp}° cuaca", onClick = s.openDetail)
        Chip("Atur", onClick = s.openSettings)
    }
}

/** Piano: tiap tuts satu aplikasi, tuts hitam untuk menu. */
@Composable
fun PianoHome(s: MenuState, openAll: () -> Unit) {
    val apps = s.list(7)
    Box(Modifier.fillMaxWidth().height(340.dp)) {
        Row(Modifier.fillMaxSize(), Arrangement.spacedBy(3.dp)) {
            apps.forEachIndexed { i, app ->
                var down by remember { mutableStateOf(false) }
                val dip by animateDpAsState(if (down) 14.dp else 0.dp, spring(.4f, 500f), finishedListener = { if (down) { down = false; s.launch(app.pkg) } }, label = "tuts")
                Column(Modifier.weight(1f).fillMaxHeight().padding(top = dip.coerceAtLeast(0.dp))
                    .clip(RoundedCornerShape(8.dp, 8.dp, 22.dp, 22.dp)).background(if (down) Picked else Color(0xFFF7F5FA))
                    .clickable { down = true }.padding(bottom = 16.dp), Arrangement.Bottom, Alignment.CenterHorizontally) {
                    Image(app.icon, app.label, Modifier.size(36.dp).clip(CircleShape))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), Arrangement.SpaceBetween) {
            listOf("Semua" to openAll, "Cuaca" to s.openDetail, "Atur" to s.openSettings).forEach { (name, go) ->
                Box(Modifier.size(52.dp, 150.dp).clip(RoundedCornerShape(0.dp, 0.dp, 16.dp, 16.dp)).background(Color(0xFF1C1A22))
                    .clickable(onClick = go).padding(bottom = 12.dp), Alignment.BottomCenter) {
                    Text(name, color = Color.White, fontSize = 11.sp, maxLines = 1)
                }
            }
        }
    }
}

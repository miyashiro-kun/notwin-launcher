package com.ian.notwin

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

// Daftar semua aplikasi bergaya Windows: dikelompokkan per huruf, ketuk huruf untuk melompat.

/** Geser mendatar: [toLeft] menentukan arah yang memicu [action]. */
fun Modifier.metroSwipe(toLeft: Boolean, action: () -> Unit): Modifier = composed {
    val latest by rememberUpdatedState(action)
    pointerInput(toLeft) {
        var total = 0f
        detectHorizontalDragGestures(
            onDragStart = { total = 0f },
            onDragEnd = { if ((if (toLeft) -total else total) > 64.dp.toPx()) latest() },
        ) { change, amount -> change.consume(); total += amount }
    }
}

private fun letterOf(app: App) = app.label.trim().firstOrNull()?.uppercaseChar()?.takeIf { it in 'A'..'Z' } ?: '#'

/** Kartu start menu Metro: daftar aplikasi masuk dari kanan, layar Start keluar ke kiri. */
@Composable
fun MetroPanel(
    s: MenuState, sheet: Color, showList: Boolean, focus: FocusRequester, wantFocus: Boolean, focusDone: () -> Unit,
    openAll: () -> Unit, back: () -> Unit,
) {
    // tinggi layar Start dipakai juga oleh daftar, supaya kartunya tidak berubah ukuran
    var height by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val shape = neoShape(RoundedCornerShape(32.dp))
    AnimatedContent(
        showList,
        Modifier.fillMaxWidth().padding(start = Gap, end = Gap, top = Gap).clip(shape).themeBg(sheet).glassEdge(shape).tap {},
        transitionSpec = {
            val dir = if (targetState) 1 else -1
            slideInHorizontally(tween(320)) { it * dir }.togetherWith(slideOutHorizontally(tween(320)) { -it * dir })
                .using(SizeTransform { _, _ -> tween(320) })
        },
        contentAlignment = Alignment.BottomCenter,
        label = "metro",
    ) { list ->
        if (list) {
            LaunchedEffect(wantFocus) { if (wantFocus) { focus.requestFocus(); focusDone() } }
            MetroApps(s, focus, if (height > 0) Modifier.height(with(density) { height.toDp() }) else Modifier.fillMaxHeight(), back)
        } else MenuScene {
            Box(Modifier.onSizeChanged { height = it.height }.verticalScroll(rememberScrollState())) { MetroHome(s, openAll) }
        }
    }
}

@Composable
fun MetroApps(s: MenuState, focus: FocusRequester, modifier: Modifier, back: () -> Unit) {
    // urutan baris: huruf (Char) lalu aplikasinya (App)
    val rows = remember(s.apps, s.query) {
        s.apps.filter { it.label.contains(s.query, true) }.sortedBy { it.label.lowercase() }
            .groupBy(::letterOf).toSortedMap().flatMap { (letter, apps) -> listOf<Any>(letter) + apps }
    }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var jumping by remember { mutableStateOf(false) }
    LaunchedEffect(s.query) { list.scrollToItem(0) }
    BackHandler(jumping) { jumping = false }
    val text = Dark
    Column(
        modifier.fillMaxWidth().metroSwipe(toLeft = false, action = back)
            .tap {}.padding(12.dp),
        Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).then(if (chunky) Modifier.slab(RoundedCornerShape(12.dp), Tile) else Modifier.border(2.dp, text))
                .clickable(onClick = back), Alignment.Center) {
                Text("←", color = text, fontSize = 20.sp)
            }
            TextField(
                s.query, s.onQuery, Modifier.weight(1f).padding(start = 10.dp)
                    .then(if (chunky) Modifier.slab(RoundedCornerShape(12.dp), Tile) else Modifier).focusRequester(focus),
                placeholder = { Text("Cari aplikasi") }, singleLine = true, shape = RectangleShape,
                colors = TextFieldDefaults.colors(focusedContainerColor = Tile, unfocusedContainerColor = Tile),
            )
        }
        if (jumping) {
            val used = rows.filterIsInstance<Char>()
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
                (listOf('#') + ('A'..'Z')).chunked(4).forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        line.forEach { c ->
                            val on = c in used
                            Box(
                                Modifier.weight(1f).aspectRatio(1f).slab(metroShape(), if (on) Theme.accent else Tile)
                                    .clickable(enabled = on) {
                                        jumping = false
                                        scope.launch { list.scrollToItem(rows.indexOf(c)) }
                                    },
                                Alignment.BottomStart,
                            ) { Text("$c", Modifier.padding(8.dp), if (on) OnAccent else text.copy(alpha = .35f), 24.sp) }
                        }
                        repeat(4 - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        } else LazyColumn(Modifier.weight(1f), list, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(rows.size, key = { i -> rows[i].let { if (it is App) it.pkg else "huruf $it" } }) { i ->
                when (val row = rows[i]) {
                    is App -> MetroRow(row, s)
                    else -> Box(
                        Modifier.padding(top = 8.dp).size(48.dp).border(2.dp, Theme.accent).clickable { jumping = true },
                        Alignment.BottomStart,
                    ) { Text("$row", Modifier.padding(start = 6.dp, bottom = 2.dp), text, 24.sp) }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MetroRow(app: App, s: MenuState) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = { s.launch(app.pkg) }, onLongClick = { menu = true }),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).slab(metroShape(), Theme.accent), Alignment.Center) {
            Image(app.icon, null, Modifier.size(34.dp).appIcon())
        }
        Text(app.label, Modifier.padding(start = 14.dp), Dark, 18.sp, fontWeight = FontWeight.Light,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        AppMenu(app, menu, app in s.pins, { s.togglePin(app) }) { menu = false }
    }
}

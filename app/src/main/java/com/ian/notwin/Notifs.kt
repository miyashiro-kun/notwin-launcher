package com.ian.notwin

import android.app.ActivityOptions
import android.os.Build
import android.text.format.DateUtils
import androidx.compose.animation.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Layout yang tidak memakai tumpukan notifikasi di atasnya. */
private val NoStack = setOf(16, 17, 19, 20)

/** Notifikasi ringkas yang ditanam di dalam layout. */
@Composable
fun InlineNotif(item: Notif) {
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth().clip(Big).background(Tile).clickable { runCatching { item.open?.send() } }.padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(Round).background(Purple))
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(item.title, color = Dark, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.text, color = Dark.copy(alpha = .65f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private val CardH = 68.dp
private val Peek = 10.dp
private val MinGap = 3.dp
private val MaxGap = 5.dp

/** Start menu diukur dulu; notifikasi hanya memakai sisa tinggi di atasnya. */
@Composable
fun WithNotifs(open: Boolean, menu: @Composable () -> Unit) {
    Layout({
        Box { menu() }
        Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
            androidx.compose.animation.AnimatedVisibility(
                open && StartLayout.selected !in NoStack,
                enter = slideInVertically(spring(.6f, 250f)) { it / 4 } + fadeIn(tween(250, 100)),
                exit = fadeOut(tween(120)),
            ) { NotifStack() }
        }
    }) { measurables, c ->
        val m = measurables[0].measure(c.copy(minHeight = 0))
        val free = (c.maxHeight - m.height).coerceAtLeast(0)
        val n = measurables[1].measure(Constraints.fixed(c.maxWidth, (free + 6.dp.roundToPx()).coerceAtMost(c.maxHeight)))
        layout(c.maxWidth, c.maxHeight) {
            n.place(0, 0)
            m.place((c.maxWidth - m.width) / 2, c.maxHeight - m.height)
        }
    }
}

@Composable
private fun NotifStack() = BoxWithConstraints(Modifier.fillMaxSize().padding(start = Gap, end = Gap, top = Gap), Alignment.BottomCenter) {
    val list = NotifListener.items
    val n = list.size
    val room = maxHeight
    if (n == 0 || room < CardH) return@BoxWithConstraints
    // muat semua kalau bisa, kalau tidak sisakan ruang untuk kartu yang mengintip
    val all = CardH * n + MinGap * (n - 1) <= room
    val full = if (all) n else ((room - Peek * 2 + MinGap) / (CardH + MinGap)).toInt().coerceIn(1, n)
    val behind = minOf(n - full, 2).coerceAtMost(((room - CardH) / Peek).toInt())
    // gap melar supaya tumpukan mengisi ruang dengan pas
    val gap = if (all || full < 2) MinGap + 1.dp else ((room - Peek * behind - CardH * full) / (full - 1)).coerceIn(MinGap, MaxGap)
    val height by animateDpAsState(CardH * full + gap * (full - 1) + Peek * behind, spring(.7f, 300f), label = "tinggi")
    val density = LocalDensity.current
    val step = with(density) { (CardH + gap).toPx() }
    val maxTop = step * (full - 1)
    val maxScroll by rememberUpdatedState((step * (n - 1) - maxTop).coerceAtLeast(0f))
    var scroll by remember { mutableFloatStateOf(0f) }
    val scrolling = rememberScrollableState { delta ->
        val old = scroll.coerceAtMost(maxScroll)
        scroll = (old - delta).coerceIn(0f, maxScroll)
        old - scroll
    }
    Box(Modifier.fillMaxWidth().height(height).clipToBounds().scrollable(scrolling, Orientation.Vertical)) {
        list.forEachIndexed { i, item ->
            key(item.key) {
                val slot by animateFloatAsState(i.toFloat(), spring(.6f, 260f), label = "urutan")
                val pos = slot * step - scroll.coerceAtMost(maxScroll)
                // 0 = terlihat penuh, 1 dan 2 = mengintip di bawah kartu terakhir
                val depth = ((pos - maxTop) / step).coerceAtLeast(0f)
                val peek = with(density) { Peek.toPx() }
                NotifCard(item, depth, pos > -step / 2 && depth < .5f, Modifier.zIndex(-i.toFloat()).graphicsLayer {
                    translationY = minOf(pos, maxTop) + minOf(depth, 2f) * peek
                    scaleX = 1f - minOf(depth, 2f) * .05f
                    scaleY = scaleX
                    transformOrigin = TransformOrigin(.5f, 1f)
                    alpha = minOf(3f - depth, 1f + pos / (step * .8f)).coerceIn(0f, 1f)
                })
            }
        }
    }
}

@Composable
private fun NotifCard(item: Notif, depth: Float, active: Boolean, modifier: Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val x = remember { Animatable(0f) }
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, spring(.5f, 250f)) }
    val icon = remember(item.pkg) {
        runCatching { ctx.packageManager.getApplicationIcon(item.pkg).styledIcon(ctx).asImageBitmap() }.getOrNull()
    }
    Row(
        modifier.fillMaxWidth().height(CardH).graphicsLayer {
            translationX = x.value
            scaleX = .8f + .2f * enter.value
            alpha = (1f - abs(x.value) / size.width).coerceIn(0f, 1f) * enter.value.coerceIn(0f, 1f)
        }.clip(Big)
            // kartu belakang diberi warna aksen dan garis tepi supaya tidak menyatu
            .background(lerp(Tile, Theme.accent, minOf(depth, 2f) * .22f))
            .border(1.dp, Theme.accent.copy(alpha = .25f + minOf(depth, 1f) * .45f), Big)
            .pointerInput(item.key, item.clearable) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (item.clearable && abs(x.value) > size.width * .35f) {
                                x.animateTo(if (x.value > 0) size.width.toFloat() else -size.width.toFloat(), tween(180))
                                NotifListener.dismiss(item.key)
                            } else x.animateTo(0f, spring(.5f, 400f))
                        }
                    },
                    onDragCancel = { scope.launch { x.animateTo(0f) } },
                ) { _, d -> scope.launch { x.snapTo(x.value + d) } }
            }
            .clickable(enabled = active) {
                runCatching {
                    val options = if (Build.VERSION.SDK_INT >= 34) ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle() else null
                    item.open?.send(ctx, 0, null, null, null, null, options)
                }
                if (item.auto) NotifListener.dismiss(item.key)
            }.padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.fillMaxWidth().graphicsLayer { alpha = (1f - depth * 2f).coerceIn(0f, 1f) }, verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) Image(icon, null, Modifier.size(36.dp).appIcon())
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(item.title, color = Dark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(item.text, color = Dark, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(DateUtils.formatDateTime(ctx, item.time, DateUtils.FORMAT_SHOW_TIME), color = Purple, fontSize = 11.sp)
        }
    }
}

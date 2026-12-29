package com.ian.notwin

import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.gestures.animateScrollBy
import kotlinx.coroutines.delay
import android.app.ActivityOptions
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Layout yang tidak memakai tumpukan notifikasi di atasnya. */
private val NoStack = setOf(16, 17, 19, 20, 36)

/** Tinggi bagian kartu berikutnya yang mengintip di bawah tumpukan. */
private val Peek = 12.dp

/** Layar mendatar: start menu di kiri, notifikasi di kanan. */
@Composable
fun isWide() = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

/** 0 = kartu tampil utuh, 1 = kartu tertahan di belakang kartu di atasnya. */
private fun LazyListState.stackDepth(index: Int): Float {
    val info = layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.index == index } ?: return 0f
    val floor = info.viewportEndOffset - info.afterContentPadding
    return ((item.offset + item.size - floor).toFloat() / item.size.coerceAtLeast(1)).coerceIn(0f, 1f)
}

private fun send(ctx: Context, intent: PendingIntent?, fill: Intent? = null): Boolean = runCatching {
    val options = if (Build.VERSION.SDK_INT >= 34) ActivityOptions.makeBasic()
        .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle() else null
    intent!!.send(ctx, 0, fill, null, null, null, options)
}.isSuccess

/** Notifikasi yang ditanam di dalam layout; bisa dibuka di tempat. */
@Composable
fun InlineNotif(item: Notif) {
    var expanded by remember(item.key) { mutableStateOf(false) }
    NotifCard(item, expanded, RoundedCornerShape(24.dp), Modifier) { expanded = !expanded }
}

/**
 * Start menu diukur dulu; notifikasi memakai sisa tinggi di atasnya dan baru muncul setelah
 * animasi masuk start menu selesai ([settled]). Saat salah satu dibuka, kartu memanjang di tempat: start menu terdorong ke bawah sebanyak yang dibutuhkan.
 * Kalau terdorong sampai ke belakang taskbar, tepi bawahnya memudar. Selama kartu yang dibuka
 * masih muat di ruang kosong, start menu tetap solid.
 * Di layar mendatar keduanya berdampingan seperti Windows, jadi tidak saling mendorong.
 */
@Composable
fun WithNotifs(open: Boolean, settled: Boolean, menu: @Composable () -> Unit) {
    var expanded by remember { mutableStateOf<String?>(null) }
    val exists = NotifListener.items.any { it.key == expanded }
    LaunchedEffect(open, exists) { if (!open || !exists) expanded = null }
    val full = open && exists && StartLayout.selected !in NoStack
    if (isWide()) {
        BackHandler(full) { expanded = null }
        SideBySide(open && settled && StartLayout.selected !in NoStack, expanded, full, menu) { expanded = it }
        return
    }
    val grow by animateFloatAsState(if (full) 1f else 0f, spring(.85f, 300f), label = "dorong")
    val shift = remember { mutableIntStateOf(0) }
    // tinggi ruang kosong di atas start menu, dasar hitungan tumpukan
    val room = remember { mutableIntStateOf(0) }
    BackHandler(full) { expanded = null }
    // 0 = tidak terdorong (solid), 1 = terdorong cukup jauh; naik bertahap supaya gradasinya tidak muncul mendadak
    fun Density.fadeStrength() = grow.coerceIn(0f, 1f) * (shift.intValue / 48.dp.toPx()).coerceIn(0f, 1f)
    Layout({
        Box(Modifier.graphicsLayer {
            compositingStrategy = if (fadeStrength() > 0f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
        }.drawWithContent {
            drawContent()
            val strength = fadeStrength()
            if (strength > 0f) {
                // batas bawah yang masih terlihat di atas taskbar
                val end = (size.height - shift.intValue).coerceAtLeast(1f)
                val fade = minOf(96.dp.toPx(), end * .45f)
                drawRect(
                    Brush.verticalGradient(
                        listOf(Color.Black, Color.Black.copy(alpha = 1f - strength)),
                        startY = end - fade, endY = end,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
        }) { menu() }
        // ketuk di luar kartu untuk menutup
        Box(if (full) Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { expanded = null } } else Modifier)
        Box(Modifier.fillMaxWidth(), Alignment.BottomCenter) {
            androidx.compose.animation.AnimatedVisibility(
                open && settled && StartLayout.selected !in NoStack,
                enter = slideInVertically(spring(.7f, 300f)) { it / 4 } + fadeIn(tween(250, 100)),
                exit = fadeOut(tween(120)),
            ) { NotifList(expanded, full, room) { expanded = it } }
        }
    }) { measurables, c ->
        val m = measurables[0].measure(c.copy(minHeight = 0))
        val free = (c.maxHeight - m.height).coerceAtLeast(0)
        val base = (free + 6.dp.roundToPx()).coerceAtMost(c.maxHeight)
        room.intValue = base
        // batas luar saja; tinggi daftar diatur NotifList mengikuti kartu yang sedang membesar/mengecil
        val cap = maxOf(base, (c.maxHeight * .8f).toInt())
        val scrim = measurables[1].measure(if (full) Constraints.fixed(c.maxWidth, c.maxHeight) else Constraints.fixed(0, 0))
        val n = measurables[2].measure(Constraints(c.maxWidth, c.maxWidth, 0, cap))
        shift.intValue = (n.height - base).coerceAtLeast(0)
        layout(c.maxWidth, c.maxHeight) {
            m.place((c.maxWidth - m.width) / 2, c.maxHeight - m.height + shift.intValue)
            scrim.place(0, 0)
            n.place(0, base + shift.intValue - n.height)
        }
    }
}

/** Susunan mendatar: start menu di kiri bawah, kolom notifikasi di kanan bawah. */
@Composable
private fun SideBySide(
    show: Boolean, expanded: String?, full: Boolean, menu: @Composable () -> Unit, expand: (String?) -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val menuWidth = minOf(420.dp, maxWidth * .52f)
    val notifWidth = minOf(380.dp, maxWidth * .42f)
    // tinggi kolom kanan, dasar hitungan tumpukan notifikasi
    val room = remember { mutableIntStateOf(0) }
    Box(Modifier.align(Alignment.BottomStart).width(menuWidth).fillMaxHeight(), Alignment.BottomStart) { menu() }
    Box(
        Modifier.align(Alignment.BottomEnd).width(notifWidth).fillMaxHeight().onSizeChanged { room.intValue = it.height },
        Alignment.BottomCenter,
    ) {
        androidx.compose.animation.AnimatedVisibility(
            show,
            enter = slideInHorizontally(spring(.8f, 300f)) { it / 3 } + fadeIn(tween(250, 100)),
            exit = slideOutHorizontally(tween(180)) { it / 3 } + fadeOut(tween(150)),
        ) { NotifList(expanded, full, room, expand) }
    }
}

@Composable
private fun NotifList(expanded: String?, full: Boolean, room: IntState, expand: (String?) -> Unit) =
    BoxWithConstraints(Modifier.fillMaxWidth(), Alignment.BottomCenter) {
        val list = NotifListener.items
        val density = LocalDensity.current
        val space0 = with(density) { room.intValue.toDp() }
        if (list.isEmpty() || (!full && space0 < 76.dp)) return@BoxWithConstraints
        val state = rememberLazyListState()
        // kalau kartu yang dibuka terpotong di bawah, gulir seperlunya saja
        LaunchedEffect(expanded, full) {
            if (!full) return@LaunchedEffect
            delay(350)
            val info = state.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.key == expanded } ?: return@LaunchedEffect
            val over = item.offset + item.size - info.viewportEndOffset
            if (over > 0) state.animateScrollBy(minOf(over, item.offset).toFloat())
        }
        // tinggi satu kartu tertutup, dipakai untuk menghitung berapa kartu yang muat utuh
        var card by remember { mutableIntStateOf(with(density) { 82.dp.roundToPx() }) }
        // kartu yang pernah dibuka, beserta tingginya saat ini (ikut animasi buka dan tutup)
        val touched = remember { mutableStateListOf<String>() }
        val heights = remember { mutableStateMapOf<String, Int>() }
        LaunchedEffect(state) {
            snapshotFlow { state.layoutInfo.visibleItemsInfo.filter { it.key !in touched }.minOfOrNull { it.size } }
                .collect { if (it != null && it > 0) card = it }
        }
        // Tumpukan dihitung sama persis saat tertutup maupun terbuka, lalu ditambah selisih tinggi
        // kartu yang dibuka. Notifikasi berikutnya tetap di bawahnya dan start menu bergeser mulus.
        var stacked = false
        var limit = space0
        with(density) {
            val gap = 3.dp.roundToPx()
            val top = Gap.roundToPx()
            val space = room.intValue - top + gap
            // semua muat: tidak perlu ditumpuk
            if (list.size > space / (card + gap)) {
                stacked = true
                val fit = ((space - Peek.roundToPx()) / (card + gap)).coerceAtLeast(1)
                limit = minOf(space0, (top + fit * (card + gap) - gap + Peek.roundToPx()).toDp())
            }
            val extra = heights.values.sumOf { (it - card).coerceAtLeast(0) }
            limit = minOf(maxHeight, limit + extra.toDp())
        }
        LazyColumn(
            Modifier.fillMaxWidth().heightIn(max = limit).padding(horizontal = Gap),
            state,
            contentPadding = PaddingValues(top = Gap, bottom = if (stacked) Peek else 0.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            itemsIndexed(list, key = { _, it -> it.key }) { i, item ->
                // sudut besar di ujung kelompok, kecil di sambungan, seperti panel notifikasi Android
                val open = item.key == expanded
                // kartu paling bawah yang utuh dan kartu yang mengintip ikut bersudut besar
                val behind by remember(i, stacked) { derivedStateOf { stacked && state.stackDepth(i) > .5f } }
                val cover by remember(i, stacked) { derivedStateOf { stacked && state.stackDepth(i + 1) > .5f } }
                val top = if (i == 0 || open || behind) 26.dp else 6.dp
                val bottom = if (i == list.lastIndex || open || behind || cover) 26.dp else 6.dp
                // indeks lebih kecil digambar di atas, supaya kartu berikutnya tersembunyi di belakangnya
                DisposableEffect(item.key) { onDispose { heights.remove(item.key) } }
                val measure = if (item.key in touched) Modifier.onSizeChanged { heights[item.key] = it.height } else Modifier
                val pile = Modifier.zIndex(-i.toFloat()).then(measure).graphicsLayer {
                    // kartu yang sedang membesar/mengecil tidak ikut ditahan di belakang
                    val moving = open || (heights[item.key] ?: 0) > card + 8
                    val depth = if (stacked && !moving) state.stackDepth(i) else 0f
                    if (depth > 0f) {
                        val info = state.layoutInfo
                        val own = info.visibleItemsInfo.firstOrNull { it.index == i } ?: return@graphicsLayer
                        val floor = info.viewportEndOffset - info.afterContentPadding
                        translationY = floor + Peek.toPx() * depth - (own.offset + own.size)
                        scaleX = 1f - .08f * depth
                        alpha = 1f - .2f * depth
                        transformOrigin = TransformOrigin(.5f, 1f)
                    }
                }
                NotifCard(item, open, RoundedCornerShape(top, top, bottom, bottom), pile) {
                    if (item.key !in touched) touched.add(item.key)
                    expand(if (open) null else item.key)
                }
            }
        }
    }

@Composable
private fun NotifCard(item: Notif, expanded: Boolean, shape: RoundedCornerShape, modifier: Modifier, toggle: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val x = remember(item.key) { Animatable(0f) }
    val icon by produceState<ImageBitmap?>(null, item.pkg, IconStyle.key) {
        value = io { IconPack.forPackage(ctx, item.pkg)?.asImageBitmap() }
    }
    val large by produceState<ImageBitmap?>(null, item.key, item.time) {
        value = io { runCatching { item.large?.loadDrawable(ctx)?.toBitmap(144, 144) }.getOrNull()?.asImageBitmap() }
    }
    val app = remember(item.pkg) {
        runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(item.pkg, 0)).toString() }
            .getOrDefault(item.pkg)
    }
    Column(
        modifier.fillMaxWidth().graphicsLayer {
            translationX = x.value
            alpha = (1f - abs(x.value) / size.width.coerceAtLeast(1f)).coerceIn(0f, 1f)
        }.clip(shape).background(Tile)
            .pointerInput(item.key, item.clearable) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (item.clearable && abs(x.value) > size.width * .35f) {
                                x.animateTo(if (x.value > 0) size.width.toFloat() else -size.width.toFloat(), tween(180))
                                NotifListener.dismiss(item.key)
                            } else x.animateTo(0f, spring(.6f, 400f))
                        }
                    },
                    onDragCancel = { scope.launch { x.animateTo(0f) } },
                ) { _, d -> scope.launch { x.snapTo(x.value + d) } }
            }
            .clickable {
                if (send(ctx, item.open) && item.auto) NotifListener.dismiss(item.key)
            }
            .animateContentSize(spring(.8f, 400f))
            .padding(14.dp),
    ) {
        Row {
            Box(Modifier.size(40.dp).clip(Round).background(Picked), Alignment.Center) {
                icon?.let { Image(it, null, Modifier.size(28.dp).appIcon()) }
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text("$app · ${DateUtils.formatDateTime(ctx, item.time, DateUtils.FORMAT_SHOW_TIME)}",
                    color = Purple, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(item.title, color = Dark, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    maxLines = if (expanded) 3 else 1, overflow = TextOverflow.Ellipsis)
                if (!expanded) Text(item.text, color = Dark.copy(alpha = .75f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!expanded) large?.let {
                Image(it, null, Modifier.padding(end = 8.dp).size(40.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
            }
            // tombol buka/tutup terpisah dari ketukan kartu yang membuka aplikasi
            Box(Modifier.size(32.dp).clip(Round).background(Picked).clickable(onClickLabel = if (expanded) "Tutup" else "Buka", onClick = toggle), Alignment.Center) {
                Icon(Ic.Next, if (expanded) "Tutup" else "Buka", Modifier.size(18.dp).graphicsLayer { rotationZ = if (expanded) -90f else 90f }, Dark)
            }
        }
        if (expanded) Details(item, large)
    }
}

@Composable
private fun Details(item: Notif, large: ImageBitmap?) {
    val ctx = LocalContext.current
    var replying by remember(item.key) { mutableStateOf<NotifAction?>(null) }
    var reply by remember(item.key) { mutableStateOf("") }
    Column(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp)) {
        if (item.lines.isNotEmpty()) item.lines.forEach { Text(it, color = Dark, fontSize = 13.sp, lineHeight = 18.sp) }
        else Row {
            Text(item.big.ifEmpty { item.text }, Modifier.weight(1f).heightIn(max = 260.dp).verticalScroll(rememberScrollState()),
                Dark, 13.sp, lineHeight = 19.sp)
            large?.let {
                Image(it, null, Modifier.padding(start = 10.dp).size(56.dp).clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Crop)
            }
        }
        item.picture?.let {
            Image(it, null, Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(18.dp)), contentScale = ContentScale.Crop)
        }
        if (item.progressMax > 0 || item.indeterminate) {
            if (item.indeterminate) LinearProgressIndicator(Modifier.fillMaxWidth())
            else LinearProgressIndicator({ item.progress.toFloat() / item.progressMax }, Modifier.fillMaxWidth())
        }
        val target = replying
        if (target == null) Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            item.actions.forEach { action ->
                FilledTonalButton({
                    if (action.inputs != null) replying = action
                    else if (!send(ctx, action.intent)) Toast.makeText(ctx, "Aksi gagal dijalankan", Toast.LENGTH_SHORT).show()
                }) { Text(action.title, maxLines = 1) }
            }
            if (item.clearable) TextButton({ NotifListener.dismiss(item.key) }) { Text("Hapus") }
        } else {
            fun submit() {
                val inputs = target.inputs ?: return
                if (reply.isBlank()) return
                val fill = Intent()
                val results = Bundle()
                inputs.forEach { results.putCharSequence(it.resultKey, reply) }
                RemoteInput.addResultsToIntent(inputs, fill, results)
                if (send(ctx, target.intent, fill)) { reply = ""; replying = null }
                else Toast.makeText(ctx, "Balasan gagal dikirim", Toast.LENGTH_SHORT).show()
            }
            OutlinedTextField(
                reply, { reply = it }, Modifier.fillMaxWidth(), placeholder = { Text(target.title) },
                shape = RoundedCornerShape(24.dp), maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { submit() }),
            )
            Row(Modifier.fillMaxWidth(), Arrangement.End) {
                TextButton({ replying = null }) { Text("Batal") }
                Button({ submit() }, enabled = reply.isNotBlank()) { Text("Kirim") }
            }
        }
    }
}

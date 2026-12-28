package com.ian.notwin

import android.app.ActivityOptions
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Layout yang tidak memakai tumpukan notifikasi di atasnya. */
private val NoStack = setOf(16, 17, 19, 20)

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
 * Start menu diukur dulu; notifikasi memakai sisa tinggi di atasnya. Saat salah satu dibuka,
 * daftar naik ke depan dan memakai seluruh tinggi layar.
 */
@Composable
fun WithNotifs(open: Boolean, menu: @Composable () -> Unit) {
    var expanded by remember { mutableStateOf<String?>(null) }
    val exists = NotifListener.items.any { it.key == expanded }
    LaunchedEffect(open, exists) { if (!open || !exists) expanded = null }
    val full = open && exists && StartLayout.selected !in NoStack
    BackHandler(full) { expanded = null }
    Layout({
        Box { menu() }
        Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
            androidx.compose.animation.AnimatedVisibility(
                open && StartLayout.selected !in NoStack,
                enter = slideInVertically(spring(.7f, 300f)) { it / 4 } + fadeIn(tween(250, 100)),
                exit = fadeOut(tween(120)),
            ) { NotifList(expanded, full) { expanded = it } }
        }
    }) { measurables, c ->
        val m = measurables[0].measure(c.copy(minHeight = 0))
        val free = (c.maxHeight - m.height).coerceAtLeast(0)
        val height = if (full) c.maxHeight else (free + 6.dp.roundToPx()).coerceAtMost(c.maxHeight)
        val n = measurables[1].measure(Constraints.fixed(c.maxWidth, height))
        layout(c.maxWidth, c.maxHeight) {
            val x = (c.maxWidth - m.width) / 2
            if (!full) n.place(0, 0)
            m.place(x, c.maxHeight - m.height)
            if (full) n.place(0, 0)
        }
    }
}

@Composable
private fun NotifList(expanded: String?, full: Boolean, expand: (String?) -> Unit) =
    BoxWithConstraints(Modifier.fillMaxSize(), Alignment.BottomCenter) {
        val list = NotifListener.items
        if (list.isEmpty() || (!full && maxHeight < 76.dp)) return@BoxWithConstraints
        val state = rememberLazyListState()
        val collapse by rememberUpdatedState(expand)
        LaunchedEffect(expanded, full) {
            val at = list.indexOfFirst { it.key == expanded }
            if (full && at >= 0) state.animateScrollToItem(at)
        }
        // latar gelap; ketuk di luar kartu untuk menutup
        if (full) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .45f))
            .pointerInput(Unit) { detectTapGestures { collapse(null) } })
        LazyColumn(
            Modifier.fillMaxWidth().heightIn(max = maxHeight).padding(horizontal = Gap),
            state,
            contentPadding = PaddingValues(top = Gap),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            itemsIndexed(list, key = { _, it -> it.key }) { i, item ->
                // sudut besar di ujung kelompok, kecil di sambungan, seperti panel notifikasi Android
                val open = item.key == expanded
                val top = if (i == 0 || open) 26.dp else 6.dp
                val bottom = if (i == list.lastIndex || open) 26.dp else 6.dp
                NotifCard(item, open, RoundedCornerShape(top, top, bottom, bottom), Modifier) {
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

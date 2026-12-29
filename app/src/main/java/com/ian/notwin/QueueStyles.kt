package com.ian.notwin

import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

val QueueStyles = listOf(
    "Klasik", "Linimasa", "Tiket", "Mozaik",
    "Kaset", "Kompak", "Piringan", "Fokus",
    "Zigzag", "Tangga", "Buku", "Gelombang",
)

object QueueStyle {
    var selected by mutableIntStateOf(0)
    fun load(p: SharedPreferences) { selected = p.getInt("queueStyle", 0).coerceIn(QueueStyles.indices) }
}

/** Selalu langsung melompat ke lagu aktif saat pertama kali terbaca (termasuk nomor besar),
 * lalu menganimasikan perpindahan track ke atas dengan lembut menggunakan animateScrollBy. */
@Composable
private fun rememberSyncedListState(activeAt: Int): androidx.compose.foundation.lazy.LazyListState {
    val state = rememberLazyListState(initialFirstVisibleItemIndex = activeAt.coerceAtLeast(0))
    var jumped by remember { mutableStateOf(activeAt >= 0) }
    LaunchedEffect(activeAt) {
        if (activeAt < 0) return@LaunchedEffect
        if (!jumped) {
            state.scrollToItem(activeAt)
            jumped = true
        } else {
            val visible = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == activeAt }
            if (visible != null) {
                // Item sudah di layar: geser lembut ke paling atas
                state.animateScrollBy(
                    value = visible.offset.toFloat(),
                    animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing)
                )
            } else {
                // Item jauh di luar layar: lompat dekat dulu lalu luncurkan halus ke atas
                val targetNear = if (activeAt > state.firstVisibleItemIndex) {
                    (activeAt - 1).coerceAtLeast(0)
                } else {
                    (activeAt + 1)
                }
                state.scrollToItem(targetNear)
                val nearItem = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == activeAt }
                if (nearItem != null) {
                    state.animateScrollBy(
                        value = nearItem.offset.toFloat(),
                        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing)
                    )
                } else {
                    state.animateScrollToItem(activeAt)
                }
            }
        }
    }
    return state
}

/** Versi grid untuk Mozaik dengan transisi lembut. */
@Composable
private fun rememberSyncedGridState(activeAt: Int): androidx.compose.foundation.lazy.grid.LazyGridState {
    val state = rememberLazyGridState(initialFirstVisibleItemIndex = activeAt.coerceAtLeast(0))
    var jumped by remember { mutableStateOf(activeAt >= 0) }
    LaunchedEffect(activeAt) {
        if (activeAt < 0) return@LaunchedEffect
        if (!jumped) {
            state.scrollToItem(activeAt)
            jumped = true
        } else {
            val visible = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == activeAt }
            if (visible != null) {
                state.animateScrollBy(
                    value = visible.offset.y.toFloat(),
                    animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing)
                )
            } else {
                val targetNear = if (activeAt > state.firstVisibleItemIndex) {
                    (activeAt - 2).coerceAtLeast(0)
                } else {
                    (activeAt + 2)
                }
                state.scrollToItem(targetNear)
                val nearItem = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == activeAt }
                if (nearItem != null) {
                    state.animateScrollBy(
                        value = nearItem.offset.y.toFloat(),
                        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing)
                    )
                } else {
                    state.animateScrollToItem(activeAt)
                }
            }
        }
    }
    return state
}

data class QueueRow(val id: Long, val title: String, val subtitle: String)

@Composable
private fun SongText(q: QueueRow, ink: Color, big: Boolean, modifier: Modifier = Modifier) = Column(modifier) {
    Text(q.title, color = ink, fontSize = if (big) 17.sp else 14.sp,
        fontWeight = if (big) FontWeight.Bold else null, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(q.subtitle, color = ink.copy(alpha = .65f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Garis waktu: lagu yang sudah lewat memudar, yang berikutnya diberi nomor urut dari lagu sekarang. */
@Composable
fun TimelineQueue(queue: List<QueueRow>, activeAt: Int, modifier: Modifier, skip: (Long) -> Unit) {
    val state = rememberSyncedListState(activeAt)
    val accent = Theme.accent
    val faint = Dark.copy(alpha = .18f)
    LazyColumn(modifier, state) {
        itemsIndexed(queue) { i, q ->
            val on = i == activeAt
            val passed = i < activeAt
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clickable { skip(q.id) }) {
                Box(Modifier.width(36.dp).fillMaxHeight().drawBehind {
                    val c = center
                    val w = 3.dp.toPx()
                    if (i > 0) drawLine(if (i <= activeAt) accent else faint, Offset(c.x, 0f), c, w)
                    if (i < queue.lastIndex) drawLine(if (passed) accent else faint, c, Offset(c.x, size.height), w)
                    if (on) drawCircle(accent.copy(alpha = .25f), 13.dp.toPx(), c)
                    drawCircle(if (on || passed) accent else faint, (if (on) 8.dp else 5.dp).toPx(), c)
                })
                Row(
                    Modifier.weight(1f).padding(vertical = 3.dp)
                        .alpha(if (passed) .5f else 1f).clip(RoundedCornerShape(if (on) 24.dp else 14.dp))
                        .background(if (on) MaterialTheme.colorScheme.primary else Tile)
                        .padding(horizontal = 16.dp, vertical = if (on) 20.dp else 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SongText(q, if (on) MaterialTheme.colorScheme.onPrimary else Dark, on, Modifier.weight(1f))
                    if (activeAt >= 0 && i > activeAt) Text("+${i - activeAt}", Modifier.padding(start = 8.dp),
                        Purple, fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

/** Sobekan tiket: dua lekukan setengah lingkaran di batas potongan, yang lebarnya sama dengan tinggi. */
private val TicketShape = GenericShape { size, _ ->
    val x = size.height
    val r = size.height * .13f
    moveTo(0f, 0f)
    lineTo(x - r, 0f)
    arcTo(Rect(x - r, -r, x + r, r), 180f, -180f, false)
    lineTo(size.width, 0f)
    lineTo(size.width, size.height)
    lineTo(x + r, size.height)
    arcTo(Rect(x - r, size.height - r, x + r, size.height + r), 0f, -180f, false)
    lineTo(0f, size.height)
    close()
}

@Composable
fun TicketQueue(queue: List<QueueRow>, activeAt: Int, modifier: Modifier, skip: (Long) -> Unit) {
    val state = rememberSyncedListState(activeAt)
    LazyColumn(modifier, state, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(queue) { i, q ->
            val on = i == activeAt
            val ink = if (on) MaterialTheme.colorScheme.onPrimary else Dark
            Row(
                Modifier.fillMaxWidth().height(if (on) 84.dp else 64.dp).clip(TicketShape)
                    .background(if (on) MaterialTheme.colorScheme.primary else Tile)
                    .clickable { skip(q.id) }
                    .drawWithContent {
                        drawContent()
                        // garis putus-putus tempat tiket disobek
                        val x = size.height
                        drawLine(ink.copy(alpha = .35f), Offset(x, size.height * .2f), Offset(x, size.height * .8f),
                            2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.fillMaxHeight().aspectRatio(1f), Alignment.Center) {
                    if (on) Icon(Ic.Music, "Sedang diputar", Modifier.size(28.dp), ink)
                    else Text("%02d".format(i + 1), color = Purple, style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black)
                }
                SongText(q, ink, on, Modifier.weight(1f).padding(horizontal = 18.dp))
            }
        }
    }
}

/** Ubin dua kolom; lagu yang diputar melebar penuh. */
@Composable
fun MosaicQueue(queue: List<QueueRow>, activeAt: Int, modifier: Modifier, skip: (Long) -> Unit) {
    val state = rememberSyncedGridState(activeAt)
    LazyVerticalGrid(
        GridCells.Fixed(2), modifier, state,
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(queue.size, span = { GridItemSpan(if (it == activeAt) maxLineSpan else 1) }) { i ->
            val q = queue[i]
            val on = i == activeAt
            val ink = if (on) MaterialTheme.colorScheme.onPrimary else Dark
            Box(
                Modifier.fillMaxWidth().height(if (on) 128.dp else 104.dp)
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 10.dp, bottomStart = 10.dp, bottomEnd = 28.dp))
                    .background(if (on) MaterialTheme.colorScheme.primary else Tile)
                    .clickable { skip(q.id) },
            ) {
                Text("${i + 1}", Modifier.align(Alignment.TopEnd).padding(end = 10.dp),
                    ink.copy(alpha = .16f), fontSize = if (on) 64.sp else 44.sp, fontWeight = FontWeight.Black)
                if (on) Icon(PlayerIcons.Bars, "Sedang diputar", Modifier.padding(16.dp).size(28.dp), ink)
                SongText(q, ink, on, Modifier.align(Alignment.BottomStart).padding(14.dp))
            }
        }
    }
}

/** Label pita kaset: nomor urut dengan aksen garis vertikal di kiri. */
@Composable
fun CassetteQueue(queue: List<QueueRow>, activeAt: Int, modifier: Modifier, skip: (Long) -> Unit) {
    val state = rememberSyncedListState(activeAt)
    LazyColumn(modifier, state, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        itemsIndexed(queue) { i, q ->
            val on = i == activeAt
            val ink = if (on) MaterialTheme.colorScheme.onPrimary else Dark
            Row(
                Modifier.fillMaxWidth().height(if (on) 68.dp else 54.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (on) MaterialTheme.colorScheme.primary else Tile)
                    .clickable { skip(q.id) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(8.dp).fillMaxHeight().background(if (on) ink.copy(alpha = .35f) else Theme.accent))
                Text("%02d".format(i + 1), Modifier.padding(horizontal = 12.dp),
                    if (on) ink else Purple, fontWeight = FontWeight.Black, fontSize = if (on) 18.sp else 14.sp)
                SongText(q, ink, on, Modifier.weight(1f).padding(end = 14.dp))
            }
        }
    }
}

/** Daftar rapat satu baris (judul & artis sejajar) agar muat banyak lagu. */
@Composable
fun CompactQueue(queue: List<QueueRow>, activeAt: Int, modifier: Modifier, skip: (Long) -> Unit) {
    val state = rememberSyncedListState(activeAt)
    LazyColumn(modifier, state, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        itemsIndexed(queue) { i, q ->
            val on = i == activeAt
            val ink = if (on) MaterialTheme.colorScheme.onPrimary else Dark
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(if (on) MaterialTheme.colorScheme.primary else Tile)
                    .clickable { skip(q.id) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(28.dp), Alignment.CenterStart) {
                    if (on) Icon(PlayerIcons.Bars, "Sedang diputar", Modifier.size(16.dp), ink)
                    else Text("${i + 1}", color = Purple, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Text(q.title, Modifier.weight(1f), ink, fontSize = 13.sp,
                    fontWeight = if (on) FontWeight.Bold else null, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(q.subtitle, Modifier.padding(start = 10.dp).widthIn(max = 110.dp),
                    ink.copy(alpha = .6f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Piringan: lencana lingkaran di kiri tiap baris. */
@Composable
fun VinylQueue(queue: List<QueueRow>, activeAt: Int, modifier: Modifier, skip: (Long) -> Unit) {
    val state = rememberSyncedListState(activeAt)
    LazyColumn(modifier, state, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(queue) { i, q ->
            val on = i == activeAt
            val ink = if (on) MaterialTheme.colorScheme.onPrimary else Dark
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(40.dp))
                    .background(if (on) MaterialTheme.colorScheme.primary else Tile)
                    .clickable { skip(q.id) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(if (on) 48.dp else 40.dp).clip(CircleShape)
                        .background(if (on) ink.copy(alpha = .2f) else Dark.copy(alpha = .12f)),
                    Alignment.Center,
                ) {
                    if (on) Icon(Ic.Music, "Sedang diputar", Modifier.size(22.dp), ink)
                    else Text("${i + 1}", color = Purple, fontWeight = FontWeight.Black, fontSize = 14.sp)
                }
                SongText(q, ink, on, Modifier.weight(1f).padding(start = 14.dp, end = 8.dp))
            }
        }
    }
}

/** Fokus: lagu yang sedang diputar tampil besar di dalam kartu, lagu lain ringan tanpa latar. */
@Composable
fun FocusQueue(queue: List<QueueRow>, activeAt: Int, modifier: Modifier, skip: (Long) -> Unit) {
    val state = rememberSyncedListState(activeAt)
    LazyColumn(modifier, state, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        itemsIndexed(queue) { i, q ->
            val on = i == activeAt
            val ink = if (on) MaterialTheme.colorScheme.onPrimary else Dark
            if (on) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable { skip(q.id) }
                        .padding(horizontal = 18.dp, vertical = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(PlayerIcons.Bars, "Sedang diputar", Modifier.padding(end = 14.dp).size(26.dp), ink)
                    SongText(q, ink, true, Modifier.weight(1f))
                }
            } else {
                Column(Modifier.fillMaxWidth().clickable { skip(q.id) }.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", Modifier.width(30.dp), Purple, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        SongText(q, ink, false, Modifier.weight(1f))
                    }
                    HorizontalDivider(Modifier.padding(top = 10.dp, start = 30.dp), color = Dark.copy(alpha = .08f))
                }
            }
        }
    }
}

/** Zigzag (Obrolan): baris ganjil-genap bergantian rata kiri dan kanan dengan ekor sudut membulat. */
@Composable
fun ZigzagQueue(queue: List<QueueRow>, activeAt: Int, modifier: Modifier, skip: (Long) -> Unit) {
    val state = rememberSyncedListState(activeAt)
    LazyColumn(modifier, state, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(queue) { i, q ->
            val on = i == activeAt
            val left = i % 2 == 0
            val ink = if (on) MaterialTheme.colorScheme.onPrimary else Dark
            val shape = if (left) RoundedCornerShape(topStart = 4.dp, topEnd = 24.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
                else RoundedCornerShape(topStart = 24.dp, topEnd = 4.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
            Box(Modifier.fillMaxWidth(), if (left) Alignment.CenterStart else Alignment.CenterEnd) {
                Row(
                    Modifier.fillMaxWidth(if (on) .94f else .84f)
                        .clip(shape)
                        .background(if (on) MaterialTheme.colorScheme.primary else Tile)
                        .clickable { skip(q.id) }
                        .padding(horizontal = 16.dp, vertical = if (on) 16.dp else 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!left) {
                        SongText(q, ink, on, Modifier.weight(1f))
                        Box(Modifier.padding(start = 12.dp).size(28.dp).clip(CircleShape).background(ink.copy(alpha = .12f)), Alignment.Center) {
                            if (on) Icon(PlayerIcons.Bars, "Sedang diputar", Modifier.size(16.dp), ink)
                            else Text("${i + 1}", color = Purple, fontSize = 12.sp, fontWeight = FontWeight.Black)
                        }
                    } else {
                        Box(Modifier.padding(end = 12.dp).size(28.dp).clip(CircleShape).background(ink.copy(alpha = .12f)), Alignment.Center) {
                            if (on) Icon(PlayerIcons.Bars, "Sedang diputar", Modifier.size(16.dp), ink)
                            else Text("${i + 1}", color = Purple, fontSize = 12.sp, fontWeight = FontWeight.Black)
                        }
                        SongText(q, ink, on, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** Tangga (Staircase): tiap lagu menjorok makin dalam dari kiri membentuk undakan berdasarkan jarak dari lagu aktif. */
@Composable
fun StaircaseQueue(queue: List<QueueRow>, activeAt: Int, modifier: Modifier, skip: (Long) -> Unit) {
    val state = rememberSyncedListState(activeAt)
    val accent = Theme.accent
    LazyColumn(modifier, state, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        itemsIndexed(queue) { i, q ->
            val on = i == activeAt
            val passed = activeAt >= 0 && i < activeAt
            val step = (if (activeAt >= 0) kotlin.math.abs(i - activeAt) else i % 4).coerceAtMost(4)
            val ink = if (on) MaterialTheme.colorScheme.onPrimary else Dark
            Row(
                Modifier.fillMaxWidth().padding(start = (step * 18).dp)
                    .alpha(if (passed) .55f else 1f)
                    .clip(RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp, topEnd = 6.dp, bottomEnd = 6.dp))
                    .background(if (on) MaterialTheme.colorScheme.primary else Tile)
                    .clickable { skip(q.id) }
                    .padding(horizontal = 16.dp, vertical = if (on) 18.dp else 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(26.dp), Alignment.CenterStart) {
                    if (on) Icon(Ic.Music, "Sedang diputar", Modifier.size(18.dp), ink)
                    else Text("${i + 1}", color = if (passed) Dark.copy(alpha = .4f) else accent, fontSize = 13.sp, fontWeight = FontWeight.Black)
                }
                SongText(q, ink, on, Modifier.weight(1f))
            }
        }
    }
}

/** Buku (Indeks): daftar bersih tanpa kartu dengan nomor besar di kanan dan garis batas penuh. */
@Composable
fun BookQueue(queue: List<QueueRow>, activeAt: Int, modifier: Modifier, skip: (Long) -> Unit) {
    val state = rememberSyncedListState(activeAt)
    val accent = Theme.accent
    LazyColumn(modifier, state) {
        itemsIndexed(queue) { i, q ->
            val on = i == activeAt
            val ink = if (on) accent else Dark
            Column(Modifier.fillMaxWidth().clickable { skip(q.id) }) {
                Row(
                    Modifier.fillMaxWidth()
                        .background(if (on) accent.copy(alpha = .12f) else Color.Transparent)
                        .padding(horizontal = 10.dp, vertical = if (on) 16.dp else 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (on) Box(Modifier.padding(end = 10.dp).width(4.dp).height(34.dp).clip(Round).background(accent))
                    SongText(q, ink, on, Modifier.weight(1f))
                    Text(
                        "%02d".format(i + 1),
                        Modifier.padding(start = 12.dp),
                        color = if (on) accent else Dark.copy(alpha = .22f),
                        fontSize = if (on) 30.sp else 24.sp,
                        fontWeight = FontWeight.Black,
                    )
                }
                HorizontalDivider(color = if (on) accent else Dark.copy(alpha = .14f), thickness = if (on) 2.dp else 1.dp)
            }
        }
    }
}

/** Gelombang: garis lengkung sinusoidal menghubungkan titik-titik lagu di sisi kiri secara mengalir. */
@Composable
fun WaveQueue(queue: List<QueueRow>, activeAt: Int, modifier: Modifier, skip: (Long) -> Unit) {
    val state = rememberSyncedListState(activeAt)
    val accent = Theme.accent
    val faint = Dark.copy(alpha = .18f)
    LazyColumn(modifier, state) {
        itemsIndexed(queue) { i, q ->
            val on = i == activeAt
            val passed = activeAt >= 0 && i < activeAt
            val ink = if (on) MaterialTheme.colorScheme.onPrimary else Dark
            val swing = if (i % 2 == 0) 0.28f else 0.72f
            val prevSwing = if (i % 2 == 0) 0.72f else 0.28f
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clickable { skip(q.id) }) {
                Canvas(Modifier.width(46.dp).fillMaxHeight()) {
                    val cx = size.width * swing
                    val cy = size.height / 2f
                    val px = size.width * prevSwing
                    val strokeW = 2.5.dp.toPx()
                    if (i > 0) {
                        val path = Path().apply {
                            moveTo(size.width * 0.5f, 0f)
                            quadraticTo(px, cy * 0.3f, cx, cy)
                        }
                        drawPath(path, if (i <= activeAt) accent else faint, style = androidx.compose.ui.graphics.drawscope.Stroke(strokeW))
                    }
                    if (i < queue.lastIndex) {
                        val path = Path().apply {
                            moveTo(cx, cy)
                            quadraticTo(px, cy + (size.height - cy) * 0.7f, size.width * 0.5f, size.height)
                        }
                        drawPath(path, if (passed) accent else faint, style = androidx.compose.ui.graphics.drawscope.Stroke(strokeW))
                    }
                    if (on) drawCircle(accent.copy(alpha = .28f), 12.dp.toPx(), Offset(cx, cy))
                    drawCircle(if (on || passed) accent else faint, (if (on) 7.dp else 4.5.dp).toPx(), Offset(cx, cy))
                }
                Row(
                    Modifier.weight(1f).padding(vertical = 4.dp)
                        .alpha(if (passed) .55f else 1f)
                        .clip(RoundedCornerShape(topStart = 28.dp, bottomStart = 8.dp, topEnd = 8.dp, bottomEnd = 28.dp))
                        .background(if (on) MaterialTheme.colorScheme.primary else Tile)
                        .padding(horizontal = 16.dp, vertical = if (on) 18.dp else 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SongText(q, ink, on, Modifier.weight(1f))
                    if (on) Icon(PlayerIcons.Bars, "Sedang diputar", Modifier.padding(start = 8.dp).size(20.dp), ink)
                }
            }
        }
    }
}

/** Kerangka tiap layout pada bidang 300 x 300, urutannya sama dengan [QueueStyles]. */
fun queueBones(style: Int): List<Bone> {
    fun lines(x: Float, y: Float, w: Float, tone: Int = 1) = listOf(Bone(x, y, w, 9f, 4f, tone), Bone(x, y + 15f, w * .6f, 7f, 3f, tone))
    return when (style) {
        1 -> listOf(Bone(29f, 30f, 3f, 240f, 1f)) + List(5) { i ->
            val y = 12f + i * 56f + if (i > 1) 14f else 0f
            val h = if (i == 1) 62f else 48f
            listOf(Bone(56f, y, 232f, h, if (i == 1) 20f else 12f, if (i == 1) 2 else 0),
                Bone(23f, y + h / 2 - 7f, 14f, 14f, 7f, if (i < 2) 2 else 1)) + lines(72f, y + h / 2 - 12f, 130f)
        }.flatten()
        2 -> List(4) { i ->
            val y = 12f + i * 66f + if (i > 0) 16f else 0f
            val h = if (i == 0) 72f else 56f
            listOf(Bone(12f, y, 276f, h, 10f, if (i == 0) 2 else 0), Bone(12f + h - 8f, y - 8f, 16f, 16f, 8f),
                Bone(12f + h - 8f, y + h - 8f, 16f, 16f, 8f), Bone(28f, y + h / 2 - 9f, 24f, 18f)) +
                lines(12f + h + 18f, y + h / 2 - 11f, 140f)
        }.flatten()
        3 -> listOf(Bone(12f, 12f, 276f, 100f, 24f, 2), Bone(28f, 28f, 24f, 24f, 8f, 0)) + lines(28f, 78f, 150f, 0) +
            List(4) { i ->
                val x = 12f + i % 2 * 142f
                val y = 120f + i / 2 * 86f
                listOf(Bone(x, y, 134f, 78f, 18f, 0), Bone(x + 100f, y + 10f, 22f, 24f)) + lines(x + 12f, y + 46f, 90f)
            }.flatten()
        4 -> List(5) { i -> // Kaset
            val y = 12f + i * 54f + if (i > 0) 10f else 0f
            val h = if (i == 0) 56f else 46f
            listOf(
                Bone(12f, y, 276f, h, 8f, if (i == 0) 2 else 0),
                Bone(12f, y, 10f, h, 4f, if (i == 0) 0 else 2),
                Bone(32f, y + h / 2 - 7f, 18f, 14f, 4f),
            ) + lines(62f, y + h / 2 - 11f, 150f)
        }.flatten()
        5 -> List(7) { i -> // Kompak
            val y = 12f + i * 40f
            listOf(
                Bone(12f, y, 276f, 34f, 8f, if (i == 0) 2 else 0),
                Bone(22f, y + 10f, 14f, 14f, 4f),
                Bone(48f, y + 12f, 130f, 9f, 4f, 1),
                Bone(216f, y + 13f, 56f, 7f, 3f, 1),
            )
        }.flatten()
        6 -> List(5) { i -> // Piringan
            val y = 12f + i * 56f + if (i > 0) 8f else 0f
            val h = if (i == 0) 56f else 46f
            val d = h - 12f
            listOf(
                Bone(12f, y, 276f, h, h / 2f, if (i == 0) 2 else 0),
                Bone(20f, y + 6f, d, d, d / 2f, if (i == 0) 0 else 1),
            ) + lines(20f + d + 14f, y + h / 2 - 11f, 140f)
        }.flatten()
        7 -> listOf( // Fokus
            Bone(12f, 14f, 276f, 74f, 20f, 2),
            Bone(28f, 38f, 22f, 26f, 6f, 0),
        ) + lines(64f, 39f, 160f, 0) + List(4) { i ->
            val y = 108f + i * 46f
            listOf(
                Bone(22f, y + 12f, 16f, 14f, 4f, 1),
                Bone(52f, y + 8f, 140f, 9f, 4f, 1),
                Bone(52f, y + 23f, 84f, 7f, 3f, 1),
                Bone(52f, y + 40f, 226f, 2f, 1f, 0),
            )
        }.flatten()
        8 -> List(5) { i -> // Zigzag
            val left = i % 2 == 0
            val y = 16f + i * 56f
            val w = if (i == 0) 246f else 224f
            val x = if (left) 12f else 288f - w
            val cx = if (left) x + 16f else x + w - 40f
            val lx = if (left) x + 50f else x + 18f
            listOf(
                Bone(x, y, w, 46f, 18f, if (i == 0) 2 else 0),
                Bone(cx, y + 11f, 24f, 24f, 12f, if (i == 0) 0 else 1),
            ) + lines(lx, y + 11f, 120f, if (i == 0) 0 else 1)
        }.flatten()
        9 -> List(5) { i -> // Tangga
            val y = 14f + i * 55f
            val x = 12f + i * 24f
            val h = if (i == 0) 52f else 44f
            listOf(
                Bone(x, y, 288f - x, h, 14f, if (i == 0) 2 else 0),
                Bone(x + 14f, y + h / 2 - 7f, 16f, 14f, 4f, if (i == 0) 0 else 1),
            ) + lines(x + 42f, y + h / 2 - 11f, (220f - x).coerceAtLeast(80f), if (i == 0) 0 else 1)
        }.flatten()
        10 -> List(5) { i -> // Buku
            val y = 16f + i * 54f
            val on = i == 0
            listOf(
                Bone(12f, y + 48f, 276f, if (on) 3f else 1.5f, 1f, if (on) 2 else 0),
                Bone(248f, y + 10f, 34f, 24f, 6f, if (on) 2 else 1),
            ) + (if (on) listOf(Bone(14f, y + 8f, 5f, 30f, 2f, 2)) else emptyList()) +
                lines(if (on) 28f else 16f, y + 11f, 160f, if (on) 2 else 1)
        }.flatten()
        else -> List(5) { i -> // Gelombang
            val y = 14f + i * 55f
            val cx = if (i % 2 == 0) 20f else 36f
            val h = if (i == 0) 50f else 44f
            listOf(
                Bone(27f, y, 2.5f, 55f, 1f, 1),
                Bone(cx - 7f, y + h / 2 - 7f, 14f, 14f, 7f, if (i == 0) 2 else 1),
                Bone(54f, y, 234f, h, 16f, if (i == 0) 2 else 0),
            ) + lines(70f, y + h / 2 - 11f, 140f, if (i == 0) 0 else 1)
        }.flatten()
    }
}

/** Ditampilkan selagi antrean dibaca: kerangka layout terpilih yang berdenyut. */
@Composable
fun QueueLoading() {
    val pulse by rememberInfiniteTransition(label = "muat").animateFloat(
        .45f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "denyut")
    Box(Modifier.fillMaxSize().clipToBounds().graphicsLayer { alpha = pulse }) {
        Skeleton(300f, 300f, queueBones(QueueStyle.selected), background = Color.Transparent)
    }
}

@Composable
fun QueueStyleScreen(prefs: SharedPreferences, close: () -> Unit) {
    BackHandler(onBack = close)
    Surface(Modifier.fillMaxSize().themeBg(PageBg), color = if (Theme.gradient) Color.Transparent else PageBg,
        contentColor = MaterialTheme.colorScheme.onSurface) {
        LazyVerticalGrid(
            GridCells.Fixed(2), Modifier.safeDrawingPadding().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    TopBar(close)
                    PageTitle("Antrean Musik", "Tampilan daftar lagu di panel pemutar")
                }
            }
            items(QueueStyles.size) { i ->
                PickCard(QueueStyles[i], QueueStyle.selected == i, Modifier, {
                    QueueStyle.selected = i
                    prefs.edit().putInt("queueStyle", i).apply()
                }) { Skeleton(300f, 300f, queueBones(i)) }
            }
        }
    }
}

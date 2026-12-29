package com.ian.notwin

import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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

val QueueStyles = listOf("Klasik", "Linimasa", "Tiket", "Mozaik")

object QueueStyle {
    var selected by mutableIntStateOf(0)
    fun load(p: SharedPreferences) { selected = p.getInt("queueStyle", 0).coerceIn(QueueStyles.indices) }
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
    val state = rememberLazyListState(activeAt.coerceAtLeast(0))
    LaunchedEffect(activeAt) { if (activeAt >= 0) state.animateScrollToItem(activeAt) }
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
    val state = rememberLazyListState(activeAt.coerceAtLeast(0))
    LaunchedEffect(activeAt) { if (activeAt >= 0) state.animateScrollToItem(activeAt) }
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
    val state = rememberLazyGridState(activeAt.coerceAtLeast(0))
    LaunchedEffect(activeAt) { if (activeAt >= 0) state.animateScrollToItem(activeAt) }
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
        else -> List(5) { i ->
            val y = 12f + i * 52f + if (i > 0) 16f else 0f
            val h = if (i == 0) 62f else 48f
            listOf(Bone(12f, y, 276f, h, 18f, if (i == 0) 2 else 0), Bone(30f, y + h / 2 - 8f, 16f, 16f, 5f)) +
                lines(68f, y + h / 2 - 12f, 150f)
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
    Surface(Modifier.fillMaxSize(), color = PageBg) {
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

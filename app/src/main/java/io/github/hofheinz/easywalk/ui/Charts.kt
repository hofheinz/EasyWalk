package io.github.hofheinz.easywalk.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.hofheinz.easywalk.R
import io.github.hofheinz.easywalk.core.Hills
import io.github.hofheinz.easywalk.core.Landmark
import io.github.hofheinz.easywalk.core.storey
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Draws the hills as one mountain from edge to edge, with the shaded sides darker and a flag on the highest
 * point. [raised] goes from 0 to 1 while the flag is put up.
 */
internal fun DrawScope.mountain(hills: Hills, x: (Int) -> Float, y: (Int) -> Float, raised: Float = 1f) {
    val last = hills.heights.lastIndex
    val ridge = Path().apply {
        moveTo(0f, y(0))
        for (i in 0..last) lineTo(x(i), y(i))
        lineTo(size.width, y(last))
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
        close()
    }
    drawPath(ridge, Green)
    for (d in hills.descents) {
        val from = x(d.first)
        val end = d.last == last
        val to = if (end) size.width else x(d.last)
        val peak = y(d.first)
        drawPath(
            Path().apply {
                moveTo(from, peak)
                for (i in d) lineTo(x(i), y(i))
                if (end) lineTo(to, y(last))
                lineTo(if (end) to else from + (to - from) * 0.6f, size.height)
                lineTo(from + (to - from) * 0.14f, size.height)
                lineTo(from + (to - from) * 0.04f, (peak + size.height) / 2)
                close()
            },
            DarkGreen,
        )
    }
    flag(Offset(x(hills.top), y(hills.top) + 2.dp.toPx()), raised)
}

/** Near the right edge the flag blows to the left. */
private fun DrawScope.flagIsTurned(x: Float) = x > size.width - 40.dp.toPx()

internal fun DrawScope.flag(foot: Offset, raised: Float = 1f) {
    if (raised <= 0f) return
    val tip = foot.y - FLAG.toPx() * raised
    val side = if (flagIsTurned(foot.x)) -1 else 1
    drawLine(Ink, foot, Offset(foot.x, tip), 4.dp.toPx(), StrokeCap.Round)
    drawPath(
        Path().apply {
            moveTo(foot.x + side * 1.dp.toPx(), tip)
            lineTo(foot.x + side * 30.dp.toPx(), tip + 8.dp.toPx())
            lineTo(foot.x + side * 1.dp.toPx(), tip + 17.dp.toPx())
            close()
        },
        Red,
    )
}

internal val FLAG = 30.dp

/** The mountain of a finished walk. It rises, and then the flag goes up. */
@Composable
fun WalkMountain(hills: Hills, modifier: Modifier = Modifier) {
    val format = rememberFormat()
    val measurer = rememberTextMeasurer()
    val label = stringResource(R.string.highest_point, format.metres(hills.high.roundToInt()))
    val style = LocalTextStyle.current.merge(TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink))
    val time = remember { Animatable(0f) }
    LaunchedEffect(Unit) { time.animateTo(1f, tween(1_600, easing = LinearEasing)) }
    Canvas(modifier.semantics { contentDescription = label }) {
        val rise = FastOutSlowInEasing.transform((time.value / 0.7f).coerceAtMost(1f))
        val raised = ((time.value - 0.7f) / 0.3f).coerceIn(0f, 1f)
        fun px(f: Float) = f / 390 * size.width
        fun py(f: Float) = f / 178 * size.height
        drawPath(
            Path().apply {
                moveTo(px(150f), size.height)
                lineTo(px(296f), py(50f)); lineTo(px(332f), py(82f)); lineTo(px(352f), py(70f)); lineTo(px(390f), py(102f))
                lineTo(px(390f), size.height)
                close()
            },
            DarkYellow,
        )
        val foot = size.height * 0.2f
        val room = size.height - foot - FLAG.toPx() - 4.dp.toPx()
        val x = { i: Int -> (hills.along[i] / hills.lengthM * size.width).toFloat() }
        val y = { i: Int -> size.height - (foot + hills.level(i) * room) * rise }
        mountain(hills, x, y, raised)
        if (raised > 0f) {
            val text = measurer.measure(label, style)
            val flag = x(hills.top)
            val right = flag + 38.dp.toPx()
            val left = if (right + text.size.width < size.width - 8.dp.toPx()) right else flag - text.size.width - (if (flagIsTurned(flag)) 38 else 10).dp.toPx()
            // In the middle of a narrow screen the text fits on neither side.
            if (left >= 8.dp.toPx()) drawText(text, topLeft = Offset(left, y(hills.top) - FLAG.toPx()), alpha = raised)
        }
    }
}

/**
 * The hills of a walk with a slider at the bottom. Both can be dragged, and the button walks along by itself.
 * [position] is an index into the hills, [time] is when the walker was there. The flag goes up when [conquered].
 */
@Composable
fun HillProfile(
    hills: Hills,
    position: Int,
    time: Long,
    climbM: Int?,
    playing: Boolean,
    conquered: Boolean,
    onPlay: () -> Unit,
    onMove: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val format = rememberFormat()
    val along = hills.along
    val total = hills.lengthM
    val hint = stringResource(R.string.slide_hint)
    val here = stringResource(R.string.height_here, format.metres(hills.heights[position].roundToInt()))
    val label = stringResource(R.string.height_label, format.metres(hills.low.roundToInt()), format.metres(hills.high.roundToInt()))
    val move by rememberUpdatedState(onMove)
    fun moveTo(fraction: Float) = move(hills.indexAt(fraction.toDouble()))
    val raised by animateFloatAsState(if (conquered) 1f else 0f, tween(if (conquered) 600 else 0), label = "flag")
    Surface(modifier.fillMaxWidth(), RoundedCornerShape(20.dp), Yellow, Ink) {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, top = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Surface(onPlay, Modifier.weight(1f, fill = false).heightIn(min = 52.dp), shape = RoundedCornerShape(16.dp), color = Ink, contentColor = Color.White) {
                    Row(Modifier.padding(start = 12.dp, end = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        Icon(painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play), null, Modifier.size(24.dp))
                        StrongLine(stringResource(if (playing) R.string.pause else R.string.walk_again), size = 18.sp)
                    }
                }
                Column(Modifier.padding(start = 10.dp).clearAndSetSemantics {}, horizontalAlignment = Alignment.End) {
                    Text(here, fontWeight = FontWeight.Bold)
                    Text(format.clockTime(time), fontSize = 16.sp)
                }
            }
            Canvas(
                Modifier.fillMaxWidth().height(180.dp)
                    .semantics {
                        contentDescription = "$label. $hint"
                        stateDescription = here
                        progressBarRangeInfo = ProgressBarRangeInfo((along[position] / total).toFloat(), 0f..1f)
                        setProgress { moveTo(it); true }
                    }
                    .pointerInput(hills) {
                        val edge = EDGE.toPx()
                        detectTapGestures { moveTo((it.x - edge) / (size.width - 2 * edge)) }
                    }
                    .pointerInput(hills) {
                        val edge = EDGE.toPx()
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            moveTo((change.position.x - edge) / (size.width - 2 * edge))
                        }
                    },
            ) {
                val edge = EDGE.toPx()
                val foot = 58.dp.toPx()
                val room = size.height - foot - FLAG.toPx() - 6.dp.toPx()
                val x = { i: Int -> edge + (along[i] / total * (size.width - 2 * edge)).toFloat() }
                val y = { i: Int -> size.height - foot - hills.level(i) * room }
                mountain(hills, x, y, raised)
                val at = Offset(x(position), y(position))
                val slider = size.height - 26.dp.toPx()
                drawLine(Color.White.copy(alpha = 0.45f), Offset(edge, slider), Offset(size.width - edge, slider), 8.dp.toPx(), StrokeCap.Round)
                drawLine(Color.White, at, Offset(at.x, slider), 2.dp.toPx())
                drawCircle(Color.White, 10.dp.toPx(), at)
                drawCircle(Blue, 7.dp.toPx(), at)
                drawCircle(Color.White, THUMB.toPx() / 2, Offset(at.x, slider))
                drawCircle(Blue, THUMB.toPx() / 2 - 3.dp.toPx(), Offset(at.x, slider))
            }
            storey(climbM)?.let { Text(format.storey(it), Modifier.padding(horizontal = 16.dp, vertical = 12.dp), fontWeight = FontWeight.Bold) }
        }
    }
}

private val EDGE = 28.dp
private val THUMB = 32.dp

/** Landmarks drawn to scale next to everything the user has climbed so far. */
@Composable
fun LandmarkChart(totalM: Int, landmarks: List<Landmark>, modifier: Modifier = Modifier) {
    val format = rememberFormat()
    val measurer = rememberTextMeasurer()
    val you = stringResource(R.string.you)
    val described = landmarks.joinToString { "${format.name(it)} ${format.metres(it.heightM)} m" }
    val label = stringResource(R.string.landmark_chart, format.metres(totalM), described)
    val text = LocalTextStyle.current.merge(TextStyle(fontSize = 15.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, color = Ink, textAlign = TextAlign.Center))
    Canvas(modifier.fillMaxWidth().height(250.dp).semantics { contentDescription = label }) {
        val slot = size.width / landmarks.size
        val base = size.height - 40.dp.toPx()
        val top = 26.dp.toPx()
        val scale = (base - top) / max(landmarks.last().heightM, totalM)
        val lineY = base - totalM * scale
        // Large text settings must not break a name in two.
        val widest = landmarks.maxOf { measurer.measure(format.name(it), text).size.width }
        val nameStyle = text.copy(fontSize = text.fontSize * (slot * 0.94f / widest).coerceAtMost(1f))
        landmarks.forEachIndexed { i, l ->
            val cx = slot * (i + 0.5f)
            val h = l.heightM * scale
            val w = slot * 0.96f
            val y = base - h
            val peak = Path().apply {
                moveTo(cx - w / 2, base)
                lineTo(cx - w * 0.08f, y + h * 0.12f)
                lineTo(cx, y)
                lineTo(cx + w * 0.14f, y + h * 0.24f)
                lineTo(cx + w / 2, base)
                close()
            }
            drawPath(peak, if (l.heightM <= totalM) Green else Color(0xFFC9D5CD))
        }
        drawLine(
            Ink, Offset(0f, lineY), Offset(size.width, lineY), 2.5.dp.toPx(), StrokeCap.Round,
            PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 5.dp.toPx())),
        )
        landmarks.forEachIndexed { i, l ->
            val cx = slot * (i + 0.5f)
            val y = base - l.heightM * scale
            val height = measurer.measure("${format.metres(l.heightM)} m", text.copy(fontWeight = FontWeight.ExtraBold))
            val at = Offset(cx - height.size.width / 2, y - height.size.height - 4.dp.toPx())
            // A white rim keeps the number readable where the line runs behind it.
            drawText(height, Color.White, at, drawStyle = Stroke(6.dp.toPx(), join = StrokeJoin.Round))
            drawText(height, Ink, at, drawStyle = Fill)
            val name = measurer.measure(format.name(l), nameStyle)
            drawText(name, topLeft = Offset(cx - name.size.width / 2, base + 5.dp.toPx()))
        }
        val tag = measurer.measure(you, text.copy(fontWeight = FontWeight.ExtraBold))
        val pad = 9.dp.toPx()
        val box = Size(tag.size.width + 2 * pad, 26.dp.toPx())
        // The tag sits above the line on the left, or below it if the first landmark's number is there.
        val firstTop = base - landmarks.first().heightM * scale - 26.dp.toPx()
        val above = lineY - box.height - 5.dp.toPx()
        val free = above >= 0 && (above + box.height < firstTop || box.width < slot * 0.5f - 24.dp.toPx())
        val y = if (free) above else (lineY + 5.dp.toPx()).coerceAtMost(base - box.height)
        drawRoundRect(Yellow, Offset(0f, y), box, CornerRadius(box.height / 2))
        drawText(tag, topLeft = Offset(pad, y + (box.height - tag.size.height) / 2))
    }
}

/** The time on foot in each week, with a line for the goal. All in minutes. The current week is on the right. */
@Composable
fun WeekBars(weeks: List<Int>, goal: Int, modifier: Modifier = Modifier) {
    val format = rememberFormat()
    val measurer = rememberTextMeasurer()
    val now = stringResource(R.string.now)
    val goalText = stringResource(R.string.goal_line)
    val style = LocalTextStyle.current.merge(TextStyle(fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, color = Ink))
    val values = weeks.joinToString { format.time(it) }
    Canvas(modifier.fillMaxWidth().height(170.dp).semantics { contentDescription = values }) {
        val goalLabel = measurer.measure(goalText, style)
        val nowLabel = measurer.measure(now, style)
        // The word for the goal has its own space at the right, so that no bar can cover it.
        val right = size.width - goalLabel.size.width - 8.dp.toPx()
        val slot = right / weeks.size
        val base = size.height - nowLabel.size.height - 6.dp.toPx()
        val top = goalLabel.size.height + 6.dp.toPx()
        val scale = (base - top) / max(goal * 1.1f, weeks.max().toFloat())
        val bar = 28.dp.toPx().coerceAtMost(slot * 0.7f)
        val line = base - goal * scale
        weeks.forEachIndexed { i, minutes ->
            if (minutes == 0) return@forEachIndexed
            val h = (minutes * scale).coerceAtLeast(4.dp.toPx())
            val left = slot * (i + 0.5f) - bar / 2
            val round = CornerRadius(6.dp.toPx().coerceAtMost(h))
            val shape = Path().apply { addRoundRect(RoundRect(left, base - h, left + bar, base, topLeftCornerRadius = round, topRightCornerRadius = round)) }
            drawPath(shape, Yellow)
            drawPath(shape, Ink, style = Stroke(2.dp.toPx()))
        }
        drawLine(Ink, Offset(0f, base), Offset(right, base), 2.dp.toPx())
        drawLine(
            Ink, Offset(0f, line), Offset(right, line), 2.5.dp.toPx(), StrokeCap.Round,
            PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 5.dp.toPx())),
        )
        drawText(goalLabel, topLeft = Offset(size.width - goalLabel.size.width, line - goalLabel.size.height / 2))
        weeks.forEachIndexed { i, minutes ->
            val center = slot * (i + 0.5f)
            if (minutes > 0) {
                val text = measurer.measure(format.clock(minutes), style)
                val at = Offset(center - text.size.width / 2, base - (minutes * scale).coerceAtLeast(4.dp.toPx()) - text.size.height - 3.dp.toPx())
                // A white rim keeps the number readable where the line runs behind it.
                drawText(text, Color.White, at, drawStyle = Stroke(6.dp.toPx(), join = StrokeJoin.Round))
                drawText(text, Ink, at, drawStyle = Fill)
            }
            if (i == weeks.lastIndex) drawText(nowLabel, topLeft = Offset(center - nowLabel.size.width / 2, base + 5.dp.toPx()))
        }
    }
}

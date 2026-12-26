package io.github.hofheinz.easywalk.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.graphics.drawscope.Fill
import io.github.hofheinz.easywalk.R
import io.github.hofheinz.easywalk.core.Landmark
import io.github.hofheinz.easywalk.core.TrackPoint
import io.github.hofheinz.easywalk.core.distanceM
import kotlin.math.max
import kotlin.math.roundToInt

/** The hills of a walk with a slider underneath. Both can be dragged. [position] is an index into [points]. */
@Composable
fun HillProfile(points: List<TrackPoint>, position: Int, onMove: (Int) -> Unit, modifier: Modifier = Modifier) {
    val format = rememberFormat()
    val heights = remember(points) { points.map { it.height ?: 0f } }
    val along = remember(points) { points.zipWithNext().runningFold(0.0) { sum, (a, b) -> sum + distanceM(a.position, b.position) } }
    val total = along.last().coerceAtLeast(1.0)
    val low = heights.min()
    val high = heights.max()
    // At least 40 m from bottom to top, so that a flat walk looks flat.
    val span = max(high - low, 40f)
    val hint = stringResource(R.string.slide_hint)
    val here = stringResource(R.string.height_here, format.metres(heights[position].roundToInt()))
    val label = stringResource(R.string.height_label, format.metres(low.roundToInt()), format.metres(high.roundToInt()))
    val move by rememberUpdatedState(onMove)
    fun moveTo(fraction: Float) = move(
        along.binarySearch(fraction.coerceIn(0f, 1f) * total).let { if (it >= 0) it else (-it - 1).coerceAtMost(points.lastIndex) },
    )
    Column(modifier) {
        Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, Arrangement.spacedBy(12.dp), Alignment.Bottom) {
            Text(hint, Modifier.weight(1f), fontWeight = FontWeight.Bold)
            Text(here, fontWeight = FontWeight.Bold)
        }
        Canvas(
            Modifier.fillMaxWidth().height(150.dp)
                .semantics {
                    contentDescription = "$label. $hint"
                    stateDescription = here
                    progressBarRangeInfo = ProgressBarRangeInfo((along[position] / total).toFloat(), 0f..1f)
                    setProgress { moveTo(it); true }
                }
                .pointerInput(points) {
                    val edge = THUMB.toPx() / 2
                    detectTapGestures { moveTo((it.x - edge) / (size.width - 2 * edge)) }
                }
                .pointerInput(points) {
                    val edge = THUMB.toPx() / 2
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        moveTo((change.position.x - edge) / (size.width - 2 * edge))
                    }
                },
        ) {
            val edge = THUMB.toPx() / 2
            val base = size.height - 50.dp.toPx()
            fun x(i: Int) = edge + (along[i] / total * (size.width - 2 * edge)).toFloat()
            fun y(i: Int) = base - 6.dp.toPx() - (heights[i] - low) / span * (base - 22.dp.toPx())
            val top = Path().apply { points.indices.forEach { if (it == 0) moveTo(x(0), y(0)) else lineTo(x(it), y(it)) } }
            val area = Path().apply {
                addPath(top)
                lineTo(x(points.lastIndex), base)
                lineTo(x(0), base)
                close()
            }
            drawPath(area, GreenPale)
            drawPath(top, Green, style = Stroke(3.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round))
            val at = Offset(x(position), y(position))
            val slider = size.height - 24.dp.toPx()
            drawLine(Color(0xFF9DB3A6), Offset(edge / 2, slider), Offset(size.width - edge / 2, slider), 8.dp.toPx(), StrokeCap.Round)
            drawLine(Ink, Offset(at.x, 0f), Offset(at.x, slider), 2.dp.toPx())
            drawCircle(Color.White, 10.dp.toPx(), at)
            drawCircle(Blue, 7.dp.toPx(), at)
            drawCircle(Color.White, edge, Offset(at.x, slider))
            drawCircle(Blue, edge - 3.dp.toPx(), Offset(at.x, slider))
        }
    }
}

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

/** One column per week, one dot per walk, and open circles up to the goal. The current week is on the right. */
@Composable
fun WeekDots(weeks: List<Int>, goal: Int, modifier: Modifier = Modifier) {
    val now = stringResource(R.string.now)
    val rows = max(goal, weeks.max()).coerceAtMost(7)
    Row(modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = weeks.joinToString() }) {
        weeks.forEachIndexed { i, count ->
            Column(Modifier.weight(1f), Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
                for (row in rows downTo 1) {
                    Box(
                        when {
                            row <= count -> Modifier.size(24.dp).background(Yellow, CircleShape).border(2.dp, Ink, CircleShape)
                            row <= goal -> Modifier.size(24.dp).dashedCircle(2.dp)
                            else -> Modifier.size(24.dp)
                        },
                    )
                }
                Text(if (i == weeks.lastIndex) now else "", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

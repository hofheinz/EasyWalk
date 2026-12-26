package io.github.hofheinz.easywalk.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.hofheinz.easywalk.R
import io.github.hofheinz.easywalk.core.Area
import io.github.hofheinz.easywalk.core.LatLon
import io.github.hofheinz.easywalk.core.TrackPoint
import io.github.hofheinz.easywalk.core.cornersOf
import io.github.hofheinz.easywalk.core.lengthM
import io.github.hofheinz.easywalk.core.walkingSpeed
import io.github.hofheinz.easywalk.data.SavedArea
import kotlin.math.roundToInt

/** The size of an area at first, and the largest that can be stored at once. */
const val AREA_SIDE_M = 15_000.0
private const val MAX_AREA_SIDE_M = 20_500.0

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().background(Ground).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp),
    Arrangement.spacedBy(12.dp),
    content = content,
)

// ---------- Storing a map for walks without internet ----------

/** The user moves the map under a fixed frame and stores what is in it. */
@Composable
fun SaveMapScreen(
    areas: List<SavedArea>,
    connection: Connection,
    start: Area?,
    onSave: (Area) -> Unit,
    onResume: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onBack: () -> Unit,
) {
    var target by remember { mutableStateOf(start) }
    var framed by remember { mutableStateOf(start) }
    var asking by rememberSaveable { mutableStateOf<Long?>(null) }
    val running = areas.find { it.running }
    val shown = running ?: areas.filter { area -> framed?.center?.let { it in area.area } == true }.maxByOrNull { it.progress }
    if (running != null) KeepScreenOn()
    Column(Modifier.fillMaxSize().background(Ground)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val content = MapContent(saved = areas.filter { it.complete }.map { it.area }, camera = MapCamera.Frame(target))
            WalkMap(content, Modifier.fillMaxSize(), onFrame = { framed = it }) {
                if (shown == null) Frame(Modifier.fillMaxSize())
            }
            BackButton(onBack)
        }
        Panel {
            val place = framed
            when {
                shown == null && (place == null || place.widthM > MAX_AREA_SIDE_M) -> {
                    Texts(stringResource(R.string.save_map_title), stringResource(R.string.save_map_too_large))
                    BigButton(stringResource(R.string.zoom_in), { target = place?.let { Area.around(it.center, AREA_SIDE_M) } }, icon = R.drawable.ic_plus)
                }
                shown == null && place != null -> {
                    val size = stringResource(R.string.save_map_size, place.megabytes)
                    val note = when (connection) {
                        Connection.NONE -> stringResource(R.string.save_map_no_internet)
                        Connection.MOBILE -> "$size ${stringResource(R.string.save_map_mobile)}"
                        Connection.WIFI -> size
                    }
                    Texts(stringResource(R.string.save_map_title), note)
                    if (connection != Connection.NONE) BigButton(stringResource(R.string.save_map), { onSave(place) })
                }
                shown != null && shown.complete -> {
                    val size = stringResource(R.string.megabytes, (shown.bytes / 1e6).roundToInt().coerceAtLeast(1))
                    Texts(stringResource(R.string.map_saved), "${stringResource(R.string.map_saved_text)} ($size)")
                    BigButton(stringResource(R.string.done), onBack)
                    DeleteMap { asking = shown.id }
                }
                shown != null -> {
                    val percent = (shown.progress * 100).toInt()
                    val note = when {
                        connection == Connection.NONE -> R.string.map_waiting
                        shown.running -> R.string.map_saving_text
                        else -> R.string.map_interrupted
                    }
                    Texts(stringResource(if (shown.running) R.string.map_saving else R.string.map_partly, percent), stringResource(note))
                    LinearProgressIndicator(
                        progress = { shown.progress }, Modifier.fillMaxWidth().height(14.dp), color = Green, trackColor = GreenPale,
                        strokeCap = StrokeCap.Round, gapSize = (-14).dp, drawStopIndicator = {},
                    )
                    if (!shown.running && connection != Connection.NONE) BigButton(stringResource(R.string.map_continue), { onResume(shown.id) })
                    if (shown.running) {
                        BigButton(stringResource(R.string.cancel), { onDelete(shown.id) }, color = Ink, outlined = true, height = 60.dp, size = 20.sp)
                    } else {
                        DeleteMap { asking = shown.id }
                    }
                }
            }
        }
    }
    asking?.let { id ->
        Question(
            title = stringResource(R.string.delete_map_question),
            text = stringResource(R.string.delete_map_text),
            yes = stringResource(R.string.delete_yes),
            no = stringResource(R.string.delete_no),
            onYes = { asking = null; onDelete(id) },
            onNo = { asking = null },
            yesColor = Red,
        )
    }
}

@Composable
private fun DeleteMap(onClick: () -> Unit) = BigButton(
    stringResource(R.string.delete_map), onClick, color = Red, outlined = true, height = 60.dp, size = 18.sp, icon = R.drawable.ic_trash,
)

@Composable
private fun Texts(title: String, text: String) = Column(Modifier.padding(horizontal = 8.dp), Arrangement.spacedBy(4.dp)) {
    Strong(title, size = 22.sp)
    Quiet(text)
}

/** Everything outside the frame is darker. */
@Composable
private fun Frame(modifier: Modifier) {
    val top = mapTopInset().toFloat()
    Canvas(modifier) {
        val frame = RoundRect(frameIn(size, top), CornerRadius(20.dp.toPx()))
        val outside = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(androidx.compose.ui.geometry.Rect(androidx.compose.ui.geometry.Offset.Zero, size))
            addRoundRect(frame)
        }
        drawPath(outside, Ink.copy(alpha = 0.42f))
        val edge = Path().apply { addRoundRect(frame) }
        drawPath(edge, Ink, style = Stroke(9.dp.toPx()))
        drawPath(edge, Yellow, style = Stroke(5.dp.toPx()))
    }
}

/** Otherwise the phone falls asleep and Android stops the download. */
@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

// ---------- Adding the beginning that was missed ----------

/**
 * For those who press Start only after a while: they tap where they set out, or tap their way back in
 * steps. The first line starts at the first recorded position.
 */
@Composable
fun BeginningScreen(points: List<TrackPoint>, durationMs: Long, onSave: (List<LatLon>) -> Unit, onBack: () -> Unit) {
    val format = rememberFormat()
    val recorded = remember(points) { points.filter { !it.added }.map { it.position } }
    val start = recorded.firstOrNull() ?: return onBack()
    val before = remember(points) { cornersOf(points) }
    var corners by remember(points) { mutableStateOf(before) }
    val line = listOf(start) + corners
    Column(Modifier.fillMaxSize().background(Ground)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val content = MapContent(listOf(recorded), added = line, marker = line.last(), camera = MapCamera.Near(start))
            WalkMap(content, Modifier.fillMaxSize(), onTap = { corners = corners + it })
            BackButton(onBack)
        }
        Panel {
            if (corners.isEmpty()) {
                Texts(stringResource(R.string.beginning_title), stringResource(R.string.beginning_text))
            } else {
                val length = lengthM(line)
                val time = format.duration((length / walkingSpeed(lengthM(recorded), durationMs) * 1000).toLong())
                Texts(
                    stringResource(R.string.beginning_length, format.km(length), "${time.value}\u00A0${time.unit}"),
                    stringResource(R.string.beginning_more),
                )
            }
            if (corners.isNotEmpty() || corners != before) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (corners.isNotEmpty()) {
                        BigButton(
                            stringResource(R.string.undo), { corners = corners.dropLast(1) }, Modifier.weight(1f), Ink, outlined = true,
                            height = 72.dp, size = 18.sp,
                        )
                    }
                    BigButton(stringResource(R.string.save), { onSave(corners) }, Modifier.weight(1f), height = 72.dp, size = 22.sp)
                }
            }
        }
    }
}

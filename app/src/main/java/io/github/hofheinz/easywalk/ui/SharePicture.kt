package io.github.hofheinz.easywalk.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import io.github.hofheinz.easywalk.R
import io.github.hofheinz.easywalk.core.Hills
import io.github.hofheinz.easywalk.core.LatLon
import io.github.hofheinz.easywalk.core.PictureFrame
import io.github.hofheinz.easywalk.core.Region
import io.github.hofheinz.easywalk.core.TrackPoint
import io.github.hofheinz.easywalk.core.WalkSummary
import io.github.hofheinz.easywalk.data.MapServer
import io.github.hofheinz.easywalk.data.prepareMaps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.Style
import org.maplibre.android.snapshotter.MapSnapshotter
import java.io.File
import java.time.Instant
import kotlin.coroutines.resume

private const val WIDTH = 360
private const val HEIGHT = 510
private const val MAP_HEIGHT = 262
private const val SCALE = 3f
private const val HEIGHTS = "© Mapterhorn"
private val CREDITS = mapOf(
    Region.GERMANY to "© basemap.de / BKG (CC BY 4.0)",
    Region.SWITZERLAND to "© swisstopo",
    Region.ELSEWHERE to "OpenFreeMap © OpenMapTiles © OpenStreetMap",
)
private const val MAP_TIMEOUT_MS = 12_000L

/** Makes a picture of the walk and lets the user choose an app to send it with. */
suspend fun shareWalk(context: Context, walk: WalkSummary, points: List<TrackPoint>) {
    val frame = frameOf(points)
    val map = loadMap(context, frame, points.first().position)
    // The licences of the maps ask for this wherever the map is shown.
    val credit = if (map == null) HEIGHTS else "${CREDITS.getValue(Region.of(points.first().position))}, $HEIGHTS"
    val file = withContext(Dispatchers.Default) {
        val picture = drawWalkPicture(context, walk, points, frame, map, credit)
        val folder = File(context.cacheDir, "share").apply { deleteRecursively(); mkdirs() }
        val day = Instant.ofEpochMilli(walk.startedAt).atZone(Format(context).zone).toLocalDate()
        File(folder, "EasyWalk-$day.jpg").also { f -> f.outputStream().use { picture.asAndroidBitmap().compress(Bitmap.CompressFormat.JPEG, 90, it) } }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)
    val format = Format(context)
    val distance = format.distance(walk.distanceM)
    val time = format.duration(walk.durationMs)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/jpeg"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, context.getString(R.string.share_text, "${distance.value} ${distance.unit}", "${time.value} ${time.unit}"))
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

internal fun frameOf(points: List<TrackPoint>) = PictureFrame(points.map { it.position }, WIDTH.toDouble(), MAP_HEIGHT.toDouble(), 24.0, marginTop = 44.0)

/** Null if there is no map, for example without internet. The walk is then drawn on a plain background. */
private suspend fun loadMap(context: Context, frame: PictureFrame, place: LatLon): ImageBitmap? = withContext(Dispatchers.Main) {
    prepareMaps(context)
    withTimeoutOrNull(MAP_TIMEOUT_MS) {
        suspendCancellableCoroutine { waiting ->
            val options = MapSnapshotter.Options(WIDTH, MAP_HEIGHT)
                .withPixelRatio(SCALE)
                .withStyleBuilder(Style.Builder().fromUri(MapServer.styleUrl(Region.of(place))))
                .withCameraPosition(CameraPosition.Builder().target(LatLng(frame.center.lat, frame.center.lon)).zoom(frame.zoom).build())
                .withLogo(false)
                .withAttribution(false)
            val snapshotter = MapSnapshotter(context, options)
            waiting.invokeOnCancellation { snapshotter.cancel() }
            snapshotter.start(
                { if (waiting.isActive) waiting.resume(it.bitmap.asImageBitmap()) },
                { if (waiting.isActive) waiting.resume(null) },
            )
        }
    }
}

/** Always the same size and font size, whatever the phone is set to. */
internal fun drawWalkPicture(context: Context, walk: WalkSummary, points: List<TrackPoint>, frame: PictureFrame, map: ImageBitmap?, credit: String): ImageBitmap {
    val density = Density(SCALE, 1f)
    val measurer = TextMeasurer(createFontFamilyResolver(context), density, LayoutDirection.Ltr)
    val picture = ImageBitmap((WIDTH * SCALE).toInt(), (HEIGHT * SCALE).toInt())
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(picture), Size(picture.width.toFloat(), picture.height.toFloat())) {
        val hills = Hills.of(points)
        drawRect(Yellow)
        drawMap(points, hills, frame, map)
        val source = measurer.measure(credit, BASE.copy(fontSize = 9.sp, lineHeight = 11.sp))
        val corner = Offset(size.width - source.size.width - 6.dp.toPx(), MAP_HEIGHT.dp.toPx() - source.size.height - 2.dp.toPx())
        drawRect(Color.White.copy(alpha = 0.75f), corner - Offset(6.dp.toPx(), 2.dp.toPx()), Size(size.width - corner.x + 6.dp.toPx(), source.size.height + 4.dp.toPx()))
        drawText(source, topLeft = corner)
        drawNumbers(Format(context), context, walk, measurer)
        val ground = 100.dp.toPx()
        inset(0f, size.height - ground - FLAG.toPx(), 0f, 0f) {
            if (hills == null) {
                drawRect(Green, Offset(0f, size.height - 34.dp.toPx()))
            } else {
                val foot = 34.dp.toPx()
                val room = ground - foot - 6.dp.toPx()
                mountain(hills, { (hills.along[it] / hills.lengthM * size.width).toFloat() }, { size.height - foot - hills.level(it) * room })
            }
        }
        val name = measurer.measure("EasyWalk", BASE.copy(fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color.White))
        drawText(name, topLeft = Offset(size.width - name.size.width - 14.dp.toPx(), size.height - name.size.height - 8.dp.toPx()))
    }
    return picture
}

private val BASE = TextStyle(fontFamily = Overpass, color = Ink)

private fun DrawScope.drawMap(points: List<TrackPoint>, hills: Hills?, frame: PictureFrame, map: ImageBitmap?) {
    val area = IntSize(size.width.toInt(), (MAP_HEIGHT * SCALE).toInt())
    if (map == null) drawRect(Color(0xFFDCE9D0), size = Size(area.width.toFloat(), area.height.toFloat())) else drawImage(map, dstSize = area)
    fun at(p: TrackPoint) = frame.at(p.position).let { (x, y) -> Offset((x * SCALE).toFloat(), (y * SCALE).toFloat()) }
    fun path(part: List<TrackPoint>) = Path().apply { part.forEachIndexed { i, p -> at(p).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } } }
    fun line(path: Path, color: Color, width: Float, effect: PathEffect? = null, cap: StrokeCap = StrokeCap.Round) =
        drawPath(path, color, style = Stroke(width * SCALE, cap = cap, join = StrokeJoin.Round, pathEffect = effect))
    val (added, recorded) = points.partition { it.added }
    if (added.isNotEmpty()) {
        val beginning = path(added + recorded.take(1))
        line(beginning, Ink, 8f)
        line(beginning, Color.White, 4.5f)
        line(beginning, Yellow, 4.5f, PathEffect.dashPathEffect(floatArrayOf(9 * SCALE, 6 * SCALE)), StrokeCap.Butt)
    }
    val walk = path(recorded)
    line(walk, Ink, 8f)
    line(walk, Yellow, 4.5f)
    // The same flag as on the mountain below.
    if (hills != null) flag(at(points[hills.top]))
}

private fun DrawScope.drawNumbers(format: Format, context: Context, walk: WalkSummary, measurer: TextMeasurer) {
    val left = 18.dp.toPx()
    var y = (MAP_HEIGHT + 10).dp.toPx()
    val title = measurer.measure(format.title(walk.startedAt), BASE.copy(fontSize = 25.sp, fontWeight = FontWeight.ExtraBold))
    drawText(title, topLeft = Offset(left, y))
    val day = measurer.measure(format.day(walk.startedAt), BASE.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold))
    y += title.size.height
    drawText(day, topLeft = Offset(left, y))
    y += day.size.height + 6.dp.toPx()
    val numbers = listOf(
        format.distance(walk.distanceM) to R.string.walked, format.duration(walk.durationMs) to R.string.on_foot, format.climb(walk.climbM) to R.string.climbed,
    )
    numbers.forEachIndexed { i, (quantity, label) ->
        val x = left + i * (size.width - left) / 3
        val value = measurer.measure(
            buildAnnotatedString {
                append(quantity.value)
                withStyle(SpanStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold)) { append("\u00A0${quantity.unit}") }
            },
            BASE.copy(fontSize = 28.sp, fontWeight = FontWeight.ExtraBold),
        )
        drawText(value, topLeft = Offset(x, y))
        drawText(measurer.measure(context.getString(label), BASE.copy(fontSize = 14.sp)), topLeft = Offset(x, y + value.size.height - 2.dp.toPx()))
    }
}

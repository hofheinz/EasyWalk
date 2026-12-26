package io.github.hofheinz.easywalk.ui

import android.graphics.Color
import android.graphics.Point
import android.graphics.PointF
import android.view.View
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.hofheinz.easywalk.R
import io.github.hofheinz.easywalk.core.Area
import io.github.hofheinz.easywalk.core.LatLon
import io.github.hofheinz.easywalk.core.Region
import io.github.hofheinz.easywalk.data.MapServer
import io.github.hofheinz.easywalk.data.prepareMaps
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Polygon

/** What a map shows. */
data class MapContent(
    val tracks: List<List<LatLon>> = emptyList(),
    /** The part of a walk that was added later, drawn as a dashed line. */
    val added: List<LatLon> = emptyList(),
    val marker: LatLon? = null,
    /** The part of the walk that is still ahead, while it is being walked again. */
    val ahead: List<LatLon> = emptyList(),
    /** Areas that are stored on the phone. */
    val saved: List<Area> = emptyList(),
    val camera: MapCamera = MapCamera.Everything,
)

sealed interface MapCamera {
    /** All the walks. */
    data object Everything : MapCamera

    /** Moves along with the marker. */
    data object Follow : MapCamera

    data class Near(val place: LatLon) : MapCamera

    /** Fits [area] into the frame, see [frameIn]. Null shows Germany and Switzerland. */
    data class Frame(val area: Area?) : MapCamera
}

/**
 * Where the frame for choosing an area is on a map of the given size. [top] is covered by the back button. The
 * frame is right below it, so that the zoom buttons have room at the bottom.
 */
fun frameIn(size: Size, top: Float): Rect {
    val side = minOf(size.width * 0.86f, (size.height - top) * 0.94f).coerceAtLeast(1f)
    return Rect(Offset((size.width - side) / 2, top + (size.height - top) * 0.02f), Size(side, side))
}

/** How much of the top of a full-screen map the clock and the back button cover, in pixels. */
@Composable
fun mapTopInset(): Int {
    val density = LocalDensity.current
    return WindowInsets.statusBars.getTop(density) + with(density) { 92.dp.roundToPx() }
}

/** Replaces the map in tests, which have no graphics hardware to draw it. */
val LocalMapStandIn = staticCompositionLocalOf<(@Composable (MapContent, Modifier) -> Unit)?> { null }

/**
 * [onTap] gets every place the user taps. [onFrame] gets the area in the frame whenever the map has moved.
 * [overlay] is drawn on the map, but below the zoom buttons.
 */
@Composable
fun WalkMap(
    content: MapContent,
    modifier: Modifier = Modifier,
    onTap: ((LatLon) -> Unit)? = null,
    onFrame: ((Area) -> Unit)? = null,
    overlay: @Composable () -> Unit = {},
) {
    LocalMapStandIn.current?.let { standIn ->
        standIn(content, modifier)
        overlay()
        return
    }
    val context = LocalContext.current
    val label = stringResource(R.string.map_label)
    val inset = with(LocalDensity.current) { 56.dp.roundToPx() }
    val topInset = mapTopInset()
    val controller = remember {
        prepareMaps(context)
        MapController(MapView(context).apply { onCreate(null) }, inset)
    }
    SideEffect {
        controller.topInset = topInset
        controller.onTap = onTap
        controller.onFrame = onFrame
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> controller.onLifecycle(event) }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            controller.close()
        }
    }
    Box(modifier) {
        AndroidView({ controller.view.apply { contentDescription = label } }, Modifier.fillMaxSize())
        overlay()
        // Pinching is not obvious to everyone, so there are buttons too.
        Column(Modifier.align(Alignment.BottomEnd).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SquareButton(R.drawable.ic_plus, stringResource(R.string.zoom_in), { controller.zoom(1.0) })
            SquareButton(R.drawable.ic_minus, stringResource(R.string.zoom_out), { controller.zoom(-1.0) })
        }
    }
    LaunchedEffect(content) { controller.show(content) }
}

private class MapController(val view: MapView, private val inset: Int) {
    var topInset = inset
    var onTap: ((LatLon) -> Unit)? = null
    var onFrame: ((Area) -> Unit)? = null
    private var map: MapLibreMap? = null
    private var style: Style? = null
    private var region: Region? = null
    private var content = MapContent()

    /** What the layers show already. A walk that is being walked again changes the content many times a second. */
    private var drawn: MapContent? = null

    /** What the camera was last moved to, so that it does not undo the user's own moves. */
    private var framed: Any? = null
    private var started = false
    private var resumed = false
    private var closed = false

    init {
        view.getMapAsync { m ->
            map = m
            m.uiSettings.apply {
                isRotateGesturesEnabled = false
                isTiltGesturesEnabled = false
                isLogoEnabled = false
                attributionGravity = android.view.Gravity.BOTTOM or android.view.Gravity.START
                setAttributionMargins(24, 0, 0, 24)
            }
            m.setMaxZoomPreference(18.0)
            // Before the first GPS position: all of Germany and Switzerland.
            m.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(50.0, 9.5), 4.5))
            m.addOnMapClickListener { p ->
                onTap?.invoke(LatLon(p.latitude, p.longitude))
                onTap != null
            }
            m.addOnCameraIdleListener(::reportFrame)
            update()
        }
        // The first time round the view has no size yet, and a walk cannot be fitted into it.
        view.addOnLayoutChangeListener { _: View, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) {
                if (content.camera == MapCamera.Everything || content.camera == MapCamera.Follow) framed = null
                view.post {
                    if (!closed) {
                        moveCamera()
                        reportFrame()
                    }
                }
            }
        }
    }

    fun show(content: MapContent) {
        // Walking again starts with a view of the whole walk.
        if (content.ahead.isNotEmpty() && this.content.ahead.isEmpty()) framed = null
        this.content = content
        update()
    }

    private fun update() {
        val anchor = content.tracks.firstNotNullOfOrNull { it.firstOrNull() } ?: content.marker ?: (content.camera as? MapCamera.Frame)?.area?.center
        showStyleOf(anchor?.let(Region::of) ?: region ?: Region.GERMANY)
        draw()
        moveCamera()
    }

    private fun showStyleOf(wanted: Region) {
        val map = map ?: return
        if (wanted == region) return
        region = wanted
        style = null
        map.setStyle(Style.Builder().fromUri(MapServer.styleUrl(wanted))) { loaded ->
            if (region == wanted && !closed) {
                addOwnLayers(loaded)
                drawn = null
                style = loaded
                draw()
            }
        }
    }

    private fun draw() {
        val style = style ?: return
        fun fill(source: String, features: List<Feature>) =
            style.getSourceAs<GeoJsonSource>(source)?.setGeoJson(FeatureCollection.fromFeatures(features))
        val old = drawn
        if (old?.tracks != content.tracks) fill(TRACKS, content.tracks.filter { it.size > 1 }.map { it.feature() })
        if (old?.added != content.added) fill(ADDED, listOf(content.added).filter { it.size > 1 }.map { it.feature() })
        if (old == null || old.ahead != content.ahead) fill(AHEAD, listOf(content.ahead).filter { it.size > 1 }.map { it.feature() })
        if (old == null || old.marker != content.marker) fill(MARKER, listOfNotNull(content.marker?.let { Feature.fromGeometry(it.point()) }))
        if (old?.saved != content.saved) fill(SAVED, content.saved.map { Feature.fromGeometry(Polygon.fromLngLats(listOf(it.corners().map { p -> p.point() }))) })
        drawn = content
    }

    private fun moveCamera() {
        val map = map ?: return
        if (view.width == 0) return
        when (val camera = content.camera) {
            is MapCamera.Follow -> {
                val here = content.marker ?: return
                val target = LatLng(here.lat, here.lon)
                if (framed == null) map.moveCamera(CameraUpdateFactory.newLatLngZoom(target, 15.0))
                else map.animateCamera(CameraUpdateFactory.newLatLng(target))
                framed = camera
            }
            is MapCamera.Near -> {
                if (framed == camera) return
                framed = camera
                map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(camera.place.lat, camera.place.lon), 13.8))
            }
            is MapCamera.Frame -> {
                if (framed == camera) return
                framed = camera
                val area = camera.area ?: return
                val frame = frameIn(Size(view.width.toFloat(), view.height.toFloat()), topInset.toFloat())
                val bounds = LatLngBounds.from(area.north, area.east, area.south, area.west)
                map.moveCamera(
                    CameraUpdateFactory.newLatLngBounds(
                        bounds, frame.left.toInt(), frame.top.toInt(), view.width - frame.right.toInt(), view.height - frame.bottom.toInt(),
                    ),
                )
            }
            is MapCamera.Everything -> {
                // Only when the walks change. Otherwise moving the slider would undo the user's zooming.
                val all = content.tracks.flatten() + content.added
                if (all.isEmpty() || framed == all) return
                framed = all
                showAll(map, all)
            }
        }
    }

    private fun showAll(map: MapLibreMap, all: List<LatLon>) {
        if (all.all { it == all[0] }) {
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(all[0].lat, all[0].lon), 15.0))
            return
        }
        val bounds = LatLngBounds.Builder().includes(all.map { LatLng(it.lat, it.lon) }).build()
        // On a very small map the margins must leave room for the walk.
        val shrink = minOf(1f, 0.5f * view.height / (topInset + inset))
        val side = (inset * shrink).toInt()
        map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, side, (topInset * shrink).toInt(), side, side))
        if (map.cameraPosition.zoom > 16) map.moveCamera(CameraUpdateFactory.zoomTo(16.0))
    }

    private fun reportFrame() {
        val report = onFrame ?: return
        val map = map ?: return
        if (view.width == 0 || closed) return
        val frame = frameIn(Size(view.width.toFloat(), view.height.toFloat()), topInset.toFloat())
        val northWest = map.projection.fromScreenLocation(PointF(frame.left, frame.top))
        val southEast = map.projection.fromScreenLocation(PointF(frame.right, frame.bottom))
        val area = Area(southEast.latitude, northWest.longitude, northWest.latitude, southEast.longitude)
        // Another country has another map.
        if (map.cameraPosition.zoom > 8) showStyleOf(Region.of(area.center))
        report(area)
    }

    fun zoom(by: Double) {
        val update = if (content.camera is MapCamera.Frame) {
            val center = frameIn(Size(view.width.toFloat(), view.height.toFloat()), topInset.toFloat()).center
            CameraUpdateFactory.zoomBy(by, Point(center.x.toInt(), center.y.toInt()))
        } else {
            CameraUpdateFactory.zoomBy(by)
        }
        map?.animateCamera(update)
    }

    fun onLifecycle(event: Lifecycle.Event) {
        if (closed) return
        when (event) {
            Lifecycle.Event.ON_START -> { view.onStart(); started = true }
            Lifecycle.Event.ON_RESUME -> { view.onResume(); resumed = true }
            Lifecycle.Event.ON_PAUSE -> { view.onPause(); resumed = false }
            Lifecycle.Event.ON_STOP -> { view.onStop(); started = false }
            else -> Unit
        }
    }

    fun close() {
        if (closed) return
        closed = true
        if (resumed) view.onPause()
        if (started) view.onStop()
        view.onDestroy()
    }

    private companion object {
        const val TRACKS = "easywalk-tracks"
        const val ADDED = "easywalk-added"
        const val AHEAD = "easywalk-ahead"
        const val MARKER = "easywalk-marker"
        const val SAVED = "easywalk-saved"
    }

    private fun addOwnLayers(style: Style) {
        for (source in listOf(SAVED, TRACKS, ADDED, AHEAD, MARKER)) style.addSource(GeoJsonSource(source))
        style.addLayer(
            FillLayer("easywalk-saved-fill", SAVED).withProperties(PropertyFactory.fillColor(GREEN), PropertyFactory.fillOpacity(0.18f)),
        )
        style.addLayer(line("easywalk-saved-line", SAVED, GREEN, 3f))
        style.addLayer(line("easywalk-added-casing", ADDED, INK, 9f))
        style.addLayer(line("easywalk-added-line", ADDED, Color.WHITE, 5f))
        style.addLayer(
            line("easywalk-added-dashes", ADDED, YELLOW, 5f)
                .withProperties(PropertyFactory.lineCap(Property.LINE_CAP_BUTT), PropertyFactory.lineDasharray(arrayOf(2f, 1.4f))),
        )
        style.addLayer(line("easywalk-casing", TRACKS, INK, 9f))
        style.addLayer(line("easywalk-line", TRACKS, YELLOW, 5f))
        style.addLayer(line("easywalk-ahead-line", AHEAD, PALE, 5f))
        style.addLayer(
            CircleLayer("easywalk-dot", MARKER).withProperties(
                PropertyFactory.circleRadius(10f), PropertyFactory.circleColor(BLUE),
                PropertyFactory.circleStrokeColor(Color.WHITE), PropertyFactory.circleStrokeWidth(3.5f),
            ),
        )
    }

    private fun line(id: String, source: String, color: Int, width: Float) = LineLayer(id, source).withProperties(
        PropertyFactory.lineColor(color), PropertyFactory.lineWidth(width),
        PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
    )
}

private const val INK = 0xFF12211A.toInt()
private const val YELLOW = 0xFFFFCC00.toInt()
private const val PALE = 0xFFC9D5CD.toInt()
private const val BLUE = 0xFF1F5C80.toInt()
private const val GREEN = 0xFF1A6640.toInt()

private fun LatLon.point() = org.maplibre.geojson.Point.fromLngLat(lon, lat)

private fun List<LatLon>.feature(): Feature = Feature.fromGeometry(LineString.fromLngLats(map { it.point() }))

private fun Area.corners() = listOf(LatLon(south, west), LatLon(south, east), LatLon(north, east), LatLon(north, west), LatLon(south, west))

package io.github.hofheinz.easywalk.ui

import android.annotation.SuppressLint
import android.graphics.Color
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.hofheinz.easywalk.R
import io.github.hofheinz.easywalk.core.LatLon
import io.github.hofheinz.easywalk.core.Region
import io.github.hofheinz.easywalk.data.Terrain
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.HillshadeLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.RasterDemSource
import org.maplibre.android.style.sources.TileSet
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/** Replaces the map in tests, which have no graphics hardware to draw it. */
val LocalMapStandIn = staticCompositionLocalOf<(@Composable (List<List<LatLon>>, LatLon?, Modifier) -> Unit)?> { null }

/**
 * A map with one or more walks drawn on it and a dot at [marker].
 *
 * With [follow] the map moves along with the marker, otherwise it shows the walks as a whole.
 */
@Composable
fun WalkMap(tracks: List<List<LatLon>>, marker: LatLon?, modifier: Modifier = Modifier, follow: Boolean = false) {
    LocalMapStandIn.current?.let { return it(tracks, marker, modifier) }
    val context = LocalContext.current
    val label = stringResource(R.string.map_label)
    val density = LocalDensity.current
    val inset = with(density) { 56.dp.roundToPx() }
    // Below the clock and the back button.
    val topInset = WindowInsets.statusBars.getTop(density) + with(density) { 92.dp.roundToPx() }
    val controller = remember {
        MapLibre.getInstance(context)
        MapController(MapView(context).apply { onCreate(null) }, inset)
    }
    controller.topInset = topInset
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
        // Pinching is not obvious to everyone, so there are buttons too.
        Column(Modifier.align(Alignment.BottomEnd).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SquareButton(R.drawable.ic_plus, stringResource(R.string.zoom_in), { controller.zoom(1.0) })
            SquareButton(R.drawable.ic_minus, stringResource(R.string.zoom_out), { controller.zoom(-1.0) })
        }
    }
    LaunchedEffect(tracks, marker, follow) { controller.show(tracks, marker, follow) }
}

private class MapController(val view: MapView, private val inset: Int) {
    var topInset = inset
    private var map: MapLibreMap? = null
    private var style: Style? = null
    private var region: Region? = null
    private var tracks: List<List<LatLon>> = emptyList()
    private var marker: LatLon? = null
    private var follow = false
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
            update()
        }
        // The first time round the view has no size yet, and a walk cannot be fitted into it.
        view.addOnLayoutChangeListener { _: View, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) {
                framed = null
                view.post { if (!closed) moveCamera() }
            }
        }
    }

    fun show(tracks: List<List<LatLon>>, marker: LatLon?, follow: Boolean) {
        this.tracks = tracks
        this.marker = marker
        this.follow = follow
        update()
    }

    private fun update() {
        val map = map ?: return
        val anchor = tracks.firstNotNullOfOrNull { it.firstOrNull() } ?: marker
        val wanted = anchor?.let(Region::of) ?: region ?: Region.GERMANY
        if (wanted != region) {
            region = wanted
            style = null
            map.setStyle(styleFor(wanted)) { loaded ->
                if (region == wanted && !closed) {
                    prepare(loaded, wanted)
                    style = loaded
                    draw()
                }
            }
        }
        draw()
        moveCamera()
    }

    private fun draw() {
        val style = style ?: return
        val lines = tracks.filter { it.size > 1 }.map { line -> Feature.fromGeometry(LineString.fromLngLats(line.map { it.point() })) }
        style.getSourceAs<GeoJsonSource>(TRACKS)?.setGeoJson(FeatureCollection.fromFeatures(lines))
        style.getSourceAs<GeoJsonSource>(MARKER)
            ?.setGeoJson(FeatureCollection.fromFeatures(listOfNotNull(marker?.let { Feature.fromGeometry(it.point()) })))
    }

    private fun moveCamera() {
        val map = map ?: return
        if (view.width == 0) return
        val here = marker
        if (follow) {
            if (here == null) return
            val target = LatLng(here.lat, here.lon)
            if (framed == null) map.moveCamera(CameraUpdateFactory.newLatLngZoom(target, 15.0))
            else map.animateCamera(CameraUpdateFactory.newLatLng(target))
            framed = FOLLOWING
            return
        }
        // Only when the walks change. Otherwise moving the slider would undo the user's zooming.
        if (framed == tracks) return
        val all = tracks.flatten()
        if (all.isEmpty()) return
        framed = tracks
        val first = LatLng(all[0].lat, all[0].lon)
        if (all.all { it == all[0] }) {
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(first, 15.0))
        } else {
            val bounds = LatLngBounds.Builder().includes(all.map { LatLng(it.lat, it.lon) }).build()
            // On a very small map the margins must leave room for the walk.
            val shrink = minOf(1f, 0.5f * view.height / (topInset + inset))
            val side = (inset * shrink).toInt()
            map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, side, (topInset * shrink).toInt(), side, side))
            if (map.cameraPosition.zoom > 16) map.moveCamera(CameraUpdateFactory.zoomTo(16.0))
        }
    }

    fun zoom(by: Double) {
        map?.animateCamera(CameraUpdateFactory.zoomBy(by))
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
        const val MARKER = "easywalk-marker"
        val FOLLOWING = Any()
    }

    private fun prepare(style: Style, region: Region) {
        if (region == Region.GERMANY) {
            // Borders of nature reserves look just like marked trails on this map.
            style.layers.filter { it.id.startsWith("GrenzeF_") || it.id.startsWith("GrenzeL_") }.forEach { style.removeLayer(it) }
        }
        if (region == Region.ELSEWHERE) addHillshade(style)
        style.addSource(GeoJsonSource(TRACKS))
        style.addSource(GeoJsonSource(MARKER))
        style.addLayer(line("easywalk-casing", INK, 9f))
        style.addLayer(line("easywalk-line", YELLOW, 5f))
        style.addLayer(
            CircleLayer("easywalk-dot", MARKER).withProperties(
                PropertyFactory.circleRadius(10f), PropertyFactory.circleColor(BLUE),
                PropertyFactory.circleStrokeColor(Color.WHITE), PropertyFactory.circleStrokeWidth(3.5f),
            ),
        )
    }

    private fun line(id: String, color: Int, width: Float) = LineLayer(id, TRACKS).withProperties(
        PropertyFactory.lineColor(color), PropertyFactory.lineWidth(width),
        PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
    )

    @SuppressLint("Range")
    private fun addHillshade(style: Style) {
        val tiles = TileSet("2.2.0", Terrain.TILES).apply {
            encoding = "terrarium"
            maxZoom = 12f
            attribution = "<a href=\"https://mapterhorn.com/attribution\">© Mapterhorn</a>"
        }
        style.addSource(RasterDemSource("easywalk-dem", tiles, 512))
        val hills = HillshadeLayer("easywalk-hills", "easywalk-dem").withProperties(PropertyFactory.hillshadeExaggeration(0.35f))
        val firstLabel = style.layers.firstOrNull { it is SymbolLayer }
        if (firstLabel == null) style.addLayer(hills) else style.addLayerBelow(hills, firstLabel.id)
    }
}

private const val INK = 0xFF12211A.toInt()
private const val YELLOW = 0xFFFFCC00.toInt()
private const val BLUE = 0xFF1F5C80.toInt()

private fun LatLon.point(): Point = Point.fromLngLat(lon, lat)

private fun styleFor(region: Region): Style.Builder = when (region) {
    // Official topographic map of Germany, with contour lines, hill shading, footpaths and farm tracks.
    Region.GERMANY -> Style.Builder().fromUri("https://sgx.geodatenzentrum.de/gdz_basemapde_vektor/styles/bm_web_top.json")
    // The Swiss national map.
    Region.SWITZERLAND -> Style.Builder().fromJson(SWISS_STYLE)
    // OpenStreetMap covers the rest of the world.
    Region.ELSEWHERE -> Style.Builder().fromUri("https://tiles.openfreemap.org/styles/liberty")
}

private const val SWISS_STYLE = """
{
  "version": 8,
  "sources": {
    "map": {
      "type": "raster",
      "tiles": ["https://wmts.geo.admin.ch/1.0.0/ch.swisstopo.pixelkarte-farbe/default/current/3857/{z}/{x}/{y}.jpeg"],
      "tileSize": 256,
      "maxzoom": 18,
      "attribution": "<a href=\"https://www.swisstopo.admin.ch\">© swisstopo</a>"
    }
  },
  "layers": [
    { "id": "background", "type": "background", "paint": { "background-color": "#E6EFDC" } },
    { "id": "map", "type": "raster", "source": "map" }
  ]
}
"""

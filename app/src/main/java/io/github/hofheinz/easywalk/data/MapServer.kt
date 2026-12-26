package io.github.hofheinz.easywalk.data

import io.github.hofheinz.easywalk.core.Region
import okhttp3.Dispatcher
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/**
 * Serves the maps to the map library under addresses that exist only inside this app.
 *
 * That way the official map styles can be adjusted, and an area that is stored for use without internet
 * contains exactly what the app shows later.
 */
class MapServer(
    private val germanStyle: String = "https://sgx.geodatenzentrum.de/gdz_basemapde_vektor/styles/bm_web_top.json",
    private val osmStyle: String = "https://tiles.openfreemap.org/styles/liberty",
    private val osmTiles: String = "https://tiles.openfreemap.org/planet",
) : Interceptor {
    @Volatile private var germanFonts: String? = null
    @Volatile private var osmTemplate: String? = null

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.url.host != HOST) return chain.proceed(request)
        val path = request.url.encodedPath
        return when {
            path == "/germany.json" -> chain.adapt(germanStyle, ::adaptGermany)
            path == "/switzerland.json" -> request.answer(SWISS_STYLE.toByteArray(), JSON)
            path == "/elsewhere.json" -> chain.adapt(osmStyle, ::adaptOsm)
            path.startsWith(GERMAN_FONTS) -> germanFont(chain, path.removePrefix(GERMAN_FONTS))
            path.startsWith(OSM_TILES) -> osmTile(chain, path.removePrefix(OSM_TILES))
            else -> throw IOException("No such map: $path")
        }
    }

    private fun Interceptor.Chain.adapt(address: String, change: (JSONObject) -> Unit): Response {
        // Always the whole style: "not modified" would keep the adjustments of an older app version.
        val request = request().newBuilder().url(address).removeHeader("If-None-Match").removeHeader("If-Modified-Since")
        val response = proceed(request.build())
        if (response.code != 200) return response
        val style = JSONObject(response.use { it.body!!.string() })
        change(style)
        return response.newBuilder().removeHeader("Content-Length").body(style.toString().toResponseBody(JSON)).build()
    }

    internal fun adaptGermany(style: JSONObject) {
        // Borders of nature reserves look just like marked trails on this map.
        style.keepLayers { !it.getString("id").startsWith("GrenzeF_") && !it.getString("id").startsWith("GrenzeL_") }
        // Finer hill shading adds nothing but would make a stored map four times as slow to download.
        val sources = style.getJSONObject("sources")
        for (name in sources.keys()) {
            val source = sources.getJSONObject(name)
            if (source.getString("type") == "raster") source.put("maxzoom", 14)
        }
        germanFonts = style.getString("glyphs")
        style.put("glyphs", "https://$HOST$GERMAN_FONTS{fontstack}/{range}.pbf")
    }

    internal fun adaptOsm(style: JSONObject) {
        // The address of these tiles changes every week, and a stored map would not be found any more.
        val sources = style.getJSONObject("sources")
        sources.put(
            "openmaptiles",
            JSONObject()
                .put("type", "vector")
                .put("tiles", JSONArray().put("https://$HOST$OSM_TILES{z}/{x}/{y}.pbf"))
                .put("maxzoom", 14)
                .put(
                    "attribution",
                    "<a href=\"https://openfreemap.org\">OpenFreeMap</a> <a href=\"https://www.openmaptiles.org/\">© OpenMapTiles</a> " +
                        "<a href=\"https://www.openstreetmap.org/copyright\">© OpenStreetMap</a>",
                ),
        )
        sources.put(
            "easywalk-heights",
            JSONObject()
                .put("type", "raster-dem")
                .put("encoding", "terrarium")
                .put("tiles", JSONArray().put(Terrain.TILES))
                .put("tileSize", 512)
                .put("maxzoom", 12)
                .put("attribution", "<a href=\"https://mapterhorn.com/attribution\">© Mapterhorn</a>"),
        )
        val hills = JSONObject()
            .put("id", "easywalk-hills")
            .put("type", "hillshade")
            .put("source", "easywalk-heights")
            .put("paint", JSONObject().put("hillshade-exaggeration", 0.35))
        val layers = style.getJSONArray("layers")
        val changed = JSONArray()
        var placed = false
        for (i in 0 until layers.length()) {
            val layer = layers.getJSONObject(i)
            if (!placed && layer.getString("type") == "symbol") {
                changed.put(hills)
                placed = true
            }
            changed.put(layer)
        }
        if (!placed) changed.put(hills)
        style.put("layers", changed)
    }

    /** [name] is like "Noto Sans Regular/0-255.pbf". Letters that no German map uses are not worth storing. */
    private fun germanFont(chain: Interceptor.Chain, name: String): Response {
        val first = name.substringAfterLast('/').substringBefore('-').toInt()
        if (first !in GERMAN_LETTERS) return chain.request().answer(ByteArray(0), PBF)
        val template = germanFonts ?: chain.adapt(germanStyle, ::adaptGermany).use { germanFonts }
            ?: throw IOException("The German map style is not available")
        val stack = name.substringBeforeLast('/')
        val range = name.substringAfterLast('/').removeSuffix(".pbf")
        return chain.redirect(template.replace("{fontstack}", stack).replace("{range}", range))
    }

    private fun osmTile(chain: Interceptor.Chain, tile: String): Response {
        osmTemplate?.let { known ->
            val response = chain.redirect(known.fill(tile))
            // Old addresses stop working after a while.
            if (response.code != 404) return response
            response.close()
        }
        val info = chain.redirect(osmTiles)
        if (info.code != 200) return info
        val current = JSONObject(info.use { it.body!!.string() }).getJSONArray("tiles").getString(0)
        osmTemplate = current
        return chain.redirect(current.fill(tile))
    }

    private fun String.fill(tile: String): String {
        val (z, x, y) = tile.removeSuffix(".pbf").split("/")
        return replace("{z}", z).replace("{x}", x).replace("{y}", y)
    }

    private fun Interceptor.Chain.redirect(address: String) = proceed(request().newBuilder().url(address.toHttpUrl()).build())

    private fun Request.answer(body: ByteArray, type: okhttp3.MediaType) = Response.Builder()
        .request(this).protocol(Protocol.HTTP_1_1).code(200).message("OK")
        .header("Cache-Control", "max-age=86400")
        .body(body.toResponseBody(type))
        .build()

    companion object {
        /** ".invalid" is reserved for names that can never exist on the internet. */
        private const val HOST = "easywalk.invalid"
        private const val GERMAN_FONTS = "/germany/fonts/"
        private const val OSM_TILES = "/osm/"
        private val JSON = "application/json".toMediaType()
        private val PBF = "application/x-protobuf".toMediaType()

        /** Latin letters with all accents of the neighbouring languages, capital ẞ, punctuation and symbols. */
        private val GERMAN_LETTERS = setOf(0, 256, 7680, 8192, 8448)

        fun styleUrl(region: Region) = "https://$HOST/${region.name.lowercase()}.json"

        fun client(server: MapServer = MapServer()): OkHttpClient = OkHttpClient.Builder()
            .dispatcher(Dispatcher().apply { maxRequestsPerHost = 20 })
            .addInterceptor(server)
            .build()
    }
}

private fun JSONObject.keepLayers(wanted: (JSONObject) -> Boolean) {
    val layers = getJSONArray("layers")
    val kept = JSONArray()
    for (i in 0 until layers.length()) layers.getJSONObject(i).let { if (wanted(it)) kept.put(it) }
    put("layers", kept)
}

/** The Swiss national map. */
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

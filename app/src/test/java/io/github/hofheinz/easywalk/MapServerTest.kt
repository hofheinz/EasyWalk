package io.github.hofheinz.easywalk

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sun.net.httpserver.HttpServer
import io.github.hofheinz.easywalk.core.Region
import io.github.hofheinz.easywalk.data.MapServer
import okhttp3.Request
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class)
class MapServerTest {
    private val web = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val requests = CopyOnWriteArrayList<String>()
    private var week = "week1"
    private val base get() = "http://127.0.0.1:${web.address.port}"
    private val client by lazy { MapServer.client(MapServer("$base/german", "$base/osm", "$base/planet")) }

    @Before
    fun serve() {
        web.createContext("/") { exchange ->
            val path = exchange.requestURI.rawPath
            requests += path
            val body = when {
                path == "/german" -> """{"glyphs":"$base/fonts/{fontstack}/{range}.pbf","sources":{
                    "shade":{"type":"raster","maxzoom":22,"tiles":["$base/s"]},"map":{"type":"vector","url":"$base/m"}},
                    "layers":[{"id":"Weg","type":"line"},{"id":"GrenzeF_NSG","type":"fill"},{"id":"GrenzeL_NSG","type":"line"},{"id":"Name","type":"symbol"}]}"""
                path == "/osm" -> """{"sources":{"openmaptiles":{"type":"vector","url":"$base/planet"}},
                    "layers":[{"id":"road","type":"line"},{"id":"name","type":"symbol"},{"id":"poi","type":"symbol"}]}"""
                path == "/planet" -> """{"tiles":["$base/$week/{z}/{x}/{y}.pbf"]}"""
                path.startsWith("/$week/") || path.startsWith("/fonts/") -> path
                else -> null
            }?.toByteArray()
            exchange.sendResponseHeaders(if (body == null) 404 else if ("If-None-Match" in exchange.requestHeaders) 304 else 200, if (body == null || "If-None-Match" in exchange.requestHeaders) -1 else body.size.toLong())
            if (body != null && "If-None-Match" !in exchange.requestHeaders) exchange.responseBody.write(body)
            exchange.close()
        }
        web.start()
    }

    @After
    fun stop() = web.stop(0)

    private fun get(url: String, etag: String? = null) =
        client.newCall(Request.Builder().url(url).apply { if (etag != null) header("If-None-Match", etag) }.build()).execute().use { it.code to it.body!!.string() }

    private fun style(region: Region) = JSONObject(get(MapServer.styleUrl(region)).second)

    private fun JSONObject.layerIds() = getJSONArray("layers").let { l -> (0 until l.length()).map { l.getJSONObject(it).getString("id") } }

    @Test
    fun `German style without reserve borders`() {
        val style = style(Region.GERMANY)
        assertEquals(listOf("Weg", "Name"), style.layerIds())
        assertEquals(14, style.getJSONObject("sources").getJSONObject("shade").getInt("maxzoom"))
        assertTrue(!style.getJSONObject("sources").getJSONObject("map").has("maxzoom"))
    }

    @Test
    fun `German fonts are reduced to the letters in use`() {
        val template = style(Region.GERMANY).getString("glyphs")
        fun font(range: String) = get(template.replace("{fontstack}", "Noto%20Sans%20Bold").replace("{range}", range))
        assertEquals(200 to "/fonts/Noto%20Sans%20Bold/0-255.pbf", font("0-255"))
        assertEquals(200 to "/fonts/Noto%20Sans%20Bold/7680-7935.pbf", font("7680-7935"))
        assertEquals("Greek is not needed", 200 to "", font("768-1023"))
    }

    @Test
    fun `fonts also work when the style came from the phone's memory`() {
        val template = style(Region.GERMANY).getString("glyphs")
        val fresh = MapServer.client(MapServer("$base/german", "$base/osm", "$base/planet"))
        val url = template.replace("{fontstack}", "Roboto").replace("{range}", "0-255")
        assertEquals("/fonts/Roboto/0-255.pbf", fresh.newCall(Request.Builder().url(url).build()).execute().use { it.body!!.string() })
    }

    @Test
    fun `OSM tiles keep their address when the server changes it`() {
        val style = style(Region.ELSEWHERE)
        assertEquals(listOf("road", "easywalk-hills", "name", "poi"), style.layerIds())
        val tile = style.getJSONObject("sources").getJSONObject("openmaptiles").getJSONArray("tiles").getString(0)
            .replace("{z}", "14").replace("{x}", "8700").replace("{y}", "5700")
        assertEquals(200 to "/week1/14/8700/5700.pbf", get(tile))
        week = "week2"
        assertEquals(200 to "/week2/14/8700/5700.pbf", get(tile))
        assertEquals(200 to "/week2/14/8700/5700.pbf", get(tile))
        assertEquals("the address is looked up only when needed", 2, requests.count { it == "/planet" })
    }

    @Test
    fun `styles are always sent completely`() {
        assertEquals(200, get(MapServer.styleUrl(Region.GERMANY), etag = "old").first)
    }

    @Test
    fun `Swiss style is built in`() {
        assertEquals(listOf("background", "map"), style(Region.SWITZERLAND).layerIds())
        assertTrue(requests.isEmpty())
    }
}

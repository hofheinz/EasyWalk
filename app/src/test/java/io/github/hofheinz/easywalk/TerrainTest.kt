package io.github.hofheinz.easywalk

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sun.net.httpserver.HttpServer
import io.github.hofheinz.easywalk.core.LatLon
import io.github.hofheinz.easywalk.data.Terrain
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TerrainTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val requests = CopyOnWriteArrayList<String>()
    private var status: (zoom: String) -> Int = { 200 }
    private val crete = LatLon(35.3, 24.8)

    /** Every tile is flat: 113 m high at level 13 and 112 m at level 12. */
    @Before
    fun serve() {
        server.createContext("/") { exchange ->
            requests += exchange.requestURI.path
            val zoom = exchange.requestURI.path.split("/")[1]
            val body = ByteArrayOutputStream().also {
                Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
                    .apply { eraseColor(Color.rgb(128, 100 + zoom.toInt(), 0)) }
                    .compress(Bitmap.CompressFormat.PNG, 100, it)
            }.toByteArray()
            val code = status(zoom)
            exchange.sendResponseHeaders(code, if (code == 200) body.size.toLong() else -1)
            if (code == 200) exchange.responseBody.write(body)
            exchange.close()
        }
        server.start()
    }

    @After
    fun stop() = server.stop(0)

    private fun terrain() = Terrain(folder.root, "http://127.0.0.1:${server.address.port}/{z}/{x}/{y}.webp")

    @Test
    fun `uses the finest level and keeps it on the phone`() = runBlocking {
        assertEquals(113f, terrain().heightAt(crete)!!, 0.01f)
        assertEquals(113f, terrain().heightAt(crete)!!, 0.01f)
        assertEquals(1, requests.size)
    }

    @Test
    fun `falls back to the next level where there are no laser scans`() = runBlocking {
        status = { if (it == "13") 404 else 200 }
        val terrain = terrain()
        assertEquals(112f, terrain.heightAt(crete)!!, 0.01f)
        assertEquals(112f, terrain.heightAt(crete)!!, 0.01f)
        assertEquals("each level is asked for once", 2, requests.size)
    }

    @Test
    fun `a server problem is no reason to use coarser heights`() = runBlocking {
        status = { if (it == "13") 503 else 200 }
        assertNull(terrain().heightAt(crete))
        assertEquals(1, requests.size)
    }
}

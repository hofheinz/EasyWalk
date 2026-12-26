package io.github.hofheinz.easywalk.smoketest

import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.cos
import kotlin.math.sin

/**
 * Operates the app from outside, like a person would. Walks a loop above Gersfeld in the Rhön, a rural part of Germany, on a real Android system: with the
 * real recording service, maps and elevation data. Only the GPS positions are made up. German texts.
 */
@RunWith(AndroidJUnit4::class)
class SmokeTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.context
    private val device = UiDevice.getInstance(instrumentation)
    private val gps = context.getSystemService(LocationManager::class.java)

    private fun shell(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { while (it.read() >= 0) Unit }
    }

    private fun picture(name: String) = shell("screencap -p /sdcard/Download/easywalk-$name.png")

    private fun find(selector: BySelector, seconds: Int = 20): UiObject2 {
        val found = device.wait(Until.findObject(selector), seconds * 1000L)
        if (found == null) picture("failure")
        assertNotNull("not on screen: $selector", found)
        return found
    }

    /** The emulator sometimes starts without a working connection. Then there is no map to look at. */
    private fun waitForInternet() {
        repeat(24) { attempt ->
            val connected = runCatching {
                val connection = URL("https://tiles.mapterhorn.com/12/2160/1385.webp").openConnection() as HttpURLConnection
                connection.connectTimeout = 5_000
                connection.readTimeout = 5_000
                connection.responseCode == 200
            }.getOrDefault(false)
            if (connected) return
            if (attempt % 6 == 5) {
                shell("svc wifi disable")
                Thread.sleep(2_000)
                shell("svc wifi enable")
            }
            Thread.sleep(3_000)
        }
        fail("the emulator has no internet")
    }

    @Before
    fun prepare() {
        waitForInternet()
        shell("appops set ${context.packageName} android:mock_location allow")
        shell("pm clear $APP")
        shell("cmd locale set-app-locales $APP --locales de-DE")
        shell("settings put system font_scale 1.0")
        shell("rm -f /sdcard/Download/easywalk-failure.png")
        gps.addTestProvider(
            LocationManager.GPS_PROVIDER, false, false, false, false, true, true, true,
            ProviderProperties.POWER_USAGE_HIGH, ProviderProperties.ACCURACY_FINE,
        )
        gps.setTestProviderEnabled(LocationManager.GPS_PROVIDER, true)
    }

    @After
    fun cleanUp() = gps.removeTestProvider(LocationManager.GPS_PROVIDER)

    /** The loop is about 3.3 km long. Positions carry times ten seconds apart but are sent much faster. */
    private fun walk(steps: IntRange, startedAt: Long) {
        for (i in steps) {
            val angle = i * 2 * Math.PI / STEPS
            gps.setTestProviderLocation(
                LocationManager.GPS_PROVIDER,
                Location(LocationManager.GPS_PROVIDER).apply {
                    latitude = 50.4590 + 0.0040 * sin(angle)
                    longitude = 9.9300 + 0.0085 * cos(angle)
                    accuracy = 5f
                    time = startedAt + i * 10_000L
                    elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                },
            )
            Thread.sleep(150)
        }
    }

    @Test
    fun recordAWalkAndLookAtIt() {
        context.startActivity(
            context.packageManager.getLaunchIntentForPackage(APP)!!
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        find(By.text("Bereit für einen Spaziergang?"))
        picture("1-start")
        find(By.desc("Spaziergang aufzeichnen")).click()

        find(By.text("Darf EasyWalk GPS nutzen?"))
        picture("2-permission")
        find(By.text("Weiter")).click()
        find(By.res("com.android.permissioncontroller", "permission_allow_foreground_only_button")).click()
        find(By.res("com.android.permissioncontroller", "permission_allow_button")).click()

        find(By.text("Spaziergang läuft"))
        val startedAt = System.currentTimeMillis() - STEPS * 10_000L
        walk(0..STEPS / 3, startedAt)
        Thread.sleep(8_000)
        picture("3-walking")

        // The phone goes into the pocket. The recording has to carry on.
        device.sleep()
        Thread.sleep(2_000)
        assertTrue(!device.isScreenOn)
        walk(STEPS / 3 + 1..STEPS, startedAt)
        device.wakeUp()
        shell("wm dismiss-keyguard")
        find(By.text("Spaziergang läuft"))
        Thread.sleep(5_000)
        picture("4-after-pocket")

        find(By.text("Beenden")).click()
        find(By.text("Ja, beenden")).click()
        find(By.text("Gut gemacht!"))
        find(By.textStartsWith("3,"))
        Thread.sleep(1_000)
        picture("5-finished")
        assertTrue("the climb must be known", !device.hasObject(By.textStartsWith("–")))

        find(By.text("Auf der Karte ansehen")).click()
        find(By.text("Zurück"))
        find(By.descContains("Den Punkt schieben"))
        Thread.sleep(12_000)
        picture("6-map")
        find(By.desc("Näher heran")).click()
        Thread.sleep(6_000)
        picture("7-map-closer")

        find(By.text("Zurück")).click()
        find(By.text("Meine Wege")).click()
        find(By.text("Alle Wege auf einer Karte"))
        picture("8-walks")
        find(By.text("Erfolge")).click()
        find(By.text("Meine Erfolge"))
        picture("9-progress")
    }

    private companion object {
        const val APP = "io.github.hofheinz.easywalk.preview"
        const val STEPS = 210
    }
}

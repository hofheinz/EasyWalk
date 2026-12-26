package io.github.hofheinz.easywalk.smoketest

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
import kotlin.math.cos
import kotlin.math.sin
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.net.HttpURLConnection
import java.net.URL
import java.util.regex.Pattern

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

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes().decodeToString() }

    private fun picture(name: String) = shell("screencap -p /data/local/tmp/easywalk-$name.png")

    private fun find(selector: BySelector, seconds: Int = 20): UiObject2 {
        val end = SystemClock.uptimeMillis() + seconds * 1000L
        var found: UiObject2? = null
        while (found == null && SystemClock.uptimeMillis() < end) {
            found = device.wait(Until.findObject(selector), 2_000L)
            if (found == null) closeForeignDialog()
        }
        if (found == null) picture("failure")
        assertNotNull("not on screen: $selector", found)
        return found!!
    }

    /** A slow emulator may say that its own home screen is not responding, on top of the app. */
    private fun closeForeignDialog() {
        val wait = device.findObject(By.res("android", "aerr_wait")) ?: return
        if (!device.hasObject(By.res("android", "alertTitle").textContains("EasyWalk"))) wait.click()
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
        shell("pm clear $APP")
        // Android goes on clearing in the background, which would also undo the choice of language.
        Thread.sleep(5_000)
        shell("cmd locale set-app-locales $APP --locales de-DE")
        shell("settings put system font_scale 1.0")
        shell("settings put global auto_time 0")
        shell("rm -f /data/local/tmp/easywalk-failure.png")
        for (attempt in 1..10) {
            shell("appops set ${context.packageName} android:mock_location allow")
            try {
                gps.addTestProvider(
                    LocationManager.GPS_PROVIDER, false, false, false, false, true, true, true,
                    ProviderProperties.POWER_USAGE_HIGH, ProviderProperties.ACCURACY_FINE,
                )
                break
            } catch (e: SecurityException) {
                // Right after the installation, Android sometimes forgets the permission again.
                if (attempt == 10) throw e
                Thread.sleep(2_000)
            }
        }
        gps.setTestProviderEnabled(LocationManager.GPS_PROVIDER, true)
    }

    @After
    fun cleanUp() {
        gps.removeTestProvider(LocationManager.GPS_PROVIDER)
        internet(true)
        shell("settings put global auto_time 1")
    }

    private fun internet(on: Boolean) {
        val word = if (on) "enable" else "disable"
        shell("svc wifi $word")
        shell("svc data $word")
    }

    /** The loop is about 3.3 km long. Positions carry times ten seconds apart but are sent much faster. */
    private fun walk(steps: IntRange, startedAt: Long, lat: Double = 50.4590, lon: Double = 9.9300) {
        for (i in steps) {
            val angle = i * 2 * Math.PI / STEPS
            gps.setTestProviderLocation(
                LocationManager.GPS_PROVIDER,
                Location(LocationManager.GPS_PROVIDER).apply {
                    latitude = lat + 0.0040 * sin(angle)
                    longitude = lon + 0.0085 * cos(angle)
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
        openApp()
        find(By.text("Bereit für einen Spaziergang?"), seconds = 40)
        picture("1-start")
        find(By.desc("Spaziergang aufzeichnen")).click()

        find(By.text("Darf EasyWalk GPS nutzen?"))
        picture("2-permission")
        find(By.text("Weiter")).click()
        find(By.res("com.android.permissioncontroller", "permission_allow_foreground_only_button")).click()
        find(By.res("com.android.permissioncontroller", "permission_allow_button")).click()

        find(By.text("Spaziergang läuft"))
        val startedAt = System.currentTimeMillis()
        walk(0..STEPS / 3, startedAt)
        Thread.sleep(8_000)
        picture("3-walking")

        // The phone goes into the pocket. The recording has to carry on.
        device.sleep()
        Thread.sleep(2_000)
        assertTrue(!device.isScreenOn)
        walk(STEPS / 3 + 1..STEPS, startedAt)
        setClock(startedAt + WALK_MS)
        device.wakeUp()
        shell("wm dismiss-keyguard")
        find(By.text("Spaziergang läuft"))
        Thread.sleep(5_000)
        picture("4-after-pocket")
        // On longer walks Android closes the screen, but not the recording. The app then opens in the middle of a walk.
        openApp()
        Thread.sleep(3_000)
        find(By.text("Spaziergang läuft"))

        find(By.text("Beenden")).click()
        find(By.text("Ja, beenden")).click()
        find(By.text("Gut gemacht!"))
        find(By.textStartsWith("3,"))
        Thread.sleep(1_000)
        picture("5-finished")
        assertTrue("the climb must be known", !device.hasObject(By.textStartsWith("–")))
        // Medals for the first walk and for half an hour come before the question.
        find(By.text("Aller Anfang"))
        find(By.text("Langer Atem"))
        scrollTo(By.text("Besser")).click()
        find(By.text("Schön!"))
        Thread.sleep(1_000)
        picture("5b-feeling")

        find(By.text("Auf der Karte ansehen")).click()
        find(By.text("Zurück"))
        find(By.descContains("Den Punkt schieben"))
        Thread.sleep(12_000)
        picture("6-map")
        find(By.desc("Näher heran")).click()
        Thread.sleep(6_000)
        picture("7-map-closer")
        find(By.text("Nochmal gehen")).click()
        Thread.sleep(6_000)
        picture("7b-again")
        find(By.text("Anhalten"))
        find(By.text("Nochmal gehen"), seconds = 30)
        share("7c-share")

        find(By.text("Zurück")).click()
        find(By.text("Meine Wege")).click()
        find(By.text("Alle Wege auf einer Karte"))
        picture("8-walks")
        find(By.text("Erfolge")).click()
        find(By.text("Meine Erfolge"))
        picture("9-progress")
        lookAtMedalsAndFacts()

        saveTheMap()
        internet(false)
        walkWithoutInternet()
        addTheBeginning()
        updateToThePrivateKey()
    }

    /** Android shows the picture and asks which app to send it with. */
    private fun share(name: String) {
        find(By.text("Teilen")).click()
        val end = SystemClock.uptimeMillis() + 40_000
        while (device.currentPackageName == APP && SystemClock.uptimeMillis() < end) Thread.sleep(500)
        Thread.sleep(4_000)
        picture(name)
        assertTrue("nothing to choose from", device.currentPackageName != APP)
        // The picture itself. Only the app can read it, or root.
        shell("su 0 cp -r /data/data/$APP/cache/share /data/local/tmp/easywalk-$name-sent")
        shell("su 0 chmod -R 755 /data/local/tmp/easywalk-$name-sent")
        device.pressBack()
        find(By.text("Teilen"))
    }

    /**
     * The first versions were signed with a public key. A version with a private key has to go over them, and the walks have
     * to stay. The test uses a key made for this run, because the real one is not available here.
     */
    private fun updateToThePrivateKey() {
        val answer = shell("pm install -r -t /data/local/tmp/update.apk")
        assertTrue("update: $answer", answer.contains("Success"))
        val signed = context.packageManager.getPackageInfo(APP, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo!!
        assertTrue("the new key must be in use", signed.hasPastSigningCertificates())
        openApp()
        find(By.text("Meine Wege"), seconds = 40).click()
        find(By.textStartsWith("2 Spaziergänge"))
        picture("19-after-update")
    }

    /** Always with a new screen, even if there is one already. */
    private fun openApp() = context.startActivity(
        context.packageManager.getLaunchIntentForPackage(APP)!!
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
    )

    private fun saveTheMap() {
        find(By.text("Meine Wege")).click()
        find(By.text("Karte für unterwegs speichern")).click()
        find(By.text("Wo gehst Du spazieren?"))
        Thread.sleep(8_000)
        picture("10-choose-area")
        find(By.text("Diese Karte speichern")).click()
        find(By.textStartsWith("Karte wird gespeichert"))
        Thread.sleep(3_000)
        picture("11-saving")
        find(By.text("Diese Karte ist gespeichert"), seconds = 300)
        Thread.sleep(1_000)
        picture("12-saved")
        find(By.text("Fertig")).click()
        find(By.text("Alle Wege auf einer Karte"))
    }

    /** On the Wasserkuppe, four kilometres away from the first walk. Its map can only come from the saved area. */
    /** The positions are sent much faster than anyone walks. The clock has to catch up, so that the walk takes 35 minutes. */
    private fun setClock(time: Long) {
        shell("su 0 date @${time / 1000 + 1}")
        assertTrue("the clock cannot be set", System.currentTimeMillis() >= time)
    }

    private fun lookAtMedalsAndFacts() {
        scrollTo(By.text("Alle Medaillen ansehen")).click()
        find(By.text("Deine Medaillen"))
        Thread.sleep(1_000)
        picture("9b-medals")
        find(By.text("Langer Atem")).click()
        find(By.text("30\u00A0Minuten am Stück unterwegs sein"))
        Thread.sleep(1_000)
        picture("9c-medal")
        find(By.text("Zurück")).click()
        find(By.text("Deine Medaillen"))
        find(By.text("Zurück")).click()
        find(By.text("Erfolge"))
        scrollTo(By.text("Alles nachlesen")).click()
        find(By.text("1 von 50 gesammelt"))
        picture("9d-facts")
        find(By.text("Mehr dazu")).click()
        find(By.text("Woher wissen wir das?"))
        Thread.sleep(1_000)
        picture("9e-fact")
        find(By.text("Zurück")).click()
        find(By.text("Mehr dazu"))
        find(By.text("Zurück")).click()
        find(By.text("Erfolge"))
    }

    private fun scrollTo(selector: BySelector): UiObject2 {
        repeat(8) {
            device.wait(Until.findObject(selector), 1_500L)?.let { return it }
            val x = device.displayWidth / 2
            device.swipe(x, device.displayHeight * 6 / 10, x, device.displayHeight * 4 / 10, 40)
            Thread.sleep(700)
        }
        return find(selector)
    }

    private fun walkWithoutInternet() {
        find(By.text("Los")).click()
        find(By.desc("Spaziergang aufzeichnen")).click()
        find(By.text("Spaziergang läuft"))
        val startedAt = System.currentTimeMillis()
        walk(0..STEPS, startedAt, lat = 50.4960, lon = 9.9400)
        setClock(startedAt + WALK_MS)
        Thread.sleep(6_000)
        picture("13-offline-walking")
        assertTrue("the map is there, so there is nothing to explain", !device.hasObject(By.textStartsWith("Hier ist kein Internet")))
        find(By.text("Beenden")).click()
        find(By.text("Ja, beenden")).click()
        find(By.text("Gut gemacht!"))
        find(By.textStartsWith("3,"))
        Thread.sleep(1_000)
        picture("14-offline-finished")
        assertTrue("the climb must be known", !device.hasObject(By.textStartsWith("–")))
    }

    private fun addTheBeginning() {
        find(By.text("Anfang ergänzen")).click()
        find(By.text("Wo bist Du losgegangen?"))
        Thread.sleep(6_000)
        picture("15-beginning")
        // The recorded start is in the middle of the map.
        val x = device.displayWidth / 2
        val y = device.displayHeight * 2 / 5
        device.click(x + device.displayWidth / 5, y)
        find(By.textContains("km mehr"))
        Thread.sleep(1_000)
        device.click(x + device.displayWidth / 4, y - device.displayHeight / 6)
        Thread.sleep(2_000)
        picture("16-beginning-tapped")
        find(By.text("Speichern")).click()
        find(By.text("Anfang ändern"))
        // 3.2 km were recorded.
        find(By.text(Pattern.compile("3,[6-9].*|4,.*")))
        find(By.text("Auf der Karte ansehen")).click()
        find(By.descContains("Den Punkt schieben"))
        Thread.sleep(6_000)
        picture("17-offline-map")
        share("17b-offline-share")
        assertTrue("the climb must be known", !device.hasObject(By.textStartsWith("–")))
        // From here the way back has to lead to this walk again.
        find(By.text("Zurück")).click()
        find(By.text("Meine Wege")).click()
        find(By.text("Alle Wege auf einer Karte"))
        picture("18-walks")
    }

    private companion object {
        const val APP = "io.github.hofheinz.easywalk.preview"
        const val STEPS = 210
        const val WALK_MS = STEPS * 10_000L
    }
}

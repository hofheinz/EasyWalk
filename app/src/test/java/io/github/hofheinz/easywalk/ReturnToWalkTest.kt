package io.github.hofheinz.easywalk

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.hofheinz.easywalk.data.SavedMaps
import io.github.hofheinz.easywalk.ui.EasyWalkTheme
import io.github.hofheinz.easywalk.ui.LocalMapStandIn
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

/** The map library does not run in these tests. */
@Implements(SavedMaps::class)
class NoSavedMaps {
    @Implementation
    fun load() = Unit
}

/**
 * On a longer walk Android often closes the screen of an app in the pocket, while the recording goes on.
 * The app then opens in the middle of a walk, without ever having shown its start screen.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(
    sdk = [36], qualifiers = "de-rDE-w400dp-h860dp", application = EasyWalkApp::class,
    shadows = [NoSavedMaps::class], instrumentedPackages = ["io.github.hofheinz.easywalk.data"],
)
class ReturnToWalkTest {
    @get:Rule
    val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<EasyWalkApp>()

    private fun click(text: String, scroll: Boolean = false) {
        compose.waitUntilAtLeastOneExists(hasText(text), 10_000)
        compose.onNodeWithText(text).let { if (scroll) it.performScrollTo() else it }.performClick()
    }

    private fun openDuringAWalkAndFinish() {
        runBlocking { app.recorder.startOrResume(System.currentTimeMillis() - 45 * 60_000L) }
        compose.setContent {
            CompositionLocalProvider(LocalMapStandIn provides { _, modifier -> Box(modifier) }) { EasyWalkTheme { EasyWalk(app) } }
        }
        click("Beenden")
        click("Ja, beenden")
    }

    @Test
    fun showsTheWalkOnTheMap() {
        openDuringAWalkAndFinish()
        click("Auf der Karte ansehen")
        compose.waitUntilAtLeastOneExists(hasText("Spaziergang löschen"), 10_000)
        click("Zurück")
        compose.waitUntilAtLeastOneExists(hasText("Bereit für einen Spaziergang?"), 10_000)
    }

    @Test
    fun goesBackToTheStart() {
        openDuringAWalkAndFinish()
        click("Fertig")
        compose.waitUntilAtLeastOneExists(hasText("Bereit für einen Spaziergang?"), 10_000)
    }

    /** The walk earns medals and its card comes into the collection, without any further tap. */
    @Test
    fun collectsMedalsAndFacts() {
        openDuringAWalkAndFinish()
        compose.waitUntilAtLeastOneExists(hasText("Langer Atem"), 10_000)
        compose.waitUntilAtLeastOneExists(hasText("1 von 50 gesammelt"), 10_000)
        click("Fertig")
        click("Erfolge")
        click("Alles nachlesen", scroll = true)
        click("Mehr dazu")
        compose.waitUntilAtLeastOneExists(hasText("Woher wissen wir das?"), 10_000)
        click("Zurück")
        compose.waitUntilAtLeastOneExists(hasText("Mehr dazu"), 10_000)
        click("Zurück")
        click("Alle Medaillen ansehen", scroll = true)
        click("Langer Atem")
        compose.waitUntilAtLeastOneExists(hasText("30\u00A0Minuten am Stück unterwegs sein"), 10_000)
        click("Zurück")
        click("Zurück")
        compose.waitUntilAtLeastOneExists(hasText("Meine Erfolge"), 10_000)
    }
}

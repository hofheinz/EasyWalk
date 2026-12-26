package io.github.hofheinz.easywalk

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.hofheinz.easywalk.core.Area
import io.github.hofheinz.easywalk.core.EarnedMedal
import io.github.hofheinz.easywalk.core.Encouragement
import io.github.hofheinz.easywalk.core.Fact
import io.github.hofheinz.easywalk.core.Feeling
import io.github.hofheinz.easywalk.core.FeelingRecord
import io.github.hofheinz.easywalk.core.Highlight
import io.github.hofheinz.easywalk.core.Hills
import io.github.hofheinz.easywalk.core.Landmark
import io.github.hofheinz.easywalk.core.LatLon
import io.github.hofheinz.easywalk.core.Medal
import io.github.hofheinz.easywalk.core.MedalState
import io.github.hofheinz.easywalk.core.Praise
import io.github.hofheinz.easywalk.core.TrackPoint
import io.github.hofheinz.easywalk.core.WalkSummary
import io.github.hofheinz.easywalk.core.Weeks
import io.github.hofheinz.easywalk.core.medalStates
import io.github.hofheinz.easywalk.data.SavedArea
import io.github.hofheinz.easywalk.record.Recording
import io.github.hofheinz.easywalk.ui.BeginningScreen
import io.github.hofheinz.easywalk.ui.Connection
import io.github.hofheinz.easywalk.ui.EasyWalkTheme
import io.github.hofheinz.easywalk.ui.FactScreen
import io.github.hofheinz.easywalk.ui.FactsScreen
import io.github.hofheinz.easywalk.ui.FinishedScreen
import io.github.hofheinz.easywalk.ui.HomeScreen
import io.github.hofheinz.easywalk.ui.LocalMapStandIn
import io.github.hofheinz.easywalk.ui.MedalScreen
import io.github.hofheinz.easywalk.ui.MedalsScreen
import io.github.hofheinz.easywalk.ui.ProgressScreen
import io.github.hofheinz.easywalk.ui.RecordingScreen
import io.github.hofheinz.easywalk.ui.SaveMapScreen
import io.github.hofheinz.easywalk.ui.Tab
import io.github.hofheinz.easywalk.ui.TabScaffold
import io.github.hofheinz.easywalk.ui.WalkScreen
import io.github.hofheinz.easywalk.ui.WalksScreen
import io.github.hofheinz.easywalk.ui.drawWalkPicture
import io.github.hofheinz.easywalk.ui.frameOf
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime
import java.time.ZoneId

/** Three classes, so that they can run at the same time. */
class EnglishScreensTest : ScreenshotTest("en", "en-rGB-w400dp-h860dp-xhdpi", 1f)
class GermanScreensTest : ScreenshotTest("de", "de-rDE-w400dp-h860dp-xhdpi", 1f)
class SmallScreensTest : ScreenshotTest("de-large", "de-rDE-w360dp-h640dp-xhdpi", 1.3f)

/** Draws every screen in both languages, also on a small phone with large text. Pictures go to app/build/screens. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = android.app.Application::class)
abstract class ScreenshotTest(private val name: String, private val qualifiers: String, private val fontScale: Float) {
    @get:Rule
    val compose = createComposeRule()

    private val line = (0..80).map { LatLon(50.45 + 0.005 * sin(it * Math.PI / 40), 9.93 + 0.009 * cos(it * Math.PI / 40) + 0.002 * sin(it / 6.0)) }
    private val points = line.mapIndexed { i, p -> TrackPoint(i * 50_000L, p.lat, p.lon, (430 + 30 * sin(i / 9.0) + i * (80 - i) / 40).toFloat()) }

    private fun walk(id: Long, start: String, minutes: Int, km: Double, climb: Int?) =
        LocalDateTime.parse(start).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            .let { WalkSummary(id, it, it + minutes * 60_000L, km * 1000, climb, line.take(20 + id.toInt() * 15)) }

    private val walks = listOf(
        walk(4, "2026-10-08T10:12", 68, 4.2, 96), walk(3, "2026-10-06T15:30", 48, 3.1, 41),
        walk(2, "2026-10-04T18:05", 95, 5.6, 164), walk(1, "2026-10-01T11:40", 72, 4.1, 95),
    )

    private fun shoot(screen: String, content: @Composable () -> Unit) {
        show(content)
        compose.onRoot().captureRoboImage("build/screens/$name-$screen.png")
    }

    private fun show(content: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        RuntimeEnvironment.setFontScale(fontScale)
        compose.setContent {
            CompositionLocalProvider(
                LocalMapStandIn provides { map, modifier ->
                    Canvas(modifier) {
                        drawRect(Color(0xFFE6EFDC))
                        fun at(p: LatLon) = Offset(((p.lon - 9.918) / 0.024 * size.width).toFloat(), ((50.457 - p.lat) / 0.014 * size.height).toFloat())
                        map.added.zipWithNext { a, b -> drawLine(Color.Gray, at(a), at(b), 5.dp.toPx(), StrokeCap.Round) }
                        map.tracks.forEach { t -> t.zipWithNext { a, b -> drawLine(Color(0xFF12211A), at(a), at(b), 9.dp.toPx(), StrokeCap.Round) } }
                        map.tracks.forEach { t -> t.zipWithNext { a, b -> drawLine(Color(0xFFFFCC00), at(a), at(b), 5.dp.toPx(), StrokeCap.Round) } }
                        map.marker?.let { drawCircle(Color(0xFF1F5C80), 10.dp.toPx(), at(it)) }
                    }
                },
            ) { EasyWalkTheme(content) }
        }
    }

    @Test
    fun home() = shoot("1-home") { TabScaffold(Tab.WALK, {}) { HomeScreen(35, 60, 1744, {}, {}) } }

    @Test
    fun recording() = shoot("2-recording") {
        RecordingScreen(Recording(1, 0, points.take(50), 2600.0, 82), 42 * 60_000L, true, false, {}, {})
    }

    @Test
    fun recordingWithoutInternet() = shoot("2d-no-internet") {
        RecordingScreen(Recording(1, 0, points.take(50), 2600.0, null), 42 * 60_000L, true, true, {}, {})
    }

    @Test
    fun recordingWithoutSignal() = shoot("2b-no-signal") { RecordingScreen(Recording(1, 0), 20_000L, true, false, {}, {}) }

    @Test
    fun finishAsksFirst() {
        var finished = false
        show { RecordingScreen(Recording(1, 0, points.take(50), 2600.0, 82), 42 * 60_000L, true, false, {}, { finished = true }) }
        val german = name.startsWith("de")
        compose.onNodeWithText(if (german) "Beenden" else "Finish walk").performClick()
        assertTrue(!finished)
        compose.onNode(isDialog()).captureRoboImage("build/screens/$name-2c-question.png")
        val yes = compose.onNodeWithText(if (german) "Ja, beenden" else "Yes, finish")
        yes.assertIsDisplayed()
        yes.performClick()
        assertTrue(finished)
    }

    @Test
    fun finished() = shoot("3-finished", finishedScreen(null, Praise.HOUR, Highlight.LandmarkReached(Landmark.RIGI)))

    @Test
    fun finishedBetter() = shoot("3b-better", finishedScreen(Feeling.BETTER, Praise.HALF_HOUR, Highlight.Regular(Weeks.InARow(5)), Fact.WHO_MINUTES))

    @Test
    fun finishedWorse() = shoot("3c-worse", finishedScreen(Feeling.WORSE, Praise.WELCOME_BACK, Highlight.WalkCount(12), often = true))

    @Test
    fun finishedLongestFact() = shoot("3d-longest", finishedScreen(Feeling.SAME, Praise.WALK, Highlight.Regular(Weeks.OfTheLast(9, 10)), Fact.ONE_OR_TWO_DAYS))

    /** As near the coast: hardly any difference in height. */
    private val flat = points.mapIndexed { i, p -> p.copy(height = 3f + 4 * kotlin.math.sin(i / 15f)) }

    @Test
    fun finishedFlat() = shoot("3e-flat", finishedScreen(null, Praise.HALF_HOUR, Highlight.WeeklyGoalReached(83), track = flat))

    @Test
    fun finishedWithoutHeights() = shoot("3f-no-heights", finishedScreen(null, Praise.WALK, Highlight.FirstWalk, track = emptyList()))

    /** A usual walk near home: 36 m uphill in total, and only 22 m between the lowest and the highest point. */
    private val small = points.mapIndexed { i, p -> p.copy(height = (431 + 8 * sin(i / 9.0) + 4 * sin(i / 3.7) + i * (80 - i) / 160).toFloat()) }

    @Test
    fun walkSmallHills() = shoot("4d-small-hills") { WalkScreen(walks[1].copy(climbM = 36), small, Highlight.RouteAgain(5, 0), {}, {}, {}) }

    @Test
    fun finishedSmallHills() = shoot("3g-small-hills", finishedScreen(null, Praise.HALF_HOUR, Highlight.RouteAgain(5, 0), track = small))

    @Test
    fun walksAgain() {
        show { WalkScreen(walks[0], points, null, {}, {}, {}) }
        val german = name.startsWith("de")
        val go = if (german) "Nochmal gehen" else "Walk it again"
        val pause = if (german) "Anhalten" else "Pause"
        // The slider tells screen readers how high up the dot is.
        val slider = SemanticsMatcher("has a state") { SemanticsProperties.StateDescription in it.config }
        fun height() = compose.onNode(slider).fetchSemanticsNode().config[SemanticsProperties.StateDescription].takeWhile(Char::isDigit).toInt()
        val heights = points.map { it.height!!.roundToInt() }
        compose.onNodeWithText(go).performScrollTo()
        assertEquals("shows the highest point first", heights.max(), height())
        compose.mainClock.autoAdvance = false
        fun tap(text: String, then: String) {
            compose.onNodeWithText(text).performClick()
            // The tap arrives a few frames later.
            var frames = 0
            while (compose.onAllNodesWithText(then).fetchSemanticsNodes().isEmpty()) {
                assertTrue("$text does nothing", frames++ < 60)
                compose.mainClock.advanceTimeByFrame()
            }
        }
        tap(go, pause)
        assertTrue("begins at the start, not at ${height()} m", height() == heights.first())
        val seen = List(9) { compose.mainClock.advanceTimeBy(1_000); height() }
        assertTrue("passes the highest point and the valley: $seen", seen.max() > heights.max() - 5 && seen.min() < 445)
        compose.onRoot().captureRoboImage("build/screens/$name-4e-again.png")
        // Pausing keeps the place, and going on ends at the end.
        tap(pause, go)
        val place = height()
        compose.mainClock.advanceTimeBy(20_000)
        assertEquals(place, height())
        compose.onRoot().captureRoboImage("build/screens/$name-4f-paused.png")
        tap(go, pause)
        compose.mainClock.advanceTimeBy(7_000)
        assertEquals(heights.last(), height())
        compose.onNodeWithText(go).assertExists()
    }

    @Test
    fun sharedPicture() = shoot("9-shared") {
        val track = points.mapIndexed { i, p -> if (i < 12) p.copy(added = true) else p }
        // The afternoon walk has the longest name.
        Image(drawWalkPicture(LocalContext.current, walks[1], track, frameOf(track), ImageBitmap(1080, 786), "© basemap.de / BKG (CC BY 4.0), © Mapterhorn"), null, Modifier.fillMaxWidth())
    }

    @Test
    fun sharedPictureWithoutMap() = shoot("9b-shared-without-map") {
        Image(drawWalkPicture(LocalContext.current, walks[0], small, frameOf(small), null, "© Mapterhorn"), null, Modifier.fillMaxWidth())
    }

    @Test
    fun walkFlat() = shoot("4c-flat") { WalkScreen(walks[0].copy(climbM = 7), flat, null, {}, {}, {}) }

    private fun finishedScreen(
        feeling: Feeling?, praise: Praise, highlight: Highlight, fact: Fact = Fact.IN_ONE_GO, often: Boolean = false, track: List<TrackPoint> = points,
        medals: List<EarnedMedal> = emptyList(),
    ): @Composable () -> Unit = {
        FinishedScreen(
            walks[if (praise == Praise.HOUR) 0 else 1].copy(feeling = feeling), Hills.of(track),
            Encouragement(praise, highlight, FeelingRecord(17, 20), often, fact, 9, medals), 83, 60, {}, {}, {}, {},
        )
    }

    @Test
    fun answersAndChangesTheAnswer() {
        val feeling = mutableStateOf<Feeling?>(null)
        show {
            val encouragement = Encouragement(Praise.WALK, Highlight.FirstWalk, FeelingRecord(0, 0), false, null)
            FinishedScreen(walks[0].copy(feeling = feeling.value), Hills.of(points), encouragement, 35, 60, { feeling.value = it }, {}, {}, {})
        }
        val german = name.startsWith("de")
        fun tap(de: String, en: String) = compose.onNodeWithText(if (german) de else en).performScrollTo().performClick()
        tap("Schlechter", "Worse")
        assertEquals(Feeling.WORSE, feeling.value)
        tap("Ändern", "Change")
        tap("Besser", "Better")
        assertEquals(Feeling.BETTER, feeling.value)
        compose.onNodeWithText(if (german) "Schön!" else "Lovely!").assertExists()
    }

    @Test
    fun walk() = shoot("4-walk") { WalkScreen(walks[0], points, Highlight.RouteAgain(5, 4), {}, {}, {}) }

    @Test
    fun walkWithoutGps() = shoot("4b-walk-without-gps") { WalkScreen(walks[0].copy(line = emptyList(), climbM = null), emptyList(), null, {}, {}, {}) }

    @Test
    fun walks() = shoot("5-walks") { TabScaffold(Tab.WALKS, {}) { WalksScreen(walks, {}, {}, {}) } }

    @Test
    fun progress() = shoot("6-progress") { TabScaffold(Tab.PROGRESS, {}) { progressScreen(medals, 9) } }

    @Test
    fun progressAtTheBeginning() = shoot("6b-progress-new") { TabScaffold(Tab.PROGRESS, {}) { progressScreen(medalStates(emptyList(), emptyList(), emptyList(), 60, walks[0].endedAt, zone), 0) } }

    @Composable
    private fun progressScreen(medals: List<MedalState>, facts: Int) = ProgressScreen(
        1840, listOf(25, 48, 0, 70, 125, 35), Weeks.OfTheLast(9, 10), FeelingRecord(17, 20), 60,
        medals, medals.find { it.medal == Medal.EXTRA_LAP }, facts, {}, {}, {},
    )

    private val zone = ZoneId.systemDefault()
    private val medals = Medal.entries.map { medal ->
        val level = (medal.ordinal * 7 % 5 - 1).coerceIn(0, medal.levels.size)
        val stars = (1..level).map { EarnedMedal(medal, it, 1, walks[0].endedAt - (medal.ordinal + 10L - it) * 86_400_000L * 3) }
        MedalState(medal, stars, medal.levels.getOrElse(level) { 0 } * 2 / 3)
    }

    @Test
    fun medals() = shoot("10-medals") { MedalsScreen(medals, {}, {}) }

    @Test
    fun medal() = shoot("10b-medal") { MedalScreen(medals.find { it.medal == Medal.EXTRA_LAP }!!, 60, 42) {} }

    @Test
    fun medalDistance() = shoot("10c-medal-distance") { MedalScreen(medals.find { it.medal == Medal.LONG_DISTANCE }!!, 60, 42) {} }

    @Test
    fun facts() = shoot("11-facts") { FactsScreen(Fact.entries.take(9).reversed(), {}, {}) }

    @Test
    fun fact() = shoot("11b-fact") { FactScreen(Fact.MORNING_PRESSURE) {} }

    @Test
    fun finishedMedals() = shoot("3h-medals", finishedScreen(null, Praise.HOUR, Highlight.LongestWalk, medals = listOf(EarnedMedal(Medal.LONG_BREATH, 2, 4, 0), EarnedMedal(Medal.EXTRA_LAP, 1, 4, 0))))

    @Test
    fun finishedManyMedals() = shoot("3j-many-medals", finishedScreen(null, Praise.HALF_HOUR, Highlight.FirstWalk, medals = listOf(Medal.FIRST_STEP, Medal.LONG_BREATH, Medal.MOUNTAIN_GOAT, Medal.HOLIDAY).map { EarnedMedal(it, 1, 4, 0) }))

    @Test
    fun finishedMedalsAndFact() = shoot("3i-medals-and-fact", finishedScreen(Feeling.BETTER, Praise.HOUR, Highlight.LongestWalk, medals = listOf(EarnedMedal(Medal.LUCKY_STREAK, 2, 4, 0))))

    private val area = Area.around(LatLon(50.45, 9.93), 15_000.0)

    private fun saveMap(vararg areas: SavedArea, connection: Connection = Connection.WIFI): @Composable () -> Unit =
        { SaveMapScreen(areas.toList(), connection, area, {}, {}, {}, {}) }

    @Test
    fun saveMapChoose() = shoot("7-save-map", saveMap(connection = Connection.MOBILE))

    @Test
    fun saveMapRunning() = shoot("7b-saving", saveMap(SavedArea(1, area, 0.45f, 14_000_000, true)))

    @Test
    fun saveMapDone() = shoot("7c-saved", saveMap(SavedArea(1, area, 1f, 31_400_000, false)))

    @Test
    fun saveMapInterrupted() = shoot("7d-interrupted", saveMap(SavedArea(1, area, 0.45f, 14_000_000, false)))

    @Test
    fun beginning() = shoot("8-beginning") { BeginningScreen(points.drop(12), 60 * 60_000L, {}, {}) }

    @Test
    fun beginningAdded() = shoot("8b-beginning-added") {
        BeginningScreen(points.mapIndexed { i, p -> if (i < 12) p.copy(added = true) else p }, 60 * 60_000L, {}, {})
    }
}

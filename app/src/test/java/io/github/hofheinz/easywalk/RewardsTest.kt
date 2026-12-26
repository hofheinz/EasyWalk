package io.github.hofheinz.easywalk

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.hofheinz.easywalk.core.Fact
import io.github.hofheinz.easywalk.core.Medal
import io.github.hofheinz.easywalk.core.WalkSummary
import io.github.hofheinz.easywalk.data.Rewards
import io.github.hofheinz.easywalk.data.WalkDb
import io.github.hofheinz.easywalk.ui.text
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class)
class RewardsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, WalkDb::class.java).build()
    private val zone = ZoneId.of("Europe/Berlin")
    private var goal = 60
    private val rewards = Rewards(db.rewards(), flowOf(emptyList()), { goal }, zone)

    @After
    fun close() = db.close()

    private fun walks(count: Int, minutes: Int = 45) = (0 until count).map { i ->
        val start = LocalDateTime.parse("2027-04-06T10:00").plusDays(i * 2L).atZone(zone).toInstant().toEpochMilli()
        WalkSummary(i + 1L, start, start + minutes * 60_000L, 2000.0, 20)
    }

    @Test
    fun everyWalkKeepsItsFact() = runBlocking {
        val walks = walks(3)
        rewards.update(walks.take(2))
        val before = rewards.facts.first()
        assertEquals(listOf(1L, 2L), before.map { it.walkId })
        rewards.update(walks.take(2))
        assertEquals("nothing new without a new walk", before, rewards.facts.first())
        rewards.update(walks)
        assertEquals(before, rewards.facts.first().dropLast(1))
        rewards.update(walks.drop(2))
        assertEquals("the collection survives deleted walks", 3, rewards.facts.first().size)
        assertEquals(3, rewards.facts.first().map { it.fact }.toSet().size)
    }

    @Test
    fun allFactsAreShownBeforeOneComesAgain() = runBlocking {
        rewards.update(walks(Fact.entries.size + 5))
        val shown = rewards.facts.first().map { it.fact }
        assertEquals(Fact.entries.toSet(), shown.take(Fact.entries.size).toSet())
        assertEquals("not one of the last few again", 15, shown.takeLast(15).toSet().size)
        assertEquals(listOf(1, 2, 3), rewards.medals.first().filter { it.medal == Medal.CURIOUS }.map { it.level })
    }

    @Test
    fun starsStay() = runBlocking {
        val walks = walks(6)
        rewards.update(walks)
        val before = rewards.medals.first().toSet()
        assertTrue(before.any { it.medal == Medal.KEPT_PROMISE })
        goal = 300
        rewards.update(walks.take(1))
        assertEquals(before, rewards.medals.first().toSet())
    }

    /** The facts on the phone, in both languages, and in the documentation that goes to a doctor. */
    @Test
    fun theDocumentationSaysTheSame() {
        val doc = File("../docs/good-to-know.md").readText()
        val german = strings("de")
        val english = strings("en")
        for (fact in Fact.entries) {
            for ((language, texts) in listOf(german, english).withIndex()) {
                val (title, text, more) = texts.getValue(fact)
                for (part in listOf(title, text, more)) assertTrue("$fact, $language: $part", part in doc)
                assertFalse("$fact mentions what it should not: $text", unwanted[language].containsMatchIn(text))
                assertTrue("$fact is too long", text.length <= 230)
            }
            assertTrue("$fact has no translation", german.getValue(fact).zip(english.getValue(fact)).none { (a, b) -> a == b })
            assertTrue("$fact: ${fact.source}", "[${fact.source}](${fact.link})" in doc)
        }
        assertEquals("every source once", Fact.entries.size, Fact.entries.map { it.link }.toSet().size)
    }

    private val unwanted = listOf("""\b(Tod|tot|sterb|starb|Demenz|Alzheimer|Gewicht|Übergewicht|abnehmen)""", """\b(death|died?\b|dying|dementia|weight|overweight)""")
        .map { Regex(it, RegexOption.IGNORE_CASE) }

    private fun strings(language: String): Map<Fact, List<String>> {
        RuntimeEnvironment.setQualifiers("+$language")
        return Fact.entries.associateWith { fact -> with(fact.text) { listOf(title, text, more).map(context::getString) } }
    }

    /** One text for Germany and Switzerland: words that are spelled differently there are avoided. */
    @Test
    fun theGermanTextsSuitSwitzerland() {
        assertEquals(emptyList<String>(), File("src/main/res/values-de/strings.xml").readLines().filter { "ß" in it })
    }

    @Test
    fun everyMedalHasItsOwnTextsAndPicture() {
        assertEquals(Medal.entries.size, Medal.entries.map { it.text.icon }.toSet().size)
        for (language in listOf("de", "en")) {
            RuntimeEnvironment.setQualifiers("+$language")
            assertEquals(Medal.entries.size, Medal.entries.map { context.getString(it.text.name) }.toSet().size)
            for (medal in Medal.entries) for (level in medal.levels) {
                val task = context.resources.getQuantityString(medal.text.task, level, level)
                assertTrue("$medal: $task", level == 1 || "$level" in task)
            }
        }
    }
}

package io.github.hofheinz.easywalk

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.hofheinz.easywalk.core.Feeling
import io.github.hofheinz.easywalk.core.LatLon
import io.github.hofheinz.easywalk.core.Medal
import io.github.hofheinz.easywalk.core.WalkSummary
import io.github.hofheinz.easywalk.core.cornersOf
import io.github.hofheinz.easywalk.core.distanceM
import io.github.hofheinz.easywalk.core.routeHighlight
import io.github.hofheinz.easywalk.data.HeightSource
import io.github.hofheinz.easywalk.data.Rewards
import io.github.hofheinz.easywalk.data.WalkDb
import io.github.hofheinz.easywalk.data.WalkRepository
import io.github.hofheinz.easywalk.record.Recorder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class)
class BeginningTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, WalkDb::class.java).build()
    private var online = true

    /** A slope that rises 10 m for every 100 m to the north. */
    private val heights = HeightSource { p -> if (online) ((p.lat - 49.0) * 11_119.5).toFloat() else null }
    private val repository = WalkRepository(db.walks(), heights)

    private val t0 = 1_800_000_000_000L

    /** Two corners south of the recorded start: 300 m straight back, then 400 m to the west. */
    private val corners = listOf(LatLon(50.0 - 300 / 111_195.0, 9.0), LatLon(50.0 - 300 / 111_195.0, 9.0 - 400 / 71_500.0))

    @After
    fun close() = db.close()

    /** 20 minutes to the north at 1.5 m/s. */
    private suspend fun record(): Long {
        val recorder = Recorder(repository)
        recorder.startOrResume(t0)
        for (s in 0..1200 step 2) recorder.onFix(t0 + s * 1000L, 50.0 + s * 1.5 / 111_195, 9.0, 5f)
        return recorder.finish(t0 + 1_200_000)!!
    }

    private suspend fun walk() = repository.walks.first().single()

    @Test
    fun addsTheMissedPart() = runBlocking {
        val id = record()
        val before = walk()
        repository.setBeginning(id, corners)
        val after = walk()
        assertEquals(before.distanceM + 700, after.distanceM, 5.0)
        assertEquals("300 m of the slope", before.climbM!! + 30.0, after.climbM!!.toDouble(), 2.0)
        assertEquals("700 m at the speed of the rest", 700 / 1.5, after.addedMs / 1000.0, 15.0)
        assertEquals(before.startedAt - after.addedMs, after.startedAt)
        assertEquals(before.endedAt, after.endedAt)

        val points = repository.track(id).first()
        assertTrue("in walking order", points.zipWithNext().all { (a, b) -> a.time <= b.time })
        assertTrue("no jumps", points.zipWithNext().all { (a, b) -> distanceM(a.position, b.position) < 30 })
        assertTrue(points.all { it.height != null })
        assertEquals(0.0, distanceM(corners.last(), points.first().position), 0.5)
    }

    @Test
    fun theBeginningCanBeChangedAndRemoved() = runBlocking {
        val id = record()
        val before = walk()
        val pointsBefore = repository.track(id).first()
        repository.setBeginning(id, corners)
        val found = cornersOf(repository.track(id).first())
        assertEquals(2, found.size)
        found.zip(corners).forEach { (a, b) -> assertEquals(0.0, distanceM(a, b), 1.0) }

        repository.setBeginning(id, corners.take(1))
        assertEquals("replaced, not added again", before.distanceM + 300, walk().distanceM, 5.0)

        repository.setBeginning(id, emptyList())
        assertEquals(before, walk())
        assertEquals(pointsBefore, repository.track(id).first())
        assertTrue(cornersOf(pointsBefore).isEmpty())
    }

    @Test
    fun worksWithoutInternetToo() = runBlocking {
        val id = record()
        online = false
        repository.setBeginning(id, corners)
        assertEquals(700.0, walk().distanceM - 1800, 40.0)
        online = true
        assertTrue(repository.fillMissingHeights())
        assertEquals(210.0, walk().climbM!!.toDouble(), 6.0)
    }

    @Test
    fun anEstimatedTimeIsNotCompared() {
        val line = listOf(LatLon(50.0, 9.0), LatLon(50.01, 9.0))
        val last = WalkSummary(1, 0, 30 * 60_000L, 1112.0, 0, line)
        val quick = WalkSummary(2, 100_000_000, 100_000_000 + 20 * 60_000L, 1112.0, 0, line)
        assertEquals(10, routeHighlight(quick, listOf(last))!!.minutesQuicker)
        assertEquals(0, routeHighlight(quick.copy(addedMs = 5 * 60_000L), listOf(last))!!.minutesQuicker)
    }

    /** Walks from every published version have to be there after the update. */
    @Test
    fun opensTheDatabaseOfTheFirstVersion() = opensDatabase(1, "7, 1000, 601000, 834.5, 12, ''", "")

    @Test
    fun opensTheDatabaseOfTheSecondVersion() = opensDatabase(2, "7, 1000, 601000, 834.5, 12, '', 0", ", 0")

    @Test
    fun opensTheDatabaseOfTheThirdVersion() = opensDatabase(3, "7, 1000, 601000, 834.5, 12, '', 0, NULL", ", 0")

    private fun opensDatabase(version: Int, walkRow: String, pointEnd: String) = runBlocking {
        val schema = JSONObject(File("schemas/io.github.hofheinz.easywalk.data.WalkDb/$version.json").readText()).getJSONObject("database")
        val file = context.getDatabasePath("old.db").apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) {
                val table = tables.getJSONObject(i)
                fun run(sql: String) = old.execSQL(sql.replace("\${TABLE_NAME}", table.getString("tableName")))
                run(table.getString("createSql"))
                table.optJSONArray("indices")?.let { for (j in 0 until it.length()) run(it.getJSONObject(j).getString("createSql")) }
            }
            schema.getJSONArray("setupQueries").let { for (i in 0 until it.length()) old.execSQL(it.getString(i)) }
            old.execSQL("INSERT INTO walks VALUES ($walkRow)")
            old.execSQL("INSERT INTO points VALUES (1, 7, 1000, 50.0, 9.0, 100.5$pointEnd), (2, 7, 601000, 50.0075, 9.0, NULL$pointEnd)")
            old.version = version
        }
        val updated = Room.databaseBuilder(context, WalkDb::class.java, "old.db").build()
        val repository = WalkRepository(updated.walks(), heights)
        val walk = repository.walks.first().single()
        assertEquals(834.5, walk.distanceM, 0.0)
        assertEquals(12, walk.climbM)
        assertEquals(0L, walk.addedMs)
        val points = repository.track(7).first()
        assertEquals(listOf(100.5f, null), points.map { it.height })
        assertTrue(points.none { it.added })
        assertNull(walk.feeling)
        repository.setFeeling(7, Feeling.BETTER)
        repository.setBeginning(7, corners)
        assertEquals("a new beginning keeps the answer", Feeling.BETTER, repository.walks.first().single().feeling)
        assertTrue(repository.track(7).first().any { it.added })
        // The walk from the old version gets its fact and its medals.
        val rewards = Rewards(updated.rewards(), repository.walks, { 60 })
        rewards.update(repository.walks.first())
        assertEquals(7L, rewards.facts.first().single().walkId)
        assertTrue(Medal.FIRST_STEP in rewards.medals.first().map { it.medal })
        updated.close()
    }

    @Test
    fun aWalkWithoutGpsHasNoBeginning() = runBlocking {
        val recorder = Recorder(repository)
        recorder.startOrResume(t0)
        val id = recorder.finish(t0 + 600_000)!!
        repository.setBeginning(id, corners)
        assertEquals(0.0, walk().distanceM, 0.0)
        assertNull(walk().climbM)
    }
}

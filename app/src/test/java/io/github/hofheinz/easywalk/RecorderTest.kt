package io.github.hofheinz.easywalk

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.hofheinz.easywalk.data.HeightSource
import io.github.hofheinz.easywalk.data.WalkDb
import io.github.hofheinz.easywalk.data.WalkRepository
import io.github.hofheinz.easywalk.record.Recorder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class)
class RecorderTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), WalkDb::class.java).build()
    private var online = true

    /** A slope that rises 10 m for every 100 m to the north. */
    private val repository = WalkRepository(db.walks(), HeightSource { p -> if (online) ((p.lat - 50.0) * 11_119.5).toFloat() else null })

    @After
    fun close() = db.close()

    /** Walks north at 1.5 m/s and returns the time of the last fix. */
    private suspend fun Recorder.walkNorth(fromMinute: Int, toMinute: Int): Long {
        val seconds = fromMinute * 60 until toMinute * 60 step 2
        for (s in seconds) onFix(s * 1000L, 50.0 + s * 1.5 / 111_195, 9.0, 5f)
        return seconds.last * 1000L
    }

    @Test
    fun recordsDistanceTimeAndClimb() = runBlocking {
        val recorder = Recorder(repository)
        recorder.startOrResume(0)
        val end = recorder.walkNorth(0, 20)
        val live = recorder.recording.value!!
        val id = recorder.finish(end)
        assertNull(recorder.recording.value)
        val walk = repository.walks.first().single()
        assertEquals(id, walk.id)
        assertEquals(1800.0, walk.distanceM, 40.0)
        assertEquals(180.0, walk.climbM!!.toDouble(), 6.0)
        assertEquals(end, walk.endedAt)
        assertEquals("what the screen showed is what gets saved", live.distanceM, walk.distanceM, 0.5)
        assertEquals(live.climbM, walk.climbM)
    }

    @Test
    fun carriesOnAfterTheAppWasKilled() = runBlocking {
        Recorder(repository).run {
            startOrResume(0)
            walkNorth(0, 10)
        }
        val second = Recorder(repository)
        second.startOrResume(11 * 60_000L)
        second.finish(second.walkNorth(11, 20))
        val walk = repository.walks.first().single()
        assertEquals(0L, walk.startedAt)
        assertEquals(1800.0, walk.distanceM, 40.0)
    }

    @Test
    fun leavesOutTheTimeAfterAForgottenFinish() = runBlocking {
        val recorder = Recorder(repository)
        recorder.startOrResume(0)
        val end = recorder.walkNorth(0, 20)
        // Back home, the position keeps drifting around by up to 30 m for three hours.
        for (minute in 1..180) {
            val drift = 30 * kotlin.math.sin(minute / 3.0) / 111_195
            recorder.onFix(end + minute * 60_000L, 50.0 + 1198 * 1.5 / 111_195 + drift, 9.0, 20f)
        }
        val now = end + 180 * 60_000L
        assertTrue("the service must notice", now - recorder.recording.value!!.lastMovedAt > 2 * 60 * 60_000L)
        recorder.finish(now)
        val walk = repository.walks.first().single()
        assertEquals(20.0, walk.durationMs / 60_000.0, 1.5)
        assertEquals(1800.0, walk.distanceM, 80.0)
    }

    @Test
    fun fillsInTheClimbOnceThereIsInternet() = runBlocking {
        online = false
        val recorder = Recorder(repository)
        recorder.startOrResume(0)
        recorder.finish(recorder.walkNorth(0, 20))
        assertNull(repository.walks.first().single().climbM)
        repository.fillMissingHeights()
        assertNull(repository.walks.first().single().climbM)
        online = true
        repository.fillMissingHeights()
        assertEquals(180.0, repository.walks.first().single().climbM!!.toDouble(), 6.0)
    }

    @Test
    fun fillsInTheClimbDuringTheWalkWhenTheInternetIsBack() = runBlocking {
        online = false
        val recorder = Recorder(repository)
        recorder.startOrResume(0)
        recorder.walkNorth(0, 10)
        assertNull(recorder.recording.value!!.climbM)
        online = true
        recorder.finish(recorder.walkNorth(10, 20))
        assertEquals(180.0, repository.walks.first().single().climbM!!.toDouble(), 6.0)
        assertTrue("nothing is left to do", repository.fillMissingHeights())
    }

    @Test
    fun completesShortGapsInTheHeights() = runBlocking {
        val recorder = Recorder(repository)
        recorder.startOrResume(0)
        recorder.walkNorth(0, 19)
        online = false
        recorder.finish(recorder.walkNorth(19, 20))
        val walk = repository.walks.first().single()
        assertTrue("a short gap does not hide the climb", walk.climbM != null)
        assertTrue(repository.track(walk.id).first().any { it.height == null })
        assertTrue("still offline", !repository.fillMissingHeights())
        online = true
        assertTrue(repository.fillMissingHeights())
        assertTrue(repository.track(walk.id).first().none { it.height == null })
    }

    @Test
    fun aWalkWithoutGpsIsStillSaved() = runBlocking {
        val recorder = Recorder(repository)
        recorder.startOrResume(0)
        recorder.finish(30 * 60_000L)
        val walk = repository.walks.first().single()
        assertEquals(30 * 60_000L, walk.durationMs)
        assertEquals(0.0, walk.distanceM, 0.0)
        repository.delete(walk.id)
        assertTrue(repository.walks.first().isEmpty())
    }
}

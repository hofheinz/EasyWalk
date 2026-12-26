package io.github.hofheinz.easywalk

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.room.Room
import io.github.hofheinz.easywalk.data.Rewards
import io.github.hofheinz.easywalk.data.SavedMaps
import io.github.hofheinz.easywalk.data.Terrain
import io.github.hofheinz.easywalk.data.WalkDb
import io.github.hofheinz.easywalk.data.WalkRepository
import io.github.hofheinz.easywalk.record.Recorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

class EasyWalkApp : Application() {
    /** For work that must be completed even if the screen that started it is closed. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val terrain by lazy { Terrain(File(filesDir, "terrain")) }
    private val db by lazy { Room.databaseBuilder(this, WalkDb::class.java, "walks.db").build() }
    val repository by lazy { WalkRepository(db.walks(), terrain) }
    val rewards by lazy { Rewards(db.rewards(), repository.walks, { goal.value.value }) }
    val savedMaps by lazy { SavedMaps(this, terrain) }
    val recorder by lazy { Recorder(repository) }
    val goal by lazy { WeeklyGoal(this) }
    private var filling: Job? = null

    override fun onCreate() {
        super.onCreate()
        scope.launch { rewards.keepUpToDate() }
    }

    /**
     * Whether a walk was cut off a short while ago and should go on. One that was cut off longer ago is
     * closed at its last point instead.
     */
    suspend fun hasWalkToResume(): Boolean {
        val (walk, points) = repository.unfinished() ?: return false
        val last = points.lastOrNull()?.time ?: walk.startedAt
        if (System.currentTimeMillis() - last < RESUME_WITHIN_MS) return true
        if (points.size < 2) repository.delete(walk.id) else repository.finish(walk.id, last)
        return false
    }

    /** Keeps trying for a while, because the internet often comes back on the way home. */
    fun fillMissingHeights() {
        if (filling?.isActive == true) return
        filling = scope.launch {
            repeat(FILL_ATTEMPTS) {
                if (repository.fillMissingHeights()) return@launch
                delay(FILL_PAUSE_MS)
            }
        }
    }
}

private const val RESUME_WITHIN_MS = 60 * 60_000L
private const val FILL_ATTEMPTS = 40
private const val FILL_PAUSE_MS = 31_000L

/** How many minutes on foot the user is aiming for each week. */
class WeeklyGoal(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val current = MutableStateFlow(prefs.getInt(KEY, 60))

    val value: StateFlow<Int> = current.asStateFlow()

    fun set(goal: Int) {
        current.value = goal.coerceIn(RANGE)
        prefs.edit { putInt(KEY, current.value) }
    }

    companion object {
        const val STEP = 30
        val RANGE = STEP..7 * 60
        // "weekly_goal" was the number of walks in the first versions.
        private const val KEY = "weekly_minutes"
    }
}

package io.github.hofheinz.easywalk.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import io.github.hofheinz.easywalk.core.EarnedMedal
import io.github.hofheinz.easywalk.core.Fact
import io.github.hofheinz.easywalk.core.Medal
import io.github.hofheinz.easywalk.core.ShownFact
import io.github.hofheinz.easywalk.core.WalkSummary
import io.github.hofheinz.easywalk.core.earnedMedals
import io.github.hofheinz.easywalk.core.nextFact
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.map
import java.time.ZoneId

/** Which fact was shown after which walk. It stays in the collection, even if the walk is deleted. */
@Entity(tableName = "facts", indices = [Index("walkId", unique = true)])
data class FactRow(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, val walkId: Long, val shownAt: Long)

/** A star of a medal. It stays, even if the walk is deleted. */
@Entity(tableName = "medals", primaryKeys = ["name", "level"])
data class MedalRow(val name: String, val level: Int, val walkId: Long, val earnedAt: Long)

@Dao
interface RewardDao {
    @Query("SELECT * FROM facts ORDER BY id")
    fun facts(): Flow<List<FactRow>>

    @Query("SELECT * FROM facts ORDER BY id")
    suspend fun factsNow(): List<FactRow>

    @Query("SELECT * FROM medals ORDER BY earnedAt")
    fun medals(): Flow<List<MedalRow>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFact(fact: FactRow)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMedals(medals: List<MedalRow>)
}

/** The collection of facts and medals. It is brought up to date whenever something about the walks changes. */
class Rewards(private val dao: RewardDao, private val walks: Flow<List<WalkSummary>>, private val goal: () -> Int, private val zone: ZoneId = ZoneId.systemDefault()) {
    /** Everything that was shown, the oldest first. A fact can be in it more than once. */
    val facts: Flow<List<ShownFact>> = dao.facts().map { rows -> rows.mapNotNull { it.shown() } }

    val medals: Flow<List<EarnedMedal>> = dao.medals().map { rows ->
        rows.mapNotNull { row -> Medal.entries.find { it.name == row.name }?.let { EarnedMedal(it, row.level, row.walkId, row.earnedAt) } }
    }

    suspend fun keepUpToDate() = walks.conflate().collect { update(it) }

    /**
     * Gives every walk its fact and stores new stars. This also covers walks from before there was a collection: the
     * facts are picked in the same order as in those versions, so the collection starts with what was really shown.
     */
    suspend fun update(walks: List<WalkSummary>) {
        val rows = dao.factsNow()
        val known = rows.map { it.walkId }.toSet()
        val shown = rows.mapNotNull { it.shown() }.toMutableList()
        for (walk in walks.filter { it.id !in known }.sortedBy { it.startedAt }) {
            val fact = nextFact(walk, shown.map { it.fact }, zone) ?: continue
            dao.insertFact(FactRow(name = fact.name, walkId = walk.id, shownAt = walk.endedAt))
            shown += ShownFact(fact, walk.id, walk.endedAt)
        }
        dao.insertMedals(earnedMedals(walks, shown, goal(), zone).map { MedalRow(it.medal.name, it.level, it.walkId, it.time) })
    }
}

private fun FactRow.shown() = Fact.entries.find { it.name == name }?.let { ShownFact(it, walkId, shownAt) }

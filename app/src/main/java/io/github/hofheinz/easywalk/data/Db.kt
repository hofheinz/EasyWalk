package io.github.hofheinz.easywalk.data

import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** [endedAt] is null while the walk is being recorded. [climbM] is null until the heights are known. */
@Entity(tableName = "walks")
data class WalkRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val endedAt: Long? = null,
    val distanceM: Double = 0.0,
    val climbM: Int? = null,
    /** Simplified path as an encoded polyline, for lists, overviews and comparing walks. */
    val line: String = "",
    /** By how much [startedAt] was moved back for a beginning that was added later. */
    @ColumnInfo(defaultValue = "0") val addedMs: Long = 0,
    /** How the user felt afterwards, see Feeling. Null if there was no answer. */
    val feeling: Int? = null,
)

@Entity(
    tableName = "points",
    foreignKeys = [ForeignKey(entity = WalkRow::class, parentColumns = ["id"], childColumns = ["walkId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("walkId")],
)
data class PointRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val walkId: Long,
    val time: Long,
    val lat: Double,
    val lon: Double,
    val height: Float? = null,
    /** Drawn on the map afterwards, not recorded. Always at the beginning of a walk. */
    @ColumnInfo(defaultValue = "0") val added: Boolean = false,
)

@Dao
interface WalkDao {
    @Query("SELECT * FROM walks WHERE endedAt IS NOT NULL ORDER BY startedAt DESC")
    fun finished(): Flow<List<WalkRow>>

    @Query("SELECT * FROM walks WHERE endedAt IS NULL ORDER BY startedAt DESC LIMIT 1")
    suspend fun unfinished(): WalkRow?

    @Query("SELECT * FROM walks WHERE id = :id")
    suspend fun walk(id: Long): WalkRow?

    @Query(
        "SELECT id FROM walks WHERE endedAt IS NOT NULL AND " +
            "EXISTS (SELECT 1 FROM points WHERE walkId = walks.id AND height IS NULL) ORDER BY startedAt DESC",
    )
    suspend fun withMissingHeights(): List<Long>

    @Insert
    suspend fun insert(walk: WalkRow): Long

    @Query("UPDATE walks SET endedAt = :endedAt, distanceM = :distanceM, climbM = :climbM, line = :line WHERE id = :id")
    suspend fun finish(id: Long, endedAt: Long, distanceM: Double, climbM: Int?, line: String)

    @Query("UPDATE walks SET climbM = :climbM WHERE id = :id")
    suspend fun setClimb(id: Long, climbM: Int)

    @Query("DELETE FROM walks WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM points WHERE walkId = :walkId ORDER BY added DESC, id")
    suspend fun points(walkId: Long): List<PointRow>

    @Query("SELECT * FROM points WHERE walkId = :walkId ORDER BY added DESC, id")
    fun pointsFlow(walkId: Long): Flow<List<PointRow>>

    @Insert
    suspend fun insert(point: PointRow): Long

    @Query("UPDATE points SET height = :height WHERE id = :id")
    suspend fun setHeight(id: Long, height: Float)

    @Query("DELETE FROM points WHERE walkId = :walkId AND time > :time")
    suspend fun deletePointsAfter(walkId: Long, time: Long)

    @Query("UPDATE walks SET feeling = :feeling WHERE id = :walkId")
    suspend fun setFeeling(walkId: Long, feeling: Int?)

    @Update
    suspend fun update(walk: WalkRow)

    @Insert
    suspend fun insert(points: List<PointRow>)

    @Query("DELETE FROM points WHERE walkId = :walkId AND added = 1")
    suspend fun deleteBeginning(walkId: Long)

    @Transaction
    suspend fun replaceBeginning(walk: WalkRow, points: List<PointRow>) {
        deleteBeginning(walk.id)
        insert(points)
        update(walk)
    }
}

@Database(
    entities = [WalkRow::class, PointRow::class, FactRow::class, MedalRow::class], version = 4,
    autoMigrations = [AutoMigration(1, 2), AutoMigration(2, 3), AutoMigration(3, 4)],
)
abstract class WalkDb : RoomDatabase() {
    abstract fun walks(): WalkDao
    abstract fun rewards(): RewardDao
}

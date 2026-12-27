package yoglow.yogaassistant.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/**
 * Local session summary persisted ONLY when the user opts into local history consent.
 * Stores summary metadata and valid Presage readings only — never raw video, frames, or landmarks.
 */
@Entity(tableName = "session_records")
data class SessionRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long,
    val durationSeconds: Int,
    val completedPosesCsv: String,
    val skippedPosesCsv: String,
    val notableCuesSummary: String,
    val breathingRateValue: Double?,
    val breathingConfidence: Int?,
    val breathingTimestampEpochMs: Long?,
    val pulseRateValue: Double?,
    val pulseConfidence: Int?,
    val pulseTimestampEpochMs: Long?,
    val vitalsSource: String, // "PRESAGE" or "NONE"
    val vitalsUnavailableReason: String?,
)

@Dao
interface SessionDao {
    @Query("SELECT * FROM session_records ORDER BY startedAtEpochMs DESC")
    fun observeAll(): Flow<List<SessionRecordEntity>>

    @Query("SELECT * FROM session_records ORDER BY startedAtEpochMs DESC LIMIT 1")
    fun observeLatest(): Flow<SessionRecordEntity?>

    @Query("SELECT * FROM session_records WHERE id = :id")
    suspend fun getById(id: Long): SessionRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: SessionRecordEntity): Long

    @Query("DELETE FROM session_records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM session_records")
    suspend fun deleteAll()
}

@Database(
    entities = [SessionRecordEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class YogaDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao

    companion object {
        fun build(context: Context): YogaDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                YogaDatabase::class.java,
                "yoga_assistant.db",
            ).build()
    }
}

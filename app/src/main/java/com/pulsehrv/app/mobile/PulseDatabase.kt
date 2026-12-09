package com.pulsehrv.app.mobile

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * One row per reading. The reading itself is stored as JSON so new fields never need a schema
 * migration; id and timestamp are columns for lookups and ordering.
 */
@Entity(tableName = "sessions", indices = [Index("timestamp")])
data class SessionEntity(
    @PrimaryKey val id: String,
    val timestamp: Long,
    val json: String
)

/** Beat-to-beat intervals of one reading (raw and cleaned), kept apart because they are large. */
@Entity(tableName = "session_ibis")
data class SessionIbiEntity(
    @PrimaryKey val sessionId: String,
    /** Raw IBIs as "seq:ms" pairs separated by commas, in arrival order. */
    val raw: String,
    /** Total beats the sensor reported, including ones it rejected (for the artifact ratio). */
    val totalBeats: Int,
    /** Heart-rate average the filter was anchored to. */
    val sensorHrAvg: Int
)

@Dao
interface SessionDao {
    @Query("SELECT * FROM sessions ORDER BY timestamp DESC")
    suspend fun all(): List<SessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<SessionEntity>)

    @Query("DELETE FROM sessions WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM sessions")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM sessions")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertIbis(entity: SessionIbiEntity)

    @Query("SELECT * FROM session_ibis WHERE sessionId = :id")
    suspend fun ibis(id: String): SessionIbiEntity?

    @Query("SELECT sessionId FROM session_ibis")
    suspend fun idsWithIbis(): List<String>

    @Query("DELETE FROM session_ibis WHERE sessionId = :id")
    suspend fun deleteIbis(id: String)

    @Query("SELECT * FROM session_ibis")
    suspend fun allIbis(): List<SessionIbiEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllIbis(entities: List<SessionIbiEntity>)

    @Query("DELETE FROM session_ibis")
    suspend fun clearIbis()

    /** Restore from a backup in one transaction: if anything fails, the old history stays. */
    @androidx.room.Transaction
    suspend fun importAll(sessions: List<SessionEntity>, ibis: List<SessionIbiEntity>, replace: Boolean) {
        if (replace) { clear(); clearIbis() }
        upsertAll(sessions)
        upsertAllIbis(ibis)
    }
}

@Database(entities = [SessionEntity::class, SessionIbiEntity::class], version = 1, exportSchema = false)
abstract class PulseDatabase : RoomDatabase() {
    abstract fun sessions(): SessionDao

    companion object {
        @Volatile private var instance: PulseDatabase? = null
        fun get(context: Context): PulseDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, PulseDatabase::class.java, "pulsehrv.db")
                .build().also { instance = it }
        }
    }
}

package com.gytech.gyresus.data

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
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Sessions are mutable only for lifecycle fields (checkpoint/completion). Event rows themselves
 * have no update or delete DAO operation and are only ever inserted.
 */
@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val mode: String,
    val category: String,
    val protocolId: String,
    val protocolVersion: String,
    val protocolTitleKey: String,
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long?,
    val status: String,
    val endReasonCipher: String?,
    val endHandoverCipher: String?,
    val engineSnapshotJson: String,
    val nextEventSequence: Long,
    val lastEventHash: String,
    val timingConfidence: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)

@Entity(
    tableName = "events",
    primaryKeys = ["sessionId", "sequence"],
    indices = [
        Index(value = ["id"], unique = true),
        Index(value = ["correctsEventId"]),
    ],
)
data class EventEntity(
    val sessionId: String,
    val sequence: Long,
    val id: String,
    val type: String,
    val occurredAtEpochMs: Long,
    val recordedAtEpochMs: Long,
    val source: String,
    val detailsCipher: String,
    val notesCipher: String,
    val correctsEventId: String?,
    val previousHash: String,
    val hash: String,
)

@Dao
interface SessionDao {
    @Query("SELECT * FROM sessions ORDER BY startedAtEpochMs DESC")
    fun observeAll(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE id = :id")
    suspend fun getById(id: String): SessionEntity?

    @Query("SELECT * FROM sessions ORDER BY startedAtEpochMs DESC")
    suspend fun getAll(): List<SessionEntity>

    @Query("SELECT * FROM sessions WHERE status = 'ACTIVE' ORDER BY startedAtEpochMs DESC LIMIT 1")
    suspend fun getActive(): SessionEntity?

    @Query("SELECT COUNT(*) FROM sessions WHERE status = 'ACTIVE'")
    suspend fun activeCount(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(session: SessionEntity)

    @Update
    suspend fun update(session: SessionEntity)

    @Query(
        "UPDATE sessions SET engineSnapshotJson = :snapshotJson, timingConfidence = :confidence, " +
            "updatedAtEpochMs = :updatedAt WHERE id = :id AND status = 'ACTIVE'",
    )
    suspend fun updateEngineCheckpoint(id: String, snapshotJson: String, confidence: String, updatedAt: Long): Int

    @Query(
        "UPDATE sessions SET status = 'COMPLETED', endedAtEpochMs = :endedAt, endReasonCipher = :reasonCipher, " +
            "endHandoverCipher = :handoverCipher, engineSnapshotJson = :snapshotJson, " +
            "timingConfidence = :confidence, updatedAtEpochMs = :updatedAt WHERE id = :id AND status = 'ACTIVE'",
    )
    suspend fun complete(
        id: String,
        endedAt: Long,
        reasonCipher: String,
        handoverCipher: String?,
        snapshotJson: String,
        confidence: String,
        updatedAt: Long,
    ): Int
}

@Dao
interface EventDao {
    @Query("SELECT * FROM events WHERE sessionId = :sessionId ORDER BY sequence ASC")
    fun observeForSession(sessionId: String): Flow<List<EventEntity>>

    @Query("SELECT * FROM events ORDER BY sessionId ASC, sequence ASC")
    fun observeAll(): Flow<List<EventEntity>>

    @Query("SELECT * FROM events WHERE sessionId = :sessionId ORDER BY sequence ASC")
    suspend fun getForSession(sessionId: String): List<EventEntity>

    @Query("SELECT * FROM events WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): EventEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(event: EventEntity)
}

@Database(entities = [SessionEntity::class, EventEntity::class], version = 1, exportSchema = true)
abstract class GyResusDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao
    abstract fun eventDao(): EventDao

    companion object {
        const val DATABASE_NAME = "gyresus.db"

        fun build(context: Context): GyResusDatabase =
            Room.databaseBuilder(context.applicationContext, GyResusDatabase::class.java, DATABASE_NAME)
                .build()
    }
}

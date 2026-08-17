package com.drparnassus.babybabble.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ChildDao {
    @Query("SELECT * FROM children ORDER BY createdAtEpochMs ASC")
    fun observeAll(): Flow<List<Child>>

    @Insert
    suspend fun insert(child: Child): Long
}

@Dao
interface SessionDao {
    @Query("SELECT * FROM sessions WHERE childId = :childId ORDER BY createdAtEpochMs DESC")
    fun observeForChild(childId: Long): Flow<List<Session>>

    @Query("SELECT * FROM sessions WHERE id = :id")
    suspend fun getById(id: Long): Session?

    @Query("SELECT * FROM sessions WHERE status = :status ORDER BY createdAtEpochMs ASC")
    suspend fun getByStatus(status: SessionStatus): List<Session>

    @Query(
        "SELECT * FROM sessions WHERE status = :queued ORDER BY createdAtEpochMs ASC LIMIT 1",
    )
    suspend fun getNextQueued(queued: SessionStatus = SessionStatus.QUEUED): Session?

    @Query("SELECT status FROM sessions WHERE id = :id")
    fun getStatus(id: Long): SessionStatus?

    @Insert
    suspend fun insert(session: Session): Long

    @Update
    suspend fun update(session: Session)

    @Transaction
    suspend fun claimNextQueued(nowEpochMs: Long): Session? {
        val next = getNextQueued() ?: return null
        val running = next.copy(status = SessionStatus.RUNNING, updatedAtEpochMs = nowEpochMs)
        update(running)
        return running
    }
}

@Dao
interface ClipDao {
    @Query("SELECT * FROM clips WHERE sessionId = :sessionId ORDER BY startMs ASC, id ASC")
    fun observeForSession(sessionId: Long): Flow<List<Clip>>

    @Query("SELECT * FROM clips WHERE sessionId = :sessionId ORDER BY startMs ASC, id ASC")
    suspend fun getForSession(sessionId: Long): List<Clip>

    @Query("SELECT * FROM clips WHERE id = :id")
    suspend fun getById(id: Long): Clip?

    @Query("SELECT * FROM clips WHERE childId = :childId AND favorited = 1 ORDER BY createdAtEpochMs DESC, id DESC")
    fun observeFavorited(childId: Long): Flow<List<Clip>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(clip: Clip): Long

    @Update
    suspend fun update(clip: Clip)

    @Query("DELETE FROM clips WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM clips WHERE sessionId = :sessionId")
    suspend fun deleteForSession(sessionId: Long)
}

@Dao
interface SettingsDao {
    @Query("SELECT * FROM settings WHERE id = :id")
    fun observe(id: Int = Settings.SINGLETON_ID): Flow<Settings?>

    @Query("SELECT * FROM settings WHERE id = :id")
    suspend fun get(id: Int = Settings.SINGLETON_ID): Settings?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(settings: Settings)

    @Update
    suspend fun update(settings: Settings)
}

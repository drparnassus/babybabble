package com.drparnassus.babybabble.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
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
}

@Dao
interface SettingsDao {
    @Query("SELECT * FROM settings WHERE id = :id")
    fun observe(id: Int = Settings.SINGLETON_ID): Flow<Settings?>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(settings: Settings)
}

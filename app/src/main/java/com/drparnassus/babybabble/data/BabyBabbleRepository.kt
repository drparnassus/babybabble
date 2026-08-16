package com.drparnassus.babybabble.data

import kotlinx.coroutines.flow.Flow

class BabyBabbleRepository(
    private val database: AppDatabase,
) {
    fun observeChildren(): Flow<List<Child>> = database.childDao().observeAll()

    fun observeSessions(childId: Long): Flow<List<Session>> =
        database.sessionDao().observeForChild(childId)

    fun observeSettings(): Flow<Settings?> = database.settingsDao().observe()

    suspend fun createChild(displayName: String, birthDateEpochDay: Long?): Long {
        database.settingsDao().insert(Settings())
        return database.childDao().insert(
            Child(
                displayName = displayName.trim(),
                birthDateEpochDay = birthDateEpochDay,
                createdAtEpochMs = System.currentTimeMillis(),
            ),
        )
    }
}

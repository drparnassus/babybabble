package com.drparnassus.babybabble.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "children")
data class Child(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val displayName: String,
    val birthDateEpochDay: Long?,
    val createdAtEpochMs: Long,
)

enum class SessionSource {
    RECORD,
    AUDIO_IMPORT,
    VIDEO_IMPORT,
}

enum class SessionStatus {
    QUEUED,
    RUNNING,
    DONE,
    FAILED,
    CANCELLED,
}

@Entity(
    tableName = "sessions",
    foreignKeys = [
        ForeignKey(
            entity = Child::class,
            parentColumns = ["id"],
            childColumns = ["childId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("childId")],
)
data class Session(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val childId: Long,
    val sourceType: SessionSource,
    val sourceUri: String?,
    val status: SessionStatus,
    val errorMessage: String?,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)

@Entity(tableName = "settings")
data class Settings(
    @PrimaryKey val id: Int = SINGLETON_ID,
    val autoAddToLibrary: Boolean = true,
    val notifyOnComplete: Boolean = true,
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}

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
    indices = [Index("childId"), Index("status")],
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
    val sourceSampleRateHz: Int? = null,
    val durationMs: Long? = null,
    val decodeDurationMs: Long? = null,
    val resampleDurationMs: Long? = null,
    val segmentDurationMs: Long? = null,
    val clipCount: Int? = null,
    val accepted: Boolean = false,
    val filterDurationMs: Long? = null,
    val droppedCount: Int? = null,
    val title: String? = null,
)

@Entity(
    tableName = "clips",
    foreignKeys = [
        ForeignKey(
            entity = Session::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = Child::class,
            parentColumns = ["id"],
            childColumns = ["childId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("sessionId"), Index("childId")],
)
data class Clip(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val childId: Long,
    val mediaUri: String,
    val startMs: Long,
    val endMs: Long,
    val label: String? = null,
    val inLibrary: Boolean = false,
    val kept: Boolean = true,
    val favorited: Boolean = false,
    val createdAtEpochMs: Long,
)

@Entity(tableName = "settings")
data class Settings(
    @PrimaryKey val id: Int = SINGLETON_ID,
    val autoAddToLibrary: Boolean = true,
    val notifyOnComplete: Boolean = true,
    /** Unused. Left in Room from a session-pin front door we dropped. */
    val homeSessionId: Long? = null,
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}

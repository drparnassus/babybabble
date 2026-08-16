package com.drparnassus.babybabble.data

import android.content.Context
import android.net.Uri
import com.drparnassus.babybabble.ingest.IngestFiles
import com.drparnassus.babybabble.ingest.IngestWorker
import kotlinx.coroutines.flow.Flow
import java.io.File

class BabyBabbleRepository(
    private val context: Context,
    private val database: AppDatabase,
) {
    fun observeChildren(): Flow<List<Child>> = database.childDao().observeAll()

    fun observeSessions(childId: Long): Flow<List<Session>> =
        database.sessionDao().observeForChild(childId)

    fun observeClips(sessionId: Long): Flow<List<Clip>> =
        database.clipDao().observeForSession(sessionId)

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

    suspend fun enqueueImport(childId: Long, uri: Uri): Long {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (_: SecurityException) {
            // Some providers only grant a one-shot read; the worker still tries the URI.
        }
        val mime = context.contentResolver.getType(uri).orEmpty()
        val sourceType = if (mime.startsWith("video/")) {
            SessionSource.VIDEO_IMPORT
        } else {
            SessionSource.AUDIO_IMPORT
        }
        val id = insertQueued(childId, sourceType, uri.toString())
        IngestWorker.enqueue(context)
        return id
    }

    suspend fun enqueueRecording(childId: Long, wavFile: File): Long {
        val id = insertQueued(childId, SessionSource.RECORD, wavFile.absolutePath)
        val dest = IngestFiles.sourceWav(context, id)
        dest.parentFile?.mkdirs()
        if (wavFile.canonicalPath != dest.canonicalPath) {
            if (!wavFile.renameTo(dest)) {
                wavFile.copyTo(dest, overwrite = true)
                wavFile.delete()
            }
            val session = database.sessionDao().getById(id)
            if (session != null) {
                database.sessionDao().update(session.copy(sourceUri = dest.absolutePath))
            }
        }
        IngestWorker.enqueue(context)
        return id
    }

    suspend fun cancelSession(sessionId: Long) {
        val session = database.sessionDao().getById(sessionId) ?: return
        if (session.status != SessionStatus.QUEUED && session.status != SessionStatus.RUNNING) {
            return
        }
        database.sessionDao().update(
            session.copy(
                status = SessionStatus.CANCELLED,
                errorMessage = null,
                updatedAtEpochMs = System.currentTimeMillis(),
            ),
        )
    }

    private suspend fun insertQueued(
        childId: Long,
        sourceType: SessionSource,
        sourceUri: String,
    ): Long {
        val now = System.currentTimeMillis()
        val id = database.sessionDao().insert(
            Session(
                childId = childId,
                sourceType = sourceType,
                sourceUri = sourceUri,
                status = SessionStatus.QUEUED,
                errorMessage = null,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
            ),
        )
        return id
    }
}

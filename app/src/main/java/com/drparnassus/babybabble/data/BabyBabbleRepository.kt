package com.drparnassus.babybabble.data

import android.content.Context
import android.net.Uri
import com.drparnassus.babybabble.ingest.ClipStore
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

    fun observeFavorited(childId: Long): Flow<List<Clip>> =
        database.clipDao().observeFavorited(childId)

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

    suspend fun acceptSession(sessionId: Long) {
        val session = database.sessionDao().getById(sessionId) ?: return
        database.sessionDao().update(
            session.copy(accepted = true, updatedAtEpochMs = System.currentTimeMillis()),
        )
    }

    suspend fun renameClip(clip: Clip, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        database.clipDao().update(clip.copy(label = trimmed))
    }

    suspend fun renameSession(session: Session, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val current = database.sessionDao().getById(session.id) ?: return
        database.sessionDao().update(
            current.copy(title = trimmed, updatedAtEpochMs = System.currentTimeMillis()),
        )
    }

    suspend fun clipsForSession(sessionId: Long): List<Clip> =
        database.clipDao().getForSession(sessionId)

    suspend fun setClipFavorited(clip: Clip, favorited: Boolean) {
        val current = database.clipDao().getById(clip.id) ?: return
        if (current.favorited == favorited) return
        database.clipDao().update(current.copy(favorited = favorited))
    }

    suspend fun removeClipRow(clip: Clip) {
        database.clipDao().deleteById(clip.id)
        if (clip.kept) {
            adjustClipCounts(clip.sessionId, keptDelta = -1, droppedDelta = 0)
        } else {
            adjustClipCounts(clip.sessionId, keptDelta = 0, droppedDelta = -1)
        }
    }

    suspend fun restoreClipRow(clip: Clip) {
        database.clipDao().insert(clip)
        if (clip.kept) {
            adjustClipCounts(clip.sessionId, keptDelta = 1, droppedDelta = 0)
        } else {
            adjustClipCounts(clip.sessionId, keptDelta = 0, droppedDelta = 1)
        }
    }

    suspend fun setClipKept(clip: Clip, kept: Boolean) {
        val current = database.clipDao().getById(clip.id) ?: return
        if (current.kept == kept) return
        val autoAdd = database.settingsDao().get()?.autoAddToLibrary == true
        database.clipDao().update(
            current.copy(
                kept = kept,
                inLibrary = if (kept && autoAdd) true else current.inLibrary,
            ),
        )
        if (kept) {
            adjustClipCounts(current.sessionId, keptDelta = 1, droppedDelta = -1)
        } else {
            adjustClipCounts(current.sessionId, keptDelta = -1, droppedDelta = 1)
        }
    }

    fun deleteClipFile(clip: Clip) {
        ClipStore.deleteUris(context, listOf(clip.mediaUri))
    }

    private suspend fun adjustClipCounts(sessionId: Long, keptDelta: Int, droppedDelta: Int) {
        val session = database.sessionDao().getById(sessionId) ?: return
        database.sessionDao().update(
            session.copy(
                clipCount = ((session.clipCount ?: 0) + keptDelta).coerceAtLeast(0),
                droppedCount = ((session.droppedCount ?: 0) + droppedDelta).coerceAtLeast(0),
            ),
        )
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

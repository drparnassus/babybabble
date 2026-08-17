package com.drparnassus.babybabble.ingest

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.drparnassus.babybabble.BabyBabbleApp
import com.drparnassus.babybabble.data.Clip
import com.drparnassus.babybabble.data.ClipDao
import com.drparnassus.babybabble.data.Session
import com.drparnassus.babybabble.data.SessionDao
import com.drparnassus.babybabble.data.SessionStatus
import com.drparnassus.babybabble.data.Settings
import com.drparnassus.babybabble.processing.ClipBoundary
import com.drparnassus.babybabble.processing.PcmBuffer
import com.drparnassus.babybabble.processing.ProcessingPipeline
import com.drparnassus.babybabble.processing.Resample
import com.drparnassus.babybabble.processing.WavIO
import com.drparnassus.babybabble.processing.YamnetGate
import com.drparnassus.babybabble.processing.clipSamples
import kotlinx.coroutines.CancellationException
import java.io.File

class IngestWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo =
        IngestNotifications.workingForegroundInfo(applicationContext)

    override suspend fun doWork(): Result {
        setForeground(getForegroundInfo())
        val app = applicationContext as BabyBabbleApp
        val dao = app.database.sessionDao()
        val clipDao = app.database.clipDao()
        val settings = app.database.settingsDao().get() ?: Settings()
        val notify = settings.notifyOnComplete

        for (stale in dao.getByStatus(SessionStatus.RUNNING)) {
            failSession(
                stale,
                "Interrupted",
                notify,
                dao,
                clipDao,
            )
        }

        while (true) {
            if (isStopped) return Result.success()
            val session = dao.claimNextQueued(System.currentTimeMillis()) ?: break
            try {
                ingest(session, dao, clipDao, settings, notify)
            } catch (e: CancellationException) {
                val latest = dao.getById(session.id)
                if (latest != null && latest.status == SessionStatus.RUNNING) {
                    cancelSession(latest, dao, clipDao)
                }
                throw e
            } catch (e: DecodeCancelledException) {
                val latest = dao.getById(session.id) ?: continue
                cancelSession(latest, dao, clipDao)
            } catch (e: Exception) {
                val latest = dao.getById(session.id) ?: continue
                if (latest.status == SessionStatus.CANCELLED) {
                    discardOutputs(latest.id, clipDao)
                    continue
                }
                failSession(latest, e.message ?: "Ingest failed", notify, dao, clipDao)
            }
        }
        return Result.success()
    }

    private suspend fun ingest(
        session: Session,
        dao: SessionDao,
        clipDao: ClipDao,
        settings: Settings,
        notify: Boolean,
    ) {
        val source = session.sourceUri ?: throw IllegalStateException("Session has no source")
        if (shouldAbort(session.id, dao)) {
            cancelSession(session, dao, clipDao)
            return
        }

        val dest = IngestFiles.sourceWav(applicationContext, session.id)
        val sourceUri = sourceUri(source)
        val sourceFile = sourceUri.toFileOrNull()
        if (sourceFile != null && sourceFile.canonicalPath != dest.canonicalPath) {
            dest.parentFile?.mkdirs()
            if (dest.exists()) dest.delete()
            if (!sourceFile.renameTo(dest) && !sourceFile.copyTo(dest, overwrite = true).exists()) {
                throw IllegalStateException("Could not keep the recording")
            }
            if (sourceFile.exists() && sourceFile.canonicalPath != dest.canonicalPath) {
                sourceFile.delete()
            }
        }

        val decodeStarted = System.nanoTime()
        val decoded = if (dest.exists()) {
            AudioDecoder(applicationContext).decodeToMonoWav(
                source = android.net.Uri.fromFile(dest),
                outputWav = dest,
                isCancelled = { shouldAbort(session.id, dao) },
            )
        } else {
            AudioDecoder(applicationContext).decodeToMonoWav(
                source = sourceUri,
                outputWav = dest,
                isCancelled = { shouldAbort(session.id, dao) },
            )
        }
        val decodeMs = (System.nanoTime() - decodeStarted) / 1_000_000L

        if (shouldAbort(session.id, dao)) {
            cancelSession(session, dao, clipDao)
            return
        }

        val sourcePcm = WavIO.readMono16(decoded.wavFile)
        val resampleStarted = System.nanoTime()
        val analysis = Resample.toAnalysisRate(sourcePcm.samples, sourcePcm.sampleRateHz)
        val resampleMs = (System.nanoTime() - resampleStarted) / 1_000_000L
        val segmentStarted = System.nanoTime()
        val boundaries = ProcessingPipeline().segment(analysis)
        val segmentMs = (System.nanoTime() - segmentStarted) / 1_000_000L

        if (shouldAbort(session.id, dao)) {
            cancelSession(session, dao, clipDao)
            return
        }

        discardOutputs(session.id, clipDao)
        val yamnet = try {
            YamnetInterpreter(applicationContext)
        } catch (e: Exception) {
            Log.w(TAG, "YAMNet unavailable; keeping all cuts", e)
            null
        }
        val written = try {
            writeClips(
                session = session,
                sourceSamples = sourcePcm.samples,
                sourceRateHz = sourcePcm.sampleRateHz,
                analysis = analysis,
                boundaries = boundaries,
                inLibrary = settings.autoAddToLibrary,
                clipDao = clipDao,
                yamnet = yamnet,
                shouldAbort = { shouldAbort(session.id, dao) },
            )
        } finally {
            yamnet?.close()
        }
        if (written == null) {
            cancelSession(session, dao, clipDao)
            return
        }

        val latest = dao.getById(session.id) ?: return
        dao.update(
            latest.copy(
                status = SessionStatus.DONE,
                errorMessage = null,
                updatedAtEpochMs = System.currentTimeMillis(),
                sourceSampleRateHz = decoded.sampleRateHz,
                durationMs = decoded.durationMs,
                decodeDurationMs = decodeMs,
                resampleDurationMs = resampleMs,
                segmentDurationMs = segmentMs,
                filterDurationMs = written.filterMs,
                clipCount = written.kept,
                droppedCount = written.dropped,
            ),
        )
        IngestFiles.deleteSession(applicationContext, session.id)
        Log.i(
            TAG,
            "session=${session.id} rate=${decoded.sampleRateHz} durationMs=${decoded.durationMs} " +
                "decodeMs=$decodeMs resampleMs=$resampleMs segmentMs=$segmentMs " +
                "filterMs=${written.filterMs} kept=${written.kept} dropped=${written.dropped}",
        )
        IngestNotifications.notifyDone(applicationContext, notify)
    }

    private suspend fun writeClips(
        session: Session,
        sourceSamples: ShortArray,
        sourceRateHz: Int,
        analysis: PcmBuffer,
        boundaries: List<ClipBoundary>,
        inLibrary: Boolean,
        clipDao: ClipDao,
        yamnet: YamnetInterpreter?,
        shouldAbort: () -> Boolean,
    ): WriteResult? {
        val pipeline = ProcessingPipeline()
        val temp = File(IngestFiles.sessionDir(applicationContext, session.id), "clip.wav")
        var index = 0
        var kept = 0
        var dropped = 0
        var filterMs = 0L
        for (boundary in boundaries) {
            if (shouldAbort()) return null
            val slice = clipSamples(sourceSamples, sourceRateHz, boundary.startMs, boundary.endMs)
            if (slice.isEmpty()) continue
            val analysisSlice = clipSamples(
                analysis.samples,
                analysis.sampleRateHz,
                boundary.startMs,
                boundary.endMs,
            )
            val filterStarted = System.nanoTime()
            val decision = if (yamnet != null && analysisSlice.isNotEmpty()) {
                pipeline.filter(yamnet.score(analysisSlice))
            } else {
                null
            }
            filterMs += (System.nanoTime() - filterStarted) / 1_000_000L
            val isKept = decision?.kept ?: true
            WavIO.writeMono16(temp, slice, sourceRateHz)
            val displayName = ClipStore.displayName(session.id, index, boundary.startMs)
            val uri = ClipStore.publishWav(applicationContext, temp, displayName)
            clipDao.insert(
                Clip(
                    sessionId = session.id,
                    childId = session.childId,
                    mediaUri = uri.toString(),
                    startMs = boundary.startMs,
                    endMs = boundary.endMs,
                    label = decision?.let { YamnetGate.label(it.topIndex) },
                    inLibrary = inLibrary && isKept,
                    kept = isKept,
                    createdAtEpochMs = System.currentTimeMillis(),
                ),
            )
            if (isKept) kept++ else dropped++
            index++
        }
        if (temp.exists()) temp.delete()
        return WriteResult(kept, dropped, filterMs)
    }

    private data class WriteResult(
        val kept: Int,
        val dropped: Int,
        val filterMs: Long,
    )

    private fun shouldAbort(
        sessionId: Long,
        dao: SessionDao,
    ): Boolean {
        if (isStopped) return true
        return dao.getStatus(sessionId) == SessionStatus.CANCELLED
    }

    private suspend fun cancelSession(
        session: Session,
        dao: SessionDao,
        clipDao: ClipDao,
    ) {
        val latest = dao.getById(session.id) ?: return
        if (latest.status != SessionStatus.CANCELLED) {
            dao.update(
                latest.copy(
                    status = SessionStatus.CANCELLED,
                    updatedAtEpochMs = System.currentTimeMillis(),
                ),
            )
        }
        discardOutputs(session.id, clipDao)
    }

    private suspend fun failSession(
        session: Session,
        message: String,
        notify: Boolean,
        dao: SessionDao,
        clipDao: ClipDao,
    ) {
        dao.update(
            session.copy(
                status = SessionStatus.FAILED,
                errorMessage = message,
                updatedAtEpochMs = System.currentTimeMillis(),
            ),
        )
        discardOutputs(session.id, clipDao)
        IngestNotifications.notifyFailed(applicationContext, notify, message)
        Log.w(TAG, "session=${session.id} failed: $message")
    }

    private suspend fun discardOutputs(sessionId: Long, clipDao: ClipDao) {
        val uris = clipDao.getForSession(sessionId).map { it.mediaUri }
        ClipStore.deleteUris(applicationContext, uris)
        ClipStore.deleteNamedForSession(applicationContext, sessionId)
        clipDao.deleteForSession(sessionId)
        IngestFiles.deleteSession(applicationContext, sessionId)
    }

    companion object {
        private const val TAG = "BabyBabbleIngest"
        private const val UNIQUE_WORK = "ingest_queue"

        fun enqueue(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK,
                ExistingWorkPolicy.APPEND,
                OneTimeWorkRequestBuilder<IngestWorker>().build(),
            )
        }
    }
}

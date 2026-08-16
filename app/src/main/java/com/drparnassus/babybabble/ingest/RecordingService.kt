package com.drparnassus.babybabble.ingest

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import com.drparnassus.babybabble.processing.WavIO
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.IOException
import kotlin.concurrent.thread

class RecordingService : Service() {

    data class Snapshot(
        val startedAtElapsedMs: Long,
        val sampleRateHz: Int,
    )

    data class Result(
        val file: File,
        val sampleRateHz: Int,
        val durationMs: Long,
    )

    private var recorder: AudioRecord? = null
    private var writer: WavIO.MonoWavWriter? = null
    private var captureThread: Thread? = null
    private var sampleRateHz: Int = 48_000
    private var stopRequested = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startRecording()
            ACTION_STOP -> stopRecording(discard = false)
            ACTION_DISCARD -> stopRecording(discard = true)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (captureThread?.isAlive == true) {
            stopRecording(discard = true)
        }
        super.onDestroy()
    }

    private fun startRecording() {
        if (captureThread?.isAlive == true) return
        ServiceCompat.startForeground(
            this,
            RECORDING_NOTIFICATION_ID,
            IngestNotifications.recordingNotification(this),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
        )
        val file = IngestFiles.recordingTemp(this)
        file.parentFile?.mkdirs()
        if (file.exists()) file.delete()

        sampleRateHz = nativeInputSampleRate()
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRateHz,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0) {
            failAndStop("Could not open the microphone")
            return
        }
        val audioRecord = try {
            AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.MIC)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRateHz)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(minBuf * 2)
                .build()
        } catch (e: SecurityException) {
            failAndStop("Microphone permission is required")
            return
        }
        if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
            audioRecord.release()
            failAndStop("Could not open the microphone")
            return
        }

        recorder = audioRecord
        writer = WavIO.MonoWavWriter(file, sampleRateHz)
        stopRequested = false
        val startedAt = SystemClock.elapsedRealtime()
        _state.value = Snapshot(startedAt, sampleRateHz)
        audioRecord.startRecording()
        captureThread = thread(name = "BabyBabbleRecord", isDaemon = true) {
            val buffer = ShortArray((minBuf / 2).coerceAtLeast(sampleRateHz / 10))
            try {
                while (!stopRequested) {
                    val read = audioRecord.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        writer?.write(buffer, 0, read)
                    } else if (read < 0) {
                        throw IOException("Microphone read failed ($read)")
                    }
                }
            } catch (e: Exception) {
                finishStop(Result(file, sampleRateHz, 0), e.message ?: "Recording failed", discard = true)
                return@thread
            }
        }
    }

    private fun stopRecording(discard: Boolean) {
        stopRequested = true
        val thread = captureThread
        thread?.join(2_000)
        val audioRecord = recorder
        recorder = null
        captureThread = null
        try {
            audioRecord?.stop()
        } catch (_: Exception) {
        }
        audioRecord?.release()

        val file = IngestFiles.recordingTemp(this)
        val closedWriter = writer
        writer = null
        val sampleCount = closedWriter?.sampleCount ?: 0
        try {
            closedWriter?.close()
        } catch (_: Exception) {
        }

        val durationMs = if (sampleRateHz > 0) sampleCount * 1000L / sampleRateHz else 0L
        finishStop(Result(file, sampleRateHz, durationMs), error = null, discard = discard || sampleCount == 0)
    }

    private fun finishStop(result: Result, error: String?, discard: Boolean) {
        _state.value = null
        if (discard || error != null) {
            result.file.delete()
            complete(null, error ?: if (discard) null else "Recording was empty")
        } else {
            complete(result, null)
        }
        stopServiceUi()
    }

    private fun failAndStop(message: String) {
        _state.value = null
        IngestFiles.recordingTemp(this).delete()
        complete(null, message)
        stopServiceUi()
    }

    private fun stopServiceUi() {
        Handler(Looper.getMainLooper()).post {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun complete(result: Result?, error: String?) {
        if (error != null && pendingStop == null) {
            _errors.tryEmit(error)
        }
        pendingStop?.complete(StopOutcome(result, error))
        pendingStop = null
    }

    private fun nativeInputSampleRate(): Int {
        val audioManager = getSystemService(AudioManager::class.java)
        val advertised = audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()
        val candidates = listOfNotNull(advertised, 48_000, 44_100, 16_000).distinct()
        for (rate in candidates) {
            val size = AudioRecord.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (size > 0) return rate
        }
        return 48_000
    }

    companion object {
        private const val ACTION_START = "com.drparnassus.babybabble.RECORD_START"
        private const val ACTION_STOP = "com.drparnassus.babybabble.RECORD_STOP"
        private const val ACTION_DISCARD = "com.drparnassus.babybabble.RECORD_DISCARD"
        private const val RECORDING_NOTIFICATION_ID = 1003

        private val _state = MutableStateFlow<Snapshot?>(null)
        val state: StateFlow<Snapshot?> = _state.asStateFlow()

        @Volatile
        private var pendingStop: CompletableDeferred<StopOutcome>? = null

        private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 1)
        val errors = _errors.asSharedFlow()

        data class StopOutcome(val result: Result?, val error: String?)

        fun start(context: Context) {
            val intent = Intent(context, RecordingService::class.java).setAction(ACTION_START)
            context.startForegroundService(intent)
        }

        suspend fun stop(context: Context): StopOutcome {
            val deferred = CompletableDeferred<StopOutcome>()
            pendingStop = deferred
            context.startService(Intent(context, RecordingService::class.java).setAction(ACTION_STOP))
            return deferred.await()
        }

        suspend fun discard(context: Context): StopOutcome {
            val deferred = CompletableDeferred<StopOutcome>()
            pendingStop = deferred
            context.startService(Intent(context, RecordingService::class.java).setAction(ACTION_DISCARD))
            return deferred.await()
        }
    }
}

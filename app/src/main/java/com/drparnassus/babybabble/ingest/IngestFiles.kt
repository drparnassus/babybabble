package com.drparnassus.babybabble.ingest

import android.content.Context
import java.io.File

object IngestFiles {
    fun sessionDir(context: Context, sessionId: Long): File =
        File(context.cacheDir, "ingest/$sessionId")

    fun sourceWav(context: Context, sessionId: Long): File =
        File(sessionDir(context, sessionId), "source.wav")

    fun recordingTemp(context: Context): File =
        File(context.cacheDir, "recording/in-progress.wav")

    fun deleteSession(context: Context, sessionId: Long) {
        sessionDir(context, sessionId).deleteRecursively()
    }
}

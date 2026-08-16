package com.drparnassus.babybabble.ingest

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.IOException

/**
 * Development clip files in the user-visible Documents/BabyBabble folder.
 * MediaStore insert; no SAF tree picker.
 */
object ClipStore {
    const val FOLDER_NAME = "BabyBabble"
    val relativePath: String
        get() = "${Environment.DIRECTORY_DOCUMENTS}/$FOLDER_NAME/"

    fun displayName(sessionId: Long, index: Int, startMs: Long): String =
        "s${sessionId}_${index.toString().padStart(3, '0')}_${startMs}ms.wav"

    fun publishWav(context: Context, wavFile: File, displayName: String): Uri {
        val resolver = context.contentResolver
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, "audio/wav")
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values)
            ?: throw IOException("Could not create $displayName in Documents/$FOLDER_NAME")
        try {
            resolver.openOutputStream(uri)?.use { out ->
                wavFile.inputStream().use { input -> input.copyTo(out) }
            } ?: throw IOException("Could not write $displayName")
            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                null,
                null,
            )
            return uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    fun deleteUris(context: Context, uris: Collection<String>) {
        val resolver = context.contentResolver
        for (value in uris) {
            try {
                resolver.delete(Uri.parse(value), null, null)
            } catch (_: Exception) {
                // File may already be gone from Files.
            }
        }
    }

    fun deleteNamedForSession(context: Context, sessionId: Long) {
        val resolver = context.contentResolver
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val selection =
            "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
        val args = arrayOf("s${sessionId}_%", "%${Environment.DIRECTORY_DOCUMENTS}/$FOLDER_NAME%")
        resolver.query(
            collection,
            arrayOf(MediaStore.MediaColumns._ID),
            selection,
            args,
            null,
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            while (cursor.moveToNext()) {
                val uri = ContentUris.withAppendedId(collection, cursor.getLong(idCol))
                resolver.delete(uri, null, null)
            }
        }
    }
}

package com.example.data

import android.content.Context
import android.database.ContentObserver
import android.os.FileObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import java.io.File

/** Observe only the visible directory and the media catalog. No persistent background service. */
object FileChangeObserver {
    data class Change(val directory: String? = null, val mediaChanged: Boolean = false)

    @Suppress("DEPRECATION")
    fun observe(context: Context, directory: String?) = callbackFlow<Change> {
        val path = directory?.takeIf { it.isNotBlank() && File(it).isDirectory }
        val watcher = path?.let { watched ->
            object : FileObserver(watched, FileObserver.CREATE or FileObserver.DELETE or FileObserver.MOVED_FROM or FileObserver.MOVED_TO or FileObserver.CLOSE_WRITE or FileObserver.ATTRIB) {
                override fun onEvent(event: Int, relative: String?) {
                    trySend(Change(directory = watched))
                }
            }
        }
        val resolver = context.applicationContext.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { trySend(Change(mediaChanged = true)) }
        }
        val registered = listOf(
            MediaStore.Files.getContentUri("external"),
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        ).map { uri -> runCatching { resolver.registerContentObserver(uri, true, observer) }.isSuccess }.any { it }
        runCatching { watcher?.startWatching() }
        awaitClose {
            runCatching { watcher?.stopWatching() }
            if (registered) runCatching { resolver.unregisterContentObserver(observer) }
        }
    }
}

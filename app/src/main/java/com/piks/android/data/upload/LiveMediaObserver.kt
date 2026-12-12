package com.piks.android.data.upload

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Lightweight live MediaStore ContentObserver that detects new camera shots / screenshots
 * in ~2.5 seconds while the app process or AlwaysOnBackupService is alive, complementing
 * WorkManager's ContentUriTrigger for immediate auto-backup responsiveness.
 */
class LiveMediaObserver(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onMediaChanged: () -> Unit,
) {
    private val lock = Any()
    private var registered = false
    private var watchingVideos = false
    private var debounceJob: Job? = null

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            scheduleDebouncedNotify()
        }

        override fun onChange(selfChange: Boolean, uri: Uri?) {
            scheduleDebouncedNotify()
        }
    }

    fun start(includeVideos: Boolean) {
        synchronized(lock) {
            if (registered && watchingVideos == includeVideos) return
            stopLocked()
            try {
                val resolver = context.contentResolver
                resolver.registerContentObserver(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    true,
                    observer,
                )
                if (includeVideos) {
                    resolver.registerContentObserver(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        true,
                        observer,
                    )
                }
                registered = true
                watchingVideos = includeVideos
            } catch (_: Throwable) {
                registered = false
            }
        }
    }

    fun stop() {
        synchronized(lock) {
            stopLocked()
        }
    }

    private fun stopLocked() {
        debounceJob?.cancel()
        debounceJob = null
        if (registered) {
            try {
                context.contentResolver.unregisterContentObserver(observer)
            } catch (_: Throwable) {
            }
            registered = false
        }
    }

    private fun scheduleDebouncedNotify() {
        synchronized(lock) {
            debounceJob?.cancel()
            debounceJob = scope.launch {
                // Short delay allows camera apps to finish writing EXIF/MP4 metadata to MediaStore
                delay(DEBOUNCE_MS)
                onMediaChanged()
            }
        }
    }

    companion object {
        private const val DEBOUNCE_MS = 2_500L
    }
}

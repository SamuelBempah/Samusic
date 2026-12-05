package com.samusic.app.ui.samusic

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Keeps the last crash's stack trace in a file, so it can be copied from
 * Settings and sent on. The crash still happens exactly as before: this only
 * writes the note and hands over to whatever handler was there.
 */
object CrashNotes {
    private const val FILE = "last_crash.txt"

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                File(app.filesDir, FILE).writeText(
                    "Samusic crash at $stamp on thread ${thread.name}\n\n${error.stackTraceToString().take(12_000)}",
                )
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun last(context: Context): String? =
        runCatching { File(context.applicationContext.filesDir, FILE).takeIf { it.exists() }?.readText() }.getOrNull()

    fun clear(context: Context) {
        runCatching { File(context.applicationContext.filesDir, FILE).delete() }
    }
}

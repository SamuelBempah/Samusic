package com.samusic.desktop.play

import com.samusic.desktop.AppDirs
import java.io.File

/** A few lines about how long songs take to start, kept in the cache folder (play.log) for troubleshooting. */
object PlayLog {
    private val file by lazy { File(AppDirs.cache, "play.log") }

    @Synchronized fun add(line: String) {
        runCatching {
            if (file.length() > 200_000) file.writeText("")
            file.appendText("${java.time.LocalTime.now().withNano(0)} $line\n")
        }
    }
}

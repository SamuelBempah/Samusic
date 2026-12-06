package com.samusic.desktop.update

import java.io.File

/** Helper started by the old app: waits for it to exit, swaps the jar, and relaunches. */
fun main(args: Array<String>) {
    val old = File(args[0]); val new = File(args[1]); val pid = args[2].toLong()
    ProcessHandle.of(pid).ifPresent { h -> runCatching { h.onExit().get(20, java.util.concurrent.TimeUnit.SECONDS) } }
    repeat(40) {
        if (runCatching { new.copyTo(old, overwrite = true) }.isSuccess) {
            val java = File(System.getProperty("java.home"), "bin/" + if (System.getProperty("os.name").contains("Windows")) "javaw.exe" else "java").path
            ProcessBuilder(java, "-XX:+UseZGC", "-jar", old.path).start()
            return
        }
        Thread.sleep(500)
    }
}

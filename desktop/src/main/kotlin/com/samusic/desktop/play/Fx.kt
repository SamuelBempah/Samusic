package com.samusic.desktop.play

import javafx.application.Platform

/** JavaFX is only used for its media decoders; it needs its toolkit started once, without a window. */
object Fx {
    @Volatile private var started = false

    fun ensure() {
        if (started) return
        synchronized(this) {
            if (started) return
            started = true
            try {
                Platform.startup {}
            } catch (_: IllegalStateException) {
                // Already running.
            }
            Platform.setImplicitExit(false)
        }
    }

    /** Runs [block] on the JavaFX thread. */
    fun run(block: () -> Unit) {
        ensure()
        Platform.runLater {
            try {
                block()
            } catch (e: Throwable) {
                System.err.println("Fx: ${e.message}")
            }
        }
    }
}

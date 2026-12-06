package com.samusic.desktop

import com.samusic.app.data.innertube.InnerTubeXResolver
import java.io.File
import java.util.Properties

/** Where the app keeps its own files, per platform. */
object AppDirs {
    val home: File by lazy {
        val os = System.getProperty("os.name").lowercase()
        val base = when {
            "win" in os -> System.getenv("APPDATA")?.let(::File) ?: File(System.getProperty("user.home"), "AppData/Roaming")
            "mac" in os -> File(System.getProperty("user.home"), "Library/Application Support")
            else -> System.getenv("XDG_DATA_HOME")?.let(::File) ?: File(System.getProperty("user.home"), ".local/share")
        }
        File(base, "Samusic").apply { mkdirs() }
    }
    val cache: File by lazy { File(home, "cache").apply { mkdirs() } }
}

/** Starts the shared YouTube Music layer the way the phone does, with a properties file for its config. */
object Boot {
    @Volatile private var done = false

    fun init() {
        if (done) return
        done = true
        val file = File(AppDirs.home, "innertubex.properties")
        val props = Properties().apply { if (file.isFile) file.inputStream().use(::load) }
        fun save() = runCatching { file.outputStream().use { props.store(it, null) } }
        InnerTubeXResolver.init(
            filesDir = AppDirs.home,
            store = object : InnerTubeXResolver.ConfigStore {
                override fun getString(key: String): String? = props.getProperty(key)
                override fun getLong(key: String): Long? = props.getProperty("l:$key")?.toLongOrNull()
                override fun putString(key: String, value: String) { props.setProperty(key, value); save() }
                override fun putLong(key: String, value: Long) { props.setProperty("l:$key", value.toString()); save() }
            },
            poTokenProvider = null,
        )
    }
}

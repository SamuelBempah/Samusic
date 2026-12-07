package com.samusic.desktop.update

import com.samusic.desktop.AppInfo
import com.samusic.desktop.AppDirs
import com.samusic.desktop.data.Settings
import com.samusic.app.data.Http
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File
import java.security.MessageDigest

/**
 * Updates come from the same GitHub `updates` branch as the phone app, in `desktop.json`:
 * `{ "version", "notes", "jar": {url, sha256}, "msi": {url, sha256} }`.
 * Run from the jar → the jar is swapped and Samusic relaunches; run from the installer → the new installer is opened.
 */
object Updater {
    const val MANIFEST = "https://raw.githubusercontent.com/SamuelBempah/Samusic/updates/desktop.json"

    @Serializable data class Asset(val url: String, val sha256: String = "")
    @Serializable data class Manifest(val version: String, val notes: String = "", val jar: Asset? = null, val msi: Asset? = null, val linuxJar: Asset? = null)

    sealed interface State {
        data object Idle : State
        data object Checking : State
        data object UpToDate : State
        data class Available(val version: String, val notes: String, val manifest: Manifest) : State
        data class Working(val what: String, val progress: Float? = null) : State
        data class Failed(val why: String) : State
    }

    val state = MutableStateFlow<State>(State.Idle)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }

    fun describe(s: State) = when (s) {
        State.Idle -> "Not checked yet"
        State.Checking -> "Checking…"
        State.UpToDate -> "You have the latest version"
        is State.Available -> "Version ${s.version} is available"
        is State.Working -> s.what
        is State.Failed -> "Couldn't update: ${s.why}"
    }

    fun dismiss() { state.value = State.Idle }

    fun newer(remote: String, local: String): Boolean {
        val a = remote.split('.', '-').map { it.toIntOrNull() ?: 0 }
        val b = local.split('.', '-').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    fun check(force: Boolean = false) {
        if (!force && !Settings.checkUpdates.value) return
        if (state.value is State.Checking || state.value is State.Working) return
        state.value = State.Checking
        scope.launch {
            state.value = runCatching {
                val body = Http.client.newCall(Request.Builder().url("$MANIFEST?t=${System.currentTimeMillis()}").build()).execute().use {
                    check(it.isSuccessful) { "HTTP ${it.code}" }; it.body!!.string()
                }
                val m = json.decodeFromString<Manifest>(body)
                if (newer(m.version, AppInfo.VERSION)) State.Available(m.version, m.notes, m) else State.UpToDate
            }.getOrElse { State.Failed(it.message ?: "offline") }
        }
    }

    /** The jar this app is running from, or null when running from an installer / the IDE. */
    private fun runningJar(): File? = runCatching {
        File(Updater::class.java.protectionDomain.codeSource.location.toURI()).takeIf { it.isFile && it.name.endsWith(".jar") }
    }.getOrNull()

    private fun installed(): Boolean = System.getProperty("jpackage.app-path") != null

    fun install(a: State.Available) {
        scope.launch {
            runCatching {
                val jar = runningJar()
                val linux = System.getProperty("os.name").contains("Linux")
                val asset = (if (!installed() && jar != null) (if (linux) a.manifest.linuxJar else a.manifest.jar) else a.manifest.msi ?: a.manifest.jar) ?: error("no download for this version")
                state.value = State.Working("Downloading ${a.version}…")
                val dir = File(AppDirs.cache, "update").apply { mkdirs() }
                val out = File(dir, asset.url.substringAfterLast('/').substringBefore('?'))
                Http.client.newCall(Request.Builder().url(asset.url).build()).execute().use { r ->
                    check(r.isSuccessful) { "HTTP ${r.code}" }
                    val total = r.body!!.contentLength()
                    var done = 0L
                    var shown = -1
                    out.outputStream().use { o ->
                        val buf = ByteArray(64 * 1024)
                        val src = r.body!!.byteStream()
                        while (true) {
                            val n = src.read(buf); if (n < 0) break
                            o.write(buf, 0, n); done += n
                            val pct = if (total > 0) (done * 100 / total).toInt() else -1
                            if (pct != shown) { shown = pct; state.value = State.Working("Downloading ${a.version}…", if (total > 0) done.toFloat() / total else null) }
                        }
                    }
                }
                if (asset.sha256.isNotBlank()) {
                    val sum = MessageDigest.getInstance("SHA-256").digest(out.readBytes()).joinToString("") { "%02x".format(it) }
                    check(sum.equals(asset.sha256, true)) { "download is corrupt" }
                }
                state.value = State.Working("Restarting…")
                if (out.name.endsWith(".jar") && jar != null) swapJar(out, jar) else openInstaller(out)
            }.onFailure { state.value = State.Failed(it.message ?: "failed") }
        }
    }

    private fun swapJar(new: File, old: File) {
        val java = File(System.getProperty("java.home"), "bin/" + if (System.getProperty("os.name").contains("Windows")) "javaw.exe" else "java").path
        ProcessBuilder(java, "-cp", new.path, "com.samusic.desktop.update.ApplyKt", old.path, new.path, ProcessHandle.current().pid().toString()).inheritIO().start()
        System.exit(0)
    }

    private fun openInstaller(f: File) {
        java.awt.Desktop.getDesktop().open(f)
        System.exit(0)
    }
}

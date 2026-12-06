package com.samusic.desktop.auth

import com.samusic.app.data.Http
import com.samusic.desktop.AppDirs
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.File
import java.net.ServerSocket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Signs in through the browser already on the computer (Edge or Chrome): Google
 * refuses embedded browsers, so a real one is opened on its own throwaway
 * profile, the person signs in as they would anywhere, and the session cookies
 * are read over the browser's debugging port, then the window is closed. The
 * password never touches Samusic.
 */
object BrowserLogin {
    private const val URL = "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&prompt=select_account&continue=https%3A%2F%2Fmusic.youtube.com%2F"
    private val json = Json { ignoreUnknownKeys = true }

    private fun browser(): String? {
        val win = listOf(
            System.getenv("ProgramFiles(x86)") + "\\Microsoft\\Edge\\Application\\msedge.exe",
            System.getenv("ProgramFiles") + "\\Microsoft\\Edge\\Application\\msedge.exe",
            System.getenv("ProgramFiles") + "\\Google\\Chrome\\Application\\chrome.exe",
            System.getenv("ProgramFiles(x86)") + "\\Google\\Chrome\\Application\\chrome.exe",
            System.getenv("LOCALAPPDATA") + "\\Google\\Chrome\\Application\\chrome.exe",
            System.getenv("ProgramFiles") + "\\BraveSoftware\\Brave-Browser\\Application\\brave.exe",
        )
        val nix = listOf("/usr/bin/google-chrome", "/usr/bin/chromium", "/usr/bin/chromium-browser", "/usr/bin/microsoft-edge", "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome")
        return (win + nix).firstOrNull { !it.startsWith("null") && File(it).exists() }
    }

    suspend fun run(status: (String) -> Unit): String {
        val exe = browser() ?: error("Install Microsoft Edge or Google Chrome to sign in")
        val port = ServerSocket(0).use { it.localPort }
        val profile = File(AppDirs.cache, "login-profile").apply { deleteRecursively(); mkdirs() }
        val proc = ProcessBuilder(
            exe, "--remote-debugging-port=$port", "--remote-allow-origins=*", "--user-data-dir=${profile.path}",
            "--no-first-run", "--no-default-browser-check", "--new-window", "--app=$URL",
        ).start()
        try {
            status("Sign in with Google in the window that opened")
            val ws = connect(port)
            val deadline = System.currentTimeMillis() + 10 * 60_000
            while (System.currentTimeMillis() < deadline) {
                if (!proc.isAlive) error("The sign-in window was closed")
                val cookie = readCookies(ws)
                if (cookie != null) {
                    runCatching { ws.socket.send("{\"id\":9000,\"method\":\"Browser.close\"}") }
                    status("Signed in")
                    return cookie
                }
                delay(1500)
            }
            error("Sign-in timed out")
        } finally {
            if (proc.isAlive) proc.destroy()
            runCatching { profile.deleteRecursively() }
        }
    }

    private class Conn(val socket: WebSocket, val pending: ConcurrentHashMap<Int, CompletableFuture<JsonObject>>) {
        val ids = AtomicInteger(1)
    }

    private suspend fun connect(port: Int): Conn {
        var wsUrl: String? = null
        repeat(40) {
            wsUrl = runCatching {
                Http.client.newCall(Request.Builder().url("http://127.0.0.1:$port/json/version").build()).execute().use { r ->
                    json.parseToJsonElement(r.body!!.string()).jsonObject["webSocketDebuggerUrl"]?.jsonPrimitive?.contentOrNull
                }
            }.getOrNull()
            if (wsUrl != null) return@repeat
            delay(500)
        }
        val url = wsUrl ?: error("Couldn't talk to the browser")
        val pending = ConcurrentHashMap<Int, CompletableFuture<JsonObject>>()
        val socket = Http.client.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                val o = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
                val id = o["id"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: return
                pending.remove(id)?.complete(o)
            }
        })
        return Conn(socket, pending)
    }


    /** The youtube.com cookie header once a signed-in session exists, else null. */
    private suspend fun readCookies(c: Conn): String? {
        val id = c.ids.getAndIncrement()
        val f = CompletableFuture<JsonObject>()
        c.pending[id] = f
        c.socket.send("{\"id\":$id,\"method\":\"Storage.getCookies\"}")
        val reply = runCatching { f.get(5, TimeUnit.SECONDS) }.getOrNull() ?: return null
        val list = reply["result"]?.jsonObject?.get("cookies")?.jsonArray ?: return null
        val yt = list.map { it.jsonObject }.filter {
            val d = it["domain"]?.jsonPrimitive?.contentOrNull.orEmpty()
            d.endsWith("youtube.com")
        }
        val names = yt.map { it["name"]!!.jsonPrimitive.content }
        if (names.none { it == "SAPISID" || it == "__Secure-3PAPISID" } || names.none { it == "SID" || it == "__Secure-3PSID" }) return null
        return yt.joinToString("; ") { "${it["name"]!!.jsonPrimitive.content}=${it["value"]!!.jsonPrimitive.content}" }
    }
}

package com.samusic.desktop.play

import com.samusic.app.data.Http
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * A tiny local server between the player and googlevideo.
 *
 * JavaFX's media stack can't add the headers a signed YouTube URL wants, and
 * googlevideo throttles anything that asks for the whole file in one go. So
 * the player is pointed at this instead: it answers ranges, and fetches them
 * from YouTube in bounded pieces with the right headers, the way the phone's
 * data source does.
 */
object StreamProxy {
    private class Source(val url: String, val headers: Map<String, String>, var length: Long)

    private val sources = ConcurrentHashMap<String, Source>()
    private val server: HttpServer by lazy {
        HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
            executor = Executors.newCachedThreadPool { r -> Thread(r, "stream-proxy").apply { isDaemon = true } }
            createContext("/s/") { ex -> runCatching { handle(ex) }.also { ex.close() } }
            start()
        }
    }

    private const val CHUNK = 1_048_576L

    /** A local address that plays [url]; [ext] tells the player what it is (`m4a`, `mp4`). */
    fun serve(url: String, headers: Map<String, String>, ext: String): String {
        val token = java.lang.Long.toString(System.nanoTime(), 36) + (sources.size)
        if (sources.size > 40) sources.keys.take(20).forEach(sources::remove)
        sources[token] = Source(url, headers, -1L)
        return "http://127.0.0.1:${server.address.port}/s/$token.$ext"
    }

    private fun request(src: Source, from: Long, to: Long): Request =
        Request.Builder().url(src.url).apply { src.headers.forEach { (k, v) -> header(k, v) } }
            .header("Range", "bytes=$from-$to").build()

    private fun probeLength(src: Source): Long {
        if (src.length > 0) return src.length
        // The signed address already says how long the file is; no need for a round trip to ask.
        src.url.toHttpUrlOrNull()?.queryParameter("clen")?.toLongOrNull()?.takeIf { it > 0 }?.let { src.length = it; return it }
        Http.client.newCall(request(src, 0, 0)).execute().use { r ->
            val total = r.header("Content-Range")?.substringAfter('/')?.toLongOrNull()
            src.length = total ?: r.header("Content-Length")?.toLongOrNull() ?: -1L
        }
        return src.length
    }

    private fun handle(ex: HttpExchange) {
        val token = ex.requestURI.path.substringAfterLast('/').substringBeforeLast('.')
        val src = sources[token] ?: run { ex.sendResponseHeaders(404, -1); return }
        val total = probeLength(src)
        if (total <= 0) { ex.sendResponseHeaders(502, -1); return }
        val mime = if (ex.requestURI.path.endsWith("mp4")) "video/mp4" else "audio/mp4"
        val range = ex.requestHeaders.getFirst("Range")?.removePrefix("bytes=")
        var start = 0L
        var end = total - 1
        if (range != null) {
            val (a, b) = range.split('-').let { it[0] to it.getOrElse(1) { "" } }
            if (a.isNotEmpty()) {
                start = a.toLong()
                if (b.isNotEmpty()) end = minOf(b.toLong(), total - 1)
            } else if (b.isNotEmpty()) {
                start = maxOf(0L, total - b.toLong())
            }
        }
        if (start > end) { ex.sendResponseHeaders(416, -1); return }
        ex.responseHeaders.add("Content-Type", mime)
        ex.responseHeaders.add("Accept-Ranges", "bytes")
        if (range != null) ex.responseHeaders.add("Content-Range", "bytes $start-$end/$total")
        if (ex.requestMethod == "HEAD") { ex.sendResponseHeaders(if (range != null) 206 else 200, -1); return }
        ex.sendResponseHeaders(if (range != null) 206 else 200, end - start + 1)
        var pos = start
        ex.responseBody.use { out ->
            while (pos <= end) {
                val to = minOf(pos + CHUNK - 1, end)
                Http.client.newCall(request(src, pos, to)).execute().use { r ->
                    if (!r.isSuccessful) return
                    r.body.byteStream().copyTo(out)
                }
                pos = to + 1
            }
        }
    }
}

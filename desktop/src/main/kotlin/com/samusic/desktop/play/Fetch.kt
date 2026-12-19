package com.samusic.desktop.play

import com.samusic.app.data.Http
import com.samusic.app.data.innertube.PlayerClient
import okhttp3.Request
import java.io.File

/** Reads a signed YouTube address into a file, in the bounded pieces googlevideo allows. */
object Fetch {
    private fun pieceFor(url: String): Long = PlayerClient.rangeBytesFor(url).let { if (it == Long.MAX_VALUE) 4_194_304L else it }

    /** Writes the whole of [url] to [dest]. [onProgress] gets 0..1. Throws on any refusal or short read. */
    fun toFile(url: String, headers: Map<String, String>, dest: File, onProgress: (Float) -> Unit = {}) {
        val piece = pieceFor(url)
        var pos = 0L
        var total = -1L
        dest.outputStream().buffered(256 * 1024).use { out ->
            while (total < 0 || pos < total) {
                val req = Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }
                    .header("Range", "bytes=$pos-${pos + piece - 1}").build()
                Http.client.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) error("HTTP ${r.code}")
                    if (total < 0) total = r.header("Content-Range")?.substringAfter('/')?.toLongOrNull()
                        ?: r.header("Content-Length")?.toLongOrNull() ?: error("no length")
                    val body = r.body ?: error("empty")
                    var got = 0L
                    val buf = ByteArray(64 * 1024)
                    body.byteStream().use { input ->
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n); got += n
                        }
                    }
                    if (got == 0L) error("empty")
                    pos += got
                    onProgress((pos.toFloat() / total).coerceIn(0f, 1f))
                }
            }
        }
    }
}

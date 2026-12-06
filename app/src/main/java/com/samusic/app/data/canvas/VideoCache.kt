package com.samusic.app.data.canvas

import android.content.Context
import android.content.SharedPreferences
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

/**
 * Disk cache for the YouTube pictures that play behind a cover (and the music
 * videos themselves), so a song you play again starts its picture at once and
 * can still show it with no connection.
 *
 * Three things are remembered, because a stream URL is signed and expires, so
 * bytes alone are not enough to replay offline:
 *  - the bytes, under a stable key made from the video, not the URL;
 *  - which video stands behind which song, so the lookup (a search on a good
 *    day) is not repeated and is not needed offline;
 *  - the picture's shape, so the player can lay it out before any network.
 */
@UnstableApi
object VideoCache {

    private const val LIMIT_BYTES = 700L * 1024 * 1024

    private var cache: SimpleCache? = null
    private var meta: SharedPreferences? = null
    private var map: SharedPreferences? = null

    /** What is remembered about one video's cached copy. */
    class Saved(val key: String, val aspect: Float, val height: Int)

    @Synchronized
    fun init(context: Context) {
        if (cache != null) return
        val app = context.applicationContext
        meta = app.getSharedPreferences("video_cache_meta", Context.MODE_PRIVATE)
        map = app.getSharedPreferences("video_for_song", Context.MODE_PRIVATE)
        cache = runCatching {
            SimpleCache(File(app.cacheDir, "videos"), LeastRecentlyUsedCacheEvictor(LIMIT_BYTES), StandaloneDatabaseProvider(app))
        }.getOrNull()
    }

    /** [upstream] with the disk cache in front of it; with no cache, [upstream] itself. */
    fun factory(upstream: DataSource.Factory): DataSource.Factory {
        val c = cache ?: return upstream
        return CacheDataSource.Factory()
            .setCache(c)
            .setUpstreamDataSourceFactory(upstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    /** The key a stream's bytes are stored under: the same picture, whatever URL it was minted at. */
    fun keyFor(videoId: String, height: Int, profileId: String, mimeType: String): String =
        "yv:$videoId:$height:$profileId:$mimeType"

    fun remember(videoId: String, key: String, aspect: Float, height: Int) {
        meta?.edit()?.putString(videoId, "$key\u0001$aspect\u0001$height")?.apply()
    }

    fun saved(videoId: String): Saved? {
        val f = meta?.getString(videoId, null)?.split('\u0001') ?: return null
        if (f.size != 3) return null
        return Saved(f[0], f[1].toFloatOrNull() ?: return null, f[2].toIntOrNull() ?: return null)
    }

    /** Whether any of [key]'s bytes are on disk. */
    fun hasAny(key: String): Boolean = runCatching {
        cache?.getCachedSpans(key)?.any { it.isCached && it.file?.exists() == true } == true
    }.getOrDefault(false)

    /** Whether [key] is on disk from its first byte to its last. */
    fun isComplete(key: String): Boolean = runCatching {
        val c = cache ?: return false
        val length = ContentMetadata.getContentLength(c.getContentMetadata(key))
        length > 0 && c.isCached(key, 0, length)
    }.getOrDefault(false)

    /** The video that stood behind [audioId] last time, if one was ever found. */
    fun videoFor(audioId: String): String? = map?.getString(audioId, null)

    fun rememberVideo(audioId: String, videoId: String) {
        val m = map ?: return
        if (m.all.size > 800) m.edit().clear().apply()
        m.edit().putString(audioId, videoId).apply()
    }
}

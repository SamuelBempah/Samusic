package com.samusic.desktop.data

import com.samusic.app.data.YtMusicRepository
import com.samusic.app.data.model.ArtistPage
import com.samusic.app.data.model.BrowseItem
import com.samusic.app.data.model.BrowseType
import com.samusic.app.data.model.HomeFeed
import com.samusic.app.data.model.HomeShelf
import com.samusic.app.data.model.SearchFilter
import com.samusic.app.data.model.SearchResult
import com.samusic.app.data.model.ShelfItem
import com.samusic.app.data.model.ShelfLayout
import com.samusic.app.data.model.Song

/** Everything the screens read from YouTube Music, in one place — and sample data for `--demo`. */
object Feed {
    @Volatile var demo = false

    fun ShelfItem.asSong() = videoId?.let {
        Song(videoId = it, title = title, artist = subtitle, thumbnailUrl = thumbnailUrl, isVideo = isVideo)
    }

    suspend fun home(): Result<HomeFeed> =
        if (demo) Result.success(HomeFeed(demoShelves(), null)) else YtMusicRepository.home()

    suspend fun moreHome(token: String): Result<HomeFeed> =
        if (demo) Result.success(HomeFeed(emptyList(), null)) else YtMusicRepository.moreHome(token)

    suspend fun search(query: String, filter: SearchFilter): Result<List<SearchResult>> =
        if (demo) Result.success(demoSongs(8).map { SearchResult.Track(it) } +
            demoShelves().first().items.take(4).map {
                SearchResult.Browse(BrowseItem("demo:${it.title}", it.title, it.subtitle, it.thumbnailUrl, BrowseType.ALBUM))
            })
        else YtMusicRepository.searchPage(query, filter).map { it.rows }

    suspend fun songsOf(browseId: String): Result<List<Song>> =
        if (demo) Result.success(demoSongs(14)) else YtMusicRepository.browseSongs(browseId).map { it.songs }

    suspend fun artist(browseId: String): Result<ArtistPage> =
        if (demo) Result.success(ArtistPage(demoSongs(8), null, demoShelves().take(2), null, "Demo Artist", "An artist.", "1.2M subscribers", "3.4M monthly listeners"))
        else YtMusicRepository.artistPage(browseId)

    suspend fun moods(): Result<List<com.samusic.app.data.model.MoodGenreSection>> =
        if (demo) Result.success(listOf(com.samusic.app.data.model.MoodGenreSection("Moods", listOf("Chill", "Workout", "Focus", "Party", "Sleep", "Romance").mapIndexed { i, t -> com.samusic.app.data.model.MoodGenre(t, "m$i", null) })))
        else YtMusicRepository.moodAndGenres()

    suspend fun moodShelves(browseId: String, params: String?): Result<List<HomeShelf>> =
        if (demo) Result.success(demoShelves()) else YtMusicRepository.moodGenreShelves(browseId, params)

    // ---- sample data ----------------------------------------------------

    private val titles = listOf(
        "Midnight Drive", "Ember Light", "Static Bloom", "Paper Moons", "Golden Hour", "Low Tide", "Neon Rain", "Afterglow",
        "Slow Burn", "Northern Lights", "Velvet Hour", "Sun Room", "Wildfire", "Glass Houses", "Late Bloom", "Open Road",
    )
    private val artists = listOf("Aria Vale", "The Lanterns", "Kato", "Mira & Co.", "Juno Hart", "Dusk Club", "Bellamy", "Nova Reyes")

    fun demoSongs(n: Int) = List(n) {
        Song(
            videoId = "demo$it", title = titles[it % titles.size], artist = artists[it % artists.size],
            thumbnailUrl = null, durationText = "%d:%02d".format(2 + it % 3, (it * 17) % 60), albumName = "Demo Album ${it % 4 + 1}",
        )
    }

    private fun demoShelves(): List<HomeShelf> {
        fun cards(prefix: String, n: Int) = List(n) {
            ShelfItem("$prefix ${titles[it % titles.size]}", artists[it % artists.size], null, null, "demo-b$it")
        }
        return listOf(
            HomeShelf("Quick picks", demoSongs(12).map { ShelfItem(it.title, it.artist, null, it.videoId, null) }, "Start here", layout = ShelfLayout.LIST),
            HomeShelf("Made for you", cards("Mix:", 10), "Fresh from your taste"),
            HomeShelf("New releases", cards("", 10), "Albums & singles"),
            HomeShelf("Chill", cards("Calm ", 10), "Slow it down"),
        )
    }
}

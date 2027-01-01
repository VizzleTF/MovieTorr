package vizzletf.movietorr

import androidx.annotation.StringRes
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import movietorr.core.AddResult
import movietorr.core.Filters
import movietorr.core.Movie
import movietorr.core.Preferences
import movietorr.core.Ranked
import movietorr.core.Ranker
import movietorr.core.Release
import movietorr.core.ServerFile
import movietorr.core.Torrent
import movietorr.core.Watch

sealed interface Screen {
    data object Home : Screen
    data object Settings : Screen

    /** A long post: the reader picks the line with the name. */
    data class Lines(val lines: List<String>) : Screen

    data class Choose(
        val text: String,
        val movies: List<Movie> = emptyList(),
        val loading: Boolean = false,
        val failed: Boolean = false,
        /** Opened from a film that turned out to be wrong. */
        val isOther: Boolean = false,
    ) : Screen

    data object Results : Screen
    data class Details(val release: Release) : Screen
}

enum class Order { SEEDS, SIZE, DATE }

/** How to show a search without a film. */
data class Sieve(val order: Order = Order.SEEDS, val isSeries: Boolean? = null, val days: Int? = null) {
    fun apply(releases: List<Release>, now: Long): List<Release> {
        val since = days?.let {
            SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date(now - TimeUnit.DAYS.toMillis(it.toLong())))
        }
        return releases
            .filter { isSeries == null || (it.torrent.isSeries ?: it.isSeries) == isSeries }
            .filter { since == null || it.torrent.date >= since }
            .sortedWith(
                when (order) {
                    Order.SEEDS -> compareByDescending { it.torrent.seeds }
                    Order.SIZE -> compareByDescending { it.torrent.sizeBytes ?: 0 }
                    Order.DATE -> compareByDescending { it.torrent.date }
                },
            )
    }
}

/** With no [movie] the search runs on [text] as it is, without matching or ranking. */
data class Search(
    val text: String,
    val movie: Movie?,
    val others: List<Movie> = emptyList(),
    val loading: Boolean = true,
    val releases: List<Release> = emptyList(),
    val isSilent: Boolean = false,
    val season: Int? = null,
    val filters: Filters = Filters(),
    val sieve: Sieve = Sieve(),
) {
    /** The last season that has a release, 0 for a film and for a series that is not out. */
    val lastOut: Int
        get() = movie?.takeIf { it.isSeries }?.let { Ranker.seasons(releases, it.copy(seasons = null)).maxOrNull() } ?: 0

    /** With the next season at the end while the series goes on: it can be waited for. */
    fun seasons(): List<Int> {
        val series = movie?.takeIf { it.isSeries } ?: return emptyList()
        val known = Ranker.seasons(releases, series)
        val next = lastOut + 1
        return if (lastOut > 0 && !series.isOver && next !in known) known + next else known
    }

    fun ranked(preferences: Preferences): Ranked =
        if (movie == null) {
            Ranked(sieve.apply(Ranker.unique(releases), System.currentTimeMillis()), emptyMap())
        } else {
            Ranker.rank(releases.filter { Ranker.matches(it, movie, season) }, preferences, filters)
        }
}

sealed interface SendState {
    data object Working : SendState
    data class Done(val result: AddResult, val hash: String) : SendState

    /** [isSilent]: no answer at all, so it makes sense to send later. */
    data class Failed(@param:StringRes val reason: Int, val isSilent: Boolean = false) : SendState
}

sealed interface Check {
    data object Working : Check
    data class Good(val text: String) : Check
    data class Bad(@param:StringRes val reason: Int) : Check
}

/** The files of the release that is open; null while they are on their way. */
data class Files(val key: String, val list: List<ServerFile>? = null)

data class Episodes(val hash: String, val files: List<ServerFile>)

/** An app that is missing on the phone, and where to get one. */
enum class Helper(@param:StringRes val text: Int, val page: String) {
    PLAYER(R.string.no_player, "https://f-droid.org/packages/org.videolan.vlc/"),
    TORRENTS(R.string.no_torrent_app, "https://f-droid.org/packages/org.proninyaroslav.libretorrent/"),
}

data class UiState(
    val saved: Saved = Saved(),
    val stack: List<Screen> = listOf(Screen.Home),
    val search: Search? = null,
    val sends: Map<String, SendState> = emptyMap(),
    /** The release whose files are being prepared for the player. */
    val opening: String? = null,
    val files: Files? = null,
    val episodes: Episodes? = null,
    val serverCheck: Check? = null,
    val sourceCheck: Check? = null,
    val missing: Helper? = null,
    val hasNotifications: Boolean = true,
) {
    val settings: Settings get() = saved.settings
    val screen: Screen get() = stack.last()
    val hasServer: Boolean get() = settings.torrServer.isNotBlank()

    /** The wait for what is on the screen. */
    val watch: Watch?
        get() = search?.movie?.let { movie -> saved.watches.firstOrNull { it.key == Watch.key(movie, search.season) } }

    fun isQueued(torrent: Torrent): Boolean = saved.queue.any { it.torrent.key == torrent.key }
}

sealed interface Effect {
    data class Open(val url: String, val type: String? = null, val helper: Helper? = null) : Effect
    data class Share(val text: String) : Effect
    data class Copy(val text: String) : Effect
    data class Message(@param:StringRes val text: Int) : Effect
    data object AskNotifications : Effect
    data object AskLocalNetwork : Effect
    data object OpenNotificationSettings : Effect
    data object OpenLanguage : Effect
}

interface Actions {
    fun find(text: String)
    fun pick(movie: Movie)
    fun findAsIs(text: String)
    fun wrongMovie()
    fun retry()
    fun season(number: Int)
    fun filters(filters: Filters)
    fun sieve(sieve: Sieve)
    fun await()
    fun stopWaiting()
    fun openWatch(key: String)
    fun turnOnNotifications()
    fun details(release: Release)
    fun showFiles(release: Release)
    fun send(release: Release)
    fun undo(release: Release)
    fun sendLater(release: Release)
    fun cancelQueued(key: String)
    fun sendQueued()
    fun sendAgain(recent: Recent)
    fun forget(recent: Recent)
    fun watch(release: Release)
    fun play(hash: String, file: ServerFile)
    fun closeEpisodes()
    fun openMagnet(release: Release)
    fun shareMagnet(release: Release)
    fun copyMagnet(release: Release)
    fun copyHash(release: Release)
    fun openPage(release: Release)
    fun install(helper: Helper)
    fun closeMissing()
    fun openSettings()
    fun openLanguage()
    fun change(settings: Settings)
    fun checkServer()
    fun checkSource()
    fun back()
}

package vizzletf.movietorr

import androidx.annotation.StringRes
import movietorr.core.AddResult
import movietorr.core.Filters
import movietorr.core.Movie
import movietorr.core.Preferences
import movietorr.core.Ranked
import movietorr.core.Ranker
import movietorr.core.Release
import movietorr.core.ServerFile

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
) {
    fun seasons(): List<Int> = movie?.takeIf { it.isSeries }?.let { Ranker.seasons(releases, it) }.orEmpty()

    fun ranked(preferences: Preferences): Ranked =
        if (movie == null) {
            Ranked(releases.sortedByDescending { it.torrent.seeds }, emptyMap())
        } else {
            Ranker.rank(releases.filter { Ranker.matches(it, movie, season) }, preferences, filters)
        }
}

sealed interface SendState {
    data object Working : SendState
    data class Done(val result: AddResult, val hash: String) : SendState
    data class Failed(@param:StringRes val reason: Int) : SendState
}

sealed interface Check {
    data object Working : Check
    data class Good(val text: String) : Check
    data object Bad : Check
}

data class Episodes(val hash: String, val files: List<ServerFile>)

data class UiState(
    val settings: Settings = Settings(),
    val recents: List<Recent> = emptyList(),
    val stack: List<Screen> = listOf(Screen.Home),
    val search: Search? = null,
    val sends: Map<String, SendState> = emptyMap(),
    val episodes: Episodes? = null,
    val serverCheck: Check? = null,
    val sourceCheck: Check? = null,
) {
    val screen: Screen get() = stack.last()
    val hasServer: Boolean get() = settings.torrServer.isNotBlank()
}

sealed interface Effect {
    data class Open(val url: String, val type: String? = null, @param:StringRes val noApp: Int) : Effect
    data class Share(val text: String) : Effect
    data class Copy(val text: String) : Effect
    data class Message(@param:StringRes val text: Int) : Effect
}

interface Actions {
    fun find(text: String)
    fun pick(movie: Movie)
    fun findAsIs(text: String)
    fun wrongMovie()
    fun retry()
    fun season(number: Int)
    fun filters(filters: Filters)
    fun details(release: Release)
    fun send(release: Release)
    fun undo(release: Release)
    fun forget(recent: Recent)
    fun watch(release: Release)
    fun play(hash: String, file: ServerFile)
    fun closeEpisodes()
    fun openMagnet(release: Release)
    fun shareMagnet(release: Release)
    fun copyMagnet(release: Release)
    fun copyHash(release: Release)
    fun openPage(release: Release)
    fun openSettings()
    fun change(settings: Settings)
    fun checkServer()
    fun checkSource()
    fun back()
}

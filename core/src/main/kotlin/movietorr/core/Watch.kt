package movietorr.core

import kotlinx.serialization.Serializable

/** Waits for a film, a season or the next episodes of a season until a release fits [filters]. */
@Serializable
data class Watch(
    val movie: Movie,
    val season: Int? = null,
    val filters: Filters = Filters(),
    /** The last episode that is out already, 0 when nothing suits yet. */
    val episode: Int = 0,
    val checkedAt: Long = 0,
    val isSilent: Boolean = false,
    /** The title of the release that ended the wait or brought new episodes, until the film is opened. */
    val news: String? = null,
    val isDone: Boolean = false,
) {
    val key: String get() = key(movie, season)

    /** The same wait starting from what is out now, so that only later releases are news. */
    fun startingFrom(releases: List<Release>, preferences: Preferences): Watch =
        copy(episode = fitting(releases, preferences).maxOfOrNull { it.lastEpisode } ?: 0)

    /** Nothing to wait for: a film or a whole season that fits is out already. */
    fun isOut(releases: List<Release>, preferences: Preferences): Boolean = fitting(releases, preferences).any { it.isWhole }

    fun checked(found: SearchResult, preferences: Preferences, now: Long): Watch {
        if (found.server == null) return copy(isSilent = true)
        val quiet = copy(checkedAt = now, isSilent = false)
        val newest = fitting(found.releases, preferences).maxByOrNull { it.lastEpisode } ?: return quiet
        if (episode > 0 && newest.lastEpisode <= episode) return quiet
        return quiet.copy(episode = newest.lastEpisode, news = newest.torrent.title, isDone = newest.isWhole)
    }

    private fun fitting(releases: List<Release>, preferences: Preferences) =
        Ranker.rank(releases.filter { Ranker.matches(it, movie, season) && isAbout(it) }, preferences, filters).shown

    /** Stricter than the list on the screen: what a title leaves out is not news. */
    private fun isAbout(release: Release): Boolean {
        val seasons = release.seasons
        val sameSeason = season == null || (if (seasons == null) season == 1 else seasons.first == season && seasons.last == season)
        return sameSeason && (!filters.voice || release.voices.isNotEmpty())
    }

    companion object {
        fun key(movie: Movie, season: Int?) = "${movie.id}-${season ?: 0}"
    }
}

/** 0 when a title does not number the episodes: a film or a whole season. */
val Release.lastEpisode: Int get() = episodes?.last ?: 0

/** False for a season that is still coming out. */
val Release.isWhole: Boolean get() = episodes == null || (episodesTotal != null && episodes.last >= episodesTotal)

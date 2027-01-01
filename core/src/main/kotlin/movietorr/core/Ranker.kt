package movietorr.core

import kotlinx.serialization.Serializable
import kotlin.math.abs

@Serializable
data class Preferences(
    val resolution: Int = 1080,
    val voices: Set<Voice> = setOf(Voice.DUB, Voice.MULTI),
    val preferHdr: Boolean = false,
    val maxFilmGb: Int = 30,
    val maxEpisodeGb: Int = 6,
)

@Serializable
data class Filters(
    val size: Boolean = true,
    val voice: Boolean = true,
    val hdrOnly: Boolean = false,
    /** Hides everything below the preferred resolution. */
    val resolution: Boolean = false,
)

enum class HiddenReason { CAM, NO_SEEDS, VOICE, SIZE, NOT_HDR, RESOLUTION }

data class Ranked(val shown: List<Release>, val hidden: Map<HiddenReason, List<Release>>) {
    val best: Release? get() = shown.firstOrNull()
    val hiddenCount: Int get() = hidden.values.sumOf { it.size }
}

object Ranker {
    private val ladder = listOf(480, 720, 1080, 2160)

    fun matches(release: Release, movie: Movie, season: Int? = null): Boolean {
        if (!release.isVideo || release.isSeries != movie.isSeries) return false
        val wanted = movie.allNames.map(::nameKey).toSet()
        if (release.names.none { nameKey(it) in wanted }) return false
        val years = release.years
        val year = movie.year
        if (years != null && year != null) {
            val fits = if (movie.isSeries) years.last >= year - 1 && years.first <= latestYear(release, movie, year) else years.first == years.last && years.first in year - 1..year + 1
            if (!fits) return false
        }
        return season == null || release.seasons?.contains(season) ?: fitsUnnamedSeason(release, movie, season)
    }

    // a remake shares the name and comes much later, and so may the last season of a show that returned
    private fun latestYear(release: Release, movie: Movie, first: Int): Int {
        val seasons = movie.seasons ?: return Int.MAX_VALUE
        val isLast = seasons > 1 && (release.seasons?.last ?: 0) >= seasons
        return first + 2 * seasons + if (isLast) 22 else 3
    }

    /** A title without a season number is a pack of several years, the only season or the first one. */
    private fun fitsUnnamedSeason(release: Release, movie: Movie, season: Int): Boolean {
        val years = release.years
        val isPack = years != null && years.first != years.last
        val isFirst = season == 1 && (years == null || movie.year == null || years.first <= movie.year + 1)
        return isPack || isFirst || (movie.seasons == 1 && season == 1)
    }

    fun seasons(releases: List<Release>, movie: Movie): List<Int> {
        val found = releases.filter { matches(it, movie) }.flatMap { it.seasons ?: IntRange.EMPTY }
        return (found + (1..(movie.seasons ?: 0))).distinct().sorted()
    }

    fun rank(releases: List<Release>, prefs: Preferences, filters: Filters = Filters()): Ranked {
        val (hidden, shown) = unique(releases).partition { hiddenReason(it, prefs, filters) != null }
        return Ranked(
            shown = shown.sortedWith(order(prefs)),
            hidden = hidden.sortedWith(order(prefs)).groupBy { hiddenReason(it, prefs, filters)!! },
        )
    }

    private fun hiddenReason(release: Release, prefs: Preferences, filters: Filters): HiddenReason? {
        val limit = (if (release.isSeries) prefs.maxEpisodeGb else prefs.maxFilmGb) * GB
        val size = release.unitSize
        return when {
            release.source == Source.CAM -> HiddenReason.CAM
            release.torrent.seeds == 0 -> HiddenReason.NO_SEEDS
            filters.voice && release.voices.isNotEmpty() && release.voices.none { it in prefs.voices } -> HiddenReason.VOICE
            filters.size && size != null && size > limit -> HiddenReason.SIZE
            filters.hdrOnly && !release.hdr -> HiddenReason.NOT_HDR
            filters.resolution && rung(release.resolution) < rung(prefs.resolution) -> HiddenReason.RESOLUTION
            else -> null
        }
    }

    private fun order(prefs: Preferences): Comparator<Release> =
        compareBy<Release> { abs(rung(it.resolution) - rung(prefs.resolution)) }
            .thenByDescending { rung(it.resolution) }
            .thenByDescending { if (it.isWhole) Int.MAX_VALUE else it.episodeCount ?: 0 }
            .thenByDescending { prefs.preferHdr && it.hdr }
            // some trackers do not name the voicing, so a release that does goes first
            .thenByDescending { it.voices.any(prefs.voices::contains) }
            .thenByDescending { it.torrent.seeds }

    private fun rung(resolution: Int?) = ladder.indexOfLast { it <= (resolution ?: 0) }.coerceAtLeast(0)

    /** One release for each torrent: servers list it once for every tracker. */
    fun unique(releases: List<Release>): List<Release> =
        releases.groupBy { it.torrent.key }
            .map { (_, same) -> same.maxBy { it.torrent.seeds } }
}

const val GB = 1024L * 1024 * 1024

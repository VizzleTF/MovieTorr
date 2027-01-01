package movietorr.core

import kotlinx.serialization.Serializable

@Serializable
data class Movie(
    val id: String,
    val name: String,
    val original: String? = null,
    val year: Int? = null,
    val isSeries: Boolean = false,
    val seasons: Int? = null,
    val minutes: Int? = null,
    val otherNames: Set<String> = emptySet(),
    /** The trackers list films by this name, whatever the language of the phone. */
    val russian: String? = null,
    val kinopoisk: String? = null,
    /** A series that got its last episode. */
    val isOver: Boolean = false,
) {
    val poster: String? get() = kinopoisk?.let { "https://st.kp.yandex.net/images/film_iphone/iphone360_$it.jpg" }


    val allNames: Set<String> get() = otherNames + listOfNotNull(name, original)

    fun answers(query: NameQuery): Boolean =
        allNames.any { nameKey(it) == nameKey(query.name) } &&
            (query.year == null || year == null || year in query.year - 1..query.year + 1)
}

@Serializable
data class Torrent(
    /** The same release is often posted on several trackers. */
    val trackers: List<String>,
    val title: String,
    /** A magnet or the address of a .torrent file. */
    val link: String,
    val sizeBytes: Long?,
    val seeds: Int,
    val hash: String? = null,
    /** The page on the tracker. */
    val url: String = "",
    val date: String = "",
    val isSeries: Boolean? = null,
) {
    val key: String get() = hash ?: link
    val magnet: String? get() = link.takeIf { it.startsWith("magnet:") }
}

enum class Voice { DUB, MULTI, AUTHOR, ORIGINAL }

enum class Source(val label: String) {
    CAM("CAM"),
    REMUX("BDRemux"),
    BDRIP("BDRip"),
    WEB_DL("WEB-DL"),
    WEB_RIP("WEBRip"),
    HDTV("HDTV"),
    DVD("DVD"),
}

data class Release(
    val torrent: Torrent,
    val names: List<String>,
    val years: IntRange?,
    val source: Source?,
    val resolution: Int?,
    val hdr: Boolean,
    val voices: Set<Voice>,
    val studios: List<String>,
    val seasons: IntRange?,
    val episodes: IntRange?,
    val episodesTotal: Int?,
) {
    val isVideo: Boolean get() = source != null || resolution != null
    val isSeries: Boolean get() = seasons != null || episodes != null
    val episodeCount: Int? get() = episodes?.count()

    /** Size of one episode, or of the whole film. Null when a pack does not say how many episodes it has. */
    val unitSize: Long?
        get() = if (isSeries) episodeCount?.let { count -> torrent.sizeBytes?.div(count) } else torrent.sizeBytes
}

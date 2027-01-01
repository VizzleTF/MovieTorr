package movietorr.core

import java.io.IOException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** [server] is the one that answered, null when none did. */
data class SearchResult(val releases: List<Release>, val server: String?)

/**
 * Searches catalogues with the Jackett API: public JacRed servers, Lampac, Jackett.
 * [ownServer] replaces the public ones and may carry a key: https://host?apikey=key
 */
class JacRed(private val http: Http, ownServer: String = "") {
    private val servers = if (ownServer.isBlank()) PUBLIC else listOf(ownServer.trim())

    suspend fun search(movie: Movie): SearchResult = search(
        "title" to (movie.russian ?: movie.name),
        "title_original" to (movie.original ?: movie.name),
        "year" to movie.year?.toString().orEmpty(),
        "is_serial" to if (movie.isSeries) "2" else "1",
        query = movie.russian ?: movie.name,
    )

    suspend fun search(text: String): SearchResult = search(query = text)

    private suspend fun search(vararg fields: Pair<String, String>, query: String): SearchResult {
        var answered: String? = null
        for (server in servers) {
            val found = ask(server, fields.toMap() + ("Query" to query)) ?: continue
            if (found.isNotEmpty()) return SearchResult(found.distinctBy { it.key }.map(TitleParser::parse), name(server))
            answered = answered ?: name(server)
        }
        return SearchResult(emptyList(), answered)
    }

    private suspend fun ask(server: String, fields: Map<String, String>): List<Torrent>? = try {
        val (base, key) = server.split("?", limit = 2).let { it[0].trimEnd('/') to it.getOrNull(1) }
        val query = fields.filterValues { it.isNotEmpty() }.map { (name, value) -> "$name=${encode(value)}" }
        val url = "$base/api/v2.0/indexers/all/results?" + (listOfNotNull(key) + query).joinToString("&")
        withTimeoutOrNull(TIMEOUT) { http.get(url) }
            ?.let { (Json.parseToJsonElement(it) as? JsonObject)?.get("Results") as? JsonArray }
            ?.mapNotNull(::torrent)
    } catch (_: IOException) {
        null
    } catch (_: SerializationException) {
        null
    }

    private fun torrent(element: JsonElement): Torrent? {
        val item = element as? JsonObject ?: return null
        fun field(name: String) = item.text(name)?.ifBlank { null }
        val magnet = field("MagnetUri")?.takeIf { it.startsWith("magnet:") }
        return Torrent(
            trackers = field("Tracker").orEmpty().split(",").map { trackerName(it.trim()) },
            title = field("Title") ?: return null,
            link = magnet ?: field("Link")?.takeIf(::isWeb) ?: return null,
            hash = magnet?.let { hashPattern.find(it)?.groupValues?.get(1)?.lowercase() },
            url = field("Details")?.takeIf(::isWeb).orEmpty(),
            sizeBytes = field("Size")?.toDoubleOrNull()?.toLong()?.takeIf { it > 0 },
            seeds = field("Seeders")?.toIntOrNull() ?: 0,
            date = field("PublishDate").orEmpty().take(10),
            isSeries = (item["Category"] as? JsonArray)?.firstOrNull()?.let { (it as? JsonPrimitive)?.contentOrNull }
                ?.let { it.startsWith("5") },
        )
    }

    private fun isWeb(url: String) = url.startsWith("https://") || url.startsWith("http://")

    private fun name(server: String) = server.substringAfter("://").substringBefore("?").substringBefore("/")

    companion object {
        /** In the order of their answers on 2027-01-01. The first one that finds something wins. */
        val PUBLIC = listOf("https://jac.red", "https://jacred.su", "https://jac.black")
        private const val TIMEOUT = 10_000L
        private val hashPattern = Regex("btih:([0-9a-zA-Z]+)")
        private val trackerNames = mapOf(
            "rutracker" to "RuTracker", "kinozal" to "Kinozal", "rutor" to "RuTor", "nnmclub" to "NNM-Club",
            "lostfilm" to "LostFilm", "toloka" to "Toloka", "megapeer" to "Megapeer", "bitru" to "Bitru",
            "torrentby" to "Torrent.by", "korsars" to "Korsars", "selezen" to "Selezen", "ultradox" to "Ultradox",
        )

        private fun trackerName(id: String) = trackerNames[id] ?: id
    }
}

internal fun JsonObject.text(key: String): String? = (get(key) as? JsonPrimitive)?.contentOrNull

package movietorr.core

import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlin.math.abs
import kotlin.math.roundToInt

/** Finds films and series in Wikidata. It needs no key. */
class Wikidata(private val http: Http, private val russian: Boolean) {

    suspend fun byLink(link: KnownLink): Movie? = find("haswbstatement:${link.property}=${link.id}", 1).firstOrNull()

    suspend fun byName(query: NameQuery): List<Movie> {
        val words = normalize(query.name).ifEmpty { return emptyList() }
        val wanted = nameKey(query.name)
        return find("$words $kinds", 20).sortedWith(
            compareByDescending<Movie> { movie -> movie.allNames.any { nameKey(it) == wanted } }
                .thenBy { movie -> query.year?.let { year -> abs((movie.year ?: 0) - year).coerceAtMost(3) } ?: 0 },
        )
    }

    private suspend fun find(search: String, limit: Int): List<Movie> = reading {
        val found = call("action=query&list=search&srlimit=$limit&srprop=&srsearch=${encode(search)}")
        val ids = (found["query"]?.jsonObject?.get("search") as? JsonArray).orEmpty()
            .mapNotNull { it.jsonObject.text("title") }
        if (ids.isEmpty()) return@reading emptyList()
        val languages = encode("ru|en|mul")
        val entities = call(
            "action=wbgetentities&props=${encode("labels|aliases|claims")}&languages=$languages&ids=${encode(ids.joinToString("|"))}",
        )["entities"]?.jsonObject ?: return@reading emptyList()
        ids.mapNotNull { id -> (entities[id] as? JsonObject)?.let { movie(id, it) } }
    }

    /** A busy Wikidata says so in a good answer that looks like "nothing found"; it is asked once more. */
    private suspend fun call(query: String): JsonObject {
        val answer = ask(query)
        if ("error" !in answer) return answer
        delay(1_000)
        return ask(query).also { if ("error" in it) throw IOException("Wikidata: ${it["error"]}") }
    }

    private suspend fun ask(query: String): JsonObject =
        Json.parseToJsonElement(http.get("https://www.wikidata.org/w/api.php?format=json&$query")).jsonObject

    private fun movie(id: String, entity: JsonObject): Movie? {
        val labels = entity["labels"] as? JsonObject
        fun label(language: String) = (labels?.get(language) as? JsonObject)?.text("value")
        val claims = entity["claims"] as? JsonObject ?: return null
        val order = if (russian) listOf("ru", "mul", "en") else listOf("en", "mul", "ru")
        val name = order.firstNotNullOfOrNull(::label) ?: return null
        val originalTitle = claims.values("P1476").firstNotNullOfOrNull { (it as? JsonObject)?.text("text") }
        val aliases = (entity["aliases"] as? JsonObject)?.values.orEmpty()
            .flatMap { (it as? JsonArray).orEmpty() }
            .mapNotNull { (it as? JsonObject)?.text("value") }
        val isSeries = claims.ids("P31").any { it in seriesKinds }
        val years = (if (isSeries) claims.years("P580") else emptyList()).ifEmpty { claims.years("P577") }
        return Movie(
            id = id,
            name = name,
            original = (label("en") ?: label("mul") ?: originalTitle).takeIf { it != name } ?: originalTitle?.takeIf { it != name },
            russian = label("ru")?.replace(nameNote, ""),
            year = years.minOrNull(),
            isSeries = isSeries,
            seasons = claims.amounts("P2437").maxOrNull()?.roundToInt(),
            minutes = if (isSeries) null else claims.minutes("P2047"),
            kinopoisk = claims.values("P2603").firstNotNullOfOrNull { (it as? JsonPrimitive)?.contentOrNull },
            isOver = claims.values("P582").isNotEmpty() || MINISERIES in claims.ids("P31"),
            otherNames = (aliases + listOfNotNull(label("ru"), label("en"), label("mul"), originalTitle)).toSet(),
        )
    }

    // a postponed premiere stays in the list as deprecated
    private fun JsonObject.values(property: String) = (get(property) as? JsonArray).orEmpty()
        .map { it.jsonObject }
        .filter { it.text("rank") != "deprecated" }
        .mapNotNull { ((it["mainsnak"] as? JsonObject)?.get("datavalue") as? JsonObject)?.get("value") }

    private fun JsonObject.ids(property: String) = values(property).mapNotNull { (it as? JsonObject)?.text("id") }

    private fun JsonObject.years(property: String) = values(property).mapNotNull {
        (it as? JsonObject)?.text("time")?.drop(1)?.take(4)?.toIntOrNull()
    }

    private fun JsonObject.amounts(property: String) =
        values(property).mapNotNull { (it as? JsonObject)?.text("amount")?.toDoubleOrNull() }

    private fun JsonObject.minutes(property: String) = values(property).firstNotNullOfOrNull { element ->
        val value = element as? JsonObject
        val amount = value?.text("amount")?.toDoubleOrNull()
        val inMinute = when (value?.text("unit")?.substringAfterLast('/')) {
            "Q11574" -> 60.0 // second
            "Q7727" -> 1.0 // minute
            "Q25235" -> 1 / 60.0 // hour
            else -> null
        }
        if (amount == null || inMinute == null) null else (amount / inMinute).roundToInt()
    }

    private companion object {
        const val MINISERIES = "Q1259759"
        val filmKinds = listOf(
            "Q11424", "Q24869", "Q202866", "Q29168811", "Q20650540", "Q229390", "Q506240", "Q93204", "Q24862", "Q17517379",
        )
        val seriesKinds = listOf("Q5398426", MINISERIES, "Q581714", "Q63952888", "Q526877", "Q117467246")
        val kinds = (filmKinds + seriesKinds).joinToString("|", "haswbstatement:") { "P31=$it" }
    }
}

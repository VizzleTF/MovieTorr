package movietorr.core

import java.io.IOException
import kotlin.io.encoding.Base64
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

data class ServerFile(val id: Int, val path: String, val length: Long) {
    val name: String get() = path.substringAfterLast('/')
}

enum class AddResult {
    SAVED,

    /** The server has the torrent in memory but is still looking for peers, so it is not in its saved list yet. */
    WAITING_FOR_PEERS,
    ALREADY_THERE,
}

data class Added(val result: AddResult, val hash: String)

/** [address] may carry a login: http://user:password@host:8090 */
class TorrServer(private val http: Http, address: String) {
    private val login = Regex("""^(https?://)([^/@]+)@""").find(address)?.groupValues?.get(2)
    private val baseUrl = address.replace(Regex("""^(https?://)[^/@]+@"""), "$1").trimEnd('/')
    private val headers = login
        ?.let { mapOf("Authorization" to "Basic " + Base64.encode(it.toByteArray())) }
        .orEmpty()

    /** The version answers without a login, so the list is asked as well. */
    suspend fun version(): String = http.get("$baseUrl/echo", headers).also { hashes() }

    suspend fun add(torrent: Torrent, poster: String? = null): Added {
        val listed = hashes()
        if (torrent.hash in listed) return Added(AddResult.ALREADY_THERE, torrent.hash!!)
        val answer = action("add", "link" to torrent.link, "title" to torrent.title, "poster" to poster.orEmpty(), save = true) as? JsonObject
        val hash = answer?.text("hash") ?: torrent.hash ?: throw IOException("TorrServer gave no hash")
        if (hash in listed) return Added(AddResult.ALREADY_THERE, hash)
        repeat(POLLS) {
            if (status(hash) >= STAT_WORKING) return Added(AddResult.SAVED, hash)
            delay(1_000)
        }
        return Added(AddResult.WAITING_FOR_PEERS, hash)
    }

    suspend fun remove(hash: String) {
        action("rem", "hash" to hash)
    }

    suspend fun videos(hash: String): List<ServerFile> =
        allFiles(hash).filter { it.path.substringAfterLast('.').lowercase() in videoTypes }

    private suspend fun hashes() = (action("list") as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.text("hash") }

    /** A torrent that nobody watched lately is loaded first, and its files come later. */
    private suspend fun allFiles(hash: String): List<ServerFile> {
        repeat(POLLS) {
            val found = filesNow(hash)
            if (found.isNotEmpty()) return found
            delay(1_000)
        }
        return emptyList()
    }

    private suspend fun filesNow(hash: String): List<ServerFile> =
        ((action("get", "hash" to hash) as? JsonObject)?.get("file_stats") as? JsonArray).orEmpty()
            .mapNotNull { element ->
                val file = element as? JsonObject ?: return@mapNotNull null
                ServerFile(
                    id = file.text("id")?.toIntOrNull() ?: return@mapNotNull null,
                    path = file.text("path").orEmpty(),
                    length = file.text("length")?.toLongOrNull() ?: 0,
                )
            }

    fun streamUrl(hash: String, file: ServerFile): String =
        "${baseUrlWithLogin()}/stream/${encode(file.name)}?link=$hash&index=${file.id}&play"

    /** Everything in the torrent. What was not in the server's list before does not stay there. */
    suspend fun files(torrent: Torrent): List<ServerFile> {
        val listed = hashes()
        val hash = (action("add", "link" to torrent.link, "title" to torrent.title) as? JsonObject)?.text("hash")
            ?: throw IOException("TorrServer gave no hash")
        val found = allFiles(hash)
        if (hash !in listed) action("drop", "hash" to hash)
        return found
    }

    private fun baseUrlWithLogin() =
        if (login == null) baseUrl else baseUrl.replaceFirst("://", "://$login@")

    private suspend fun status(hash: String): Int =
        (action("get", "hash" to hash) as? JsonObject)?.text("stat")?.toIntOrNull() ?: 0

    private suspend fun action(name: String, vararg fields: Pair<String, String>, save: Boolean = false) =
        http.post(
            "$baseUrl/torrents",
            buildJsonObject {
                put("action", JsonPrimitive(name))
                fields.forEach { (key, value) -> put(key, JsonPrimitive(value)) }
                if (save) put("save_to_db", JsonPrimitive(true))
            }.toString(),
            headers,
        ).let { if (it.isBlank()) null else reading { Json.parseToJsonElement(it) } }

    private companion object {
        const val STAT_WORKING = 3
        const val POLLS = 20
        val videoTypes = setOf("mkv", "mp4", "avi", "m4v", "mov", "ts", "m2ts", "webm", "mpg", "mpeg", "wmv")
    }
}

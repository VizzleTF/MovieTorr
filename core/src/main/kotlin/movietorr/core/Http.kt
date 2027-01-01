package movietorr.core

import java.io.IOException
import java.net.URLEncoder

class HttpException(val code: Int) : IOException("HTTP $code")

/** Both calls throw IOException when there is no answer, HttpException when the status is not 2xx. */
interface Http {
    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): String

    /** A page somebody shared. Addresses in the home network are refused. */
    suspend fun page(url: String): String = get(url)
    suspend fun post(url: String, json: String, headers: Map<String, String> = emptyMap()): String
}

/** An answer of an unexpected shape is as good as no answer. */
internal inline fun <T> reading(block: () -> T): T = try {
    block()
} catch (e: IllegalArgumentException) {
    throw IOException("Unexpected answer", e)
}

internal fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

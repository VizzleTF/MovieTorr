package vizzletf.movietorr

import android.util.Log
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import movietorr.core.Http
import movietorr.core.HttpException
import okhttp3.Headers.Companion.toHeaders
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttp
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class Net : Http {
    private val client = OkHttpClient.Builder()
        // a home TorrServer is out of reach on other networks
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    override suspend fun get(url: String, headers: Map<String, String>): String =
        call(request(url, headers))

    override suspend fun post(url: String, json: String, headers: Map<String, String>): String =
        call(request(url, headers).post(json.toRequestBody("application/json".toMediaType())))

    private fun request(url: String, headers: Map<String, String>) = try {
        Request.Builder().url(url).headers(headers.toHeaders())
            .header("User-Agent", if (url.startsWith(WIKIDATA)) "$NAME ($CONTACT) okhttp/${OkHttp.VERSION}" else NAME)
    } catch (e: IllegalArgumentException) {
        throw IOException("Bad address", e)
    }

    private suspend fun call(request: Request.Builder): String = runInterruptible(Dispatchers.IO) {
        val built = request.build()
        try {
            client.newCall(built).execute().use { response ->
                if (!response.isSuccessful) throw HttpException(response.code)
                // a shared link can point at a file of any size
                response.peekBody(MAX_BODY).string()
            }
        } catch (e: IOException) {
            Log.w("MovieTorr", "${built.url.host}: $e")
            throw e
        }
    }

    private companion object {
        const val MAX_BODY = 4L * 1024 * 1024
        const val NAME = "MovieTorr/${BuildConfig.VERSION_NAME}"

        // Wikimedia turns away clients that give no contact
        const val WIKIDATA = "https://www.wikidata.org/"
        const val CONTACT = "https://github.com/VizzleTF/MovieTorr"
    }
}

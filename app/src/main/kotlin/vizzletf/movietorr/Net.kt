package vizzletf.movietorr

import android.util.Log
import java.io.IOException
import java.net.Proxy
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import movietorr.core.Http
import movietorr.core.HttpException
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Headers.Companion.toHeaders
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttp
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

class Net : Http {
    private val client = OkHttpClient.Builder()
        // a home TorrServer is out of reach on other networks
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    /** Opens links from other people and apps, so it must not reach devices at home, even through a redirect. */
    private val publicOnly = client.newBuilder().proxy(Proxy.NO_PROXY).addNetworkInterceptor { chain ->
        val address = chain.connection()!!.route().socketAddress.address
        // fc00::/7 is the private range of IPv6
        val isHome = address.isSiteLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress ||
            address.isAnyLocalAddress || (address.address.size == 16 && address.address[0].toInt() and 0xfe == 0xfc)
        if (isHome) throw IOException("A link into the home network")
        chain.proceed(chain.request())
    }.build()

    override suspend fun get(url: String, headers: Map<String, String>): String =
        call(client, request(url, headers))

    override suspend fun page(url: String): String = call(publicOnly, request(url, emptyMap()))

    override suspend fun post(url: String, json: String, headers: Map<String, String>): String =
        call(client, request(url, headers).post(json.toRequestBody("application/json".toMediaType())))

    private fun request(url: String, headers: Map<String, String>) = try {
        Request.Builder().url(url).headers(headers.toHeaders())
            .header("User-Agent", if (url.startsWith(WIKIDATA)) "$NAME ($CONTACT) okhttp/${OkHttp.VERSION}" else NAME)
    } catch (e: IllegalArgumentException) {
        throw IOException("Bad address", e)
    }

    private suspend fun call(client: OkHttpClient, request: Request.Builder): String =
        suspendCancellableCoroutine { waiting ->
            val call = client.newCall(request.build())
            waiting.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : Callback {
                    override fun onResponse(call: Call, response: Response) {
                        try {
                            waiting.resume(text(response))
                        } catch (e: IOException) {
                            onFailure(call, e)
                        }
                    }

                    override fun onFailure(call: Call, e: IOException) {
                        if (!call.isCanceled()) Log.w("MovieTorr", "${call.request().url.host}: $e")
                        waiting.resumeWithException(e)
                    }
                },
            )
        }

    private fun text(response: Response): String = response.use {
        if (!it.isSuccessful) throw HttpException(it.code)
        // a shared link can point at a file of any size
        it.peekBody(MAX_BODY).string()
    }

    private companion object {
        const val MAX_BODY = 8L * 1024 * 1024
        const val NAME = "MovieTorr/${BuildConfig.VERSION_NAME}"

        // Wikimedia turns away clients that give no contact
        const val WIKIDATA = "https://www.wikidata.org/"
        const val CONTACT = "https://github.com/VizzleTF/MovieTorr"
    }
}

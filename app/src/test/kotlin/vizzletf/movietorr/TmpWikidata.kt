package vizzletf.movietorr

import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import org.junit.Test

class TmpWikidata {
    @Test
    fun probe() {
        val url = "https://www.wikidata.org/w/api.php?format=json&action=query&list=search&srlimit=1&srprop=&srsearch=haswbstatement%3AP345%3Dtt15239678"
        val both = OkHttpClient()
        val one = OkHttpClient.Builder().protocols(listOf(Protocol.HTTP_1_1)).build()
        for ((name, client) in listOf("h2" to both, "h1" to one)) {
            for (ua in listOf("MovieTorr/2.0.0-dev.1", "MovieTorr/${BuildConfig.VERSION_NAME}", "MovieTorr/2.0 (Android app)", "okhttp/5.5.1")) {
                client.newCall(Request.Builder().url(url).header("User-Agent", ua).build()).execute().use {
                    println("PROBE $name [$ua] ${it.code} ${it.headers["server"]} ${it.body.string().replace("\n", " ").take(300)}")
                }
            }
        }
    }
}

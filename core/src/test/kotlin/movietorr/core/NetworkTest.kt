package movietorr.core

import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeHttp(private val answer: (url: String, body: String?) -> String) : Http {
    val calls = mutableListOf<Triple<String, String?, Map<String, String>>>()
    override suspend fun get(url: String, headers: Map<String, String>) = call(url, null, headers)
    override suspend fun post(url: String, json: String, headers: Map<String, String>) = call(url, json, headers)
    private fun call(url: String, body: String?, headers: Map<String, String>): String {
        calls += Triple(url, body, headers)
        return answer(url, body)
    }
}

class NetworkTest {
    private val hash = "A".repeat(40)
    private val dune = Movie("Q1", "Дюна", "Dune", 2021)
    private val answer = """{"Results":[{"Tracker":"rutracker, kinozal","Title":"Дюна / Dune (2021) BDRip 1080p | D",
        "Size":9663676416,"PublishDate":"2025-03-30T00:00:00","Seeders":221,"Details":"https://rutracker.org/1",
        "MagnetUri":"magnet:?xt=urn:btih:$hash&dn=x"},{"Title":"no link"}]}"""

    @Test
    fun jacRedGoesToTheNextServer() = runTest {
        val http = FakeHttp { url, _ ->
            when {
                "jac.red" in url -> throw IOException("closed")
                "jacred.su" in url -> """{"Results":[]}"""
                else -> answer
            }
        }
        val result = JacRed(http).search(dune)
        assertEquals("jac.black", result.server)
        val torrent = result.releases.single().torrent
        assertEquals(listOf("RuTracker", "Kinozal"), torrent.trackers)
        assertEquals(hash.lowercase(), torrent.hash)
        assertEquals(9 * GB, torrent.sizeBytes)
        assertEquals(221, torrent.seeds)
        assertEquals("2025-03-30", torrent.date)
        assertTrue(http.calls.all { "title_original=Dune&year=2021&is_serial=1" in it.first })
    }

    @Test
    fun jacRedTellsSilenceFromNothingFound() = runTest {
        assertEquals("jac.red", JacRed(FakeHttp { _, _ -> """{"Results":[]}""" }).search("x").server)
        assertNull(JacRed(FakeHttp { _, _ -> "<html>" }).search("x").server)
    }

    @Test
    fun jacRedGetsTheRussianNameOnAnEnglishPhone() = runTest {
        val http = FakeHttp { _, _ -> answer }
        JacRed(http).search(Movie("Q1", "Dune", "Dune", russian = "Дюна", year = 2021))
        assertTrue("title=${encode("Дюна")}&title_original=Dune" in http.calls.single().first)
    }

    @Test
    fun jacRedDropsRepeatedReleases() = runTest {
        val item = """{"Title":"Dune (2021) BDRip","MagnetUri":"magnet:?xt=urn:btih:$hash"}"""
        assertEquals(1, JacRed(FakeHttp { _, _ -> """{"Results":[$item,$item]}""" }).search("x").releases.size)
    }

    @Test
    fun ownServerWithKey() = runTest {
        val http = FakeHttp { _, _ -> answer }
        assertEquals("box:9117", JacRed(http, "http://box:9117/?apikey=k").search("Дюна").server)
        assertTrue(http.calls.single().first.startsWith("http://box:9117/api/v2.0/indexers/all/results?apikey=k&Query="))
    }

    @Test
    fun torrServerAddsWithLoginAndWaitsForPeers() = runTest {
        var polls = 0
        val http = FakeHttp { _, body ->
            when {
                "\"list\"" in body!! -> "[]"
                "\"get\"" in body -> """{"stat":${if (++polls < 3) 2 else 3}}"""
                else -> "{}"
            }
        }
        val server = TorrServer(http, "http://me:secret@box:8090/")
        assertEquals(Added(AddResult.SAVED, "abc"), server.add(Torrent(listOf("RuTor"), "Дюна", "magnet:x", null, 1, "abc")))
        assertTrue(http.calls.all { (url, _, headers) -> url == "http://box:8090/torrents" && headers["Authorization"] == "Basic bWU6c2VjcmV0" })
        assertTrue(http.calls.any { "\"save_to_db\":true" in it.second!! })
    }

    @Test
    fun torrServerNamesTheHashOfATorrentFile() = runTest {
        val http = FakeHttp { _, body ->
            when {
                "\"list\"" in body!! -> """[{"hash":"abc"}]"""
                else -> """{"hash":"abc","stat":3}"""
            }
        }
        val added = TorrServer(http, "http://box").add(Torrent(listOf("RuTor"), "Дюна", "http://jackett/dl/1", null, 1))
        assertEquals(Added(AddResult.ALREADY_THERE, "abc"), added)
    }

    @Test
    fun busyWikidataIsAskedOnceMore() = runTest {
        var calls = 0
        val busy = """{"error":{"code":"cirrussearch-too-busy-error"}}"""
        val http = FakeHttp { _, _ -> if (++calls == 1) busy else """{"query":{"search":[]}}""" }
        assertEquals(emptyList<Movie>(), Wikidata(http, russian = true).byName(NameQuery("Sintel", null)))
        assertEquals(2, calls)
        assertTrue(runCatching { Wikidata(FakeHttp { _, _ -> busy }, russian = true).byName(NameQuery("Sintel", null)) }.exceptionOrNull() is IOException)
    }

    @Test
    fun wikidataPutsTheExactNameAndYearFirst() = runTest {
        fun film(name: String, year: Int) = """{"labels":{"ru":{"value":"$name"},"en":{"value":"Dune"}},"claims":{
            "P31":[{"mainsnak":{"datavalue":{"value":{"id":"Q11424"}}}}],
            "P577":[{"rank":"deprecated","mainsnak":{"datavalue":{"value":{"time":"+1970-01-01T00:00:00Z"}}}},
                {"rank":"normal","mainsnak":{"datavalue":{"value":{"time":"+$year-09-15T00:00:00Z"}}}}]}}"""
        val http = FakeHttp { url, _ ->
            if ("list=search" in url) {
                """{"query":{"search":[{"title":"Q1"},{"title":"Q2"},{"title":"Q3"}]}}"""
            } else {
                """{"entities":{"Q1":${film("Дюна: Часть вторая", 2024).replace("\"Dune\"", "\"Dune: Part Two\"")},
                    "Q2":${film("Дюна", 1984)},"Q3":${film("Дюна", 2021)}}}"""
            }
        }
        val found = Wikidata(http, russian = true).byName(NameQuery("Дюна", 2021))
        assertEquals(listOf("Q3", "Q2", "Q1"), found.map { it.id })
        assertEquals("Dune", found.first().original)
        assertEquals(2021, found.first().year)
    }

    @Test
    fun wikidataLengthHasAUnit() = runTest {
        suspend fun minutes(amount: String, unit: String) = Wikidata(
            FakeHttp { url, _ ->
                if ("list=search" in url) {
                    """{"query":{"search":[{"title":"Q1"}]}}"""
                } else {
                    """{"entities":{"Q1":{"labels":{"en":{"value":"Sintel"}},"claims":{"P2047":[{"mainsnak":{"datavalue":
                        {"value":{"amount":"$amount","unit":"http://www.wikidata.org/entity/$unit"}}}}]}}}}"""
                }
            },
            russian = false,
        ).byLink(KnownLink("P345", "tt1"))!!.minutes
        assertEquals(15, minutes("+888", "Q11574"))
        assertEquals(166, minutes("+166", "Q7727"))
        assertEquals(90, minutes("+1.5", "Q25235"))
    }

    @Test
    fun torrServerLoadsAnOldTorrentBeforeItsFiles() = runTest {
        var asked = 0
        val http = FakeHttp { _, _ ->
            if (++asked < 3) """{"stat":5}""" else """{"file_stats":[{"id":1,"path":"Sintel/Sintel.mkv","length":5},{"id":2,"path":"Sintel/a.srt"}]}"""
        }
        assertEquals(listOf("Sintel.mkv"), TorrServer(http, "http://box").videos("abc").map { it.name })
    }

    @Test
    fun filesOfANewTorrentDoNotStayOnTheServer() = runTest {
        val http = FakeHttp { _, body ->
            if ("\"list\"" in body!!) "[]" else """{"hash":"abc","file_stats":[{"id":1,"path":"a.mkv"}]}"""
        }
        assertEquals(1, TorrServer(http, "http://box").files(Torrent(listOf("RuTor"), "Sintel", "magnet:x", null, 1, "abc")).size)
        assertTrue(http.calls.none { "save_to_db" in it.second!! })
        assertTrue("\"drop\"" in http.calls.last().second!!)
    }

    @Test
    fun strangeAnswerIsAFailureToAnswer() = runTest {
        val server = TorrServer(FakeHttp { _, _ -> "<html>Sign in</html>" }, "http://box")
        assertTrue(runCatching { server.videos("abc") }.exceptionOrNull() is IOException)
        assertTrue(runCatching { server.version() }.exceptionOrNull() is IOException)
    }

    @Test
    fun jacRedOpensOnlyWebAddresses() = runTest {
        val http = FakeHttp { _, _ -> """{"Results":[{"Title":"a","Link":"file:///sdcard/x"},{"Title":"b","MagnetUri":"magnet:?x","Details":"file:///x"}]}""" }
        assertEquals(listOf("b" to ""), JacRed(http).search("x").releases.map { it.torrent.title to it.torrent.url })
    }

    @Test
    fun finderTriesTheWholeNameFirst() = runTest {
        val http = FakeHttp { url, _ ->
            when {
                "list=search" in url -> """{"query":{"search":[{"title":"Q1"}]}}"""
                else -> """{"entities":{"Q1":{"labels":{"en":{"value":"Blade Runner 2049"}},"claims":{
                    "P2603":[{"mainsnak":{"datavalue":{"value":"589290"}}}],
                    "P577":[{"mainsnak":{"datavalue":{"value":{"time":"+2017-10-05T00:00:00Z"}}}}]}}}}"""
            }
        }
        val film = Finder(http, russian = false).find("Blade Runner 2049") as Found.Film
        assertEquals(2017, film.movie.year)
        assertEquals("https://st.kp.yandex.net/images/film_iphone/iphone360_589290.jpg", film.movie.poster)
    }
}

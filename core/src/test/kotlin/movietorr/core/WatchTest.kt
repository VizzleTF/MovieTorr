package movietorr.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchTest {
    private val dune = Movie("Q1", "Дюна: Часть третья", "Dune: Part Three", 2026)
    private val severance = Movie("Q2", "Разделение", "Severance", 2022, isSeries = true, seasons = 2)
    private val preferences = Preferences()

    private fun found(vararg titles: String) = SearchResult(
        titles.map { TitleParser.parse(Torrent(listOf("RuTor"), it, "magnet:$it", 10 * GB, 5)) },
        "jac.red",
    )

    private fun Watch.checked(vararg titles: String) = checked(found(*titles), preferences, now = 7)

    @Test
    fun filmIsNewsOnceAndDone() {
        val name = "Дюна: Часть третья / Dune: Part Three (2026)"
        val waiting = Watch(dune).checked("$name TS 1080p | D")
        assertNull(waiting.news)
        assertEquals(7, waiting.checkedAt)
        val out = waiting.checked("$name WEB-DL 1080p | D")
        assertEquals("$name WEB-DL 1080p | D", out.news)
        assertTrue(out.isDone)
    }

    @Test
    fun releaseWithoutVoicesIsNotNews() {
        val title = "Дюна: Часть третья / Dune: Part Three (2026) WEB-DL 1080p"
        assertNull(Watch(dune).checked(title).news)
        assertEquals(title, Watch(dune, filters = Filters(voice = false)).checked(title).news)
    }

    @Test
    fun everyNewEpisodeIsNewsUntilTheLast() {
        fun episodes(last: Int) = "Разделение / Severance (2025) WEB-DL [1080p] (сезон 2, серии 1-$last из 10) LostFilm"
        val start = Watch(severance, 2).startingFrom(found(episodes(5)).releases, preferences)
        assertEquals(5, start.episode)
        assertNull(start.checked(episodes(5)).news)
        val next = start.checked(episodes(6), episodes(5))
        assertEquals(episodes(6), next.news)
        assertFalse(next.isDone)
        val read = next.copy(news = null)
        assertNull("a staler server", read.checked(episodes(5)).news)
        assertEquals(6, read.checked(episodes(5)).episode)
        assertTrue(read.checked(episodes(10)).isDone)
    }

    @Test
    fun otherSeasonsAndPacksAreNotTheAwaitedOne() {
        val single = Movie("Q3", "Уэнздей", "Wednesday", 2022, isSeries = true, seasons = 1)
        assertNull(Watch(single, 2).checked("Уэнздей / Wednesday (1-8 серии из 8) [2022, WEB-DL 1080p] Dub").news)
        assertNull(
            Watch(severance, 4, episode = 3)
                .checked("Разделение / Severance / Сезон: 1-4 / Серии: 1-32 из 32 [2022-2026, WEB-DL 1080p] Dub").news,
        )
        assertNull(Watch(severance, 2, episode = 3).checked("Разделение / Severance [S02] (2025) WEB-DL 1080p | D").news)
    }

    @Test
    fun silenceKeepsTheLastCheck() {
        val silent = Watch(dune, checkedAt = 3).checked(SearchResult(emptyList(), null), preferences, now = 7)
        assertEquals(3, silent.checkedAt)
        assertTrue(silent.isSilent)
    }

    @Test
    fun releaseOnTheScreenIsOut() {
        val title = "Дюна: Часть третья / Dune: Part Three (2026) WEB-DL 1080p"
        assertFalse(Watch(dune).isOut(found(title).releases, preferences))
        assertTrue(Watch(dune, filters = Filters(voice = false)).isOut(found(title).releases, preferences))
    }
}

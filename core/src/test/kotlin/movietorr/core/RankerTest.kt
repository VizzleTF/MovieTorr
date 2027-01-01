package movietorr.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RankerTest {
    private val dune = Movie("Q1", "Дюна: Часть вторая", "Dune: Part Two", 2024)
    private val severance = Movie("Q2", "Разделение", "Severance", 2022, isSeries = true, seasons = 2)
    private var nextId = 0

    private fun release(title: String, gb: Double = 10.0, seeds: Int = 5, link: String = "magnet:${nextId++}") =
        TitleParser.parse(Torrent(listOf("RuTor"), title, link, (gb * GB).toLong(), seeds))

    @Test
    fun matchesOnlyTheSameFilm() {
        fun fits(title: String) = Ranker.matches(release(title), dune)
        assertTrue(fits("Дюна: Часть вторая / Dune: Part Two (2024) BDRip 1080p | D"))
        assertFalse(fits("Дюна / Dune: Part One (2021) BDRip 1080p | D"))
        assertFalse(fits("Дюна: Часть вторая / Dune: Part Two [S01] (2024) WEB-DL 1080p"))
        assertFalse(fits("Дюна: Часть вторая (2024) MP3"))
    }

    @Test
    fun firstPartMatchesTheNameWithoutIt() {
        val first = Movie("Q3", "Дюна (фильм, 2021)", "Dune", 2021)
        fun fits(title: String) = Ranker.matches(release(title), first)
        assertTrue(fits("Дюна / Dune: Part One (2021) BDRip 1080p | D"))
        assertTrue(fits("Дюна (2021) BDRip 1080p | D"))
        assertFalse(fits("Дюна: Часть вторая / Dune: Part Two (2022) BDRip 1080p | D"))
        assertFalse(fits("Дюна / Dune (2021-2024) BDRip 1080p | Дилогия"))
    }

    @Test
    fun matchesSeason() {
        val pack = release("Разделение / Severance [S01-02] (2022-2025) WEB-DLRip | LostFilm")
        val second = release("Разделение / Severance [S02] (2025) WEB-DL 1080p | LostFilm")
        assertTrue(Ranker.matches(pack, severance, 1))
        assertFalse(Ranker.matches(second, severance, 1))
        assertEquals(listOf(1, 2), Ranker.seasons(listOf(pack, second), severance))
    }

    @Test
    fun titleWithoutSeasonIsNotOfferedForLaterSeasons() {
        val first = release("Беспринципные [01-08 из 08] (2020) WEBRip 1080p")
        val pack = release("Беспринципные [01-40 из 40] (2020-2024) WEBRip 1080p")
        val series = Movie("Q4", "Беспринципные", year = 2020, isSeries = true, seasons = 5)
        assertTrue(Ranker.matches(first, series))
        assertTrue(Ranker.matches(first, series, 1))
        assertFalse(Ranker.matches(first, series, 5))
        assertTrue(Ranker.matches(pack, series, 5))
        assertTrue(Ranker.matches(first, series.copy(seasons = 1), 1))
    }

    @Test
    fun hidesWithReasonAndPicksBest() {
        val name = "Дюна: Часть вторая / Dune: Part Two (2024)"
        val best = release("$name BDRip 1080p | D", seeds = 40)
        val unknownVoice = release("$name BDRip 1080p", seeds = 400)
        val ranked = Ranker.rank(
            listOf(
                unknownVoice,
                release("$name BDRip 720p | D", seeds = 900),
                best,
                release("$name UHD BDRemux 2160p | D", 69.35),
                release("$name TS 1080p | D", seeds = 999),
                release("$name WEB-DL 1080p | D", seeds = 0),
                release("$name WEB-DL 1080p | Original"),
            ),
            Preferences(),
        )
        assertEquals(best, ranked.best)
        assertEquals(unknownVoice, ranked.shown[1])
        assertEquals(
            setOf(HiddenReason.CAM, HiddenReason.NO_SEEDS, HiddenReason.VOICE, HiddenReason.SIZE),
            ranked.hidden.keys,
        )
        assertEquals(4, ranked.hiddenCount)
    }

    @Test
    fun sameHashIsOneRelease() {
        val title = "Дюна: Часть вторая / Dune: Part Two (2024) BDRip 1080p | D"
        val ranked = Ranker.rank(listOf(release(title, seeds = 1, link = "magnet:a"), release(title, seeds = 7, link = "magnet:a")), Preferences())
        assertEquals(listOf(7), ranked.shown.map { it.torrent.seeds })
    }

    @Test
    fun remakeIsNotTheOldSeries() {
        val old = Movie("Q5", "Звёздный крейсер «Галактика»", "Battlestar Galactica", 1978, isSeries = true, seasons = 1)
        assertFalse(Ranker.matches(release("Battlestar Galactica [S01] (2004-2005) BDRip 720p"), old, 1))
        assertTrue(Ranker.matches(release("Battlestar Galactica [S01] (1978-1979) BDRip 720p"), old, 1))
    }

    @Test
    fun wholeSeasonGoesBeforeOneEpisode() {
        val season = release("Разделение / Severance [S02] (2025) WEB-DL 1080p | D", seeds = 500)
        val episode = release("Разделение / Severance (2025) (сезон 2, серии 1 из 10) WEB-DL 1080p | D", seeds = 3)
        assertEquals(season, Ranker.rank(listOf(episode, season), Preferences()).best)
    }

    @Test
    fun hidesLowerResolutionOnRequest() {
        val low = release("Дюна: Часть вторая / Dune: Part Two (2024) BDRip 720p | D")
        val high = release("Дюна: Часть вторая / Dune: Part Two (2024) WEB-DL 2160p | D")
        val ranked = Ranker.rank(listOf(low, high), Preferences(), Filters(resolution = true))
        assertEquals(listOf(high), ranked.shown)
        assertEquals(setOf(HiddenReason.RESOLUTION), ranked.hidden.keys)
    }

    @Test
    fun returnedShowKeepsItsLateSeasons() {
        val show = Movie("Q", "Party Down", null, 2009, isSeries = true, seasons = 3)
        assertTrue(Ranker.matches(release("Party Down [S03] (2023) WEB-DL 1080p"), show, 3))
        val first = Movie("Q", "Charmed", null, 1998, isSeries = true, seasons = 8)
        assertFalse(Ranker.matches(release("Charmed [S01] (2018) WEB-DL 1080p"), first, 1))
    }
}

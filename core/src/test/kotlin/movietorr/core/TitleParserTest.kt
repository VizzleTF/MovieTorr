package movietorr.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleParserTest {
    private fun parse(title: String, gb: Int = 10) =
        TitleParser.parse(Torrent(listOf("RuTor"), title, "magnet:?", gb * GB, 5))

    @Test
    fun rutorFilm() {
        val film = parse("Дюна: Часть вторая / Dune: Part Two (2024) UHD BDRemux 2160p | 4K | HDR10 | Dolby Vision | D, P, A")
        assertEquals(listOf("Дюна: Часть вторая", "Dune: Part Two"), film.names)
        assertEquals(2024..2024, film.years)
        assertEquals(Source.REMUX, film.source)
        assertEquals(2160, film.resolution)
        assertTrue(film.hdr)
        assertEquals(setOf(Voice.DUB, Voice.MULTI, Voice.AUTHOR), film.voices)
        assertFalse(film.isSeries)
    }

    @Test
    fun uploaderNameIsNotVoicing() {
        val film = parse("Микки 17 / Mickey 17 (2025) BDRip от DoMiNo ~ селезень | D | Red Head Sound")
        assertEquals(listOf("Микки 17", "Mickey 17"), film.names)
        assertEquals(Source.BDRIP, film.source)
        assertEquals(480, film.resolution)
        assertEquals(setOf(Voice.DUB), film.voices)
        assertEquals(listOf("Red Head Sound"), film.studios)
    }

    @Test
    fun rutorSeries() {
        val series = parse("Разделение / Severance [S01-02] (2022-2025) WEB-DLRip | LostFilm")
        assertEquals(listOf("Разделение", "Severance"), series.names)
        assertEquals(1..2, series.seasons)
        assertEquals(2022..2025, series.years)
        assertEquals(Source.WEB_RIP, series.source)
        assertEquals(setOf(Voice.MULTI), series.voices)
        assertTrue(series.isSeries)
        assertEquals(null, series.unitSize)
    }

    @Test
    fun nnmClubSeries() {
        val series = parse(
            "Разделение / Severance (2025) WEB-DL [H.265/2160p] [4K, HDR10+, DV 8.1, 10-bit] " +
                "(сезон 2, серии 1-10 из 10) HDrezka, AlexFilm,TVShows, LostFilm",
            gb = 100,
        )
        assertEquals(listOf("Разделение", "Severance"), series.names)
        assertEquals(2..2, series.seasons)
        assertEquals(1..10, series.episodes)
        assertEquals(10, series.episodesTotal)
        assertEquals(2160, series.resolution)
        assertTrue(series.hdr)
        assertEquals(10 * GB, series.unitSize)
    }

    @Test
    fun nnmClubWithoutVoicing() {
        val film = parse("Дюна: Часть вторая / Dune: Part Two (2024) BDRip [AV1/2160p] [4K, HDR10, 10-bit]")
        assertEquals(emptySet<Voice>(), film.voices)
        assertEquals(2160, film.resolution)
    }

    @Test
    fun camera() {
        assertEquals(Source.CAM, parse("Дюна: Часть третья / Dune: Part Three (2026) TS [H.264/1080p] [DVO] [AD]").source)
    }

    @Test
    fun ruTrackerSeries() {
        val series = parse(
            "Новичок / Новобранец / The Rookie / Сезон: 6 / Серии: 1-10 из 10 (Билл Роу, Майкл Гои) " +
                "[2024, США, драма, комедия, криминал, WEB-DL 1080p] 3 x MVO (LostFilm, TVShows, HDrezka) + Original + Sub (Rus, Eng)",
        )
        assertTrue(series.names.containsAll(listOf("Новичок", "Новобранец", "The Rookie")))
        assertEquals(6..6, series.seasons)
        assertEquals(1..10, series.episodes)
        assertEquals(2024..2024, series.years)
        assertEquals(setOf(Voice.MULTI, Voice.ORIGINAL), series.voices)
    }

    @Test
    fun kinozalSeries() {
        val one = parse("Новичок (Новобранец) (6 сезон: 1-10 серии из 10) / The Rookie / 2024 / 3 x ПМ, СТ / WEB-DL (1080p)")
        assertTrue(one.names.containsAll(listOf("Новичок", "Новобранец", "The Rookie")))
        assertEquals(6..6, one.seasons)
        assertEquals(1..10, one.episodes)
        assertEquals(1080, one.resolution)
        assertEquals(setOf(Voice.MULTI, Voice.ORIGINAL), one.voices)

        val pack = parse("Новичок (Новобранец) (1-6 сезоны: 1-108 серии из 108) / The Rookie / 2018-2024 / ПМ (LostFilm) / WEB-DLRip")
        assertEquals(1..6, pack.seasons)
        assertEquals(1..108, pack.episodes)
        assertEquals(2018..2024, pack.years)
    }

    @Test
    fun korsarsSeries() {
        val part = parse("Разделение / Severance [01x01-02 из 09] (2022) WEB-DLRip-AVC | Пифагор")
        assertEquals(1..1, part.seasons)
        assertEquals(1..2, part.episodes)
        assertEquals(9, part.episodesTotal)
        assertEquals(listOf("Разделение", "Severance"), part.names)
    }

    @Test
    fun jacRedAddsVoicesAtTheEnd() {
        val season = parse(
            "Разделение (2 сезон: 1-10 серии из 10) / Severance / 2025 / ДБ, 5 x ПМ, АП (Яроцкий), ЛМ, СТ / " +
                "4K, HEVC, HDR, Dolby Vision / WEB-DL (2160p) | Невафильм | Дубляж",
        )
        assertEquals(Voice.entries.toSet(), season.voices)
        assertEquals(2160, season.resolution)
        assertTrue(season.hdr)
        assertEquals(2..2, season.seasons)
    }

    @Test
    fun seasonsAndEpisodesAsWrittenOnTrackers() {
        fun check(title: String, seasons: IntRange, episodes: IntRange?) = parse(title).let {
            assertEquals(title, seasons, it.seasons)
            assertEquals(title, episodes, it.episodes)
        }
        check("Разделение / Severance [01-02x01-12 из 19] (2022-2025) WEB-DLRip | LostFilm", 1..2, 1..12)
        check("Разделение (2 сезон: 10 серий из 10) / Severance / 2025 / ПМ / WEB-DL (2160p)", 2..2, 1..10)
        check("Поділ / Розрив / Severance (Сезони 1-2) (2022-2025) WEB-DLRip Ukr/Eng", 1..2, null)
        check("Новобранець (Сезон 4, серії 14-22) / The Rookie (Season 4, episodes 14-22) (2022) WEB-DL 1080p", 4..4, 14..22)
        check("Новичок (Новобранец) (1-8 сезоны: 1-144 серии из 144) / The Rookie / 2018-2026 / ПМ / WEB-DLRip", 1..8, 1..144)
        check("Разделение / Severance / 2 сезон 8 серия [2022]", 2..2, 8..8)
        check("Разделение (2 сезон) [+10 серия] [Ultradox] [400p]", 2..2, 10..10)
    }

    @Test
    fun notVideo() {
        listOf(
            "Одни из нас / The Last of Us - Dilogy (2023-2025) PC | RePack от SEREGA-LUS",
            "Dune: Awakening [v 1.6.05.1.2207598 + DLCs] (2025) PC | Portable от InsaneRamZes",
            "Андрей Снегов - Дюна (2025) МР3",
            "(Soundtrack, Rock) Новичок / The Rookie [2024, WEB]",
        ).forEach { assertFalse(it, parse(it).isVideo) }
    }

    @Test
    fun yearInTheNameIsNotTheReleaseYear() {
        val film = parse("Бегущий по лезвию 2049 / Blade Runner 2049 (2017) BDRip 1080p | D")
        assertEquals(2017..2017, film.years)
        assertEquals(listOf("Бегущий по лезвию 2049", "Blade Runner 2049"), film.names)
    }

    @Test
    fun soundFormatDoesNotHideAFilm() {
        val film = parse("Дюна: Часть вторая / Dune: Part Two (2024) BDRip 1080p | D | FLAC")
        assertEquals(Source.BDRIP, film.source)
        assertFalse(parse("Hans Zimmer - Dune (2021) FLAC").isVideo)
    }

    @Test
    fun cameraInAnyCase() {
        listOf("Telesync 1080p", "CamRip", "TS", "HDTS").forEach {
            assertEquals(it, Source.CAM, parse("Анора / Anora (2024) $it | D").source)
        }
    }

    @Test
    fun filmIsNotASeries() {
        assertFalse(parse("Анора / Anora (2024) BDRip 1080p DTS5.1 | D").isSeries)
        assertFalse(parse("Сезон охоты 2 / Open Season 2 (2008) BDRip").isSeries)
    }

    @Test
    fun seasonWordAfterTheNameOfASeries() {
        fun seasons(title: String) = TitleParser.parse(Torrent(listOf("RuTor"), title, "magnet:x", null, 1, isSeries = true)).seasons
        assertEquals(2..2, seasons("Severance Season 2 Complete 1080p WEB-DL"))
        assertEquals(2..2, seasons("Разделение / Severance (2025) Сезон 2 WEB-DL 1080p | D"))
        assertEquals(null, seasons("Разделение (2024) Весь сезон 8 серий WEB-DL 1080p"))
    }
}

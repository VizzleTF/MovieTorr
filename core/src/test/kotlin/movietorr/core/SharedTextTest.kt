package movietorr.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedTextTest {
    @Test
    fun knownLinks() {
        fun known(url: String) = SharedText.parse(url).known
        assertEquals(KnownLink("P345", "tt15239678"), known("https://www.imdb.com/title/tt15239678/?ref_=x"))
        assertEquals(KnownLink("P345", "tt15239678"), known("https://m.imdb.com/ru/title/tt15239678/"))
        assertEquals(KnownLink("P2603", "4540126"), known("Дюна https://www.kinopoisk.ru/film/4540126/"))
        assertEquals(KnownLink("P4983", "95396"), known("https://www.themoviedb.org/tv/95396-severance"))
        assertEquals(null, known("https://example.com/dune"))
    }

    @Test
    fun textAndLink() {
        val shared = SharedText.parse("Дюна: Часть вторая\nhttps://example.com/dune.")
        assertEquals(listOf("Дюна: Часть вторая"), shared.lines)
        assertEquals("https://example.com/dune", shared.url)
        assertFalse(shared.isPost)
        assertTrue(SharedText.parse("Топ недели:\n1. Дюна\n2. Микки 17").isPost)
    }

    @Test
    fun nameFromPageTitle() {
        fun last(line: String) = NameQuery.candidates(line).last()
        assertEquals(NameQuery("Дюна", 2021), last("Фильм «Дюна» (2021) — смотреть онлайн"))
        assertEquals(NameQuery("Dune: Part Two", 2024), last("Dune: Part Two (2024) - IMDb"))
        assertEquals(NameQuery("1917", null), last("1917"))
        assertEquals(NameQuery("Микки 17", 2025), last("Микки 17, 2025"))
        assertEquals(NameQuery("Человек-паук", null), last("Человек-паук"))
    }

    @Test
    fun wholeNameGoesFirst() {
        fun first(line: String) = NameQuery.candidates(line).first()
        assertEquals(NameQuery("Blade Runner 2049", null), first("Blade Runner 2049"))
        assertEquals(NameQuery("Wonder Woman 1984", 2020), first("Wonder Woman 1984 (2020)"))
        assertEquals(NameQuery("Отель «Гранд Будапешт»", null), first("Отель «Гранд Будапешт»"))
        assertEquals(listOf("Джон Уик - 4"), NameQuery.candidates("Джон Уик - 4").map { it.name })
    }

    @Test
    fun filmAnswersToItsNameAndYear() {
        val dune = Movie("Q1", "Дюна", "Dune", 2021)
        assertTrue(dune.answers(NameQuery("dune", null)))
        assertTrue(dune.answers(NameQuery("Дюна", 2022)))
        assertFalse(dune.answers(NameQuery("Дюна", 1984)))
        assertFalse(dune.answers(NameQuery("Дюна: Часть вторая", 2021)))
    }

    @Test
    fun pageTitle() {
        assertEquals("Дюна & Co", PageTitle.find("""<title>x</title><meta content="Дюна &amp; Co" property="og:title">"""))
        assertEquals("Tom's", PageTitle.find("<title>\n Tom&#39;s </title>"))
        assertEquals(null, PageTitle.find("<html></html>"))
    }

    @Test
    fun qualityAfterADashIsNotTheName() {
        assertTrue(NameQuery("Oppenheimer", null) in NameQuery.candidates("Oppenheimer - 4K"))
        assertTrue(NameQuery("Джон Уик - 4", null) in NameQuery.candidates("Джон Уик - 4"))
    }
}

package movietorr.core

import java.io.IOException

sealed interface Found {
    data class Film(val movie: Movie, val others: List<Movie>, val text: String) : Found

    /** A long post: the reader picks the line with the name. */
    data class Lines(val lines: List<String>) : Found

    data class Several(val text: String, val movies: List<Movie>) : Found
}

/** Tells which film a shared text, a link or a typed name is about. */
class Finder(private val http: Http, russian: Boolean) {
    private val wikidata = Wikidata(http, russian)

    suspend fun find(text: String): Found {
        val shared = SharedText.parse(text)
        val known = shared.known?.let { wikidata.byLink(it) }
        return when {
            known != null -> Found.Film(known, emptyList(), text)
            shared.isPost -> Found.Lines(shared.lines)
            else -> byName(shared.lines.firstOrNull() ?: pageTitle(shared.url) ?: text)
        }
    }

    suspend fun others(movie: Movie, text: String): List<Movie> =
        wikidata.byName(NameQuery(text, null)).filter { it.id != movie.id }

    private suspend fun byName(line: String): Found {
        val queries = NameQuery.candidates(line)
        val seen = mutableListOf<Movie>()
        for (query in queries) {
            val movies = wikidata.byName(query)
            val exact = movies.filter { it.answers(query) }
            val sure = exact.singleOrNull() ?: exact.filter { it.year != null }.singleOrNull()
            if (sure != null) return Found.Film(sure, movies - sure, query.name)
            if (exact.isNotEmpty()) return Found.Several(query.name, movies)
            seen += movies
        }
        return Found.Several(queries.last().name, seen.distinctBy { it.id })
    }

    private suspend fun pageTitle(url: String?): String? = url?.let {
        try {
            PageTitle.find(http.page(it))
        } catch (_: IOException) {
            null
        }
    }
}

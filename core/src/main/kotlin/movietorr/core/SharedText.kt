package movietorr.core

/** A database page that names one title. [property] is the Wikidata property that holds its id. */
data class KnownLink(val property: String, val id: String)

data class SharedText(val lines: List<String>, val url: String?, val known: KnownLink?) {
    /** A long post has to be narrowed down to one line by the reader. */
    val isPost: Boolean get() = lines.size > 1 || lines.any { it.length > 120 }

    companion object {
        private val link = Regex("""https?://\S+""")
        private val sites = listOf(
            "P345" to Regex("""imdb\.com/(?:\w{2}(?:-\w{2})?/)?title/(tt\d+)"""),
            "P2603" to Regex("""kinopoisk\.ru/(?:film|series)/(\d+)"""),
            "P4947" to Regex("""themoviedb\.org/movie/(\d+)"""),
            "P4983" to Regex("""themoviedb\.org/tv/(\d+)"""),
            "P6127" to Regex("""letterboxd\.com/film/([\w-]+)"""),
        )

        fun parse(text: String): SharedText {
            val url = link.find(text)?.value?.trimEnd('.', ',', ')', '»')
            return SharedText(
                lines = text.replace(link, " ").lines()
                    .map { it.trim() }
                    .filter { line -> line.any(Char::isLetterOrDigit) },
                url = url,
                known = sites.firstNotNullOfOrNull { (property, regex) ->
                    regex.find(url.orEmpty())?.let { KnownLink(property, it.groupValues[1]) }
                },
            )
        }
    }
}

data class NameQuery(val name: String, val year: Int?) {
    companion object {
        private val quoted = Regex("""[«“"]([^»”"]{2,})[»”"]""")
        private val year = Regex("""(?<!\d)(19\d{2}|20[0-4]\d)(?!\d)""")
        // "Джон Уик - 4" is a whole name, "Дюна — Кинопоиск" is not
        private val siteTail = Regex("""\s+[—–|•·-]\s+(?!\d{1,2}(?![\p{L}\d])|(?:часть|глава|эпизод|сезон|part|chapter|episode|season)(?!\p{L})).*$""", RegexOption.IGNORE_CASE)
        private val brackets = Regex("""\([^)]*\)|\[[^\]]*\]""")
        private val noise = Regex(
            """(?<!\p{L})(?:смотреть|онлайн|бесплатно|трейлер|рецензия|отзывы|фильм|сериал|в хорошем качестве|watch|online|trailer|review)(?!\p{L})""",
            RegexOption.IGNORE_CASE,
        )

        /**
         * What a line may be called, from the whole of it to a part: a number at the end, a dash or quotes
         * belong to some names and not to others.
         * "Фильм «Дюна» (2021) — смотреть онлайн" ends with "Дюна", 2021.
         */
        fun candidates(line: String): List<NameQuery> {
            val inBrackets = brackets.findAll(line).mapNotNull { year.find(it.value)?.value }.lastOrNull()
            val anywhere = inBrackets ?: year.findAll(line).lastOrNull { it.range.first > 0 }?.value
            val cut = line.replace(siteTail, "").replace(brackets, " ")
            return listOfNotNull(
                clean(line.replace(brackets, " ")) to inBrackets,
                clean(cut) to inBrackets,
                clean(if (anywhere == null) cut else cut.replace(Regex("""[\s,]+$anywhere\s*$"""), " ")) to anywhere,
                quoted.find(line)?.let { clean(it.groupValues[1]) to anywhere },
            )
                .filter { it.first.isNotEmpty() }
                .map { (name, year) -> NameQuery(name, year?.toInt()) }
                .ifEmpty { listOf(NameQuery(line.collapse(), null)) }
                .distinct()
        }

        private fun clean(text: String) = text.replace(noise, " ").collapse()

        private fun String.collapse() = replace(Regex("""\s+"""), " ").trim(' ', ',', '.', ':', '-', '—', '–', '|', '/')
    }
}

object PageTitle {
    private val meta = Regex("""<meta\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val content = Regex("""content\s*=\s*(?:"([^"]*)"|'([^']*)')""", RegexOption.IGNORE_CASE)
    private val title = Regex("""<title\b[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

    fun find(html: String): String? {
        val og = meta.findAll(html).firstOrNull { "og:title" in it.value }
            ?.let { content.find(it.value) }
            ?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } }
        return (og?.ifBlank { null } ?: title.find(html)?.groupValues?.get(1))
            ?.let(::unescape)?.trim()?.ifEmpty { null }
    }

    private fun unescape(text: String) = text
        .replace(Regex("""&#(x?)([0-9a-fA-F]+);""")) { match ->
            val radix = if (match.groupValues[1].isEmpty()) 10 else 16
            match.groupValues[2].toIntOrNull(radix)?.takeIf(Character::isValidCodePoint)
                ?.let { String(Character.toChars(it)) }.orEmpty()
        }
        .replace("&quot;", "\"").replace("&laquo;", "«").replace("&raquo;", "»")
        .replace("&mdash;", "—").replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&amp;", "&")
}

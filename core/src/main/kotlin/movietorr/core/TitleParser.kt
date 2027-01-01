package movietorr.core

/** Reads quality, voicing, season and names out of a tracker title. */
object TitleParser {
    private val bracket = Regex("""\(([^()]*)\)|\[([^\[\]]*)\]""")
    private val year = Regex("""(?<![\d.])(19\d{2}|20[0-4]\d)(?:\s*[-–]\s*(19\d{2}|20[0-4]\d))?(?![\dpр.])""")
    private val yearOnly = Regex("""\s*(?:19|20)\d{2}(?:\s*[-–]\s*(?:19|20)\d{2})?\s*""")
    private const val MARK = '\u0000'

    private fun words(pattern: String) =
        Regex("""(?<![\p{L}\d])(?:$pattern)(?![\p{L}\d])""", RegexOption.IGNORE_CASE)

    // case matters: "ts" and "tc" are ordinary letters in names
    private val cam = Regex("""(?<![\p{L}\d])(?:TS|TC|CAM|(?i:HDTS|HDTC|HDCAM|CAMRip|TSRip|TeleSync|Telecine|HDTSRip))(?![\p{L}\d])""")
    private val sources = listOf(
        Source.REMUX to words("""(?:BD|UHD|WEB-?DL|HDTV|DVD)?[- ]?Remux"""),
        Source.WEB_RIP to words("""WEB-?DL-?Rip(?:-\w+)?|WEB-?Rip(?:-\w+)?"""),
        Source.WEB_DL to words("""WEB-?DL(?:-\w+)?"""),
        Source.BDRIP to words("""(?:UHD[ -])?BD-?Rip(?:-\w+)?|Blu-?Ray|HDRip(?:-\w+)?|BRRip"""),
        Source.HDTV to words("""HDTV(?:Rip)?(?:-\w+)?|SATRip|TVRip|IPTVRip"""),
        Source.DVD to words("""DVD(?:Rip|Scr|[59])?(?:-\w+)?"""),
    )
    private val resolution = Regex("""(?<!\d)(2160|1440|1080|720|576|540|480)\s?[pрiх]""", RegexOption.IGNORE_CASE)
    private val ultraHd = words("4K|UHD")
    private val hdr = words("""HDR(?:10)?\+?|Dolby Vision|DV""")
    private val notVideo = words("""PC|PDF|FB2|EPUB|Soundtrack|OST|Nintendo Switch|PS[345]|Repack|RePack|Android|CBR""")

    private val music = words("MP3|FLAC")

    private val dub = words("""D|Dub|DUB|Дубляж|дублированный|ДБ|Лицензия|iTunes""")
    private val multi = words("""P|P1|P2|MVO|DVO|ПМ|ЛМ|ПД|ЛД|многоголос\p{L}*|двухголос\p{L}*""")
    private val author = words("""A|L|L1|L2|AVO|VO|ПО|ЛО|АП|одноголос\p{L}*|авторск\p{L}*""")
    private val original = words("""Original|Оригинал\p{L}*|Sub|Subs|СТ|Субтитры|Sub Rus""")
    private val studioNames = listOf(
        "LostFilm", "HDrezka", "AlexFilm", "TVShows", "Red Head Sound", "RHS", "NewStudio", "Кубик в Кубе",
        "Кураж-Бамбей", "Jaskier", "Невафильм", "1WinStudio", "WStudio", "LE-Production", "BaibaKo", "ColdFilm",
        "IdeaFilm", "Amedia", "Пифагор", "Cinema Sound Production", "CPI Films", "Кириллица", "Videofilm", "ViruseProject",
        "Ultradox", "Dubbing-Pro", "Good People", "SDI Media", "Novamedia", "AniLibria", "AniDUB", "Flarrow Films",
    ).map { it to words(Regex.escape(it)) }

    private val seasonsPatterns = listOf(
        Regex("""(?<!\d)(\d{1,2})\s?[-–]\s?(\d{1,2})[xх]\d{1,3}(?!\d)"""),
        Regex("""(?<!\d)(\d{1,2})[xх]\d{1,3}(?!\d)()"""),
        Regex("""(?<![\p{L}\d])S(\d{1,2})(?:\s*[-–]\s*S?(\d{1,2}))?(?=E|\b)"""),
        Regex("""(\d{1,2})(?:\s*[-–]\s*(\d{1,2}))?(?:-?й)?\s+(?:сезон[ыи]?|season)""", RegexOption.IGNORE_CASE),
    )
    private val seasonWord = Regex("""(?:сезон[ыи]?|season)\s*:?\s*(\d{1,2})(?!\d|\s*сер(?:ий|ій))(?:\s*[-–]\s*(\d{1,2}))?""", RegexOption.IGNORE_CASE)
    // "Open Season 2" is a film
    private val seasonWordApart = Regex("""(?:^|[(\[/|,.;:+–—-])\s*""" + seasonWord.pattern, RegexOption.IGNORE_CASE)
    private val episodesPatterns = listOf(
        Regex("""(?<!\d)\d{1,2}[xх](\d{1,3})(?:\s*[-–]\s*(\d{1,3}))?(?!\d)(?:\s*(?:из|of)\s*(\d{1,3}))?"""),
        Regex("""S\d{1,2}E(\d{1,3})(?:\s*[-–]\s*E?(\d{1,3}))?(?:\s*(?:из|of)\s*(\d{1,3}))?"""),
        Regex("""сер(?:и[ияй]|і[їйя])\s*:?\s*(\d{1,3})(?:\s*[-–]\s*(\d{1,3}))?(?:\s*(?:из|of)\s*(\d{1,3}))?""", RegexOption.IGNORE_CASE),
        // "10 серий" is a count, "10 серия" is a number
        Regex("""(?<![\d–-])(?<![–-]\s)()(\d{1,3})\s*сер(?:ий|ій)(?:\s*(?:из|of|з)\s*(\d{1,3}))?""", RegexOption.IGNORE_CASE),
        Regex("""(\d{1,3})(?:\s*[-–]\s*(\d{1,3}))?\s*сер(?:и[ияй]|і[їйя])(?:\s*(?:из|of)\s*(\d{1,3}))?""", RegexOption.IGNORE_CASE),
        Regex("""[\[(](\d{1,3})(?:\s*[-–]\s*(\d{1,3}))?\s*(?:из|of)\s*(\d{1,3})"""),
    )

    fun parse(torrent: Torrent): Release {
        val title = torrent.title
        val yearAt = year.findAll(title).firstOrNull { insideBrackets(title, it.range.first) }
            ?: year.findAll(title).firstOrNull { title.getOrNull(it.range.first - 2) == '/' || it.range.first == 0 }
        val tail = if (yearAt != null) title.substring(yearAt.range.last + 1) else title

        val isCam = cam.containsMatchIn(tail)
        val isOther = notVideo.containsMatchIn(title) ||
            (music.containsMatchIn(title) && sources.none { (_, regex) -> regex.containsMatchIn(title) } && !resolution.containsMatchIn(title))
        val source = when {
            isOther -> null
            isCam -> Source.CAM
            else -> sources.firstOrNull { (_, regex) -> regex.containsMatchIn(title) }?.first
        }
        val lines = resolution.find(title)?.groupValues?.get(1)?.toInt()
        val studios = studioNames.filter { (_, regex) -> regex.containsMatchIn(tail) }.map { it.first }
        val voices = buildSet {
            val spoken = voicePart(tail)
            if (dub.containsMatchIn(spoken)) add(Voice.DUB)
            if (multi.containsMatchIn(spoken) || (studios.isNotEmpty() && Voice.DUB !in this)) add(Voice.MULTI)
            if (author.containsMatchIn(spoken)) add(Voice.AUTHOR)
            if (original.containsMatchIn(spoken)) add(Voice.ORIGINAL)
        }
        val episodes = episodesPatterns.firstNotNullOfOrNull { it.find(title) }
        return Release(
            torrent = torrent,
            names = names(title),
            years = yearAt?.let { range(it.groupValues[1], it.groupValues[2]) },
            source = source,
            resolution = when {
                isOther -> null
                lines != null -> lines
                ultraHd.containsMatchIn(tail) -> 2160
                source != null -> 480
                else -> null
            },
            hdr = hdr.containsMatchIn(tail),
            voices = voices,
            studios = studios,
            seasons = (seasonsPatterns + if (torrent.isSeries == true) seasonWord else seasonWordApart).firstNotNullOfOrNull { it.find(title) }
                ?.let { range(it.groupValues[1], it.groupValues[2]) },
            episodes = episodes?.let { range(it.groupValues[1], it.groupValues[2]) },
            episodesTotal = episodes?.groupValues?.get(3)?.toIntOrNull(),
        )
    }

    // "от <ripper>" names the uploader, and letters in it are not voice codes
    private fun voicePart(tail: String) = tail.replace(Regex("""\sот\s[^|]*"""), " ").replace(Regex("""\[AD\]"""), " ")

    private fun insideBrackets(text: String, index: Int): Boolean {
        val before = text.substring(0, index)
        return before.count { it == '(' || it == '[' } > before.count { it == ')' || it == ']' }
    }

    private fun names(title: String): List<String> {
        val extra = mutableListOf<String>()
        val flat = bracket.replace(title) { match ->
            val inner = match.groupValues[1].ifEmpty { match.groupValues[2] }
            if (inner.any(Char::isDigit)) MARK.toString() else " ".also { extra += inner }
        }
        val segments = flat.split(" / ", "/").map { it.trim() }.takeWhile { !yearOnly.matches(it) }
        return (segments.map { it.substringBefore(MARK).substringBefore(" | ") } + extra)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }

    private fun range(from: String, to: String): IntRange {
        val first = from.toIntOrNull() ?: 1
        return first..(to.toIntOrNull()?.takeIf { it >= first } ?: first)
    }
}

internal val nameNote = Regex("""\s*\([^()]*\)\s*$""")
private val firstPart = Regex(""" (?:part|часть) (?:one|1|i|первая|один)$""")

/** One film is "Дюна (фильм, 2021)" in Wikidata and "Dune: Part One" on trackers. */
internal fun nameKey(name: String): String = normalize(name.replace(nameNote, "")).replace(firstPart, "")

internal fun normalize(name: String): String =
    name.lowercase().replace('ё', 'е').replace(Regex("""[^\p{L}\d]+"""), " ").trim()

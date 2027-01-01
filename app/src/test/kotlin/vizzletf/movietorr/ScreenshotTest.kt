package vizzletf.movietorr

import android.app.Application
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import java.lang.reflect.Proxy
import java.util.Locale
import java.util.TimeZone
import movietorr.core.AddResult
import movietorr.core.GB
import movietorr.core.Movie
import movietorr.core.Release
import movietorr.core.ServerFile
import movietorr.core.TitleParser
import movietorr.core.Torrent
import movietorr.core.Watch
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import vizzletf.movietorr.ui.App

/** Pictures of every screen on made-up data, in app/build/outputs/roborazzi. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "ru-w393dp-h852dp-xhdpi")
class ScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val actions = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Actions::class.java)) { _, _, _ -> null } as Actions

    private val dune = Movie("Q1", "Дюна: Часть вторая", "Dune: Part Two", 2024, minutes = 166)
    private val severance = Movie("Q2", "Разделение", "Severance", 2022, isSeries = true, seasons = 2)
    private val ready = UiState(Saved(Settings(ready = true, torrServer = "http://192.168.1.2:8090")))
    private val noon = 1_798_800_000_000

    @Before
    fun fixedLocale() {
        Locale.setDefault(Locale.forLanguageTag("ru"))
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    private fun release(title: String, gb: Double, seeds: Int, tracker: String = "RuTor"): Release = TitleParser.parse(
        Torrent(listOf(tracker, "Kinozal"), title, "magnet:$title", (gb * GB).toLong(), seeds, title, "https://example.com", "2026-12-31"),
    )

    private val name = "Дюна: Часть вторая / Dune: Part Two (2024)"
    private val films = listOf(
        release("$name WEB-DL 1080p | D", 9.8, 312),
        release("$name BDRip 1080p | D, P, A", 14.6, 96, "RuTracker"),
        release("$name BDRip [H.264/1080p]", 12.0, 540, "NNM-Club"),
        release("$name BDRip 720p | D", 6.1, 44),
        release("$name UHD BDRemux 2160p | HDR10 | D", 69.3, 61),
        release("$name TS 1080p | D", 3.0, 900),
        release("$name TS 720p | D", 2.0, 20),
        release("$name WEB-DL 1080p | D", 8.0, 0),
    )
    private val film = ready.copy(
        stack = listOf(Screen.Home, Screen.Results),
        search = Search("Дюна", dune, loading = false, releases = films),
    )

    private fun shoot(picture: String, state: UiState) {
        compose.setContent { App(state, actions) }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$picture.png")
    }

    @Test
    fun setup() = shoot("setup", UiState())

    @Test
    fun homeEmpty() = shoot("home-empty", ready)

    @Test
    fun home() = shoot(
        "home",
        ready.copy(
            saved = ready.saved.copy(
                recents = listOf(Recent(dune, noon, Sent(films[0].torrent.title, "a", noon)), Recent(severance, noon)),
                watches = listOf(
                    Watch(severance, 3, checkedAt = noon),
                    Watch(dune, news = films[0].torrent.title, isDone = true),
                ),
                queue = listOf(Queued(films[1].torrent, dune)),
            ),
            hasNotifications = false,
        ),
    )

    @Test
    fun choose() = shoot(
        "choose",
        ready.copy(stack = listOf(Screen.Home, Screen.Choose("Дюна", listOf(dune, dune.copy(id = "Q3", name = "Дюна", year = 2021))))),
    )

    @Test
    fun results() = shoot("results", film)

    @Test
    fun resultsSent() = shoot(
        "results-sent",
        film.copy(sends = mapOf(films[0].torrent.key to SendState.Done(AddResult.SAVED, "a"))),
    )

    @Test
    fun resultsFailed() = shoot(
        "results-failed",
        film.copy(sends = mapOf(films[0].torrent.key to SendState.Failed(R.string.server_silent, isSilent = true))),
    )

    @Test
    fun resultsDark() = shoot("results-dark", film.copy(saved = Saved(ready.settings.copy(theme = ThemeMode.DARK))))

    @Test
    fun onlyCam() = shoot("only-cam", film.copy(search = film.search!!.copy(releases = films.filter { "TS" in it.torrent.title })))

    @Test
    fun waiting() = shoot("waiting", film.copy(saved = ready.saved.copy(watches = listOf(Watch(dune, checkedAt = noon))), search = film.search!!.copy(releases = emptyList())))

    @Test
    fun asIs() = shoot("as-is", film.copy(search = film.search!!.copy(movie = null)))

    @Test
    fun missing() = shoot("missing", film.copy(missing = Helper.TORRENTS))

    @Test
    fun silent() = shoot("silent", film.copy(search = film.search!!.copy(releases = emptyList(), isSilent = true)))

    @Test
    fun details() = shoot(
        "details",
        film.copy(
            stack = film.stack + Screen.Details(films[1]),
            files = Files(films[1].torrent.key, listOf(ServerFile(1, "Dune.Part.Two.2024/Dune.Part.Two.2024.mkv", 14 * GB))),
        ),
    )

    @Test
    fun settings() = shoot("settings", ready.copy(stack = listOf(Screen.Home, Screen.Settings)))

    @Test
    @Config(qualifiers = "ru-w750dp-h800dp-xhdpi")
    fun seriesUnfolded() {
        val title = "Разделение / Severance (2025) WEB-DL"
        shoot(
            "series-unfolded",
            film.copy(
                search = Search(
                    "Разделение",
                    severance,
                    loading = false,
                    season = 2,
                    releases = listOf(
                        release("$title [H.264/1080p] (сезон 2, серии 1-10 из 10) LostFilm", 41.7, 188, "NNM-Club"),
                        release("$title [H.264/1080p] (сезон 2, серии 1-10 из 10) HDrezka", 38.2, 64, "NNM-Club"),
                        release("$title [H.264/720p] (сезон 2, серии 1-6 из 10) LostFilm", 9.9, 23, "NNM-Club"),
                        release("$title [H.265/2160p] (сезон 2, серии 1-10 из 10) LostFilm", 102.0, 90, "NNM-Club"),
                        release("Разделение / Severance [S01] (2022) WEB-DL 1080p | LostFilm", 30.0, 12),
                    ),
                ),
            ),
        )
    }
}

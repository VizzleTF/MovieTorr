package vizzletf.movietorr

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import movietorr.core.AddResult
import movietorr.core.Http
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "ru")
class FlowTest {
    private val hash = "a".repeat(40)
    private var wikidataIsUp = true

    private val http = object : Http {
        override suspend fun get(url: String, headers: Map<String, String>): String = when {
            "wikidata" in url && !wikidataIsUp -> throw IOException("offline")
            "list=search" in url -> """{"query":{"search":[{"title":"Q1"}]}}"""
            "wbgetentities" in url -> """{"entities":{"Q1":{"labels":{"ru":{"value":"Дюна"},"en":{"value":"Dune"}},"claims":{
                "P31":[{"mainsnak":{"datavalue":{"value":{"id":"Q11424"}}}}],
                "P577":[{"mainsnak":{"datavalue":{"value":{"time":"+2021-09-15T00:00:00Z"}}}}]}}}}"""
            "jac.red" in url -> """{"Results":[{"Tracker":"rutor","Title":"Дюна / Dune (2021) BDRip 1080p | D","Size":9663676416,
                "Seeders":12,"MagnetUri":"magnet:?xt=urn:btih:$hash"}]}"""
            else -> throw IOException("no answer")
        }

        override suspend fun post(url: String, json: String, headers: Map<String, String>): String =
            if ("\"list\"" in json) "[]" else """{"hash":"$hash","stat":3}"""
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun model() = MainViewModel(ApplicationProvider.getApplicationContext<Application>(), http).apply {
        change(Settings(ready = true, torrServer = "http://box:8090"))
    }

    @Test
    fun sharedFilmGoesToTorrServerAndBack() = runTest {
        val model = model()
        model.openShared("Дюна https://www.kinopoisk.ru/film/409424/")

        val state = model.state.value
        assertEquals(Screen.Results, state.screen)
        assertEquals("Dune", state.search!!.movie!!.original)
        val best = state.search.ranked(state.settings.preferences).best!!

        model.send(best)
        assertEquals(SendState.Done(AddResult.SAVED, hash), model.state.value.sends[best.torrent.key])
        assertEquals(hash, model.state.value.recents.single().sent!!.hash)

        model.undo(best)
        assertTrue(model.state.value.sends.isEmpty())
        assertEquals(null, model.state.value.recents.single().sent)

        assertTrue(model.leaveOrBack())
        assertEquals(Screen.Home, model.state.value.screen)
    }

    @Test
    fun wrongFilmSearchesAgainAndBackReturnsToTheReleases() = runTest {
        val model = model()
        model.openShared("https://www.kinopoisk.ru/film/409424/")
        model.wrongMovie()
        assertEquals(Screen.Choose("Дюна", isOther = true), model.state.value.screen)
        wikidataIsUp = false
        model.back()
        model.wrongMovie()
        assertEquals(Screen.Choose("Дюна", failed = true), model.state.value.screen)
        model.back()
        assertEquals(Screen.Results, model.state.value.screen)
    }

    @Test
    fun searchStillWorksWithoutWikidata() = runTest {
        wikidataIsUp = false
        val model = model()
        model.find("Дюна")
        assertEquals(Screen.Choose("Дюна", failed = true), model.state.value.screen)
        model.findAsIs("Дюна")
        assertEquals(1, model.state.value.search!!.releases.size)
    }
}

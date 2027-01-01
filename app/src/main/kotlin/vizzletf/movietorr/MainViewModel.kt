package vizzletf.movietorr

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import movietorr.core.AddResult
import movietorr.core.Filters
import movietorr.core.Http
import movietorr.core.HttpException
import movietorr.core.JacRed
import movietorr.core.Movie
import movietorr.core.NameQuery
import movietorr.core.PageTitle
import movietorr.core.Release
import movietorr.core.ServerFile
import movietorr.core.SharedText
import movietorr.core.TorrServer
import movietorr.core.Wikidata

class MainViewModel @JvmOverloads constructor(app: Application, private val http: Http = Net()) :
    AndroidViewModel(app), Actions {

    private val store = Store(app)
    private val mutableState = MutableStateFlow(UiState(settings = store.settings, recents = store.recents))
    val state: StateFlow<UiState> = mutableState

    private val effectChannel = Channel<Effect>(Channel.BUFFERED)
    val effects = effectChannel.receiveAsFlow()

    private var searching: Job? = null
    private var openedFromShare = false

    private val now get() = state.value
    private val source get() = JacRed(http, now.settings.source)
    private val server get() = TorrServer(http, now.settings.torrServer)
    private val wikidata get() = Wikidata(http, russian = Locale.getDefault().language == "ru")

    fun openShared(text: String) {
        openedFromShare = true
        start(text)
    }

    override fun find(text: String) {
        openedFromShare = false
        start(text)
    }

    private fun start(text: String) {
        if (text.isBlank()) return
        val shared = SharedText.parse(text)
        searching?.cancel()
        show(Screen.Home, Screen.Choose(text.trim(), loading = true))
        searching = viewModelScope.launch {
            try {
                val known = shared.known?.let { wikidata.byLink(it) }
                when {
                    known != null -> open(known, emptyList(), text)
                    shared.isPost -> show(Screen.Home, Screen.Lines(shared.lines))
                    else -> identify(shared.lines.firstOrNull() ?: pageTitle(shared.url) ?: text)
                }
            } catch (_: IOException) {
                show(Screen.Home, Screen.Choose(shared.lines.firstOrNull() ?: text.trim(), failed = true))
            } catch (_: SerializationException) {
                show(Screen.Home, Screen.Choose(shared.lines.firstOrNull() ?: text.trim(), failed = true))
            }
        }
    }

    private suspend fun pageTitle(url: String?): String? = url?.let {
        try {
            PageTitle.find(http.get(it))
        } catch (_: IOException) {
            null
        }
    }

    private suspend fun identify(line: String) {
        val query = NameQuery.of(line)
        val movies = wikidata.byName(query)
        val exact = movies.filter { it.answers(query) }
        val sure = exact.singleOrNull() ?: exact.filter { it.year != null }.singleOrNull()
        if (sure != null) open(sure, movies - sure, query.name) else show(Screen.Home, Screen.Choose(query.name, movies))
    }

    override fun pick(movie: Movie) {
        val others = (now.screen as? Screen.Choose)?.movies.orEmpty() - movie
        open(movie, others, movie.name)
    }

    override fun findAsIs(text: String) {
        mutableState.update { it.copy(search = Search(text, movie = null)) }
        show(Screen.Home, Screen.Results)
        load()
    }

    override fun wrongMovie() {
        val search = now.search ?: return
        val text = search.movie?.name ?: search.text
        if (search.others.isNotEmpty()) return push(Screen.Choose(text, search.others))
        val waiting = Screen.Choose(text, loading = true)
        push(waiting)
        viewModelScope.launch {
            val answer = try {
                Screen.Choose(text, wikidata.byName(NameQuery(text, null)).filter { it.id != search.movie?.id }, isOther = true)
            } catch (_: IOException) {
                Screen.Choose(text, failed = true)
            } catch (_: SerializationException) {
                Screen.Choose(text, failed = true)
            }
            mutableState.update { if (it.screen === waiting) it.copy(stack = it.stack.dropLast(1) + answer) else it }
        }
    }

    private fun open(movie: Movie, others: List<Movie>, text: String) {
        val before = now.recents.firstOrNull { it.movie.id == movie.id }
        saveRecents(listOf(Recent(movie, System.currentTimeMillis(), before?.sent)) + (now.recents - setOfNotNull(before)))
        mutableState.update { it.copy(search = Search(text, movie, others)) }
        show(Screen.Home, Screen.Results)
        load()
    }

    override fun retry() {
        when (val screen = now.screen) {
            is Screen.Choose -> start(screen.text)
            else -> load()
        }
    }

    private fun load() {
        val search = now.search ?: return
        mutableState.update { it.copy(search = search.copy(loading = true, releases = emptyList(), isSilent = false)) }
        searching?.cancel()
        searching = viewModelScope.launch {
            val found = if (search.movie == null) source.search(search.text) else source.search(search.movie)
            mutableState.update { state ->
                val loaded = state.search!!.copy(loading = false, releases = found.releases, isSilent = found.server == null)
                state.copy(search = loaded.copy(season = loaded.season ?: loaded.seasons().singleOrNull()))
            }
        }
    }

    override fun season(number: Int) = mutableState.update { it.copy(search = it.search?.copy(season = number)) }

    override fun filters(filters: Filters) = mutableState.update { it.copy(search = it.search?.copy(filters = filters)) }

    override fun details(release: Release) = push(Screen.Details(release))

    override fun send(release: Release) {
        viewModelScope.launch { sendNow(release) }
    }

    private suspend fun sendNow(release: Release): SendState.Done? {
        val key = release.torrent.key
        when (val current = now.sends[key]) {
            is SendState.Done -> return current
            is SendState.Working -> return null
            else -> Unit
        }
        setSend(key, SendState.Working)
        return try {
            val movie = now.search?.movie
            val added = server.add(release.torrent)
            val done = SendState.Done(added.result, added.hash)
            setSend(key, done)
            if (movie != null) setSent(movie.id, Sent(release.torrent.title, added.hash, System.currentTimeMillis()))
            done
        } catch (e: HttpException) {
            setSend(key, SendState.Failed(if (e.code == 401) R.string.server_login else R.string.server_error))
            null
        } catch (_: IOException) {
            setSend(key, SendState.Failed(R.string.server_silent))
            null
        } catch (_: SerializationException) {
            setSend(key, SendState.Failed(R.string.server_error))
            null
        }
    }

    override fun undo(release: Release) {
        val done = now.sends[release.torrent.key] as? SendState.Done ?: return
        if (done.result != AddResult.ALREADY_THERE) remove(done.hash)
    }

    override fun forget(recent: Recent) {
        recent.sent?.let { remove(it.hash) }
    }

    private fun remove(hash: String) {
        viewModelScope.launch {
            try {
                server.remove(hash)
                mutableState.update { state ->
                    state.copy(sends = state.sends.filterValues { (it as? SendState.Done)?.hash != hash })
                }
                saveRecents(now.recents.map { if (it.sent?.hash == hash) it.copy(sent = null) else it })
            } catch (_: IOException) {
                effectChannel.send(Effect.Message(R.string.server_silent))
            }
        }
    }

    override fun watch(release: Release) {
        viewModelScope.launch {
            val done = sendNow(release) ?: return@launch
            val files = try {
                server.videos(done.hash)
            } catch (_: IOException) {
                effectChannel.send(Effect.Message(R.string.server_silent))
                return@launch
            }
            when (files.size) {
                0 -> effectChannel.send(Effect.Message(R.string.no_files_yet))
                1 -> play(done.hash, files.single())
                else -> mutableState.update { it.copy(episodes = Episodes(done.hash, files)) }
            }
        }
    }

    override fun play(hash: String, file: ServerFile) {
        closeEpisodes()
        effectChannel.trySend(Effect.Open(server.streamUrl(hash, file), "video/*", R.string.no_player))
    }

    override fun closeEpisodes() = mutableState.update { it.copy(episodes = null) }

    override fun openMagnet(release: Release) {
        effectChannel.trySend(Effect.Open(release.torrent.link, noApp = R.string.no_torrent_app))
    }

    override fun shareMagnet(release: Release) {
        effectChannel.trySend(Effect.Share("${release.torrent.title}\n${release.torrent.link}"))
    }

    override fun copyMagnet(release: Release) {
        effectChannel.trySend(Effect.Copy(release.torrent.link))
    }

    override fun copyHash(release: Release) {
        release.torrent.hash?.let { effectChannel.trySend(Effect.Copy(it)) }
    }

    override fun openPage(release: Release) {
        effectChannel.trySend(Effect.Open(release.torrent.url, noApp = R.string.no_browser))
    }

    override fun openSettings() = push(Screen.Settings)

    override fun change(settings: Settings) {
        val before = now.settings
        store.settings = settings
        mutableState.update {
            it.copy(
                settings = settings,
                serverCheck = it.serverCheck.takeIf { settings.torrServer == before.torrServer },
                sourceCheck = it.sourceCheck.takeIf { settings.source == before.source },
            )
        }
    }

    override fun checkServer() {
        mutableState.update { it.copy(serverCheck = Check.Working) }
        viewModelScope.launch {
            val check = try {
                Check.Good(server.version().trim().take(40))
            } catch (_: IOException) {
                Check.Bad
            }
            mutableState.update { it.copy(serverCheck = check) }
        }
    }

    override fun checkSource() {
        mutableState.update { it.copy(sourceCheck = Check.Working) }
        viewModelScope.launch {
            val check = source.search("Dune").server?.let(Check::Good) ?: Check.Bad
            mutableState.update { it.copy(sourceCheck = check) }
        }
    }

    override fun back() {
        leaveOrBack()
    }

    /** True when the reader came from another app and goes back to it. */
    fun leaveOrBack(): Boolean {
        val leaves = openedFromShare && now.stack.size == 2
        if (leaves) openedFromShare = false
        if (now.stack.size == 2) searching?.cancel()
        mutableState.update { if (it.stack.size > 1) it.copy(stack = it.stack.dropLast(1)) else it }
        return leaves
    }

    private fun show(vararg screens: Screen) = mutableState.update { it.copy(stack = screens.toList()) }

    private fun push(screen: Screen) = mutableState.update { it.copy(stack = it.stack + screen) }

    private fun setSend(key: String, send: SendState) = mutableState.update { it.copy(sends = it.sends + (key to send)) }

    private fun setSent(movieId: String, sent: Sent) =
        saveRecents(now.recents.map { if (it.movie.id == movieId) it.copy(sent = sent) else it })

    private fun saveRecents(recents: List<Recent>) {
        val kept = recents.take(MAX_RECENTS)
        store.recents = kept
        mutableState.update { it.copy(recents = kept) }
    }

    private companion object {
        const val MAX_RECENTS = 30
    }
}

package vizzletf.movietorr

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import movietorr.core.AddResult
import movietorr.core.Filters
import movietorr.core.Finder
import movietorr.core.Found
import movietorr.core.HttpException
import movietorr.core.JacRed
import movietorr.core.Movie
import movietorr.core.Ranker
import movietorr.core.Release
import movietorr.core.ServerFile
import movietorr.core.Torrent
import movietorr.core.Watch

class MainViewModel(app: Application) : AndroidViewModel(app), Actions {
    private val shared = app as MovieTorr
    private val store = shared.store
    private val sender = shared.sender

    private val mutableState = MutableStateFlow(UiState(store.saved.value))
    val state: StateFlow<UiState> = mutableState

    private val effectChannel = Channel<Effect>(Channel.BUFFERED)
    val effects = effectChannel.receiveAsFlow()

    private var searching: Job? = null
    private var openedFromShare = false
    private var networkAnswer: CompletableDeferred<Unit>? = null

    private val now get() = state.value
    private val source get() = JacRed(shared.http, now.settings.source)
    private val finder get() = Finder(shared.http, russian = Locale.getDefault().language == "ru")

    init {
        viewModelScope.launch { store.saved.collect { saved -> mutableState.update { it.copy(saved = saved) } } }
    }

    /** The system may hold background work back for days, so the open app catches up. */
    fun onStart() {
        refreshPermissions()
        viewModelScope.launch { withContext(shared.parsing) { shared.watcher.check() } }
        if (now.saved.queue.isNotEmpty()) {
            viewModelScope.launch {
                try {
                    flush()
                } catch (_: IOException) {
                    // it stays in the queue, and the queue is on the screen
                }
            }
        }
    }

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
        searching?.cancel()
        show(Screen.Home, Screen.Choose(text.trim(), loading = true))
        searching = viewModelScope.launch {
            try {
                when (val found = withContext(shared.parsing) { finder.find(text) }) {
                    is Found.Film -> open(Search(found.text, found.movie, found.others))
                    is Found.Lines -> show(Screen.Home, Screen.Lines(found.lines))
                    is Found.Several -> show(Screen.Home, Screen.Choose(found.text, found.movies))
                }
            } catch (_: IOException) {
                show(Screen.Home, Screen.Choose(text.trim(), failed = true))
            }
        }
    }

    override fun pick(movie: Movie) {
        val others = (now.screen as? Screen.Choose)?.movies.orEmpty() - movie
        open(Search(movie.name, movie, others))
    }

    override fun findAsIs(text: String) {
        mutableState.update { it.copy(search = Search(text, movie = null)) }
        show(Screen.Home, Screen.Results)
        load()
    }

    override fun wrongMovie() {
        val search = now.search ?: return
        val movie = search.movie ?: return
        if (search.others.isNotEmpty()) return push(Screen.Choose(movie.name, search.others))
        val waiting = Screen.Choose(movie.name, loading = true)
        push(waiting)
        viewModelScope.launch {
            val answer = try {
                val others = withContext(shared.parsing) { finder.others(movie, movie.name) }
                Screen.Choose(movie.name, others, isOther = true)
            } catch (_: IOException) {
                Screen.Choose(movie.name, failed = true)
            }
            mutableState.update { if (it.screen === waiting) it.copy(stack = it.stack.dropLast(1) + answer) else it }
        }
    }

    private fun open(search: Search) {
        val movie = search.movie ?: return
        store.update { saved ->
            val before = saved.recents.firstOrNull { it.movie.id == movie.id }
            val recent = Recent(movie, System.currentTimeMillis(), before?.sent)
            saved.copy(recents = (listOf(recent) + (saved.recents - setOfNotNull(before))).take(MAX_RECENTS))
        }
        mutableState.update { it.copy(search = search) }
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
            askForNetwork(isNeeded = now.settings.source.isNotBlank())
            val found = withContext(shared.parsing) {
                if (search.movie == null) source.search(search.text) else source.search(search.movie)
            }
            mutableState.update { state ->
                val loaded = state.search!!.copy(loading = false, releases = found.releases, isSilent = found.server == null)
                val seasons = loaded.seasons()
                val only = when {
                    // nothing is out, so the first season is the one to wait for
                    found.server != null && seasons.isEmpty() && loaded.movie?.isSeries == true &&
                        found.releases.none { Ranker.matches(it, loaded.movie) } -> 1
                    else -> seasons.filter { it <= loaded.lastOut }.singleOrNull()
                }
                state.copy(search = loaded.copy(season = loaded.season ?: only)).withWatchedFilters()
            }
        }
    }

    override fun season(number: Int) =
        mutableState.update { it.copy(search = it.search?.copy(season = number)).withWatchedFilters() }

    /** The chips show the conditions of the wait, so that a change of one keeps the others. */
    private fun UiState.withWatchedFilters() = watch?.let { copy(search = search?.copy(filters = it.filters)) } ?: this

    override fun filters(filters: Filters) {
        mutableState.update { it.copy(search = it.search?.copy(filters = filters)) }
        val search = now.search ?: return
        // with conditions that a release on the screen meets there is nothing to wait for: the wait keeps its own
        val watch = now.watch?.copy(filters = filters) ?: return
        if (watch.episode > 0 || !watch.isOut(search.releases, now.settings.preferences)) await()
    }

    override fun sieve(sieve: Sieve) = mutableState.update { it.copy(search = it.search?.copy(sieve = sieve)) }

    /** Waits for what the screen shows, from now on. A second call starts the wait over with other filters. */
    override fun await() {
        val search = now.search ?: return
        val movie = search.movie ?: return
        val watch = Watch(movie, search.season, search.filters, checkedAt = System.currentTimeMillis())
            .startingFrom(search.releases, now.settings.preferences)
        val isNew = now.watch == null
        store.update { saved -> saved.copy(watches = saved.watches.filter { it.key != watch.key } + watch) }
        if (isNew && !now.hasNotifications) effectChannel.trySend(Effect.AskNotifications)
    }

    override fun stopWaiting() {
        val key = now.watch?.key ?: return
        store.update { saved -> saved.copy(watches = saved.watches.filter { it.key != key }) }
    }

    override fun openWatch(key: String) {
        val watch = now.saved.watches.firstOrNull { it.key == key } ?: return
        openedFromShare = false
        // read news is not news, and a wait that came true is over
        store.update { saved ->
            saved.copy(watches = saved.watches.mapNotNull { if (it.key != key) it else if (it.isDone) null else it.copy(news = null) })
        }
        open(Search(watch.movie.name, watch.movie, season = watch.season, filters = watch.filters))
    }

    override fun turnOnNotifications() {
        effectChannel.trySend(Effect.OpenNotificationSettings)
    }

    override fun details(release: Release) = push(Screen.Details(release))

    override fun showFiles(release: Release) {
        val waiting = Files(release.torrent.key)
        mutableState.update { it.copy(files = waiting) }
        viewModelScope.launch {
            val files = withServer { sender.files(release.torrent) }
            if (files?.isEmpty() == true) effectChannel.send(Effect.Message(R.string.no_files_yet))
            mutableState.update { state ->
                if (state.files === waiting) state.copy(files = waiting.copy(list = files).takeIf { !files.isNullOrEmpty() }) else state
            }
        }
    }

    override fun send(release: Release) {
        viewModelScope.launch { sendNow(release.torrent, now.search?.movie) }
    }

    private suspend fun sendNow(torrent: Torrent, movie: Movie?): SendState.Done? {
        when (val current = now.sends[torrent.key]) {
            is SendState.Done -> return current
            is SendState.Working -> return null
            else -> Unit
        }
        setSend(torrent.key, SendState.Working)
        askForNetwork()
        val result = try {
            sender.send(torrent, movie).let { SendState.Done(it.result, it.hash) }
        } catch (e: IOException) {
            SendState.Failed(reason(e), isSilent = e !is HttpException)
        }
        setSend(torrent.key, result)
        return result as? SendState.Done
    }

    override fun undo(release: Release) {
        val done = now.sends[release.torrent.key] as? SendState.Done ?: return
        if (done.result != AddResult.ALREADY_THERE) remove(done.hash)
    }

    override fun sendLater(release: Release) {
        mutableState.update { it.copy(sends = it.sends - release.torrent.key) }
        sender.queue(release.torrent, now.search?.movie)
    }

    override fun cancelQueued(key: String) = sender.cancel(key)

    override fun sendQueued() {
        viewModelScope.launch { withServer { flush() }?.let { effectChannel.send(Effect.Message(R.string.sent)) } }
    }

    private suspend fun flush() {
        sender.flush()
        mutableState.update { state -> state.copy(sends = state.sends.filterValues { it !is SendState.Failed }) }
    }

    override fun sendAgain(recent: Recent) {
        val sent = recent.sent ?: return
        // the magnet of the first time may be gone, its hash is enough
        val torrent = Torrent(emptyList(), sent.title, "magnet:?xt=urn:btih:${sent.hash}", null, 0, sent.hash)
        mutableState.update { it.copy(sends = it.sends - torrent.key) }
        viewModelScope.launch {
            val done = sendNow(torrent, recent.movie)
            val failed = now.sends[torrent.key] as? SendState.Failed
            val text = when {
                done?.result == AddResult.ALREADY_THERE -> R.string.already_there
                done != null -> R.string.sent
                else -> failed?.reason ?: return@launch
            }
            effectChannel.send(Effect.Message(text))
        }
    }

    override fun forget(recent: Recent) {
        recent.sent?.let { remove(it.hash) }
    }

    private fun remove(hash: String) {
        viewModelScope.launch {
            withServer { sender.remove(hash) } ?: return@launch
            mutableState.update { state ->
                state.copy(sends = state.sends.filterValues { (it as? SendState.Done)?.hash != hash })
            }
        }
    }

    override fun watch(release: Release) {
        val key = release.torrent.key
        val stack = now.stack
        viewModelScope.launch {
            val done = sendNow(release.torrent, now.search?.movie) ?: return@launch
            mutableState.update { it.copy(opening = key) }
            val files = withServer { sender.videos(done.hash) }
            mutableState.update { if (it.opening == key) it.copy(opening = null) else it }
            when {
                // the reader went on to something else
                files == null || now.stack !== stack -> Unit
                files.isEmpty() -> effectChannel.send(Effect.Message(R.string.no_files_yet))
                files.size == 1 -> play(done.hash, files.single())
                else -> mutableState.update { it.copy(episodes = Episodes(done.hash, files)) }
            }
        }
    }

    override fun play(hash: String, file: ServerFile) {
        closeEpisodes()
        effectChannel.trySend(Effect.Open(sender.streamUrl(hash, file), "video/*", Helper.PLAYER))
    }

    override fun closeEpisodes() = mutableState.update { it.copy(episodes = null) }

    override fun openMagnet(release: Release) {
        effectChannel.trySend(Effect.Open(release.torrent.link, helper = Helper.TORRENTS))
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
        effectChannel.trySend(Effect.Open(release.torrent.url))
    }

    fun lacks(helper: Helper) = mutableState.update { it.copy(missing = helper) }

    override fun install(helper: Helper) {
        closeMissing()
        effectChannel.trySend(Effect.Open(helper.page))
    }

    override fun closeMissing() = mutableState.update { it.copy(missing = null) }

    override fun openSettings() = push(Screen.Settings)

    override fun openLanguage() {
        effectChannel.trySend(Effect.OpenLanguage)
    }

    override fun change(settings: Settings) {
        val before = now.settings
        store.update { it.copy(settings = settings) }
        mutableState.update {
            it.copy(
                serverCheck = it.serverCheck.takeIf { settings.torrServer == before.torrServer },
                sourceCheck = it.sourceCheck.takeIf { settings.source == before.source },
            )
        }
    }

    override fun checkServer() {
        mutableState.update { it.copy(serverCheck = Check.Working) }
        viewModelScope.launch {
            askForNetwork()
            val check = try {
                Check.Good(sender.version().trim().take(40))
            } catch (e: IOException) {
                Check.Bad(reason(e))
            }
            mutableState.update { if (it.serverCheck == Check.Working) it.copy(serverCheck = check) else it }
        }
    }

    override fun checkSource() {
        mutableState.update { it.copy(sourceCheck = Check.Working) }
        viewModelScope.launch {
            askForNetwork(isNeeded = now.settings.source.isNotBlank())
            val found = withContext(shared.parsing) { source.search("Dune") }
            val check = found.server?.let(Check::Good) ?: Check.Bad(R.string.check_bad)
            mutableState.update { if (it.sourceCheck == Check.Working) it.copy(sourceCheck = check) else it }
        }
    }

    /** Runs [call] and tells the reader when TorrServer fails; null then. */
    private suspend fun <T> withServer(call: suspend () -> T): T? {
        askForNetwork()
        return try {
            call()
        } catch (e: IOException) {
            effectChannel.send(Effect.Message(reason(e)))
            null
        }
    }

    private fun reason(e: IOException): Int = when {
        e is HttpException -> if (e.code == 401) R.string.server_login else R.string.server_error
        lacksLocalNetwork() -> R.string.server_forbidden
        else -> R.string.server_silent
    }

    // since Android 17 an app reaches devices at home only with the consent of the reader
    private fun lacksLocalNetwork() = hasLocalNetworkPermission && ContextCompat.checkSelfPermission(
        shared,
        Manifest.permission.ACCESS_LOCAL_NETWORK,
    ) != PackageManager.PERMISSION_GRANTED

    /** Waits for the answer to the system's question, if it has to be asked. Once refused, it is not repeated. */
    private suspend fun askForNetwork(isNeeded: Boolean = true) {
        if (!isNeeded || networkAnswer?.isCompleted == true || !lacksLocalNetwork()) return
        val answer = networkAnswer ?: CompletableDeferred<Unit>().also {
            networkAnswer = it
            effectChannel.send(Effect.AskLocalNetwork)
        }
        answer.await()
    }

    fun onLocalNetworkAnswer() {
        networkAnswer?.complete(Unit)
    }

    fun refreshPermissions() = mutableState.update {
        it.copy(hasNotifications = NotificationManagerCompat.from(shared).areNotificationsEnabled())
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

    private companion object {
        const val MAX_RECENTS = 30

        @get:ChecksSdkIntAtLeast(api = 37)
        val hasLocalNetworkPermission get() = Build.VERSION.SDK_INT >= 37
    }
}

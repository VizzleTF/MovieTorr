package vizzletf.movietorr

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import movietorr.core.Added
import movietorr.core.Http
import movietorr.core.HttpException
import movietorr.core.Movie
import movietorr.core.ServerFile
import movietorr.core.Torrent
import movietorr.core.TorrServer

/** Everything that goes to TorrServer and is remembered about it. Each call throws IOException without an answer. */
class Sender(private val http: Http, private val store: Store) {
    private val flushing = Mutex()
    // the file list takes a torrent off the server again, and must not do that to one being saved
    private val talking = Mutex()
    private val server get() = TorrServer(http, store.saved.value.settings.torrServer)

    suspend fun version(): String = server.version()

    suspend fun files(torrent: Torrent): List<ServerFile> = talking.withLock { server.files(torrent) }

    suspend fun videos(hash: String): List<ServerFile> = server.videos(hash)

    fun streamUrl(hash: String, file: ServerFile): String = server.streamUrl(hash, file)

    suspend fun send(torrent: Torrent, movie: Movie?): Added {
        val added = talking.withLock { server.add(torrent, movie?.poster) }
        val sent = Sent(torrent.title, added.hash, System.currentTimeMillis())
        store.update { saved ->
            saved.copy(
                recents = saved.recents.map { if (it.movie.id == movie?.id) it.copy(sent = sent) else it },
                queue = saved.queue.filter { it.torrent.key != torrent.key },
            )
        }
        return added
    }

    suspend fun remove(hash: String) {
        server.remove(hash)
        store.update { saved ->
            saved.copy(recents = saved.recents.map { if (it.sent?.hash == hash) it.copy(sent = null) else it })
        }
    }

    fun queue(torrent: Torrent, movie: Movie?) = store.update { saved ->
        saved.copy(queue = saved.queue.filter { it.torrent.key != torrent.key } + Queued(torrent, movie))
    }

    fun cancel(key: String) = store.update { saved -> saved.copy(queue = saved.queue.filter { it.torrent.key != key }) }

    /** Sends what waits, one after another. What the server turns down does not hold up the rest. */
    suspend fun flush() = flushing.withLock {
        var refusal: HttpException? = null
        for (queued in store.saved.value.queue) {
            // cancelled while the ones before it were on their way
            if (queued !in store.saved.value.queue) continue
            try {
                send(queued.torrent, queued.movie)
            } catch (e: HttpException) {
                refusal = e
            }
        }
        refusal?.let { throw it }
    }
}

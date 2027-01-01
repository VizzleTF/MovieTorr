package vizzletf.movietorr

import android.app.Application
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import movietorr.core.Http

/** Holds what the screens and the background checks share. */
class MovieTorr : Application() {
    val store by lazy { Store(this) }
    val sender by lazy { Sender(http, store) }
    val watcher by lazy { Watcher(http, store, Notifier(this)::tell) }

    // tests put their own in place
    var http: Http = Net()
    var parsing: CoroutineDispatcher = Dispatchers.Default

    override fun onCreate() {
        super.onCreate()
        MainScope().launch {
            store.saved.map { saved -> saved.watches.any { !it.isDone } }.distinctUntilChanged()
                .collect { CheckWorker.schedule(this@MovieTorr, it) }
        }
        MainScope().launch {
            store.saved.map { it.queue.isNotEmpty() }.distinctUntilChanged()
                .collect { SendWorker.schedule(this@MovieTorr, it) }
        }
    }
}

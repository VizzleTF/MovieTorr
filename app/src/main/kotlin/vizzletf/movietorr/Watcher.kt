package vizzletf.movietorr

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import movietorr.core.Http
import movietorr.core.JacRed
import movietorr.core.Watch

class Watcher(private val http: Http, private val store: Store, private val tell: (Watch) -> Unit) {
    private val checking = Mutex()

    /** Checks what was not checked lately, the oldest first. False when the source was silent. */
    suspend fun check(): Boolean = checking.withLock {
        val due = store.saved.value.watches
            .filter { !it.isDone && System.currentTimeMillis() - it.checkedAt > PAUSE }
            .sortedBy { it.checkedAt }
        due.map { check(it) }.all { it }
    }

    private suspend fun check(watch: Watch): Boolean {
        val settings = store.saved.value.settings
        val found = JacRed(http, settings.source).search(watch.movie)
        val checked = watch.checked(found, settings.preferences, System.currentTimeMillis())
        // the reader may have changed or dropped it meanwhile
        if (watch in store.saved.value.watches) {
            // first the notice: when the process dies in between, a second one only replaces it
            if (checked.news != null && checked.news != watch.news) tell(checked)
            store.update { saved -> saved.copy(watches = saved.watches.map { if (it == watch) checked else it }) }
        }
        return found.server != null
    }

    private companion object {
        // less than the 12 hours between background checks
        const val PAUSE = 10 * 60 * 60 * 1000L
    }
}

package vizzletf.movietorr

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import movietorr.core.Movie
import movietorr.core.Preferences
import movietorr.core.Torrent
import movietorr.core.Watch

enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Serializable
data class Settings(
    val ready: Boolean = false,
    val preferences: Preferences = Preferences(),
    val torrServer: String = "",
    /** Empty means the public JacRed servers. */
    val source: String = "",
    val theme: ThemeMode = ThemeMode.SYSTEM,
)

@Serializable
data class Sent(val title: String, val hash: String, val at: Long)

@Serializable
data class Recent(val movie: Movie, val openedAt: Long, val sent: Sent? = null)

/** A release that waits until TorrServer answers. */
@Serializable
data class Queued(val torrent: Torrent, val movie: Movie? = null)

data class Saved(
    val settings: Settings = Settings(),
    val recents: List<Recent> = emptyList(),
    val watches: List<Watch> = emptyList(),
    val queue: List<Queued> = emptyList(),
)

/** The only owner of saved data: the screens and the background checks change it at the same time. */
class Store(context: Context) {
    private val file = context.getSharedPreferences("movietorr", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val state = MutableStateFlow(
        Saved(
            read("settings") ?: Settings(),
            read("recents") ?: emptyList(),
            read("watches") ?: emptyList(),
            read("queue") ?: emptyList(),
        ),
    )
    val saved: StateFlow<Saved> = state

    @Synchronized
    fun update(change: (Saved) -> Saved) {
        val before = state.value
        val after = change(before)
        file.edit {
            write("settings", before.settings, after.settings)
            write("recents", before.recents, after.recents)
            write("watches", before.watches, after.watches)
            write("queue", before.queue, after.queue)
        }
        state.value = after
    }

    private inline fun <reified T> SharedPreferences.Editor.write(key: String, before: T, after: T) {
        if (before != after) putString(key, json.encodeToString(after))
    }

    private inline fun <reified T> read(key: String): T? = try {
        file.getString(key, null)?.let { json.decodeFromString<T>(it) }
    } catch (e: SerializationException) {
        Log.w("MovieTorr", "$key: $e")
        null
    }
}

package vizzletf.movietorr

import android.content.Context
import androidx.core.content.edit
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import movietorr.core.Movie
import movietorr.core.Preferences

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

class Store(context: Context) {
    private val file = context.getSharedPreferences("movietorr", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    var settings: Settings
        get() = read("settings") ?: Settings()
        set(value) = file.edit { putString("settings", json.encodeToString(value)) }

    var recents: List<Recent>
        get() = read("recents") ?: emptyList()
        set(value) = file.edit { putString("recents", json.encodeToString(value)) }

    private inline fun <reified T> read(key: String): T? = try {
        file.getString(key, null)?.let { json.decodeFromString<T>(it) }
    } catch (_: SerializationException) {
        null
    }
}

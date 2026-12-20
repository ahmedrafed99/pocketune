package app.pocketune.library

import app.pocketune.util.Prefs
import app.pocketune.util.Signal
import org.json.JSONObject

data class Playlist(val url: String, val name: String)

/** Playlist links that were added, so they can be synced again. */
object Playlists {
    val changed = Signal()

    val all: List<Playlist>
        get() = json().let { saved -> saved.keys().asSequence().map { Playlist(it, saved.getString(it)) }.toList() }

    fun isPlaylist(url: String) = "/playlist" in url || "/sets/" in url

    @Synchronized
    fun save(url: String, name: String) = store(json().put(url, name))

    @Synchronized
    fun forget(url: String) = store(json().apply { remove(url) })

    private fun json() = JSONObject(Prefs.playlists.ifEmpty { "{}" })

    private fun store(updated: JSONObject) {
        Prefs.playlists = updated.toString()
        changed.emit()
    }
}

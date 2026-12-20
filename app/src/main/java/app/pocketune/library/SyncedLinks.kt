package app.pocketune.library

import app.pocketune.util.Prefs
import app.pocketune.util.Signal
import org.json.JSONObject

data class SyncedLink(val url: String, val name: String)

/** Online playlist links that were added, so they can be synced again. */
object SyncedLinks {
    val changed = Signal()

    val all: List<SyncedLink>
        get() = json().let { saved -> saved.keys().asSequence().map { SyncedLink(it, saved.getString(it)) }.toList() }

    fun isPlaylist(url: String) = "/playlist" in url || "/sets/" in url

    @Synchronized
    fun save(url: String, name: String) = store(json().put(url, name))

    @Synchronized
    fun forget(url: String) = store(json().apply { remove(url) })

    private fun json() = JSONObject(Prefs.syncedLinks.ifEmpty { "{}" })

    private fun store(updated: JSONObject) {
        Prefs.syncedLinks = updated.toString()
        changed.emit()
    }
}

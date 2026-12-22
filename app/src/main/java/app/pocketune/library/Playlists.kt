package app.pocketune.library

import app.pocketune.util.Prefs
import app.pocketune.util.Signal
import org.json.JSONArray
import org.json.JSONObject

/** [link] is set when the playlist is filled by a synced online playlist. */
data class Playlist(
    override val id: String,
    override val name: String,
    val files: List<String> = emptyList(),
    val link: String = "",
) : Group {
    /** Its songs, most played first (ties keep their saved order), leaving out any that are gone. */
    override val tracks get() = files.mapNotNull { Library.find(it) }.sortedByDescending { PlayCounts.of(it) }
}

/** The user's own groups of songs. A song can be in several. */
object Playlists {
    val changed = Signal()

    var all: List<Playlist> = emptyList()
        private set

    fun init() {
        val array = JSONArray(Prefs.playlists.ifEmpty { "[]" })
        all = (0 until array.length()).map { array.getJSONObject(it) }.map { saved ->
            val files = saved.getJSONArray("files")
            Playlist(
                saved.getString("id"), saved.getString("name"),
                (0 until files.length()).map { files.getString(it) }, saved.optString("link"),
            )
        }
    }

    fun find(id: String) = all.firstOrNull { it.id == id }

    /** The playlist after [id] (wrapping round) that has songs, or null if [id] is not a playlist or none other has. */
    fun after(id: String): Playlist? {
        val at = all.indexOfFirst { it.id == id }
        if (at < 0) return null
        return (1 until all.size).map { all[(at + it) % all.size] }.firstOrNull { it.tracks.isNotEmpty() }
    }

    @Synchronized
    fun create(name: String): Playlist =
        Playlist(System.currentTimeMillis().toString(), name).also { save(all + it) }

    @Synchronized
    fun rename(id: String, name: String) = change(id) { it.copy(name = name) }

    @Synchronized
    fun delete(id: String) {
        PlayCounts.playlistDeleted(id)
        save(all.filter { it.id != id })
    }

    /** Puts the song in the playlist, or takes it out if it is already there. */
    @Synchronized
    fun toggle(id: String, file: String) = change(id) {
        it.copy(files = if (file in it.files) it.files - file else it.files + file)
    }

    /** Adds the songs that aren't in the playlist yet. */
    @Synchronized
    fun add(id: String, files: List<String>) = change(id) { it.copy(files = (it.files + files).distinct()) }

    @Synchronized
    fun take(id: String, files: List<String>) = change(id) { it.copy(files = it.files - files.toSet()) }

    /** Adds a newly downloaded song to the playlist that mirrors an online one. */
    @Synchronized
    fun addFromLink(link: String, name: String, file: String) {
        val existing = all.firstOrNull { it.link == link }
            ?: Playlist(System.currentTimeMillis().toString(), name, link = link).also { save(all + it) }
        change(existing.id) { it.copy(files = it.files.filter { f -> f != file } + file) }
    }

    /** Follows a song to its new file, or drops it when [new] is null. */
    @Synchronized
    fun moved(old: String, new: String?) =
        save(all.map { list -> list.copy(files = list.files.mapNotNull { if (it == old) new else it }) })

    private fun change(id: String, edit: (Playlist) -> Playlist) = save(all.map { if (it.id == id) edit(it) else it })

    private fun save(updated: List<Playlist>) {
        all = updated
        val array = JSONArray()
        updated.forEach {
            array.put(
                JSONObject().put("id", it.id).put("name", it.name)
                    .put("files", JSONArray(it.files)).put("link", it.link)
            )
        }
        Prefs.playlists = array.toString()
        changed.emit()
    }
}

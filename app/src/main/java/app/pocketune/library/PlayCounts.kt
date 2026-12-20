package app.pocketune.library

import app.pocketune.util.Prefs
import org.json.JSONObject

/** How many times the user started each song and playlist, so the most played come first. */
object PlayCounts {
    private var counts: Map<String, Int> = emptyMap()

    fun init() {
        val saved = JSONObject(Prefs.playCounts.ifEmpty { "{}" })
        counts = saved.keys().asSequence().associateWith { saved.getInt(it) }
    }

    fun of(track: Track) = counts[songKey(track.file)] ?: 0
    fun of(playlist: Playlist) = counts[listKey(playlist.id)] ?: 0

    @Synchronized
    fun played(track: Track) = bump(songKey(track.file))

    @Synchronized
    fun played(playlist: Playlist) = bump(listKey(playlist.id))

    /** Keeps a song's count when its file gets a new name; [new] null drops it. */
    @Synchronized
    fun songMoved(old: String, new: String?) {
        val count = counts[songKey(old)] ?: return
        save(counts - songKey(old) + if (new == null) emptyMap() else mapOf(songKey(new) to count))
    }

    @Synchronized
    fun playlistDeleted(id: String) = save(counts - listKey(id))

    private fun bump(key: String) = save(counts + (key to (counts[key] ?: 0) + 1))

    private fun save(updated: Map<String, Int>) {
        counts = updated
        Prefs.playCounts = JSONObject(updated).toString()
    }

    private fun songKey(file: String) = "song:$file"
    private fun listKey(id: String) = "list:$id"
}

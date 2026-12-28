package app.pocketune.ui

import android.app.Activity
import app.pocketune.library.Library
import app.pocketune.library.Playlists
import app.pocketune.library.Tag
import app.pocketune.library.deleteSong
import app.pocketune.library.tagged

/** What can be done to one song, from its tooltip or its page. Each does nothing once the song is gone. */

fun renameSong(activity: Activity, file: String) {
    val track = Library.find(file) ?: return
    askName(activity, "Rename song", track.title, "Song name") { name ->
        Library.find(file)?.let { Library.update(it.copy(title = name)) }
    }
}

/** A blank value removes the tag. */
fun askTag(activity: Activity, file: String, tag: Tag) {
    val track = Library.find(file) ?: return
    askName(activity, tag.title, track.tags[tag].orEmpty(), "Such as ${tag.example}", allowEmpty = true) { value ->
        Library.find(file)?.let { Library.update(it.tagged(mapOf(tag to value))) }
    }
}

fun confirmDeleteSong(activity: Activity, file: String) {
    val track = Library.find(file) ?: return
    confirm(activity, track.title, "Delete this song from your phone?", "Delete") {
        Library.find(file)?.let { deleteSong(it) }
    }
}

/**
 * Keeps something that shows a song up to date: [changed] runs when the library or playlists
 * change, [gone] once the song is deleted. Returns what stops it.
 */
fun whileSong(file: String, gone: () -> Unit, changed: () -> Unit): () -> Unit {
    val signals = listOf(Library.changed, Playlists.changed)
    val listener: () -> Unit = { if (Library.find(file) == null) gone() else changed() }
    signals.forEach { it.add(listener) }
    return { signals.forEach { it.remove(listener) } }
}

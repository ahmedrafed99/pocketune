package app.pocketune.library

import app.pocketune.player.Player
import app.pocketune.ui.songCount

/** Songs in the playlist with this name are deleted from the phone along with it. */
const val TO_DELETE = "To delete"

private const val LISTED = 8

/** Takes a song off the phone. Main thread only. */
fun deleteSong(track: Track) {
    Player.forget(track)
    Library.remove(track)
}

/** What deleting a playlist will do, to show the user before [run]ning it. Main thread only. */
class PlaylistDeletion(playlist: Playlist) {
    private val id = playlist.id
    /** Fixed now, so only the songs the user was shown can be deleted. */
    private val doomed =
        if (playlist.link.isEmpty() && playlist.name.trim().equals(TO_DELETE, ignoreCase = true)) playlist.tracks
        else emptyList()

    val title = playlist.name
    val note = if (doomed.isEmpty()) "Its songs stay on your phone" else "Also deletes its ${songCount(doomed.size)}"
    val message = if (doomed.isEmpty()) "Delete this playlist? Its songs stay on your phone."
    else buildString {
        append("Delete this playlist AND these ${songCount(doomed.size)} from your phone?\n")
        doomed.take(LISTED).forEach { append("\n• ${it.title}") }
        if (doomed.size > LISTED) append("\n…and ${doomed.size - LISTED} more")
    }

    fun run() {
        doomed.mapNotNull { Library.find(it.file) }.forEach(::deleteSong)
        Playlists.delete(id)
    }
}

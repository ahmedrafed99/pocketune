package app.pocketune.ui

import android.app.Activity
import app.pocketune.library.Artist
import app.pocketune.library.Library

/** Ticks songs to put them under [artist]; unticking gives a song back the artist it had. */
fun showArtistSongsSheet(activity: Activity, artist: Artist) {
    // Fixed when opened, so lines don't leave the list when ticked.
    val others = Library.tracks - artist.tracks.toSet()
    val before = others.associate { it.file to it.artist }
    val note = if (others.isEmpty()) "Every song is already here" else "Tick the songs by this artist"
    val sheet = Sheet(activity, "Add to ${artist.name}", note)

    fun fill() {
        sheet.body.removeAllViews()
        others.mapNotNull { Library.find(it.file) }.forEach { song ->
            val old = before.getValue(song.file)
            val ticked = song.artist != old
            val name = if (old.isEmpty()) song.title else "${song.title} · $old"
            sheet.body.addTickLine(name, ticked) {
                Library.update(song.copy(artist = if (ticked) old else artist.name))
                fill()
            }
        }
    }
    fill()
    sheet.show()
}

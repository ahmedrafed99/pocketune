package app.pocketune.ui

import android.app.Activity
import app.pocketune.library.Library
import app.pocketune.library.Playlists
import app.pocketune.library.Tag
import app.pocketune.library.tagged

/** The [SongPanel] in a sheet, for places with no list to open it in, such as the player. */
fun showSongSheet(activity: Activity, file: String) {
    val track = Library.find(file) ?: return
    val sheet = Sheet(activity, track.title, details(track))
    val panel = SongPanel(activity, file)
    sheet.body.addView(panel.view)
    val changes = listOf(Library.changed, Playlists.changed)
    val refresh: () -> Unit = {
        if (Library.find(file) == null) sheet.dismiss() else panel.refresh()
    }
    changes.forEach { it.add(refresh) }
    sheet.onDismiss { changes.forEach { it.remove(refresh) } }
    sheet.show()
}

/** The song's tags, each set by tapping it. */
fun showTagSheet(activity: Activity, file: String) {
    val track = Library.find(file) ?: return
    val sheet = Sheet(activity, "Tags", track.title)

    fun fill() {
        sheet.body.removeAllViews()
        val song = Library.find(file) ?: return
        Tag.entries.forEach { tag ->
            val row = sheet.context.inflateRow(sheet.body)
            sheet.body.addView(row)
            row.bindRow(tag.title, song.tags[tag] ?: "Not set", "›")
            row.setOnClickListener {
                askName(activity, tag.title, song.tags[tag].orEmpty(), "Such as ${tag.example}", allowEmpty = true) {
                    Library.update(song.tagged(mapOf(tag to it)))
                    fill()
                }
            }
        }
    }
    fill()
    sheet.show()
}

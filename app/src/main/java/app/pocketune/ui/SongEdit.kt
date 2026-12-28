package app.pocketune.ui

import android.app.Activity
import android.view.LayoutInflater
import android.widget.TextView
import app.pocketune.R
import app.pocketune.library.Library
import app.pocketune.library.Playlists
import app.pocketune.library.Tag

/** Everything about a song that can be changed, each set by tapping it. */
fun showEditSheet(activity: Activity, file: String) {
    val track = Library.find(file) ?: return
    val sheet = Sheet(activity, "Edit song", details(track))

    fun fill() {
        val song = Library.find(file) ?: return
        sheet.body.removeAllViews()
        sheet.subtitle = details(song)
        fun field(name: String, value: String, action: () -> Unit) {
            val line = LayoutInflater.from(sheet.context).inflate(R.layout.field, sheet.body, false)
            line.findViewById<TextView>(R.id.field_name).text = name
            line.findViewById<TextView>(R.id.field_value).text = value
            line.setOnClickListener { action() }
            sheet.body.addView(line)
        }
        val lists = Playlists.all.filter { file in it.files }.joinToString(", ") { it.name }
        field("Name", song.title) { renameSong(activity, file) }
        field("Artist", song.artist.ifEmpty { "Not set" }) { showMoveSheet(activity, file, Destination.ARTIST) }
        field("Playlists", lists.ifEmpty { "None" }) { showMoveSheet(activity, file, Destination.PLAYLISTS) }
        Tag.entries.forEach { tag ->
            field(tag.title, song.tags[tag] ?: "Not set") { askTag(activity, file, tag) }
        }
        field("Delete", "Remove from phone") { confirmDeleteSong(activity, file) }
    }
    val stop = whileSong(file, gone = sheet::dismiss, changed = ::fill)
    sheet.onDismiss(stop)
    fill()
    sheet.show()
}

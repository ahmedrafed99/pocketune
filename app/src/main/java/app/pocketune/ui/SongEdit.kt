package app.pocketune.ui

import android.app.Activity
import app.pocketune.library.Library
import app.pocketune.library.Tag
import app.pocketune.library.tagged

/** A song's name, artist and tags, each set by tapping it. */
fun showEditSheet(activity: Activity, file: String) {
    val track = Library.find(file) ?: return
    val sheet = Sheet(activity, "Edit song", details(track))

    fun fill() {
        sheet.body.removeAllViews()
        val song = Library.find(file) ?: return
        sheet.subtitle = details(song)
        fun row(title: String, value: String, edit: () -> Unit) {
            val row = sheet.context.inflateRow(sheet.body)
            sheet.body.addView(row)
            row.bindRow(title, value, "›")
            row.setOnClickListener { edit() }
        }
        row("Name", song.title) {
            askName(activity, "Rename song", song.title, "Song name") {
                Library.update(song.copy(title = it))
                fill()
            }
        }
        row("Artist", song.artist.ifEmpty { "Not set" }) {
            askName(activity, "Artist", song.artist, "Artist name", allowEmpty = true) {
                Library.update(song.copy(artist = it))
                fill()
            }
        }
        Tag.entries.forEach { tag ->
            row(tag.title, song.tags[tag] ?: "Not set") {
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

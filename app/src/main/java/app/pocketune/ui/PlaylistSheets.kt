package app.pocketune.ui

import android.app.Activity
import android.app.AlertDialog
import android.widget.EditText
import android.widget.FrameLayout
import app.pocketune.R
import app.pocketune.library.Library
import app.pocketune.library.Playlist
import app.pocketune.library.PlaylistDeletion
import app.pocketune.library.Playlists
import app.pocketune.library.Tag
import app.pocketune.library.Track
import app.pocketune.library.deleteSong
import app.pocketune.library.tagged

/** What can be done with one song: tag it, put it in playlists, or delete it. */
fun showSongSheet(activity: Activity, track: Track) {
    val sheet = Sheet(activity, track.title, details(track))

    fun row() = sheet.context.inflateRow(sheet.body).also { sheet.body.addView(it) }

    fun fill() {
        sheet.body.removeAllViews()
        val song = Library.find(track.file) ?: return
        sheet.section("Tags")
        Tag.entries.forEach { tag ->
            row().apply {
                bindRow(tag.title, song.tags[tag] ?: "Not set", "›")
                setOnClickListener {
                    askName(activity, tag.title, song.tags[tag].orEmpty(), "Such as ${tag.example}", allowEmpty = true) {
                        Library.update(song.tagged(mapOf(tag to it)))
                        fill()
                    }
                }
            }
        }
        sheet.section("Playlists")
        row().apply {
            bindRow("New playlist", icon = R.drawable.ic_plus)
            setOnClickListener {
                askName(activity, "New playlist") { name ->
                    Playlists.toggle(Playlists.create(name).id, track.file)
                    fill()
                }
            }
        }
        Playlists.all.forEach { playlist ->
            row().apply {
                val inside = track.file in playlist.files
                bindRow(
                    playlist.name, songCount(playlist.tracks.size), if (inside) "✓" else "○",
                    covers = playlist.tracks, icon = R.drawable.ic_playlist, highlighted = inside,
                )
                setOnClickListener {
                    Playlists.toggle(playlist.id, track.file)
                    fill()
                }
            }
        }
        row().apply {
            bindRow("Delete from phone", "Removes the song everywhere", icon = R.drawable.ic_storage)
            setOnClickListener {
                sheet.dismiss()
                confirm(activity, track.title, "Delete this song from your phone?", "Delete") {
                    deleteSong(song)
                }
            }
        }
    }
    fill()
    sheet.show()
}

/** Rename or delete a playlist. */
fun showPlaylistSheet(activity: Activity, playlist: Playlist) {
    val sheet = Sheet(activity, playlist.name, songCount(playlist.tracks.size))

    fun row(title: String, note: String, icon: Int, action: () -> Unit) =
        sheet.context.inflateRow(sheet.body).apply {
            sheet.body.addView(this)
            bindRow(title, note, icon = icon)
            setOnClickListener {
                sheet.dismiss()
                action()
            }
        }

    row("Rename", "", R.drawable.ic_playlist) {
        askName(activity, "Rename playlist", playlist.name) { Playlists.rename(playlist.id, it) }
    }
    val deletion = PlaylistDeletion(playlist)
    row("Delete playlist", deletion.note, R.drawable.ic_storage) {
        confirm(activity, deletion.title, deletion.message, "Delete", action = deletion::run)
    }
    sheet.show()
}

fun askName(
    activity: Activity,
    title: String,
    current: String = "",
    hint: String = "Name, such as Night drive",
    allowEmpty: Boolean = false,
    done: (String) -> Unit,
) {
    val field = EditText(activity).apply {
        setText(current)
        this.hint = hint
        setSingleLine()
    }
    val padded = FrameLayout(activity).apply {
        setPadding(context.dp(20), 0, context.dp(20), 0)
        addView(field)
    }
    AlertDialog.Builder(activity)
        .setTitle(title)
        .setView(padded)
        .setPositiveButton("Save") { _, _ -> field.text.toString().trim().takeIf { allowEmpty || it.isNotEmpty() }?.let(done) }
        .setNegativeButton("Cancel", null)
        .show()
}

fun confirm(
    activity: Activity,
    title: String,
    message: String,
    button: String,
    declined: () -> Unit = {},
    action: () -> Unit,
): AlertDialog = AlertDialog.Builder(activity)
    .setTitle(title)
    .setMessage(message)
    .setPositiveButton(button) { _, _ -> action() }
    .setNegativeButton("Cancel") { _, _ -> declined() }
    .show()

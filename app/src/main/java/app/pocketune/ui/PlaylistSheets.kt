package app.pocketune.ui

import android.app.Activity
import android.app.AlertDialog
import android.widget.EditText
import android.widget.FrameLayout
import app.pocketune.R
import app.pocketune.library.Library
import app.pocketune.library.Playlist
import app.pocketune.library.Playlists
import app.pocketune.library.Track
import app.pocketune.player.Player

/** What can be done with one song: put it in playlists, or delete it. */
fun showSongSheet(activity: Activity, track: Track) {
    val sheet = Sheet(activity, track.title, details(track))

    fun row() = sheet.context.inflateRow(sheet.body).also { sheet.body.addView(it) }

    fun fill() {
        sheet.body.removeAllViews()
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
                    Player.forget(track)
                    Library.remove(track)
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
    row("Delete playlist", "Its songs stay on your phone", R.drawable.ic_storage) {
        confirm(activity, playlist.name, "Delete this playlist? Its songs stay on your phone.", "Delete") {
            Playlists.delete(playlist.id)
        }
    }
    sheet.show()
}

fun askName(activity: Activity, title: String, current: String = "", done: (String) -> Unit) {
    val field = EditText(activity).apply {
        setText(current)
        hint = "Name, such as Night drive"
        setSingleLine()
    }
    val padded = FrameLayout(activity).apply {
        setPadding(context.dp(20), 0, context.dp(20), 0)
        addView(field)
    }
    AlertDialog.Builder(activity)
        .setTitle(title)
        .setView(padded)
        .setPositiveButton("Save") { _, _ -> field.text.toString().trim().takeIf { it.isNotEmpty() }?.let(done) }
        .setNegativeButton("Cancel", null)
        .show()
}

private fun confirm(activity: Activity, title: String, message: String, button: String, action: () -> Unit) {
    AlertDialog.Builder(activity)
        .setTitle(title)
        .setMessage(message)
        .setPositiveButton(button) { _, _ -> action() }
        .setNegativeButton("Cancel", null)
        .show()
}

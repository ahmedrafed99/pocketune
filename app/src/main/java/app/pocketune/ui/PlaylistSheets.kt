package app.pocketune.ui

import android.app.Activity
import android.app.AlertDialog
import android.widget.EditText
import android.widget.FrameLayout
import app.pocketune.R
import app.pocketune.library.Playlist
import app.pocketune.library.PlaylistDeletion
import app.pocketune.library.Playlists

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

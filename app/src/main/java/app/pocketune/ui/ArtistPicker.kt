package app.pocketune.ui

import android.app.Activity
import app.pocketune.library.Artists
import app.pocketune.library.artistKey

/**
 * Chooses a song's artist from those in the library, or a new one. Tapping the [current]
 * one clears it. With no artists yet, it asks for a name straight away.
 */
fun showArtistPicker(activity: Activity, current: String, picked: (String) -> Unit) {
    fun askNew() = askName(activity, "New artist", hint = "Artist name", done = picked)

    val names = Artists.names
    if (names.isEmpty()) {
        askNew()
        return
    }
    val sheet = Sheet(activity, "Artist")
    sheet.body.addTickLine("New artist", ticked = false, mark = "+") {
        sheet.dismiss()
        askNew()
    }
    names.forEach { name ->
        val ticked = artistKey(name) == artistKey(current)
        sheet.body.addTickLine(name, ticked) {
            sheet.dismiss()
            picked(if (ticked) "" else name)
        }
    }
    sheet.show()
}

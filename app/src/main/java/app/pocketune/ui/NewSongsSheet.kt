package app.pocketune.ui

import android.app.Activity
import android.widget.LinearLayout
import android.widget.TextView
import app.pocketune.R
import app.pocketune.download.DownloadService
import app.pocketune.download.Link
import app.pocketune.download.NewSongs
import app.pocketune.download.PlaylistCheck
import app.pocketune.library.Playlist
import app.pocketune.util.mainThread
import kotlin.concurrent.thread

/** Looks for songs added online to [playlist], and downloads only those the user leaves ticked. */
fun showNewSongsSheet(activity: Activity, playlist: Playlist) {
    val sheet = Sheet(activity, playlist.name, "Checking for new songs…")
    sheet.show()
    thread {
        val found = runCatching { PlaylistCheck.run(activity.applicationContext, playlist.link) }
        mainThread.post {
            found.onSuccess { offer(activity, sheet, playlist.link, it) }
                .onFailure { sheet.subtitle = "Couldn't check. Are you online?" }
        }
    }
}

private fun offer(activity: Activity, sheet: Sheet, link: String, found: NewSongs) {
    val gone = if (found.unavailable == 0) "" else " · ${found.unavailable} unavailable"
    val count = if (found.songs.isEmpty()) "No new songs" else counted(found.songs.size, "new song")
    sheet.subtitle = count + gone
    if (found.songs.isEmpty()) return

    // The buttons sit above the songs, so a long list doesn't hide them.
    val actions = sheet.add(R.layout.new_songs_actions)
    val download = actions.findViewById<TextView>(R.id.download_picked)
    val pickAll = actions.findViewById<TextView>(R.id.pick_all)
    val lines = LinearLayout(sheet.context).apply { orientation = LinearLayout.VERTICAL }
    sheet.body.addView(lines)
    val picked = found.songs.map { it.url }.toMutableSet()

    fun draw() {
        lines.removeAllViews()
        pickAll.text = if (picked.size == found.songs.size) "Select none" else "Select all"
        found.songs.forEach { song ->
            lines.addTickLine(song.title, song.url in picked) {
                if (!picked.remove(song.url)) picked.add(song.url)
                draw()
            }
        }
        download.text = "Download ${picked.size}"
        download.isEnabled = picked.isNotEmpty()
        download.alpha = if (picked.isEmpty()) 0.4f else 1f
    }

    pickAll.setOnClickListener {
        if (picked.size == found.songs.size) picked.clear() else picked.addAll(found.songs.map { it.url })
        draw()
    }
    download.setOnClickListener {
        val chosen = found.songs.map { it.url }.filter { it in picked }
        DownloadService.add(activity, Link(link, picked = chosen).key)
        sheet.dismiss()
    }
    draw()
}

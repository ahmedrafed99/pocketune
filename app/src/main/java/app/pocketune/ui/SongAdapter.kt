package app.pocketune.ui

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.TextView
import app.pocketune.R
import app.pocketune.download.DownloadQueue
import app.pocketune.download.DownloadService
import app.pocketune.download.Job
import app.pocketune.library.Library
import app.pocketune.library.Playlist
import app.pocketune.library.Playlists
import app.pocketune.library.Track
import app.pocketune.player.Player
import app.pocketune.util.Prefs

/** The first line of the Playlists tab. */
object NewPlaylist

/** What the current view lists: songs (with downloads on top), playlists, or one playlist's songs. */
class SongAdapter(private val context: Context) : BaseAdapter() {
    private var items: List<Any> = emptyList()
    var query = ""
        set(value) {
            field = value
            refresh()
        }

    /** The playlist being looked at, or null. */
    val open: Playlist? get() = if (Prefs.playlistsTab) Playlists.find(Prefs.openPlaylist) else null

    /** The songs of the current view, before searching. */
    val songs: List<Track> get() = open?.tracks ?: if (Prefs.playlistsTab) emptyList() else Library.tracks

    private fun matches(vararg texts: String) = texts.any { it.contains(query, ignoreCase = true) }

    fun refresh() {
        val found = songs.filter { matches(it.title, it.artist) }
        items = when {
            !Prefs.playlistsTab -> DownloadQueue.jobs + found
            open == null -> listOf(NewPlaylist) + Playlists.all.filter { matches(it.name) }
            else -> found
        }
        notifyDataSetChanged()
    }

    override fun getCount() = items.size
    override fun getItem(position: Int) = items[position]
    override fun getItemId(position: Int) = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val row = convertView ?: context.inflateRow(parent)
        when (val item = items[position]) {
            is Track -> row.bindRow(
                item.title, item.artist, time(item.durationMs),
                covers = listOf(item), highlighted = item.file == Player.current?.file,
            )
            is Playlist -> row.bindRow(
                item.name, songCount(item.tracks.size) + if (item.link.isEmpty()) "" else ", synced", "›",
                covers = item.tracks, icon = R.drawable.ic_playlist,
            )
            is NewPlaylist -> row.bindRow("New playlist", icon = R.drawable.ic_plus)
            is Job -> bindJob(row, item)
        }
        return row
    }

    private fun bindJob(row: View, job: Job) {
        val state = when {
            job.error != null -> "${job.error}\nTap to retry"
            job.waitingForWifi -> "Waiting for Wi-Fi\nTap to download now"
            else -> job.status
        }
        row.bindRow(job.title, state, "✕", progress = job.progress.takeIf { job.error == null && !job.waitingForWifi })
        row.findViewById<TextView>(R.id.row_side).setOnClickListener { DownloadService.cancel(job.url) }
    }
}

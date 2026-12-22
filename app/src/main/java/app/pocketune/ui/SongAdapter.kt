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
import app.pocketune.library.Artist
import app.pocketune.library.Artists
import app.pocketune.library.Group
import app.pocketune.library.Library
import app.pocketune.library.PlayCounts
import app.pocketune.library.Playlist
import app.pocketune.library.Playlists
import app.pocketune.library.TagGroup
import app.pocketune.library.Tags
import app.pocketune.library.Track
import app.pocketune.library.findGroup
import app.pocketune.player.Player
import app.pocketune.util.Prefs

/** The first line of the Playlists tab. */
object NewPlaylist

/** What the current view lists: songs (with downloads on top), playlists, artists or tags, or one of their songs. */
class SongAdapter(private val context: Context) : BaseAdapter() {
    private var items: List<Any> = emptyList()
    var query = ""
        set(value) {
            field = value
            refresh()
        }

    /** The song whose tooltip is open, or null. */
    var held: String? = null
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    /** The playlist, artist or tag being looked at, or null. */
    val open: Group? get() = if (Tab.current == Tab.SONGS) null else findGroup(Prefs.openGroup)

    /** The songs of the current view, before searching. */
    val songs: List<Track> get() = open?.tracks ?: if (Tab.current == Tab.SONGS) Library.tracks else emptyList()

    private fun matches(vararg texts: String) = texts.any { it.contains(query, ignoreCase = true) }

    fun refresh() {
        val found = songs.filter { matches(it.title, it.artist, *it.tags.values.toTypedArray()) }
        items = when {
            open != null -> found
            Tab.current == Tab.SONGS -> DownloadQueue.jobs + found
            Tab.current == Tab.PLAYLISTS -> listOf(NewPlaylist) +
                Playlists.all.filter { matches(it.name) }.sortedByDescending { PlayCounts.of(it) }
            Tab.current == Tab.ARTISTS -> Artists.all.filter { matches(it.name) }
            else -> Tags.all.filter { matches(it.name) }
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
                held = item.file == held,
            )
            is Playlist -> row.bindRow(
                item.name, songCount(item.tracks.size) + if (item.link.isEmpty()) "" else ", synced", "›",
                covers = item.tracks, icon = R.drawable.ic_playlist,
            )
            is Artist -> row.bindRow(item.name, songCount(item.tracks.size), "›", covers = item.tracks)
            is TagGroup -> row.bindRow(
                item.name, "${item.tag.title}, ${songCount(item.tracks.size)}", "›", covers = item.tracks,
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

package io.github.ahmedrafed99.pocketune.ui

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ProgressBar
import android.widget.TextView
import io.github.ahmedrafed99.pocketune.R
import io.github.ahmedrafed99.pocketune.download.DownloadQueue
import io.github.ahmedrafed99.pocketune.download.Job
import io.github.ahmedrafed99.pocketune.library.Library
import io.github.ahmedrafed99.pocketune.library.Track
import io.github.ahmedrafed99.pocketune.player.Player

/** Downloads in progress on top, then the songs matching the search. */
class SongAdapter(private val context: Context) : BaseAdapter() {
    private var items: List<Any> = emptyList()
    var query = ""
        set(value) {
            field = value
            refresh()
        }

    fun refresh() {
        val songs = Library.tracks.filter {
            it.title.contains(query, ignoreCase = true) || it.artist.contains(query, ignoreCase = true)
        }
        items = DownloadQueue.jobs + songs
        notifyDataSetChanged()
    }

    override fun getCount() = items.size
    override fun getItem(position: Int) = items[position]
    override fun getItemId(position: Int) = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val row = convertView ?: LayoutInflater.from(context).inflate(R.layout.row, parent, false)
        val title = row.findViewById<TextView>(R.id.row_title)
        val subtitle = row.findViewById<TextView>(R.id.row_subtitle)
        val side = row.findViewById<TextView>(R.id.row_side)
        val progress = row.findViewById<ProgressBar>(R.id.row_progress)
        var highlighted = false
        when (val item = items[position]) {
            is Track -> {
                title.text = item.title
                subtitle.text = item.artist
                side.text = time(item.durationMs)
                progress.visibility = View.GONE
                highlighted = item.file == Player.current?.file
            }
            is Job -> {
                title.text = item.title
                subtitle.text = item.error?.let { "$it\nTap to retry" } ?: item.status
                side.text = "✕"
                progress.visibility = if (item.error == null) View.VISIBLE else View.GONE
                progress.progress = item.progress
            }
        }
        title.setTextColor(context.getColor(if (highlighted) R.color.accent else R.color.text))
        side.setOnClickListener((items[position] as? Job)?.let { job ->
            View.OnClickListener { io.github.ahmedrafed99.pocketune.download.DownloadService.cancel(job.url) }
        })
        side.isClickable = items[position] is Job
        return row
    }
}

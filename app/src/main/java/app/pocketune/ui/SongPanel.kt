package app.pocketune.ui

import android.app.Activity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import app.pocketune.R
import app.pocketune.library.Library
import app.pocketune.library.Playlists
import app.pocketune.library.deleteSong

/** How many playlists show before More. */
private const val SHOWN = 4
private const val LINE_DP = 44

/**
 * What can be done with one song: put it in playlists, rename, tag or delete it.
 * Lives under the song in the list, or in a sheet. Call [refresh] when playlists change.
 */
class SongPanel(private val activity: Activity, val file: String) {
    val view: View = LayoutInflater.from(activity).inflate(R.layout.song_panel, null)
    private val lines = view.findViewById<ViewGroup>(R.id.panel_lines)
    private val more = view.findViewById<TextView>(R.id.panel_more)
    private var showingAll = false
    private val song get() = Library.find(file)

    /** The song's own playlists first, fixed when opened so lines don't jump when ticked. */
    private val order = Playlists.all.sortedByDescending { file in it.files }.map { it.id }.toMutableList()

    init {
        click(R.id.panel_more) {
            showingAll = !showingAll
            refresh()
        }
        click(R.id.panel_new) {
            askName(activity, "New playlist") { name ->
                val id = Playlists.create(name).id
                order.add(0, id)
                Playlists.toggle(id, file)
            }
        }
        click(R.id.panel_rename) {
            val track = song ?: return@click
            askName(activity, "Rename song", track.title, "Song name") {
                Library.update(track.copy(title = it))
            }
        }
        click(R.id.panel_tags) { song?.let { showTagSheet(activity, it.file) } }
        click(R.id.panel_delete) {
            val track = song ?: return@click
            confirm(activity, track.title, "Delete this song from your phone?", "Delete") { deleteSong(track) }
        }
        refresh()
    }

    fun refresh() {
        val all = Playlists.all
        // Playlists made elsewhere while open go on top.
        order.addAll(0, all.map { it.id }.filter { it !in order })
        more.visibility = if (all.size > SHOWN) View.VISIBLE else View.GONE
        more.text = if (showingAll) "Show less" else "More playlists (${all.size - SHOWN})"
        lines.removeAllViews()
        val found = order.mapNotNull { Playlists.find(it) }
        (if (showingAll) found else found.take(SHOWN)).forEach { list ->
            val inside = file in list.files
            val line = LayoutInflater.from(activity).inflate(R.layout.check_line, lines, false)
            line.findViewById<TextView>(R.id.line_tick).apply {
                text = if (inside) "✓" else ""
                setBackgroundResource(if (inside) R.drawable.tick_on else R.drawable.tick_off)
            }
            line.findViewById<TextView>(R.id.line_name).apply {
                text = list.name
                setTextColor(context.getColor(if (inside) R.color.accent else R.color.text))
            }
            line.setBackgroundResource(if (inside) R.drawable.line_on else 0)
            line.isSelected = inside
            line.setOnClickListener { Playlists.toggle(list.id, file) }
            lines.addView(line, ViewGroup.LayoutParams.MATCH_PARENT, activity.dp(LINE_DP))
        }
    }

    private fun click(id: Int, action: () -> Unit) = view.findViewById<View>(id).setOnClickListener { action() }
}

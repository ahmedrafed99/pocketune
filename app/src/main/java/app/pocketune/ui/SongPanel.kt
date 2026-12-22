package app.pocketune.ui

import android.app.Activity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ScrollView
import android.widget.TextView
import app.pocketune.R
import app.pocketune.library.Library
import app.pocketune.library.Playlists
import app.pocketune.library.deleteSong

private const val SHOWN = 4
private const val LINE_DP = 44

/**
 * What can be done with one song: put it in playlists, rename, tag or delete it.
 * Lives under the song in the list, or in a sheet. Call [refresh] when playlists change.
 */
class SongPanel(private val activity: Activity, val file: String, onSearching: () -> Unit = {}) {
    val view: View = LayoutInflater.from(activity).inflate(R.layout.song_panel, null)
    private val find = view.findViewById<EditText>(R.id.panel_find)
    private val scroll = view.findViewById<ScrollView>(R.id.panel_scroll)
    private val lines = view.findViewById<ViewGroup>(R.id.panel_lines)
    private val song get() = Library.find(file)
    val searching get() = find.hasFocus()

    /** The song's own playlists first, fixed when opened so lines don't jump when ticked. */
    private val order = Playlists.all.sortedByDescending { file in it.files }.map { it.id }.toMutableList()

    init {
        find.addTextChangedListener(afterTyping { refresh() })
        find.setOnFocusChangeListener { _, focused ->
            // Tells a list to keep this view, and so the typing, when it lays itself out again.
            view.setHasTransientState(focused)
            onSearching()
        }
        click(R.id.panel_new) {
            askName(activity, "New playlist", find.text.toString().trim()) { name ->
                val id = Playlists.create(name).id
                order.add(0, id)
                find.setText("")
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
        // Dragging the playlists scrolls them, not the list around the panel.
        scroll.setOnTouchListener { touched, _ ->
            if (touched.canScrollVertically(1) || touched.canScrollVertically(-1)) {
                touched.parent.requestDisallowInterceptTouchEvent(true)
            }
            false
        }
        refresh()
    }

    fun refresh() {
        val all = Playlists.all
        // Playlists made elsewhere while open go on top.
        order.addAll(0, all.map { it.id }.filter { it !in order })
        val height = activity.dp(LINE_DP) * all.size.coerceAtMost(SHOWN)
        if (scroll.layoutParams.height != height) {
            scroll.layoutParams = scroll.layoutParams.also { it.height = height }
        }
        val query = find.text.toString().trim()
        lines.removeAllViews()
        order.mapNotNull { Playlists.find(it) }.filter { it.name.contains(query, ignoreCase = true) }.forEach { list ->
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

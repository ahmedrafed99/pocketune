package app.pocketune.ui

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import app.pocketune.R
import app.pocketune.library.Library
import app.pocketune.library.Playlists
import app.pocketune.library.deleteSong

/** How many lines of playlists show before they scroll. */
private const val SHOWN = 5
private const val LINE_DP = 44

/**
 * The tooltip for one song: edit it, choose its playlists, or delete it.
 * It floats by [anchor], so the list under it never moves.
 */
class SongMenu(
    private val activity: Activity,
    private val file: String,
    private val anchor: View,
    private val closed: () -> Unit = {},
) {
    private val view = LayoutInflater.from(activity).inflate(R.layout.song_menu, null)
    private val scroll = view.findViewById<ScrollView>(R.id.menu_scroll)
    private val lines = view.findViewById<ViewGroup>(R.id.menu_lines)
    private val popup = PopupWindow(view, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, true)

    /** The song's own playlists first, fixed when opened so lines don't jump when ticked. */
    private val order = Playlists.all.sortedByDescending { file in it.files }.map { it.id }.toMutableList()

    private val changes = listOf(Library.changed, Playlists.changed)
    private val refresh: () -> Unit = {
        if (Library.find(file) == null) popup.dismiss() else fill()
    }

    init {
        // A background is what lets a tap outside, or back, close it.
        popup.setBackgroundDrawable(ColorDrawable(0))
        popup.elevation = activity.dp(16).toFloat()
        click(R.id.menu_edit) {
            popup.dismiss()
            showEditSheet(activity, file)
        }
        click(R.id.menu_playlists) {
            val open = scroll.visibility != View.VISIBLE
            scroll.visibility = if (open) View.VISIBLE else View.GONE
            view.findViewById<View>(R.id.menu_playlists).isSelected = open
            fill()
        }
        click(R.id.menu_delete) {
            popup.dismiss()
            val track = Library.find(file) ?: return@click
            confirm(activity, track.title, "Delete this song from your phone?", "Delete") { deleteSong(track) }
        }
        popup.setOnDismissListener {
            changes.forEach { it.remove(refresh) }
            closed()
        }
    }

    fun show() {
        changes.forEach { it.add(refresh) }
        val (x, y) = place()
        popup.showAtLocation(anchor, Gravity.NO_GRAVITY, x, y)
    }

    fun dismiss() = popup.dismiss()

    /** Under the anchor's right end, or above it when there is no room below. */
    private fun place(): Pair<Int, Int> {
        view.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED)
        val at = IntArray(2).also { anchor.getLocationInWindow(it) }
        val window = anchor.rootView
        val x = (at[0] + anchor.width - view.measuredWidth - activity.dp(16)).coerceAtLeast(activity.dp(8))
        val below = at[1] + anchor.height - activity.dp(4)
        val fits = below + view.measuredHeight <= window.height - activity.dp(56)
        val y = if (fits) below else (at[1] - view.measuredHeight).coerceAtLeast(activity.dp(32))
        return x to y
    }

    private fun fill() {
        if (scroll.visibility == View.VISIBLE) {
            // Playlists made elsewhere while open go on top.
            order.addAll(0, Playlists.all.map { it.id }.filter { it !in order })
            lines.removeAllViews()
            line("New playlist", "+", R.drawable.tick_off) {
                askName(activity, "New playlist") { name ->
                    val id = Playlists.create(name).id
                    order.add(0, id)
                    Playlists.toggle(id, file)
                }
            }
            order.mapNotNull { Playlists.find(it) }.forEach { list ->
                val inside = file in list.files
                line(list.name, if (inside) "✓" else "", if (inside) R.drawable.tick_on else R.drawable.tick_off, inside) {
                    Playlists.toggle(list.id, file)
                }
            }
            scroll.layoutParams = scroll.layoutParams.also {
                it.height = activity.dp(LINE_DP) * lines.childCount.coerceAtMost(SHOWN)
            }
        }
        if (popup.isShowing) {
            val (x, y) = place()
            popup.update(x, y, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }

    private fun line(name: String, mark: String, circle: Int, inside: Boolean = false, action: () -> Unit) {
        val line = LayoutInflater.from(activity).inflate(R.layout.check_line, lines, false)
        line.findViewById<TextView>(R.id.line_tick).apply {
            text = mark
            setTextColor(context.getColor(if (inside) R.color.on_accent else R.color.mute))
            setBackgroundResource(circle)
        }
        line.findViewById<TextView>(R.id.line_name).apply {
            text = name
            setTextColor(context.getColor(if (inside) R.color.accent else R.color.text))
        }
        line.setBackgroundResource(if (inside) R.drawable.line_on else 0)
        line.setOnClickListener { action() }
        lines.addView(line, ViewGroup.LayoutParams.MATCH_PARENT, activity.dp(LINE_DP))
    }

    private fun click(id: Int, action: () -> Unit) = view.findViewById<View>(id).setOnClickListener { action() }
}

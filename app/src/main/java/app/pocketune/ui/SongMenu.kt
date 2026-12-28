package app.pocketune.ui

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.widget.PopupWindow
import app.pocketune.R

/**
 * The tooltip for one song: rename it, move it, or delete it.
 * It floats by [anchor], so the list under it never moves.
 */
class SongMenu(
    private val activity: Activity,
    private val file: String,
    private val anchor: View,
    private val closed: () -> Unit = {},
) {
    private val view = LayoutInflater.from(activity).inflate(R.layout.song_menu, null)
    private val popup = PopupWindow(view, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, true)
    private val panelView = view.findViewById<View>(R.id.menu_panel)
    private val panel = MovePanel(activity, file, panelView, ::follow)
    private var stop: () -> Unit = {}

    init {
        // A background is what lets a tap outside, or back, close it.
        popup.setBackgroundDrawable(ColorDrawable(0))
        popup.elevation = activity.dp(16).toFloat()
        click(R.id.menu_rename) {
            popup.dismiss()
            renameSong(activity, file)
        }
        click(R.id.menu_move) {
            val open = panelView.visibility != View.VISIBLE
            panelView.visibility = if (open) View.VISIBLE else View.GONE
            view.findViewById<View>(R.id.menu_move).isSelected = open
            if (open) panel.show() else follow()
        }
        click(R.id.menu_delete) {
            popup.dismiss()
            confirmDeleteSong(activity, file)
        }
        popup.setOnDismissListener {
            stop()
            closed()
        }
    }

    fun show() {
        stop = whileSong(file, gone = popup::dismiss) {
            if (panelView.visibility == View.VISIBLE) panel.fill()
        }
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

    /** Stays in place as its size changes. */
    private fun follow() {
        if (!popup.isShowing) return
        val (x, y) = place()
        popup.update(x, y, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun click(id: Int, action: () -> Unit) = view.findViewById<View>(id).setOnClickListener { action() }
}

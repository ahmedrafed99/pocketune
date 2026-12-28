package app.pocketune.ui

import android.app.Activity
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import app.pocketune.R
import app.pocketune.remote.Presence
import app.pocketune.util.mainThread

/** The glow, the creature at the top and the bubble with Claude's latest note. */
class PresenceOverlay(private val activity: Activity) {
    private val glow = view<View>(R.id.glow)
    private val buddy = view<BuddyView>(R.id.buddy)
    private val bubble = view<View>(R.id.bubble)
    private val note = view<TextView>(R.id.claude_note)
    private val heading = view<TextView>(R.id.heading)

    /** The notes as last shown, to spot a new one. */
    private var shown = Presence.notes
    private val fade = Runnable {
        bubble.animate().alpha(0f).translationY(-activity.dp(8).toFloat()).withEndAction { bubble.visibility = View.GONE }
    }

    init {
        buddy.setOnClickListener { showNotes() }
        bubble.setOnClickListener { showNotes() }
        view<View>(R.id.root).viewTreeObserver.addOnGlobalLayoutListener { place() }
    }

    fun refresh() {
        val active = Presence.active
        glow.visibility = if (active) View.VISIBLE else View.GONE
        buddy.mood = Presence.mood
        if (!active) hideBubble()
        else if (shown !== Presence.notes) Presence.notes.lastOrNull()?.let(::pop)
        shown = Presence.notes
        place()
    }

    private fun pop(text: String) {
        note.text = text
        mainThread.removeCallbacks(fade)
        bubble.animate().cancel()
        bubble.visibility = View.VISIBLE
        bubble.alpha = 1f
        bubble.translationY = 0f
        mainThread.postDelayed(fade, BUBBLE_MS)
    }

    private fun hideBubble() {
        mainThread.removeCallbacks(fade)
        bubble.animate().cancel()
        bubble.visibility = View.GONE
    }

    /** Beside the title in the library, under the top buttons on full screens. */
    private fun place() {
        // On the stage he is already in the picture, and the note goes to the bottom.
        val staged = shows(R.id.stage)
        val full = !staged && listOf(R.id.player, R.id.effects, R.id.trim).any(::shows)
        buddy.visibility = if (Presence.active && !staged) View.VISIBLE else View.GONE
        val size = buddy.layoutParams.width
        val screen = view<View>(R.id.root).width
        var left = (screen - size) / 2
        var top = activity.dp(if (full) 60 else 9)
        if (!full) {
            // As near the middle as the title and the top buttons allow.
            val title = heading.left + heading.paddingStart + heading.paint.measureText(heading.text.toString()).toInt()
            val buttons = listOf(R.id.sync_button, R.id.search_button, R.id.add_button, R.id.add_songs_button, R.id.menu_button)
                .map { view<View>(it) }.filter { it.visibility == View.VISIBLE }.minOfOrNull { it.left } ?: screen
            val first = title + activity.dp(4)
            if (buttons - size >= first) left = left.coerceIn(first, buttons - size)
            else {
                // No room on a narrow screen: just under the buttons instead.
                left = screen - size - activity.dp(14)
                top = activity.dp(58)
            }
        }
        move(buddy, Gravity.TOP or Gravity.LEFT, left, top, 0)
        if (staged) move(bubble, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, 0, 0, activity.dp(14))
        else move(bubble, Gravity.TOP or Gravity.CENTER_HORIZONTAL, 0, top + size, 0)
        val tail = view<View>(R.id.bubble_tail)
        tail.visibility = if (staged) View.INVISIBLE else View.VISIBLE
        // Under him as far as the screen allows, with the tail pointing at him.
        val centre = if (staged) screen / 2 else left + size / 2
        val reach = ((screen - bubble.width) / 2 + activity.dp(12)).coerceAtLeast(0)
        val shift = (centre - screen / 2).coerceIn(-reach, reach)
        bubble.translationX = shift.toFloat()
        tail.translationX = (centre - screen / 2 - shift).toFloat()
    }

    private fun move(target: View, gravity: Int, left: Int, top: Int, bottom: Int) {
        val params = target.layoutParams as FrameLayout.LayoutParams
        if (params.gravity == gravity && params.leftMargin == left && params.topMargin == top && params.bottomMargin == bottom) return
        params.gravity = gravity
        params.setMargins(left, top, 0, bottom)
        target.layoutParams = params
    }

    private fun showNotes() {
        hideBubble()
        val sheet = Sheet(activity, "Claude", if (Presence.notes.isEmpty()) "Nothing said yet." else "Newest first")
        Presence.notes.asReversed().forEach { text ->
            sheet.body.addView(TextView(sheet.context).apply {
                this.text = text
                textSize = 14f
                setTextColor(activity.getColor(R.color.text))
                setPadding(context.dp(22), context.dp(8), context.dp(22), context.dp(8))
            })
        }
        sheet.show()
    }

    private fun shows(id: Int) = view<View>(id).visibility == View.VISIBLE

    private fun <T : View> view(id: Int): T = activity.findViewById(id)

    private companion object {
        const val BUBBLE_MS = 4_000L
    }
}

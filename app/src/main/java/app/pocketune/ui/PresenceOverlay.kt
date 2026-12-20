package app.pocketune.ui

import android.app.Activity
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import app.pocketune.R
import app.pocketune.remote.Presence

/** The glow, the buddy and Claude's latest note, over whatever screen is showing. */
class PresenceOverlay(private val activity: Activity) {
    private val glow = view<View>(R.id.glow)
    private val card = view<View>(R.id.claude_card)
    private val buddy = view<BuddyView>(R.id.buddy)
    private val note = view<TextView>(R.id.claude_note)

    init {
        card.setOnClickListener { showNotes() }
        view<View>(R.id.root).viewTreeObserver.addOnGlobalLayoutListener { place() }
    }

    fun refresh() {
        val visibility = if (Presence.active) View.VISIBLE else View.GONE
        glow.visibility = visibility
        card.visibility = visibility
        buddy.mood = Presence.mood
        place()
        note.text = Presence.notes.lastOrNull() ?: "Claude is here"
    }

    /** Above the bottom bar in the library; near the top on full screens, clear of their controls. */
    private fun place() {
        // On the stage he is already in the picture.
        val staged = view<View>(R.id.stage).visibility == View.VISIBLE
        buddy.visibility = if (staged) View.GONE else View.VISIBLE
        val full = !staged && listOf(R.id.player, R.id.effects, R.id.trim).any { view<View>(it).visibility == View.VISIBLE }
        val mini = view<View>(R.id.mini)
        val below = if (!staged && mini.visibility == View.VISIBLE) mini.height + activity.dp(10) else 0
        val gravity = if (full) Gravity.TOP else Gravity.BOTTOM
        val top = activity.dp(64)
        val bottom = below + activity.dp(10)
        val params = card.layoutParams as FrameLayout.LayoutParams
        if (params.gravity == gravity && params.topMargin == top && params.bottomMargin == bottom) return
        params.gravity = gravity
        params.topMargin = top
        params.bottomMargin = bottom
        card.layoutParams = params
    }

    private fun showNotes() {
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

    private fun <T : View> view(id: Int): T = activity.findViewById(id)
}

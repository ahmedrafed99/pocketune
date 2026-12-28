package app.pocketune.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import app.pocketune.R

private const val LINE_DP = 44

/** The height of one [addTickLine]. */
fun tickLineHeight(parent: ViewGroup) = parent.context.dp(LINE_DP)

/** A line with a round tick, for the song tooltip and sheets. */
fun ViewGroup.addTickLine(name: String, ticked: Boolean, mark: String = if (ticked) "✓" else "", action: () -> Unit) {
    val line = LayoutInflater.from(context).inflate(R.layout.check_line, this, false)
    line.findViewById<TextView>(R.id.line_tick).apply {
        text = mark
        setTextColor(context.getColor(if (ticked) R.color.on_accent else R.color.mute))
        setBackgroundResource(if (ticked) R.drawable.tick_on else R.drawable.tick_off)
    }
    line.findViewById<TextView>(R.id.line_name).apply {
        text = name
        setTextColor(context.getColor(if (ticked) R.color.accent else R.color.text))
    }
    line.setOnClickListener { action() }
    addView(line, ViewGroup.LayoutParams.MATCH_PARENT, tickLineHeight(this))
}

package app.pocketune.ui

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.TextView
import app.pocketune.R
import app.pocketune.library.Track

/** The list line shared by the library and the sheets. */
fun Context.inflateRow(parent: ViewGroup): View = LayoutInflater.from(this).inflate(R.layout.row, parent, false)

fun View.bindRow(
    title: String,
    subtitle: String = "",
    side: String = "",
    covers: List<Track> = emptyList(),
    icon: Int = R.drawable.ic_note,
    highlighted: Boolean = false,
    progress: Int? = null,
    held: Boolean = false,
) {
    setBackgroundResource(if (held) R.color.held else 0)
    findViewById<CoverView>(R.id.row_cover).show(covers, icon)
    findViewById<TextView>(R.id.row_title).apply {
        text = title
        setTextColor(context.getColor(if (highlighted) R.color.accent else R.color.text))
    }
    findViewById<TextView>(R.id.row_subtitle).apply {
        text = subtitle
        visibility = if (subtitle.isEmpty()) View.GONE else View.VISIBLE
    }
    findViewById<TextView>(R.id.row_side).apply {
        text = side
        setOnClickListener(null)
        isClickable = false
    }
    findViewById<ProgressBar>(R.id.row_progress).apply {
        visibility = if (progress == null) View.GONE else View.VISIBLE
        this.progress = progress ?: 0
    }
}

package app.pocketune.ui

import android.app.Activity
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import app.pocketune.R
import app.pocketune.library.Tag
import app.pocketune.library.Track

/** One chip for each tag of the song page's song; tapping it sets the tag. */
fun ViewGroup.showTagChips(activity: Activity, track: Track) {
    removeAllViews()
    Tag.entries.forEach { tag ->
        val value = track.tags[tag]
        val chip = LayoutInflater.from(context).inflate(R.layout.chip, this, false) as TextView
        chip.text = value ?: "+ ${tag.title}"
        chip.setTextColor(context.getColor(if (value == null) R.color.mute else R.color.text))
        chip.setBackgroundResource(if (value == null) R.drawable.chip_empty else R.drawable.chip_set)
        chip.setOnClickListener { askTag(activity, track.file, tag) }
        addView(chip)
    }
}

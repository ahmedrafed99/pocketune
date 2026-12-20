package app.pocketune.ui

import android.app.Activity
import android.content.res.ColorStateList
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import app.pocketune.R
import app.pocketune.effects.Preset
import app.pocketune.effects.Presets
import app.pocketune.library.Library
import app.pocketune.player.Player
import java.util.Locale

/** Choose, create and adjust presets (heard live), and rename the song. */
class EffectPanel(private val activity: Activity, private val openTrim: () -> Unit) {
    private class Knob(
        val name: String,
        val range: IntRange,
        val get: (Preset) -> Int,
        val set: (Preset, Int) -> Preset,
        val show: (Int) -> String,
    )

    private val knobs = listOf(
        Knob("Speed", 50..150, { it.speed }, { p, v -> p.copy(speed = v) }, { String.format(Locale.US, "%.2f×", it / 100f) }),
        Knob("Pitch (lower is deeper)", -6..6, { it.pitch }, { p, v -> p.copy(pitch = v) }, { if (it > 0) "+$it" else "$it" }),
        Knob("Reverb", 0..100, { it.reverb }, { p, v -> p.copy(reverb = v) }, { "$it%" }),
        Knob("Bass", 0..100, { it.bass }, { p, v -> p.copy(bass = v) }, { "$it%" }),
    )

    private val panel = view<View>(R.id.effects)
    private val presetName = view<EditText>(R.id.preset_name)
    private val songName = view<EditText>(R.id.song_name)
    private val sliders: List<Pair<TextView, SeekBar>>
    private var editing = 0
    private var filling = false

    val isOpen get() = panel.visibility == View.VISIBLE

    init {
        val rows = view<LinearLayout>(R.id.knobs)
        sliders = knobs.map { knob ->
            val label = TextView(ContextThemeWrapper(activity, R.style.Sub)).apply { setPadding(0, dp(14), 0, 0) }
            val bar = SeekBar(activity).apply {
                min = knob.range.first
                max = knob.range.last
                minimumHeight = dp(36)
            }
            bar.onChange { value ->
                val preset = knob.set(Presets.get(editing), value)
                Presets.update(preset)
                label.text = "${knob.name}: ${knob.show(value)}"
                Player.preview(preset)
            }
            rows.addView(label)
            rows.addView(bar)
            label to bar
        }
        presetName.addTextChangedListener(afterTyping { text ->
            if (!filling && text.isNotBlank()) {
                Presets.update(Presets.get(editing).copy(name = text))
                listPresets()
            }
        })
        songName.addTextChangedListener(afterTyping { text ->
            val track = Player.current
            if (!filling && track != null && text.isNotBlank()) Library.update(track.copy(title = text))
        })
        view<View>(R.id.preset_new).setOnClickListener { choose(Presets.add().id) }
        view<View>(R.id.preset_delete).setOnClickListener {
            Presets.delete(editing)
            choose(Presets.all.first().id)
        }
        view<View>(R.id.effects_done).setOnClickListener { close() }
        view<View>(R.id.trim_open).setOnClickListener {
            close()
            openTrim()
        }
    }

    fun open() {
        val track = Player.current ?: return
        panel.visibility = View.VISIBLE
        panel.scrollTo(0, 0)
        filling = true
        songName.setText(track.title)
        filling = false
        choose(Presets.get(track.preset).id)
    }

    fun close() {
        activity.hideKeyboard(panel)
        panel.visibility = View.GONE
        Player.preview(null)
    }

    /** Makes a preset the song's own and shows its settings. */
    private fun choose(id: Int) {
        editing = id
        val preset = Presets.get(id)
        Player.current?.let { Library.update(it.copy(preset = id)) }
        filling = true
        presetName.setText(preset.name)
        filling = false
        knobs.zip(sliders).forEach { (knob, slider) ->
            slider.second.progress = knob.get(preset)
            slider.first.text = "${knob.name}: ${knob.show(knob.get(preset))}"
        }
        view<View>(R.id.preset_delete).visibility = if (Presets.all.size > 1) View.VISIBLE else View.GONE
        listPresets()
        Player.preview(preset)
    }

    private fun listPresets() {
        val list = view<ViewGroup>(R.id.presets)
        list.removeAllViews()
        Presets.all.forEach { preset ->
            val button = Button(ContextThemeWrapper(activity, R.style.Action), null, 0, R.style.Action)
            button.text = preset.name
            button.gravity = Gravity.CENTER
            if (preset.id == editing) {
                button.backgroundTintList = ColorStateList.valueOf(activity.getColor(R.color.accent))
                button.setTextColor(activity.getColor(R.color.background))
            }
            button.setOnClickListener { choose(preset.id) }
            val size = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52))
            size.topMargin = dp(10)
            list.addView(button, size)
        }
    }

    private fun dp(value: Int) = (value * activity.resources.displayMetrics.density).toInt()

    private fun <T : View> view(id: Int): T = activity.findViewById(id)
}

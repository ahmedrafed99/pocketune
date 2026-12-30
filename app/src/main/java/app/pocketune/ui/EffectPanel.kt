package app.pocketune.ui

import android.app.Activity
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
import app.pocketune.effects.Sound
import app.pocketune.effects.SongEffect
import app.pocketune.library.Library
import app.pocketune.library.Track
import app.pocketune.player.Player
import java.util.Locale

/** Adjust the song's effect (heard live), try presets on it, and rename the song. Sized for use in a car. */
class EffectPanel(private val activity: Activity, private val openTrim: () -> Unit) {
    private class Knob(
        val name: String,
        val range: IntRange,
        /** How far one press of − or + goes. */
        val step: Int,
        val get: (Sound) -> Int,
        val set: (Sound, Int) -> Sound,
        val show: (Int) -> String,
    )

    private class Slider(val knob: Knob, val label: TextView, val bar: SeekBar)

    private val knobs = listOf(
        Knob("Speed", 50..150, 5, { it.speed }, { s, v -> s.copy(speed = v) }, { String.format(Locale.US, "%.2f×", it / 100f) }),
        Knob("Pitch (lower is deeper)", -6..6, 1, { it.pitch }, { s, v -> s.copy(pitch = v) }, { if (it > 0) "+$it" else "$it" }),
        Knob("Reverb", 0..100, 5, { it.reverb }, { s, v -> s.copy(reverb = v) }, { "$it%" }),
        Knob("Bass", 0..100, 5, { it.bass }, { s, v -> s.copy(bass = v) }, { "$it%" }),
    )

    private val panel = view<View>(R.id.effects)
    private val songName = view<EditText>(R.id.song_name)
    private val sliders: List<Slider>
    /** The file of the song the panel is showing. */
    private var shown = ""
    private var filling = false

    val isOpen get() = panel.visibility == View.VISIBLE

    init {
        val rows = view<LinearLayout>(R.id.knobs)
        sliders = knobs.map { knob ->
            val row = activity.layoutInflater.inflate(R.layout.knob, rows, false)
            rows.addView(row)
            val bar = row.findViewById<SeekBar>(R.id.knob_bar).apply {
                min = knob.range.first
                max = knob.range.last
                contentDescription = knob.name
            }
            bar.onChange { value -> adjust(knob, value) }
            listOf(R.id.knob_less to -knob.step, R.id.knob_more to knob.step).forEach { (id, by) ->
                row.findViewById<View>(id).apply {
                    contentDescription = "${knob.name} ${if (by < 0) "down" else "up"}"
                    setOnClickListener { adjust(knob, (bar.progress + by).coerceIn(knob.range)) }
                }
            }
            Slider(knob, row.findViewById(R.id.knob_label), bar)
        }
        songName.addTextChangedListener(afterTyping { text ->
            val track = Player.current
            if (!filling && track != null && text.isNotBlank()) Library.update(track.copy(title = text))
        })
        click(R.id.effect_back) { change(SongEffect::backToOwn) }
        click(R.id.effect_keep) { change(SongEffect::keep) }
        click(R.id.preset_new) { change { SongEffect.tryPreset(it, Presets.add(Presets.soundOf(it)).id) } }
        click(R.id.effects_done) { close() }
        click(R.id.trim_open) {
            close()
            openTrim()
        }
    }

    fun open() {
        if (Player.current == null) return
        panel.visibility = View.VISIBLE
        panel.scrollTo(0, 0)
        show()
        Player.preview(true)
    }

    fun close() {
        activity.hideKeyboard(panel)
        panel.visibility = View.GONE
        Player.preview(false)
    }

    /** Follows the player on to another song while open. */
    fun refresh() {
        if (isOpen && Player.current?.file != shown) show()
    }

    private fun adjust(knob: Knob, value: Int) = change { track -> SongEffect.adjust(track) { knob.set(it, value) } }

    /** Changes the current song's effect, then shows and plays the result. */
    private fun change(edit: (Track) -> Unit) {
        val track = Player.current ?: return
        edit(track)
        show()
        Player.applySound()
    }

    private fun show() {
        val track = Player.current ?: return
        val sound = Presets.soundOf(track)
        val preset = Presets.of(track)
        if (track.file != shown) {
            shown = track.file
            filling = true
            songName.setText(track.title)
            filling = false
        }
        view<TextView>(R.id.effect_status).text = preset?.let { "Trying ${it.name}" } ?: "This song's own effect"
        view<View>(R.id.effect_trial).visibility = if (preset == null) View.GONE else View.VISIBLE
        sliders.forEach {
            val value = it.knob.get(sound)
            it.bar.progress = value
            it.label.text = "${it.knob.name}: ${it.knob.show(value)}"
        }
        listPresets(preset)
    }

    /** Two large buttons a row; holding one renames or deletes it. */
    private fun listPresets(chosen: Preset?) {
        val list = view<ViewGroup>(R.id.presets)
        list.removeAllViews()
        Presets.all.chunked(2).forEach { pair ->
            val row = LinearLayout(activity)
            pair.forEach { preset ->
                val button = activity.layoutInflater.inflate(R.layout.preset, row, false) as Button
                button.text = preset.name
                button.isSelected = preset.id == chosen?.id
                button.setOnClickListener { change { SongEffect.tryPreset(it, preset.id) } }
                button.setOnLongClickListener {
                    showPresetSheet(activity, preset) { change {} }
                    true
                }
                row.addView(button)
            }
            // Keeps a lone last button at half width.
            if (pair.size == 1) row.addView(View(activity), LinearLayout.LayoutParams(0, 0, 1f))
            list.addView(row)
        }
    }

    private fun click(id: Int, action: () -> Unit) = view<View>(id).setOnClickListener { action() }

    private fun <T : View> view(id: Int): T = activity.findViewById(id)
}

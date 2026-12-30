package app.pocketune.ui

import android.app.Activity
import app.pocketune.R
import app.pocketune.effects.Preset
import app.pocketune.effects.Presets
import app.pocketune.effects.SongEffect

/** Rename or delete a preset. */
fun showPresetSheet(activity: Activity, preset: Preset, changed: () -> Unit) {
    val sheet = Sheet(activity, preset.name)
    sheet.action("Rename", "", R.drawable.ic_edit) {
        askName(activity, "Rename preset", preset.name) {
            Presets.rename(preset.id, it)
            changed()
        }
    }
    if (Presets.all.size > 1) {
        sheet.action("Delete preset", "Songs using it go back to their own effect", R.drawable.ic_delete) {
            confirm(activity, "Delete \"${preset.name}\"?", "Songs keep their own effects.", "Delete") {
                SongEffect.deletePreset(preset.id)
                changed()
            }
        }
    }
    sheet.show()
}

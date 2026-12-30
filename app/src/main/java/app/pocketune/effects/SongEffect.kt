package app.pocketune.effects

import app.pocketune.library.Library
import app.pocketune.library.Track

/** The changes made to songs' effects, all saved in the library. */
object SongEffect {
    /** Changes what is heard: the song's own sound, or the trial of a preset. */
    fun adjust(track: Track, change: (Sound) -> Sound) {
        val sound = change(Presets.soundOf(track))
        val preset = Presets.of(track)
        Library.update(
            if (preset == null) own(track, sound)
            else track.copy(draft = sound.takeIf { it != preset.sound })
        )
    }

    fun tryPreset(track: Track, id: Int) = Library.update(track.copy(preset = id, draft = null))

    /** Makes what is heard the song's own. */
    fun keep(track: Track) = Library.update(own(track, Presets.soundOf(track)))

    fun backToOwn(track: Track) = Library.update(track.copy(preset = 0, draft = null))

    /** The default isn't stored, so a song put back on it counts as unchanged. */
    private fun own(track: Track, sound: Sound) =
        track.copy(preset = 0, sound = sound.takeIf { it != Sound.DEFAULT }, draft = null)

    fun deletePreset(id: Int) {
        Presets.delete(id)
        if (Presets.all.none { it.id == id }) {
            Library.update(Library.tracks.filter { it.preset == id }.map { it.copy(preset = 0, draft = null) })
        }
    }
}

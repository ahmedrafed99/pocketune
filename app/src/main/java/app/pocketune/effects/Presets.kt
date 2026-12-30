package app.pocketune.effects

import app.pocketune.library.Track
import app.pocketune.util.Prefs
import org.json.JSONArray
import org.json.JSONObject

data class Preset(val id: Int, val name: String, val sound: Sound)

/** The effect presets, shared by all songs. Trying one on a song leaves the song's own sound alone. */
object Presets {
    private val defaults = listOf(
        Preset(1, "Slowed + reverb", Sound.DEFAULT),
        Preset(2, "Slowed", Sound(speed = 85)),
        Preset(3, "Deep", Sound(pitch = -3, bass = 20)),
        Preset(4, "Bass boost", Sound(bass = 70)),
    )

    var all: List<Preset> = emptyList()
        private set

    fun init() {
        all = runCatching {
            val array = JSONArray(Prefs.presets)
            (0 until array.length()).map { array.getJSONObject(it) }.map {
                Preset(it.getInt("id"), it.getString("name"), Sound.from(it))
            }
        }.getOrDefault(emptyList()).ifEmpty { defaults }
    }

    /** The preset being tried on a song, or null when it plays its own sound. */
    fun of(track: Track) = all.firstOrNull { it.id == track.preset }

    /** What a song plays with. */
    fun soundOf(track: Track): Sound {
        val preset = of(track) ?: return track.sound ?: Sound.DEFAULT
        return track.draft ?: preset.sound
    }

    /** What to call a song's effect: "Effect" until it is changed. */
    fun labelOf(track: Track): String {
        val preset = of(track)
        return when {
            preset != null && track.draft == null -> preset.name
            preset == null && track.sound == null -> "Effect"
            else -> "Custom"
        }
    }

    fun add(sound: Sound): Preset {
        val id = all.maxOf { it.id } + 1
        return Preset(id, "My preset $id", sound).also { save(all + it) }
    }

    fun rename(id: Int, name: String) = save(all.map { if (it.id == id) it.copy(name = name) else it })

    fun delete(id: Int) {
        if (all.size > 1) save(all.filter { it.id != id })
    }

    private fun save(updated: List<Preset>) {
        all = updated
        val array = JSONArray()
        updated.forEach { array.put(it.sound.writeTo(JSONObject().put("id", it.id).put("name", it.name))) }
        Prefs.presets = array.toString()
    }
}

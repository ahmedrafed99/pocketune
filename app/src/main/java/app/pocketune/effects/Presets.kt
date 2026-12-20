package app.pocketune.effects

import app.pocketune.util.Prefs
import org.json.JSONArray
import org.json.JSONObject

/** Speed in percent, pitch in semitones, reverb and bass in percent. */
data class Preset(
    val id: Int,
    val name: String,
    val speed: Int = 100,
    val pitch: Int = 0,
    val reverb: Int = 0,
    val bass: Int = 0,
) {
    /** True when the song would sound exactly as it is. */
    val changesNothing get() = speed == 100 && pitch == 0 && reverb == 0 && bass == 0
}

/** The effect presets, shared by all songs. */
object Presets {
    private val defaults = listOf(
        Preset(1, "Slowed + reverb", speed = 85, reverb = 50),
        Preset(2, "Slowed", speed = 85),
        Preset(3, "Deep", pitch = -3, bass = 20),
        Preset(4, "Bass boost", bass = 70),
    )

    var all: List<Preset> = emptyList()
        private set

    fun init() {
        all = runCatching {
            val array = JSONArray(Prefs.presets)
            (0 until array.length()).map { array.getJSONObject(it) }.map {
                Preset(
                    it.getInt("id"), it.getString("name"), it.getInt("speed"),
                    it.getInt("pitch"), it.getInt("reverb"), it.getInt("bass"),
                )
            }
        }.getOrDefault(emptyList()).ifEmpty { defaults }
    }

    /** The preset with this id, or the first one if it was deleted or never chosen. */
    fun get(id: Int) = all.firstOrNull { it.id == id } ?: all.first()

    fun add(): Preset {
        val id = all.maxOf { it.id } + 1
        return Preset(id, "My preset $id").also { save(all + it) }
    }

    fun update(preset: Preset) = save(all.map { if (it.id == preset.id) preset else it })

    fun delete(id: Int) {
        if (all.size > 1) save(all.filter { it.id != id })
    }

    private fun save(updated: List<Preset>) {
        all = updated
        val array = JSONArray()
        updated.forEach {
            array.put(
                JSONObject().put("id", it.id).put("name", it.name).put("speed", it.speed)
                    .put("pitch", it.pitch).put("reverb", it.reverb).put("bass", it.bass)
            )
        }
        Prefs.presets = array.toString()
    }
}

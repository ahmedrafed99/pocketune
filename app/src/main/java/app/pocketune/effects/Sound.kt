package app.pocketune.effects

import org.json.JSONObject

/** What an effect does to the audio: speed in percent, pitch in semitones, reverb and bass in percent. */
data class Sound(
    val speed: Int = 100,
    val pitch: Int = 0,
    val reverb: Int = 0,
    val bass: Int = 0,
) {
    fun writeTo(json: JSONObject): JSONObject =
        json.put("speed", speed).put("pitch", pitch).put("reverb", reverb).put("bass", bass)

    companion object {
        /** What a song has until it is given its own. */
        val DEFAULT = Sound(speed = 85, reverb = 50)

        fun from(json: JSONObject) =
            Sound(json.getInt("speed"), json.getInt("pitch"), json.getInt("reverb"), json.getInt("bass"))
    }
}

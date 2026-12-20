package app.pocketune.player

import android.media.MediaPlayer
import android.media.PlaybackParams
import android.media.audiofx.BassBoost
import android.media.audiofx.PresetReverb
import app.pocketune.effects.Preset
import kotlin.math.pow

/** Applies a preset to a playing song. Phones without an effect simply skip it. */
class SoundEffects {
    private var bass: BassBoost? = null
    private var reverb: PresetReverb? = null

    fun apply(player: MediaPlayer, preset: Preset?, playing: Boolean) {
        // Setting speed on a paused player would start it, so that waits until it plays.
        if (playing) runCatching {
            val speed = (preset?.speed ?: 100) / 100f
            val pitch = 2f.pow((preset?.pitch ?: 0) / 12f)
            val now = player.playbackParams
            if (now.speed != speed || now.pitch != pitch) {
                player.playbackParams = PlaybackParams().setSpeed(speed).setPitch(pitch)
            }
        }
        runCatching {
            val strength = (preset?.bass ?: 0) * 10
            if (strength > 0 && bass == null) bass = BassBoost(0, player.audioSessionId)
            bass?.setStrength(strength.toShort())
            bass?.enabled = strength > 0
        }
        runCatching {
            val level = (preset?.reverb ?: 0) / 100f
            if (level > 0 && reverb == null) {
                reverb = PresetReverb(0, 0).apply {
                    this.preset = PresetReverb.PRESET_LARGEHALL
                    enabled = true
                }
                player.attachAuxEffect(reverb!!.id)
            }
            if (reverb != null) player.setAuxEffectSendLevel(level)
        }
    }

    fun release() {
        bass?.release()
        reverb?.release()
        bass = null
        reverb = null
    }
}

@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package app.pocketune.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import app.pocketune.effects.Preset
import java.nio.ByteBuffer

/** Puts [Dsp] into the player's audio path. */
class SoundEffects : BaseAudioProcessor() {
    private var dsp: Dsp? = null
    private var samples = ShortArray(0)
    private var bass = 0f
    private var reverb = 0f

    fun apply(preset: Preset?) {
        bass = (preset?.bass ?: 0) / 100f
        reverb = (preset?.reverb ?: 0) / 100f
        dsp?.let {
            it.bass = bass
            it.reverb = reverb
        }
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        dsp = Dsp(inputAudioFormat.sampleRate, inputAudioFormat.channelCount).also {
            it.bass = bass
            it.reverb = reverb
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val count = inputBuffer.remaining() / 2
        if (count == 0) return
        if (samples.size < count) samples = ShortArray(count)
        inputBuffer.asShortBuffer().get(samples, 0, count)
        inputBuffer.position(inputBuffer.limit())
        dsp?.process(samples, count)
        val output = replaceOutputBuffer(count * 2)
        output.asShortBuffer().put(samples, 0, count)
        output.limit(count * 2)
    }
}

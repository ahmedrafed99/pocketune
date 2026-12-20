package app.pocketune.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

/** Measures the effects, since an emulator test can't hear them. */
class DspTest {
    private val rate = 48000

    private fun tone(hz: Int, level: Double = 0.2) =
        ShortArray(rate) { (sin(2 * PI * hz * it / rate) * level * 32767).toInt().toShort() }

    private fun loudness(samples: ShortArray, from: Int = rate / 2, to: Int = rate) =
        sqrt((from until to).sumOf { samples[it].toDouble() * samples[it] } / (to - from))

    private fun processed(input: ShortArray, bass: Float = 0f, reverb: Float = 0f) =
        input.copyOf().also {
            Dsp(rate, 1).apply {
                this.bass = bass
                this.reverb = reverb
            }.process(it)
        }

    @Test
    fun offLeavesTheSongUntouched() {
        val input = tone(440)
        assertTrue(input.contentEquals(processed(input)))
    }

    @Test
    fun bassRaisesLowNotesComparedToHighOnes() {
        val low = tone(60)
        val high = tone(3000)
        val lowGain = loudness(processed(low, bass = 1f)) / loudness(low)
        val highGain = loudness(processed(high, bass = 1f)) / loudness(high)
        assertTrue("low $lowGain high $highGain", lowGain / highGain > 3.0)
    }

    @Test
    fun reverbKeepsRingingAfterTheSoundStops() {
        val burst = tone(440).also { it.fill(0, rate / 4, rate) }
        val tail = loudness(processed(burst, reverb = 0.5f), rate / 4 + 2400, rate / 2)
        assertEquals(0.0, loudness(burst, rate / 4 + 2400, rate / 2), 0.0)
        assertTrue("tail $tail", tail > 0.05 * loudness(burst, 0, rate / 4))
    }
}

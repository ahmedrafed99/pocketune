package app.pocketune.player

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sign
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * The app's own bass boost and reverb, so they sound the same on every phone.
 * Works on interleaved 16-bit samples. [bass] and [reverb] run from 0 to 1.
 */
class Dsp(sampleRate: Int, private val channels: Int) {
    @Volatile var bass = 0f
    @Volatile var reverb = 0f

    private val shelves = Array(channels) { LowShelf(sampleRate) }
    private val rooms = Array(channels) { Room(sampleRate, spread = (it % 2) * 23) }

    fun process(samples: ShortArray, count: Int = samples.size) {
        val boost = bass
        val wet = reverb
        if (boost <= 0f && wet <= 0f) return
        for (i in 0 until count) {
            val channel = i % channels
            var x = samples[i] / 32768f
            if (boost > 0f) x = shelves[channel].process(x, boost)
            if (wet > 0f) x = x * (1f - 0.35f * wet) + rooms[channel].process(x) * wet * 2.5f
            samples[i] = (limit(x) * 32767f).toInt().toShort()
        }
    }

    fun reset() {
        shelves.forEach { it.reset() }
        rooms.forEach { it.reset() }
    }

    /** Rounds off peaks that would otherwise crackle. */
    private fun limit(x: Float): Float {
        val level = abs(x)
        return if (level <= 0.8f) x else sign(x) * (0.8f + 0.2f * tanh((level - 0.8f) / 0.2f))
    }

    /** Raises everything below about 150 Hz by up to 15 dB. */
    private class LowShelf(private val sampleRate: Int) {
        private var amount = -1f
        private var b0 = 1f
        private var b1 = 0f
        private var b2 = 0f
        private var a1 = 0f
        private var a2 = 0f
        private var headroom = 1f
        private var z1 = 0f
        private var z2 = 0f

        fun process(x: Float, boost: Float): Float {
            if (boost != amount) tune(boost)
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y * headroom
        }

        fun reset() {
            z1 = 0f
            z2 = 0f
        }

        private fun tune(boost: Float) {
            amount = boost
            val gain = 15.0 * boost
            val a = 10.0.pow(gain / 40)
            val w = 2 * PI * 150 / sampleRate
            val alpha = sin(w) / 2 * sqrt(2.0)
            val c = cos(w)
            val r = 2 * sqrt(a) * alpha
            val a0 = (a + 1) + (a - 1) * c + r
            b0 = (a * ((a + 1) - (a - 1) * c + r) / a0).toFloat()
            b1 = (2 * a * ((a - 1) - (a + 1) * c) / a0).toFloat()
            b2 = (a * ((a + 1) - (a - 1) * c - r) / a0).toFloat()
            a1 = (-2 * ((a - 1) + (a + 1) * c) / a0).toFloat()
            a2 = (((a + 1) + (a - 1) * c - r) / a0).toFloat()
            // Turns the whole song down a little so the boosted bass has room.
            headroom = 10.0.pow(-gain * 0.3 / 20).toFloat()
        }
    }

    /** A Freeverb-style room: parallel echoes, then smeared so they blend. */
    private class Room(private val sampleRate: Int, private val spread: Int) {
        private fun line(samples: Int) = FloatArray((samples + spread) * sampleRate / 44100)

        private val combs = intArrayOf(1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617).map { line(it) }
        private val passes = intArrayOf(556, 441, 341, 225).map { line(it) }
        private val combAt = IntArray(combs.size)
        private val passAt = IntArray(passes.size)
        private val damped = FloatArray(combs.size)

        fun process(x: Float): Float {
            var out = 0f
            for (i in combs.indices) {
                val buffer = combs[i]
                val echo = buffer[combAt[i]]
                damped[i] = echo * 0.8f + damped[i] * 0.2f
                buffer[combAt[i]] = x * 0.015f + damped[i] * 0.86f
                combAt[i] = (combAt[i] + 1) % buffer.size
                out += echo
            }
            for (i in passes.indices) {
                val buffer = passes[i]
                val held = buffer[passAt[i]]
                buffer[passAt[i]] = out + held * 0.5f
                passAt[i] = (passAt[i] + 1) % buffer.size
                out = held - out
            }
            return out
        }

        fun reset() {
            combs.forEach { it.fill(0f) }
            passes.forEach { it.fill(0f) }
            damped.fill(0f)
        }
    }
}

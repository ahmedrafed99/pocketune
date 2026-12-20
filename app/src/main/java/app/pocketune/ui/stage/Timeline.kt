package app.pocketune.ui.stage

import kotlin.math.PI
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** How a movement speeds up and slows down: maps 0..1 to 0..1 (and may overshoot). */
typealias Ease = (Float) -> Float

val smooth: Ease = { if (it < 0.5f) 4 * it * it * it else 1 - (-2 * it + 2).pow(3) / 2 }
val springy: Ease = { 1 + 2.7f * (it - 1).pow(3) + 1.7f * (it - 1).pow(2) }

/** One number on its way to a new value. [arc] bends the path: it is taken off halfway there. */
class Move(
    private val get: () -> Float,
    private val set: (Float) -> Unit,
    private val to: () -> Float,
    private val ease: Ease = smooth,
    private val arc: Float = 0f,
) {
    private var from = 0f
    private var end = 0f

    fun start() {
        from = get()
        end = to()
    }

    fun at(t: Float) = set(from + (end - from) * ease(t) - arc * sin(t * PI).toFloat())
}

/** Beats played one after another; the moves inside a beat happen together. */
class Timeline {
    private class Beat(val ms: Float, val moves: List<Move>, val begin: () -> Unit, val during: (Float) -> Unit)

    private val beats = ArrayDeque<Beat>()
    private var time = -1f

    val idle get() = beats.isEmpty()

    fun then(ms: Int, vararg moves: Move, during: (Float) -> Unit = {}, begin: () -> Unit = {}) {
        beats.addLast(Beat(ms.toFloat(), moves.toList(), begin, during))
    }

    /** Runs [action] once everything before it has played. */
    fun run(action: () -> Unit) = then(1, begin = action)

    fun advance(elapsedMs: Float) {
        // The work itself is instant, so hurry when there is a queue.
        var left = elapsedMs * (1f + (beats.size - 10).coerceAtLeast(0) / 10f)
        while (left > 0 && beats.isNotEmpty()) {
            val beat = beats.first()
            if (time < 0) {
                time = 0f
                beat.begin()
                beat.moves.forEach { it.start() }
            }
            val used = min(left, beat.ms - time)
            time += used
            left -= used
            val t = (time / beat.ms).coerceAtMost(1f)
            beat.moves.forEach { it.at(t) }
            beat.during(t)
            if (time >= beat.ms) {
                beats.removeFirst()
                time = -1f
            }
        }
    }

    fun clear() {
        beats.clear()
        time = -1f
    }
}

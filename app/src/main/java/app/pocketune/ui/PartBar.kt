package app.pocketune.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import app.pocketune.R
import kotlin.math.abs

/** What a finger on a [PartBar] is moving. */
enum class Grip {
    POSITION, START, END;

    companion object {
        /**
         * Under the line, the handle within [reach] of [x], the nearer of the two; otherwise the playing
         * position, which the line itself always moves, even where a handle is.
         */
        fun at(x: Float, underLine: Boolean, startX: Float, endX: Float, reach: Float): Grip {
            val toStart = abs(x - startX)
            val toEnd = abs(x - endX)
            return when {
                !underLine || minOf(toStart, toEnd) > reach -> POSITION
                toStart < toEnd || toStart == toEnd && x < startX -> START
                else -> END
            }
        }
    }
}

/** A time bar with the playing position as a dot, and a handle under each end of the part to keep. */
class PartBar(context: Context, attributes: AttributeSet) : View(context, attributes) {
    private var length = 0L
    private var start = 0L
    private var end = 0L
    private var position = 0L
    private var grip = Grip.POSITION
    /** Where the finger has the dot; the player's own position is ignored meanwhile. */
    private var held: Long? = null

    /** Where the dot is. */
    val dotMs get() = held ?: position

    /** A finger is moving [Grip] to this time; [onRelease] when it lifts. */
    var onDrag: (Grip, Long) -> Unit = { _, _ -> }
    var onRelease: (Grip) -> Unit = {}

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val inset = context.dp(10).toFloat()
    private val lineY = context.dp(16).toFloat()
    private val knobY = context.dp(40).toFloat()

    fun show(lengthMs: Long, startMs: Long, endMs: Long, positionMs: Long) {
        if (lengthMs == length && startMs == start && endMs == end && positionMs == position) return
        length = lengthMs
        start = startMs
        end = endMs
        position = positionMs
        invalidate()
    }

    private fun xOf(ms: Long) = inset + (width - 2 * inset) * if (length > 0) ms.toFloat() / length else 0f

    private fun timeAt(x: Float) = (length * ((x - inset) / (width - 2 * inset)).coerceIn(0f, 1f)).toLong()

    override fun onDraw(canvas: Canvas) {
        fun line(from: Float, to: Float, colour: Int, thickness: Int) {
            paint.color = context.getColor(colour)
            paint.strokeWidth = context.dp(thickness).toFloat()
            paint.strokeCap = Paint.Cap.ROUND
            canvas.drawLine(from, lineY, to, lineY, paint)
        }
        val from = xOf(start)
        val to = if (length > 0) xOf(end) else width - inset
        line(inset, width - inset, R.color.mute, 2)
        line(from, to, R.color.accent, 4)
        paint.color = context.getColor(R.color.accent)
        paint.strokeWidth = context.dp(3).toFloat()
        for (x in listOf(from, to)) {
            canvas.drawLine(x, lineY, x, knobY, paint)
            canvas.drawCircle(x, knobY, context.dp(9).toFloat(), paint)
        }
        paint.color = context.getColor(R.color.text)
        canvas.drawCircle(xOf(dotMs), lineY, context.dp(7).toFloat(), paint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (length <= 0) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // The sheet scrolls; a drag along the bar must not.
                parent.requestDisallowInterceptTouchEvent(true)
                val underLine = event.y > lineY + context.dp(10)
                grip = Grip.at(event.x, underLine, xOf(start), xOf(end), context.dp(24).toFloat())
                if (grip == Grip.POSITION) drag(event.x)
            }
            MotionEvent.ACTION_MOVE -> drag(event.x)
            MotionEvent.ACTION_UP -> {
                onRelease(grip)
                held = null
            }
            MotionEvent.ACTION_CANCEL -> held = null
        }
        return true
    }

    private fun drag(x: Float) {
        val ms = timeAt(x)
        if (grip == Grip.POSITION) {
            held = ms
            invalidate()
        }
        onDrag(grip, ms)
    }
}

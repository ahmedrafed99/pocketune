package app.pocketune.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import app.pocketune.R
import app.pocketune.remote.Mood

/** Claude as a little pixel creature, drawn on a 20 by 20 grid and animated to suit the [mood]. */
class BuddyView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    var mood = Mood.THINKING
        set(value) {
            if (field != value) frame = 0
            field = value
            invalidate()
        }
    private var frame = 0
    private val paint = Paint()
    private val body = context.getColor(R.color.claude)
    private val eyes = context.getColor(R.color.on_accent)
    private val gold = context.getColor(R.color.accent)
    private val step = Runnable {
        frame++
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        removeCallbacks(step)
        val unit = minOf(width, height) / 20f
        canvas.scale(unit, unit)
        val t = frame
        val beat = t % 12
        when (mood) {
            Mood.THINKING -> {
                draw(canvas, eye = LOOK[beat], shut = beat == 11)
                for (i in 0..2) if (t % 4 > i) box(canvas, 14 + i * 2, 3 - i % 2, 1, 1, gold)
            }
            Mood.SEARCHING -> draw(canvas, x = WALK[beat], legs = 1 + t % 2, eye = if (beat < 6) 1 else -1)
            Mood.DOWNLOADING -> {
                val fall = t % 6
                val raised = if (fall > 3) 2 else 1
                draw(canvas, left = raised, right = raised, eyeY = if (fall < 4) -1 else 0, y = if (fall == 5) 1 else 0)
                if (fall < 5) {
                    box(canvas, 9, fall, 1, 3, gold)
                    box(canvas, 8, fall + 2, 1, 1, gold)
                    box(canvas, 10, fall, 1, 1, gold)
                }
            }
            Mood.TIDYING -> {
                draw(canvas, left = if (t % 2 == 1) 2 else 0, right = if (t % 2 == 1) 0 else 2, eyeY = 1)
                box(canvas, if (t % 2 == 1) 1 else 17, 5 + t % 3, 2, 2, gold)
            }
            Mood.DONE -> {
                val y = HOP[beat]
                val up = if (y < 0) 3 else 0
                draw(canvas, y = y, left = up, right = up, shut = y < 0)
                if (y < -2) SPARKS.forEach { (sx, sy) -> box(canvas, sx, sy, 1, 1, gold) }
            }
        }
        if (isShown) postDelayed(step, PACE.getValue(mood))
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(step)
        super.onDetachedFromWindow()
    }

    /** [y] lifts him, [eye] and [eyeY] look around, [legs] picks which pair steps, [left] and [right] raise arms. */
    private fun draw(
        canvas: Canvas, x: Int = 0, y: Int = 0, eye: Int = 0, eyeY: Int = 0,
        shut: Boolean = false, legs: Int = 0, left: Int = 0, right: Int = 0,
    ) {
        val px = 4 + x
        val py = 6 + y
        box(canvas, px + 1, py, 10, 8, body)
        box(canvas, px - 1, py + 3 - left, 2, 2, body)
        box(canvas, px + 11, py + 3 - right, 2, 2, body)
        listOf(2, 4, 7, 9).forEachIndexed { i, leg ->
            box(canvas, px + leg, py + 8, 1, if (legs != 0 && i % 2 == legs - 1) 1 else 2, body)
        }
        listOf(3, 8).forEach {
            box(canvas, px + it + eye, py + 2 + eyeY + if (shut) 1 else 0, 1, if (shut) 1 else 2, eyes)
        }
    }

    private fun box(canvas: Canvas, x: Int, y: Int, w: Int, h: Int, color: Int) {
        paint.color = color
        canvas.drawRect(x.toFloat(), y.toFloat(), (x + w).toFloat(), (y + h).toFloat(), paint)
    }

    private companion object {
        val LOOK = intArrayOf(0, 0, 0, 1, 1, 1, 0, 0, -1, -1, -1, 0)
        val WALK = intArrayOf(-2, -1, 0, 1, 2, 2, 2, 1, 0, -1, -2, -2)
        val HOP = intArrayOf(0, 1, -2, -4, -5, -4, -2, 1, 0, 0, 0, 0)
        val SPARKS = listOf(1 to 4, 18 to 3, 3 to 1, 16 to 7)
        val PACE = mapOf(
            Mood.THINKING to 260L, Mood.SEARCHING to 180L, Mood.DOWNLOADING to 190L,
            Mood.TIDYING to 160L, Mood.DONE to 150L,
        )
    }
}

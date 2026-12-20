package app.pocketune.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import app.pocketune.R
import kotlin.math.abs
import kotlin.math.sin

/** How Claude's little creature is standing right now. All from 0 to 1 unless said otherwise. */
class Pose {
    var walk = 0f
    /** Arms up. */
    var lift = 0f
    /** Below 0 stretches him, above 0 flattens him. */
    var squash = 0f
    var happy = 0f
    /** -1 looks left, 1 right. */
    var look = 0f
}

/** Draws him around (0, 0), about 90 wide and 70 high, breathing and blinking by [now] (ms). */
class BuddyPainter(context: Context) {
    private val body = context.getColor(R.color.claude)
    private val eyes = context.getColor(R.color.on_accent)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun draw(canvas: Canvas, pose: Pose, now: Long) {
        val step = sin(now / 1000f * 14f) * pose.walk
        val breathe = sin(now / 1000f * 2.6f) * 1.2f
        val blink = if (now % 3200 < 130) 0.15f else 1f
        canvas.save()
        canvas.translate(0f, -abs(step) * 5)
        paint.style = Paint.Style.FILL
        paint.color = 0x66000000
        val shadow = 30 - abs(step) * 6
        canvas.drawOval(-shadow, 28 + abs(step) * 5, shadow, 38 + abs(step) * 5, paint)
        canvas.rotate(step * 3.4f)
        canvas.scale(1 + pose.squash * 0.2f, 1 - pose.squash * 0.2f + breathe * 0.008f, 0f, 32f)
        paint.color = body
        LEGS.forEachIndexed { i, x -> box(canvas, x, 14f, 5.5f, 17 + (if (i % 2 == 1) step else -step) * 5, 2.5f) }
        for (side in intArrayOf(-1, 1)) {
            canvas.save()
            canvas.translate(side * 26f, 0f)
            canvas.rotate(side * -pose.lift * 77 + step * 14)
            box(canvas, if (side < 0) -15f else 0f, -6f, 15f, 12f, 5f)
            canvas.restore()
        }
        box(canvas, -28f, -26 + breathe * 0.4f, 56f, 44f, 11f)
        paint.color = eyes
        for (x in floatArrayOf(-13f, 13f)) {
            if (pose.happy > 0.5f) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 3.5f
                paint.strokeCap = Paint.Cap.ROUND
                canvas.drawArc(x - 5, -10f, x + 5, 0f, 200f, 140f, false, paint)
                paint.style = Paint.Style.FILL
            } else {
                box(canvas, x - 3.5f + pose.look * 4, -7 - 6 * blink - pose.lift * 3, 7f, 13 * blink, 3.5f)
            }
        }
        canvas.restore()
    }

    private fun box(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, r: Float) =
        canvas.drawRoundRect(x, y, x + w, y + h, r, r, paint)

    private companion object {
        val LEGS = floatArrayOf(-22f, -11f, 7f, 18f)
    }
}

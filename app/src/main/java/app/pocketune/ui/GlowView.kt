package app.pocketune.ui

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import app.pocketune.R

/** A soft gold glow round the edge of the screen that slowly breathes. Touches pass through it. */
class GlowView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = context.getColor(R.color.accent)
    }
    private var breathing: ObjectAnimator? = null

    override fun onDraw(canvas: Canvas) {
        val ring = context.dp(2).toFloat()
        val corner = context.dp(26).toFloat()
        paint.strokeWidth = ring
        for (i in 0 until RINGS) {
            val inset = ring * i + ring / 2
            val fade = 1f - i.toFloat() / RINGS
            paint.alpha = if (i == 0) 255 else (150 * fade * fade).toInt()
            canvas.drawRoundRect(inset, inset, width - inset, height - inset, corner - inset, corner - inset, paint)
        }
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        // Also called while the parent class is being built, when nothing is shown yet.
        if (!isShown) {
            breathing?.cancel()
            breathing = null
        } else if (breathing == null) {
            breathing = ObjectAnimator.ofFloat(this, ALPHA, 1f, 0.35f).apply {
                duration = 1100
                repeatMode = ValueAnimator.REVERSE
                repeatCount = ValueAnimator.INFINITE
                start()
            }
        }
    }

    private companion object {
        const val RINGS = 12
    }
}

package app.pocketune.ui

import android.content.Context
import android.graphics.Canvas
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import app.pocketune.remote.Mood
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** The creature on the note card, moving to suit the [mood]. */
class BuddyView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    var mood = Mood.THINKING
    private val painter = BuddyPainter(context)
    private val pose = Pose()

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        val t = now / 1000f
        pose.walk = when (mood) {
            Mood.SEARCHING -> 1f
            Mood.TIDYING -> 0.6f
            else -> 0f
        }
        pose.look = if (mood == Mood.THINKING || mood == Mood.SEARCHING) sin(t * 2) else 0f
        pose.lift = if (mood == Mood.DOWNLOADING) 0.7f + sin(t * 7) * 0.3f else 0f
        pose.happy = if (mood == Mood.DONE) 1f else 0f
        val hop = if (mood == Mood.DONE) abs(sin(t * PI.toFloat() * 1.5f)) else 0f
        val scale = minOf(width, height) / 84f
        canvas.translate(width / 2f, height / 2f)
        canvas.scale(scale, scale)
        canvas.translate(0f, -hop * 12)
        painter.draw(canvas, pose, now)
        if (isShown) postInvalidateOnAnimation()
    }
}

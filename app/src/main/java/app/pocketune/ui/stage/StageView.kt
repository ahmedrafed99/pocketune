package app.pocketune.ui.stage

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.text.TextPaint
import android.text.TextUtils
import android.util.AttributeSet
import android.view.View
import app.pocketune.R
import app.pocketune.download.DownloadQueue
import app.pocketune.ui.BuddyPainter

/** Draws the [Scene] and moves it on, frame by frame. */
class StageView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    /** Set by the director before anything is played. */
    var scene: Scene? = null

    private var last = 0L
    private val painter = BuddyPainter(context)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val heading = context.resources.getFont(R.font.display)
    private val body = context.resources.getFont(R.font.body)
    private val background = color(R.color.background)
    private val card = color(R.color.card)
    private val grooves = color(R.color.line)
    private val ink = color(R.color.text)
    private val mute = color(R.color.mute)
    private val gold = color(R.color.accent)
    private val deep = color(R.color.accent_deep)
    private val dark = color(R.color.on_accent)

    override fun onDraw(canvas: Canvas) {
        val scene = scene ?: return
        val now = SystemClock.uptimeMillis()
        val elapsed = if (last == 0L) 0f else (now - last).coerceAtMost(50L).toFloat()
        last = now
        scene.timeline.advance(elapsed)
        follow(scene)

        canvas.drawColor(background)
        val unit = minOf(width / 360f, height / 720f)
        canvas.translate((width - 360 * unit) / 2, 0f)
        canvas.scale(unit, unit)
        write(canvas, "Claude at work", 22f, 46f, 26f, ink, heading)
        write(canvas, "Tap to close", 338f, 44f, 12f, mute, body, Paint.Align.RIGHT)
        scene.folders.forEach { draw(canvas, it) }
        scene.cards.filter { !it.carried }.forEach { draw(canvas, it) }
        canvas.save()
        canvas.translate(scene.hero.x, scene.hero.y)
        painter.draw(canvas, scene.hero.pose, now)
        canvas.restore()
        scene.cards.filter { it.carried }.forEach { draw(canvas, it) }
        sparkle(canvas, scene, elapsed / 1000)
        if (isShown) postInvalidateOnAnimation() else last = 0L
    }

    /** Keeps downloading cards in step with the real download. */
    private fun follow(scene: Scene) = scene.cards.forEach { card ->
        val link = card.link ?: return@forEach
        val job = DownloadQueue.jobs.firstOrNull { it.url == link }
        if (job == null) {
            card.link = null
            card.ring = -1f
        } else {
            if (job.title != job.url) card.title = job.title
            card.artist = job.error ?: job.status
            card.ring = job.progress / 100f
        }
    }

    private fun draw(canvas: Canvas, it: Card) {
        if (it.scale <= 0f) return
        canvas.save()
        canvas.translate(it.x, it.y)
        canvas.rotate(it.rotation)
        canvas.scale(it.scale, it.scale)
        fill.color = card
        fill.setShadowLayer(14 + it.glow * 22, 0f, 0f, if (it.glow > 0.05f) gold else 0x99000000.toInt())
        canvas.drawRoundRect(-158f, -29f, 158f, 29f, 16f, 16f, fill)
        fill.clearShadowLayer()
        if (it.glow > 0.05f) {
            line.color = gold
            line.alpha = (255 * it.glow.coerceAtMost(1f)).toInt()
            line.strokeWidth = 1.5f
            canvas.drawRoundRect(-158f, -29f, 158f, 29f, 16f, 16f, line)
        }
        val art = RectF(-148f, -20f, -108f, 20f)
        val cover = it.cover
        if (cover != null) {
            canvas.save()
            canvas.clipPath(Path().apply { addRoundRect(art, 11f, 11f, Path.Direction.CW) })
            canvas.drawBitmap(cover, null, art, fill)
            canvas.restore()
        } else {
            fill.shader = LinearGradient(art.left, art.top, art.right, art.bottom, deep, grooves, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(art, 11f, 11f, fill)
            fill.shader = null
            write(canvas, "♪", art.centerX(), 7f, 20f, ink, body, Paint.Align.CENTER)
        }
        val room = if (it.ring >= 0) 208f else 244f
        write(canvas, it.title, -98f, -3f, 14.5f, ink, body, room = room, bold = true)
        write(canvas, it.artist, -98f, 16f, 12f, mute, body, room = room)
        if (it.ring >= 0) {
            line.strokeWidth = 3f
            line.color = grooves
            canvas.drawCircle(132f, 0f, 13f, line)
            line.color = gold
            canvas.drawArc(119f, -13f, 145f, 13f, -90f, it.ring * 360, false, line)
        }
        canvas.restore()
    }

    private fun draw(canvas: Canvas, folder: Folder) {
        if (folder.scale <= 0f) return
        canvas.save()
        canvas.translate(folder.x, folder.y)
        canvas.scale(folder.scale * (1 + folder.bump * 0.12f), folder.scale * (1 - folder.bump * 0.1f))
        fill.color = deep
        if (folder.open > 0.05f) fill.setShadowLayer(folder.open * 30, 0f, 0f, gold)
        canvas.drawRoundRect(-62f, -42f, -12f, -22f, 8f, 8f, fill)
        canvas.drawRoundRect(-62f, -32f, 62f, 44f, 14f, 14f, fill)
        fill.clearShadowLayer()
        fill.color = ink
        canvas.drawRoundRect(-50f, -28 - folder.open * 16, 50f, 12f, 6f, 6f, fill)
        fill.color = gold
        canvas.drawRoundRect(-64f, -18 + folder.open * 11, 64f, 44f, 14f, 14f, fill)
        write(canvas, folder.name, 0f, 16 + folder.open * 6, 16f, dark, body, Paint.Align.CENTER, 112f, bold = true)
        val songs = "${folder.count} ${if (folder.count == 1) "song" else "songs"}"
        write(canvas, songs, 0f, 33 + folder.open * 4, 11f, dark, body, Paint.Align.CENTER)
        canvas.restore()
    }

    private fun sparkle(canvas: Canvas, scene: Scene, seconds: Float) {
        scene.sparks.removeAll { it.life <= 0 }
        fill.color = gold
        for (spark in scene.sparks) {
            spark.x += spark.vx * seconds
            spark.y += spark.vy * seconds
            spark.vy += 130 * seconds
            spark.life -= seconds * 1.3f
            fill.alpha = (255 * spark.life.coerceIn(0f, 1f)).toInt()
            canvas.drawCircle(spark.x, spark.y, spark.radius, fill)
        }
        fill.alpha = 255
    }

    private fun write(
        canvas: Canvas, words: String, x: Float, y: Float, size: Float, color: Int, face: Typeface,
        align: Paint.Align = Paint.Align.LEFT, room: Float = 320f, bold: Boolean = false,
    ) {
        text.typeface = face
        text.textSize = size
        text.color = color
        text.textAlign = align
        text.isFakeBoldText = bold
        canvas.drawText(TextUtils.ellipsize(words, text, room, TextUtils.TruncateAt.END).toString(), x, y, text)
    }

    private fun color(id: Int) = context.getColor(id)
}

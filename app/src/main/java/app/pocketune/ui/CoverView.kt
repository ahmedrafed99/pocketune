package app.pocketune.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Rect
import android.util.AttributeSet
import android.util.LruCache
import android.widget.ImageView
import app.pocketune.R
import app.pocketune.library.Covers
import app.pocketune.library.Track
import java.io.File

/** A square, rounded cover: one picture, four for a playlist, or an icon when there is none. */
class CoverView(context: Context, attributes: AttributeSet? = null) : ImageView(context, attributes) {
    private var shown = ""

    init {
        setBackgroundResource(R.drawable.art)
        clipToOutline = true
    }

    /** The first cover found, in one colour; null when there is none. */
    var tint: Int? = null
        private set

    fun show(tracks: List<Track>, icon: Int = R.drawable.ic_note) {
        val files = tracks.map { Covers.fileOf(it) }.distinct().filter { it.exists() }
        val used = if (files.size >= 4) files.take(4) else files.take(1)
        val key = used.joinToString { "${it.path}:${it.lastModified()}" }.ifEmpty { "icon$icon" }
        if (key == shown) return
        shown = key
        val size = layoutParams?.width?.takeIf { it > 0 } ?: context.dp(320)
        val images = used.mapNotNull { load(it, if (used.size > 1) size / 2 else size) }
        tint = images.firstOrNull()?.let { Bitmap.createScaledBitmap(it, 1, 1, true).getPixel(0, 0) }
        if (images.isEmpty()) {
            scaleType = ScaleType.CENTER
            imageTintList = ColorStateList.valueOf(context.getColor(R.color.accent))
            setImageResource(icon)
        } else {
            scaleType = ScaleType.CENTER_CROP
            imageTintList = null
            setImageBitmap(if (images.size == 4) collage(images, size) else images.first())
        }
    }

    private fun collage(images: List<Bitmap>, size: Int): Bitmap {
        val result = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val half = size / 2
        images.forEachIndexed { i, image ->
            val x = (i % 2) * half
            val y = (i / 2) * half
            canvas.drawBitmap(image, null, Rect(x, y, x + half, y + half), null)
        }
        return result
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val side = minOf(measuredWidth, measuredHeight)
        setMeasuredDimension(side, side)
    }

    private companion object {
        val cache = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
            override fun sizeOf(key: String, value: Bitmap) = value.byteCount
        }

        /** Reads a picture no larger than needed, so long lists stay light. */
        fun load(file: File, size: Int): Bitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= size) sample *= 2
            val key = "${file.path}:${file.lastModified()}:$sample"
            return cache.get(key)
                ?: BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
                    ?.also { cache.put(key, it) }
        }
    }
}

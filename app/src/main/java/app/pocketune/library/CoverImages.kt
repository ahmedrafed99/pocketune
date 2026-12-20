package app.pocketune.library

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.io.File

/** Decoded cover pictures, kept in memory so they aren't read from disk again and again. */
object CoverImages {
    private val cache = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** Reads a picture no larger than needed, so long lists stay light. Null if there is none. */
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

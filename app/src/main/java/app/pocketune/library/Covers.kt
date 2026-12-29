package app.pocketune.library

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import app.pocketune.util.Network
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/** Cover pictures, one square JPEG per online item, so trimmed copies share their original's. */
object Covers {
    const val SIZE = 600
    private lateinit var dir: File
    private val fetching = AtomicBoolean()

    fun init(context: Context) {
        dir = File(context.filesDir, "covers").apply { mkdirs() }
    }

    fun fileOf(track: Track) = File(dir, Library.sourceOf(track).replace(Regex("[^A-Za-z0-9_-]"), "_") + ".jpg")

    fun totalBytes() = dir.listFiles().orEmpty().sumOf { it.length() }

    /** Downloads a picture and keeps its middle square. Call off the main thread; failures are ignored. */
    fun save(track: Track, url: String): Boolean = runCatching {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 15_000
        val image = try {
            connection.inputStream.use { BitmapFactory.decodeStream(it) } ?: return false
        } finally {
            connection.disconnect()
        }
        store(track, image)
    }.getOrDefault(false)

    /** The same, for a picture found inside an imported file. */
    fun save(track: Track, picture: ByteArray): Boolean = runCatching {
        store(track, BitmapFactory.decodeByteArray(picture, 0, picture.size) ?: return false)
    }.getOrDefault(false)

    private fun store(track: Track, image: Bitmap): Boolean {
        val side = minOf(image.width, image.height)
        val square = Bitmap.createBitmap(image, (image.width - side) / 2, (image.height - side) / 2, side, side)
        val scaled = if (side > SIZE) Bitmap.createScaledBitmap(square, SIZE, SIZE, true) else square
        val temp = File(fileOf(track).path + ".tmp")
        temp.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        return temp.renameTo(fileOf(track))
    }

    /** Deletes the picture once no remaining song uses it. */
    fun forget(track: Track, remaining: List<Track>) {
        val file = fileOf(track)
        if (remaining.none { fileOf(it) == file }) file.delete()
    }

    /** Songs downloaded before covers existed: YouTube's pictures can be found from the video id. */
    fun fetchMissing() {
        if (!fetching.compareAndSet(false, true)) return
        thread {
            try {
                fetch()
            } finally {
                fetching.set(false)
            }
        }
    }

    private fun fetch() {
        for (track in Library.tracks) {
            if (!Network.mayDownload()) return
            val (site, id) = Library.sourceOf(track).split(' ', limit = 2).takeIf { it.size == 2 } ?: continue
            if (site != "youtube" || fileOf(track).exists()) continue
            val found = listOf("maxresdefault", "mqdefault").any { save(track, "https://i.ytimg.com/vi/$id/$it.jpg") }
            if (found) Library.changed.emit()
        }
    }
}

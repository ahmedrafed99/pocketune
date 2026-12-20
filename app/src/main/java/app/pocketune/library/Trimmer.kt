package app.pocketune.library

import android.media.MediaMetadataRetriever
import app.pocketune.media.Remux
import java.io.File

/** Turns a song's start and end points into a real, shorter file. Call off the main thread. */
object Trimmer {
    /** Returns the new song; the original is untouched. */
    fun cut(track: Track): Track {
        val source = Library.fileOf(track)
        val name = "${source.nameWithoutExtension.substringBefore("-cut")}-cut${System.currentTimeMillis()}"
        val endUs = if (track.endMs > 0) track.endMs * 1000 else Long.MAX_VALUE
        val file = Remux.audio(source, name, track.startMs * 1000, endUs)
        return track.copy(file = file.name, durationMs = lengthOf(file), startMs = 0, endMs = 0)
    }

    /** Also used for downloads from sites that don't say how long a song is. */
    fun lengthOf(file: File): Long {
        val reader = MediaMetadataRetriever()
        return try {
            reader.setDataSource(file.path)
            reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 0
        } catch (e: Exception) {
            0
        } finally {
            reader.release()
        }
    }
}

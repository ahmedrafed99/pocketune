package app.pocketune.download

import android.content.Context
import android.media.MediaMetadataRetriever
import android.util.Log
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import app.pocketune.library.Library
import app.pocketune.library.Track
import org.json.JSONObject
import java.io.File

/** Downloads one link (a song or a playlist) into the library. */
object Downloader {
    private const val NAME = "@NAME@"
    private const val DONE = "@DONE@"

    fun download(context: Context, url: String, onUpdate: () -> Unit) {
        val partial = File(Library.musicDir.parentFile, "partial/${url.hashCode()}").apply { mkdirs() }
        val request = YoutubeDLRequest(url)
            // Best audio stream as published (no re-encoding). "b" only if there is no audio-only one.
            .addOption("-f", "ba/b")
            .addOption("-S", "acodec:opus,abr,+res")
            .addOption("-o", "${partial.path}/%(extractor)s-%(id).80B.%(ext)s")
            .addOption("--no-playlist")
            .addOption("--ignore-errors")
            .addOption("--no-mtime")
            .addOption("--no-simulate")
            .addOption("--progress")
            .addOption("--newline")
        request.addCommands(
            listOf(
                "--print", "before_dl:$NAME%(title)s",
                "--print", "after_move:$DONE%(.{title,uploader,artist,duration,filepath})j",
            )
        )
        YoutubeDL.execute(request, url, false) { percent, _, line ->
            runCatching {
                when {
                    line.startsWith(NAME) ->
                        DownloadQueue.update(url) { it.copy(title = line.removePrefix(NAME), progress = 0) }
                    line.startsWith(DONE) -> keep(JSONObject(line.removePrefix(DONE)))
                    percent >= 0 -> DownloadQueue.update(url) {
                        it.copy(progress = percent.toInt(), status = "${percent.toInt()}%")
                    }
                }
                onUpdate()
            }.onFailure { Log.e("Downloader", "bad output: $line", it) }
        }
        partial.deleteRecursively()
    }

    private fun keep(info: JSONObject) {
        fun text(key: String) = if (info.isNull(key)) "" else info.optString(key)
        val audio = AudioOnly.from(File(info.getString("filepath")))
        val target = File(Library.musicDir, audio.name)
        if (!audio.renameTo(target)) return
        Library.add(
            Track(
                file = target.name,
                title = text("title").ifEmpty { target.nameWithoutExtension },
                artist = text("artist").ifEmpty { text("uploader").removeSuffix(" - Topic") },
                durationMs = (info.optDouble("duration", 0.0) * 1000).toLong().takeIf { it > 0 } ?: lengthOf(target),
            )
        )
    }

    /** For sites that don't say how long a song is. */
    private fun lengthOf(file: File): Long {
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

package app.pocketune.download

import android.content.Context
import android.util.Log
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import app.pocketune.library.Covers
import app.pocketune.library.Library
import app.pocketune.library.Playlists
import app.pocketune.library.SyncedLinks
import app.pocketune.library.Track
import app.pocketune.library.Trimmer
import app.pocketune.util.Prefs
import org.json.JSONObject
import java.io.File

/** Downloads one link (a song or a playlist) into the library. */
object Downloader {
    private const val NAME = "@NAME@"
    private const val DONE = "@DONE@"

    private fun partialRoot() = File(Library.musicDir.parentFile, "partial")

    /** Where a link's unfinished files wait, so a retry can carry on from them. */
    private fun partialOf(url: String) = File(partialRoot(), "${url.hashCode()}")

    /** Deletes the unfinished files of a link that was given up on. */
    fun discard(url: String) {
        partialOf(url).deleteRecursively()
    }

    /** Deletes unfinished files that belong to none of the [queued] links. */
    fun discardAllBut(queued: List<String>) {
        val kept = queued.map { partialOf(it).name }.toSet()
        partialRoot().listFiles().orEmpty().filter { it.name !in kept }.forEach { it.deleteRecursively() }
    }

    /** Returns how many songs were added. Songs already in the library are skipped. */
    fun download(context: Context, url: String, onUpdate: () -> Unit): Int {
        val partial = partialOf(url).apply { mkdirs() }
        val deleted = if (SyncedLinks.isPlaylist(url)) Prefs.deletedSongs else emptySet()
        val have = Library.tracks.map { Library.sourceOf(it) } + deleted
        val archive = File(partial, "have.txt").apply { writeText(have.joinToString("") { "$it\n" }) }
        var added = 0
        val request = YoutubeDLRequest(url)
            // Best audio stream as published (no re-encoding). "b" only if there is no audio-only one.
            .addOption("-f", "ba/b")
            .addOption("-S", "acodec:opus,abr,+res")
            .addOption("-o", "${partial.path}/%(extractor)s-%(id).80B.%(ext)s")
            .addOption("--no-playlist")
            .addOption("--download-archive", archive.path)
            .addOption("--ignore-errors")
            .addOption("--no-mtime")
            .addOption("--no-simulate")
            .addOption("--progress")
            .addOption("--newline")
        request.addCommands(
            listOf(
                "--print", "before_dl:$NAME%(.{title,playlist_title,playlist_index,n_entries})j",
                "--print", "after_move:$DONE%(.{title,uploader,artist,duration,filepath,thumbnail})j",
            )
        )
        YoutubeDL.execute(request, url, false) { percent, _, line ->
            runCatching {
                val changed = when {
                    line.startsWith(NAME) -> starting(url, JSONObject(line.removePrefix(NAME)))
                    line.startsWith(DONE) -> {
                        if (keep(url, JSONObject(line.removePrefix(DONE)))) added++
                        false
                    }
                    percent >= 0 -> DownloadQueue.update(url) {
                        it.copy(progress = percent.toInt(), status = "${it.count}${percent.toInt()}%")
                    }
                    else -> false
                }
                if (changed) onUpdate()
            }.onFailure { Log.e("Downloader", "bad output: $line", it) }
        }
        partial.deleteRecursively()
        return added
    }

    private fun starting(url: String, info: JSONObject): Boolean {
        val total = info.optInt("n_entries")
        val count = if (total > 1) "${info.optInt("playlist_index")} of $total · " else ""
        if (SyncedLinks.isPlaylist(url)) {
            SyncedLinks.save(url,if (info.isNull("playlist_title")) url else info.optString("playlist_title", url))
        }
        return DownloadQueue.update(url) {
            it.copy(title = info.optString("title"), progress = 0, count = count, status = "${count}0%")
        }
    }

    private fun keep(url: String, info: JSONObject): Boolean {
        fun text(key: String) = if (info.isNull(key)) "" else info.optString(key)
        val audio = AudioOnly.from(File(info.getString("filepath")))
        val target = File(Library.musicDir, audio.name)
        if (!audio.renameTo(target)) return false
        val track = Track(
            file = target.name,
            title = text("title").ifEmpty { target.nameWithoutExtension },
            artist = text("artist").ifEmpty { text("uploader").removeSuffix(" - Topic") },
            durationMs = (info.optDouble("duration", 0.0) * 1000).toLong().takeIf { it > 0 } ?: Trimmer.lengthOf(target),
        )
        text("thumbnail").takeIf { it.isNotEmpty() }?.let { Covers.save(track, it) }
        Library.add(track)
        SyncedLinks.all.firstOrNull { it.url == url }?.let { Playlists.addFromLink(url, it.name, track.file) }
        return true
    }
}

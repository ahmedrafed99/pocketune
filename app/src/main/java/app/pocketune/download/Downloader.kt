package app.pocketune.download

import android.content.Context
import android.util.Log
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import app.pocketune.library.Covers
import app.pocketune.library.Library
import app.pocketune.library.Playlists
import app.pocketune.library.Track
import app.pocketune.library.Trimmer
import app.pocketune.media.AudioOnly
import app.pocketune.util.Prefs
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** Downloads one link (a song, part of one, or a playlist) into the library. */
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

    /** [unavailable] counts the songs of a playlist that no longer exist to download. */
    data class Result(val added: Int, val unavailable: Int)

    /** Songs already in the library are skipped. */
    fun download(context: Context, url: String, onUpdate: () -> Unit): Result {
        val link = Link.parse(url)
        val partial = partialOf(url).apply { mkdirs() }
        val playlist = Link.isPlaylist(link.url)
        val deleted = if (playlist) Prefs.deletedSongs else emptySet()
        // Another part of a video we have is a new song, so a clip is never skipped.
        val have = if (link.clip != null) emptyList() else Library.tracks.map { Library.sourceOf(it) } + deleted
        val archive = File(partial, "have.txt").apply { writeText(have.joinToString("") { "$it\n" }) }
        var added = 0
        var unavailable = 0
        var cutFailed: Throwable? = null
        val request = Engine.preferOpus(YoutubeDLRequest(link.picked.ifEmpty { listOf(link.url) }))
            // Best audio stream as published (no re-encoding). "b" only if there is no audio-only one.
            .addOption("-f", "ba/b")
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
                "--print", "before_dl:$NAME%(.{title,playlist_index,n_entries})j",
                "--print", "after_move:$DONE%(.{title,uploader,artist,duration,filepath,thumbnail,playlist_title})j",
            )
        )
        val onLine = { percent: Float, _: Long, line: String ->
            runCatching {
                val changed = when {
                    line.startsWith(NAME) -> starting(url, JSONObject(line.removePrefix(NAME)))
                    line.startsWith(DONE) -> {
                        val info = JSONObject(line.removePrefix(DONE))
                        runCatching { if (keep(link, info)) added++ }
                            .onFailure { if (link.clip != null) cutFailed = it else throw it }
                        false
                    }
                    percent >= 0 -> DownloadQueue.update(url) {
                        it.copy(progress = percent.toInt(), status = "${it.count}${percent.toInt()}%")
                    }
                    else -> false
                }
                if (changed) onUpdate()
            }.onFailure { Log.e("Downloader", "bad output: $line", it) }
            Unit
        }
        try {
            YoutubeDL.execute(request, url, false, onLine)
        } catch (e: YoutubeDLException) {
            // The rest of the playlist is saved, so songs that are gone are no reason to fail.
            if (!playlist) throw e
            unavailable = Unavailable.count(e.message.orEmpty()) ?: throw e
            Prefs.unavailableSongs += Unavailable.sources(e.message.orEmpty())
        }
        // The whole download is kept for a retry.
        cutFailed?.let { throw IOException("ERROR: Couldn't cut that part. Are the times within the video?", it) }
        partial.deleteRecursively()
        return Result(added, unavailable)
    }

    private fun starting(url: String, info: JSONObject): Boolean {
        val total = info.optInt("n_entries")
        val count = if (total > 1) "${info.optInt("playlist_index")} of $total · " else ""
        return DownloadQueue.update(url) {
            it.copy(title = info.optString("title"), progress = 0, count = count, status = "${count}0%")
        }
    }

    private fun keep(link: Link, info: JSONObject): Boolean {
        val clip = link.clip
        fun text(key: String) = if (info.isNull(key)) "" else info.optString(key)
        val whole = AudioOnly.from(File(info.getString("filepath")))
        // Cut before moving, so a whole copy already in the library is left alone.
        val audio = if (clip == null) whole else Trimmer.cut(whole, clip.startMs, clip.endMs)
        val target = File(Library.musicDir, audio.name)
        if (!audio.renameTo(target)) return false
        val track = Track(
            file = target.name,
            title = text("title").ifEmpty { target.nameWithoutExtension },
            artist = text("artist").ifEmpty { text("uploader").removeSuffix(" - Topic") },
            durationMs = (info.optDouble("duration", 0.0) * 1000).toLong().takeIf { it > 0 && clip == null }
                ?: Trimmer.lengthOf(target),
        )
        text("thumbnail").takeIf { it.isNotEmpty() }?.let { Covers.save(track, it) }
        Library.add(track)
        if (Link.isPlaylist(link.url)) {
            Playlists.addFromLink(link.url, text("playlist_title").ifEmpty { link.url }, track.file)
        }
        return true
    }
}

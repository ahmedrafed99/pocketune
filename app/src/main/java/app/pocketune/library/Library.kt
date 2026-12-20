package app.pocketune.library

import android.content.Context
import app.pocketune.util.Prefs
import app.pocketune.util.Signal
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Track(
    val file: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val preset: Int = 0,
    val effectOn: Boolean = false,
    val startMs: Long = 0,
    /** 0 means "to the end". */
    val endMs: Long = 0,
)

/** The downloaded songs, newest first, with their details kept in one JSON index. */
object Library {
    val changed = Signal()
    lateinit var musicDir: File
        private set
    private lateinit var index: File

    @Volatile
    var tracks: List<Track> = emptyList()
        private set

    fun init(context: Context) {
        musicDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "music").apply { mkdirs() }
        index = File(context.filesDir, "library.json")
        tracks = runCatching {
            val array = JSONArray(index.readText())
            (0 until array.length()).map { array.getJSONObject(it) }.map {
                Track(
                    it.getString("file"), it.getString("title"), it.getString("artist"), it.getLong("duration"),
                    it.optInt("preset"), it.optBoolean("effectOn"), it.optLong("start"), it.optLong("end"),
                )
            }
        }.getOrDefault(emptyList()).filter { fileOf(it).exists() }
    }

    fun fileOf(track: Track) = File(musicDir, track.file)

    fun find(file: String) = tracks.firstOrNull { it.file == file }

    /** Which online item a song came from, as yt-dlp names it: file names are "site-id". */
    fun sourceOf(track: Track) = track.file.substringBeforeLast('.').substringBefore("-cut").replaceFirst('-', ' ')

    @Synchronized
    fun add(track: Track) = save(listOf(track) + tracks.filter { it.file != track.file })

    /** Saves new details of a song, keeping its place in the list. */
    @Synchronized
    fun update(track: Track) = save(tracks.map { if (it.file == track.file) track else it })

    /** Puts [new] where [old] was and deletes the old audio. */
    @Synchronized
    fun replace(old: Track, new: Track) {
        if (old.file != new.file) fileOf(old).delete()
        Playlists.moved(old.file, new.file)
        PlayCounts.songMoved(old.file, new.file)
        save(tracks.map { if (it.file == old.file) new else it })
    }

    @Synchronized
    fun remove(track: Track) {
        fileOf(track).delete()
        Prefs.deletedSongs += sourceOf(track)
        val remaining = tracks.filter { it.file != track.file }
        Covers.forget(track, remaining)
        Playlists.moved(track.file, null)
        PlayCounts.songMoved(track.file, null)
        save(remaining)
    }

    private fun save(updated: List<Track>) {
        tracks = updated
        val array = JSONArray()
        updated.forEach {
            array.put(
                JSONObject().put("file", it.file).put("title", it.title)
                    .put("artist", it.artist).put("duration", it.durationMs)
                    .put("preset", it.preset).put("effectOn", it.effectOn)
                    .put("start", it.startMs).put("end", it.endMs)
            )
        }
        val temp = File(index.path + ".tmp")
        temp.writeText(array.toString())
        temp.renameTo(index)
        changed.emit()
    }
}

package app.pocketune.library

import android.content.Context
import app.pocketune.effects.Presets
import app.pocketune.effects.Sound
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
    /** Only the tags that have a value. */
    val tags: Map<Tag, String> = emptyMap(),
    /** The song's own effect; null until it is changed. */
    val sound: Sound? = null,
    /** Adjustments made while trying [preset], which don't replace [sound]. */
    val draft: Sound? = null,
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
                    triedPreset(it), it.optBoolean("effectOn"), it.optLong("start"), it.optLong("end"),
                    sound = it.optJSONObject("sound")?.let(Sound::from),
                    draft = it.optJSONObject("draft")?.let(Sound::from),
                ).tagged(Tag.entries.associateWith { tag -> it.optString(tag.key) })
            }
        }.getOrDefault(emptyList()).filter { fileOf(it).exists() }
    }

    /**
     * Older versions saved the song's preset as "preset", also when the default one had only been looked at:
     * that one counts as none.
     */
    private fun triedPreset(saved: JSONObject): Int {
        if (saved.has("trial")) return saved.getInt("trial")
        val old = saved.optInt("preset")
        return if (Presets.all.any { it.id == old && it.sound == Sound.DEFAULT }) 0 else old
    }

    fun fileOf(track: Track) = File(musicDir, track.file)

    fun find(file: String) = tracks.firstOrNull { it.file == file }

    /** Which online item a song came from, as yt-dlp names it: file names are "site-id". */
    fun sourceOf(track: Track) = track.file.substringBeforeLast('.').substringBefore("-cut").replaceFirst('-', ' ')

    @Synchronized
    fun add(track: Track) = save(listOf(track) + tracks.filter { it.file != track.file })

    /** Saves new details of a song, keeping its place in the list. */
    fun update(track: Track) = update(listOf(track))

    @Synchronized
    fun update(changed: List<Track>) {
        val byFile = changed.associateBy { it.file }
        save(tracks.map { byFile[it.file] ?: it })
    }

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
        updated.forEach { track ->
            val saved = JSONObject().put("file", track.file).put("title", track.title)
                .put("artist", track.artist).put("duration", track.durationMs)
                .put("trial", track.preset).put("effectOn", track.effectOn)
                .put("start", track.startMs).put("end", track.endMs)
            track.sound?.let { saved.put("sound", it.writeTo(JSONObject())) }
            track.draft?.let { saved.put("draft", it.writeTo(JSONObject())) }
            track.tags.forEach { (tag, value) -> saved.put(tag.key, value) }
            array.put(saved)
        }
        val temp = File(index.path + ".tmp")
        temp.writeText(array.toString())
        temp.renameTo(index)
        changed.emit()
    }
}

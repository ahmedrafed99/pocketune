package io.github.ahmedrafed99.pocketune.library

import android.content.Context
import io.github.ahmedrafed99.pocketune.util.Signal
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Track(val file: String, val title: String, val artist: String, val durationMs: Long)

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
                Track(it.getString("file"), it.getString("title"), it.getString("artist"), it.getLong("duration"))
            }
        }.getOrDefault(emptyList()).filter { fileOf(it).exists() }
    }

    fun fileOf(track: Track) = File(musicDir, track.file)

    fun find(file: String) = tracks.firstOrNull { it.file == file }

    @Synchronized
    fun add(track: Track) = save(listOf(track) + tracks.filter { it.file != track.file })

    @Synchronized
    fun remove(track: Track) {
        fileOf(track).delete()
        save(tracks - track)
    }

    private fun save(updated: List<Track>) {
        tracks = updated
        val array = JSONArray()
        updated.forEach {
            array.put(
                JSONObject().put("file", it.file).put("title", it.title)
                    .put("artist", it.artist).put("duration", it.durationMs)
            )
        }
        val temp = File(index.path + ".tmp")
        temp.writeText(array.toString())
        temp.renameTo(index)
        changed.emit()
    }
}

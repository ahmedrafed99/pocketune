package app.pocketune.library

data class Artist(override val id: String, override val name: String, override val tracks: List<Track>) : Group

const val UNKNOWN_ARTIST = "Unknown artist"

/** The library grouped by the artist saved with each song. */
object Artists {
    val all: List<Artist> get() = byArtist(Library.tracks)

    fun find(id: String) = all.firstOrNull { it.id == id }
}

/** Alphabetical, ignoring capitals; songs without an artist come last. */
fun byArtist(tracks: List<Track>): List<Artist> =
    tracks.groupBy { it.artist.trim().lowercase() }
        .map { (key, songs) ->
            Artist("artist:$key", songs.first().artist.trim().ifEmpty { UNKNOWN_ARTIST }, songs)
        }
        .sortedWith(compareBy({ it.name == UNKNOWN_ARTIST }, { it.name.lowercase() }))

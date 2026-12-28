package app.pocketune.library

data class Artist(override val id: String, override val name: String, override val tracks: List<Track>) : Group

const val UNKNOWN_ARTIST = "Unknown artist"

/** The library grouped by the artist saved with each song. */
object Artists {
    val all: List<Artist> get() = byArtist(Library.tracks)

    /** The artists a song can be put under, so without "Unknown artist". */
    val names: List<String> get() = all.map { it.name }.filter { it != UNKNOWN_ARTIST }

    fun find(id: String) = all.firstOrNull { it.id == id }
}

/** Names that differ only in capitals or outer spaces are the same artist. */
fun artistKey(artist: String) = artist.trim().lowercase()

/** Alphabetical, ignoring capitals; songs without an artist come last. */
fun byArtist(tracks: List<Track>): List<Artist> =
    tracks.groupBy { artistKey(it.artist) }
        .map { (key, songs) ->
            Artist("artist:$key", songs.first().artist.trim().ifEmpty { UNKNOWN_ARTIST }, songs)
        }
        .sortedWith(compareBy({ it.name == UNKNOWN_ARTIST }, { it.name.lowercase() }))

package app.pocketune.library

data class Artist(override val id: String, override val name: String, override val tracks: List<Track>) : Group

const val UNKNOWN_ARTIST = "Unknown artist"

/** The library grouped by the artists saved with each song. */
object Artists {
    val all: List<Artist> get() = byArtist(Library.tracks)

    /** The artists a song can be put under, so without "Unknown artist". */
    val names: List<String> get() = all.map { it.name }.filter { it != UNKNOWN_ARTIST }

    fun find(id: String) = all.firstOrNull { it.id == id }
}

/** Names that differ only in capitals or outer spaces are the same artist. */
fun artistKey(artist: String) = artist.trim().lowercase()

private val SEPARATOR = Regex("[,،]")

/** A song by several artists has them in one text, separated by commas, Latin or Arabic. */
fun artistsIn(artist: String) = artist.split(SEPARATOR).map { it.trim() }.filter { it.isNotEmpty() }.distinctBy(::artistKey)

/** The artist text without one of its names. */
fun withoutArtist(artist: String, name: String) =
    artistsIn(artist).filter { artistKey(it) != artistKey(name) }.joinToString(if ('،' in artist) "، " else ", ")

/** Alphabetical, ignoring capitals; songs without an artist come last. */
fun byArtist(tracks: List<Track>): List<Artist> =
    tracks.flatMap { track -> artistsIn(track.artist).ifEmpty { listOf("") }.map { it to track } }
        .groupBy { (name, _) -> artistKey(name) }
        .map { (key, songs) ->
            Artist("artist:$key", songs.first().first.ifEmpty { UNKNOWN_ARTIST }, songs.map { it.second })
        }
        .sortedWith(compareBy({ it.name == UNKNOWN_ARTIST }, { it.name.lowercase() }))

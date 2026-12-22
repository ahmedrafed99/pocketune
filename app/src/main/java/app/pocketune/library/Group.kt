package app.pocketune.library

/** A set of songs that can be opened and played: a playlist, an artist or a tag. */
interface Group {
    val id: String
    val name: String
    val tracks: List<Track>
}

fun findGroup(id: String): Group? = Playlists.find(id) ?: Artists.find(id) ?: Tags.find(id)

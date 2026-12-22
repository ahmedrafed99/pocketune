package app.pocketune.library

/**
 * What a song can be labelled with, one value of each. [key] is the name it is saved and
 * asked for under; [example] shows the kind of value meant.
 */
enum class Tag(val key: String, val title: String, val example: String) {
    LANGUAGE("language", "Language", "Arabic, French, Instrumental"),
    GENRE("genre", "Genre", "Pop, Classical, Soundtrack"),
    CATEGORY("category", "Category", "Samai, Game of Thrones, Religious"),
}

data class TagGroup(val tag: Tag, override val name: String, override val tracks: List<Track>) : Group {
    override val id = "tag:${tag.key}:${name.lowercase()}"
}

/** The library grouped by each value of each tag. */
object Tags {
    val all: List<TagGroup> get() = byTag(Library.tracks)

    fun find(id: String) = all.firstOrNull { it.id == id }
}

/** In the order of [Tag], then alphabetical, ignoring capitals; songs without a value are left out. */
fun byTag(tracks: List<Track>): List<TagGroup> = Tag.entries.flatMap { tag ->
    tracks.filter { tag in it.tags }
        .groupBy { it.tags.getValue(tag).lowercase() }
        .toSortedMap()
        .map { (_, songs) -> TagGroup(tag, songs.first().tags.getValue(tag), songs) }
}

/** This song with [changes] made to its tags: a blank value removes that tag. */
fun Track.tagged(changes: Map<Tag, String>): Track =
    copy(tags = (tags + changes.mapValues { it.value.trim() }).filterValues { it.isNotEmpty() })

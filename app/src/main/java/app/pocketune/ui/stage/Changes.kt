package app.pocketune.ui.stage

/** The parts of the library that the stage acts out. */
data class Shelf(
    /** Song file to title. */
    val songs: Map<String, String> = emptyMap(),
    val playlists: Map<String, Box> = emptyMap(),
    /** Links being downloaded. */
    val downloads: Set<String> = emptySet(),
)

data class Box(val name: String, val files: List<String>)

/** One thing that happened. */
sealed interface Act {
    data class Downloading(val url: String) : Act
    data class Arrived(val file: String) : Act
    data class Renamed(val file: String, val from: String, val to: String) : Act
    data class Opened(val id: String) : Act
    data class Relabelled(val id: String) : Act
    data class Added(val id: String, val files: List<String>) : Act
    data class Removed(val id: String, val files: List<String>) : Act
    data class Closed(val id: String, val name: String) : Act
}

/** What happened between two looks at the shelf, in the order it is best shown. */
fun changes(before: Shelf, after: Shelf): List<Act> = buildList {
    (after.downloads - before.downloads).forEach { add(Act.Downloading(it)) }
    (after.songs.keys - before.songs.keys).forEach { add(Act.Arrived(it)) }
    after.songs.forEach { (file, title) ->
        val old = before.songs[file]
        if (old != null && old != title) add(Act.Renamed(file, old, title))
    }
    after.playlists.forEach { (id, box) ->
        val old = before.playlists[id]
        if (old == null) add(Act.Opened(id)) else if (old.name != box.name) add(Act.Relabelled(id))
        val had = old?.files.orEmpty()
        (had - box.files.toSet()).filter { it in after.songs }.takeIf { it.isNotEmpty() }?.let { add(Act.Removed(id, it)) }
        (box.files - had.toSet()).takeIf { it.isNotEmpty() }?.let { add(Act.Added(id, it)) }
    }
    before.playlists.forEach { (id, box) -> if (id !in after.playlists) add(Act.Closed(id, box.name)) }
}

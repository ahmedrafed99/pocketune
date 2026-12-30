package app.pocketune.ui

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import app.pocketune.R
import app.pocketune.library.Artists
import app.pocketune.library.Library
import app.pocketune.library.Playlist
import app.pocketune.library.Playlists
import app.pocketune.library.artistKey
import app.pocketune.library.artistsIn
import app.pocketune.library.withoutArtist

/** How many lines show before they scroll. */
private const val SHOWN = 5

/** Where a song can be moved: into any number of playlists, or under one artist. */
enum class Destination { PLAYLISTS, ARTIST }

/**
 * Moves one song, inside [root] (move_panel.xml). Call [fill] when the library or playlists
 * change; [resized] runs after it has redrawn.
 */
class MovePanel(
    private val activity: Activity,
    private val file: String,
    private val root: View,
    private val resized: () -> Unit = {},
) {
    private val scroll = root.findViewById<ScrollView>(R.id.move_scroll)
    private val lines = root.findViewById<ViewGroup>(R.id.move_lines)
    private val segments = mapOf(
        Destination.PLAYLISTS to root.findViewById<View>(R.id.move_playlists),
        Destination.ARTIST to root.findViewById<View>(R.id.move_artist),
    )
    private var destination = Destination.PLAYLISTS

    // All fixed when opened, so lines don't jump or vanish when ticked.
    private val playlists = Playlists.all.map { it.id }.toMutableList()
    private val artists = Artists.names.toMutableList()

    /** What the song already belongs to is listed at the very top. */
    private val ownPlaylists = Playlists.all.filter { file in it.files }.map { it.id }.toSet()
    private val ownArtists = artistsIn(Library.find(file)?.artist.orEmpty()).map(::artistKey).toSet()

    init {
        segments.forEach { (segment, view) -> view.setOnClickListener { show(segment) } }
    }

    fun show(destination: Destination = this.destination) {
        if (destination != this.destination) scroll.scrollTo(0, 0)
        this.destination = destination
        fill()
    }

    fun fill() {
        val song = Library.find(file) ?: return
        segments.forEach { (segment, view) -> view.isSelected = segment == destination }
        lines.removeAllViews()
        when (destination) {
            Destination.PLAYLISTS -> fillPlaylists()
            Destination.ARTIST -> fillArtists(song.artist)
        }
        scroll.layoutParams = scroll.layoutParams.also {
            it.height = tickLineHeight(lines) * lines.childCount.coerceAtMost(SHOWN)
        }
        resized()
    }

    private fun fillPlaylists() {
        // Playlists made elsewhere while open go on top.
        playlists.addAll(0, Playlists.all.map { it.id }.filter { it !in playlists })
        val (own, others) = playlists.mapNotNull { Playlists.find(it) }.partition { it.id in ownPlaylists }
        fun line(list: Playlist) = lines.addTickLine(list.name, file in list.files) { Playlists.toggle(list.id, file) }
        own.forEach(::line)
        lines.addTickLine("New playlist", ticked = false, mark = "+") {
            askName(activity, "New playlist") { name ->
                val id = Playlists.create(name).id
                playlists.add(0, id)
                Playlists.toggle(id, file)
            }
        }
        others.forEach(::line)
    }

    /** Tapping one of the [current] artists takes it off; tapping another replaces them all. */
    private fun fillArtists(current: String) {
        val known = artists.map(::artistKey).toSet()
        artists.addAll(0, Artists.names.filter { artistKey(it) !in known })
        val (own, others) = artists.partition { artistKey(it) in ownArtists }
        fun line(name: String) {
            val ticked = artistsIn(current).any { artistKey(it) == artistKey(name) }
            lines.addTickLine(name, ticked) { setArtist(if (ticked) withoutArtist(current, name) else name) }
        }
        own.forEach(::line)
        lines.addTickLine("New artist", ticked = false, mark = "+") {
            askName(activity, "New artist", hint = "Artist name") { setArtist(it) }
        }
        others.forEach(::line)
    }

    private fun setArtist(artist: String) {
        Library.find(file)?.let { Library.update(it.copy(artist = artist)) }
    }
}

/** The move panel as a sheet of its own, open on [destination]. */
fun showMoveSheet(activity: Activity, file: String, destination: Destination) {
    val track = Library.find(file) ?: return
    val sheet = Sheet(activity, "Move song", track.title)
    val panel = MovePanel(activity, file, sheet.add(R.layout.move_panel))
    val stop = whileSong(file, gone = sheet::dismiss) { panel.fill() }
    sheet.onDismiss(stop)
    panel.show(destination)
    sheet.show()
}

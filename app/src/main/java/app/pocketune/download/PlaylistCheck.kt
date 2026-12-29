package app.pocketune.download

import android.content.Context
import app.pocketune.library.Library
import app.pocketune.util.Prefs

/** One song an online playlist lists. [source] is written as [Library.sourceOf] writes it. */
data class Listed(val source: String, val url: String, val title: String)

/** What a playlist has that the phone doesn't, and how many of its songs are gone. */
data class NewSongs(val songs: List<Listed>, val unavailable: Int)

/** Reads an online playlist, only when asked. Nothing is downloaded. Not for the main thread. */
object PlaylistCheck {
    /** How a listing names songs it can't give. */
    private val GONE_TITLES = setOf("[Private video]", "[Deleted video]", "[Unavailable video]")

    fun run(context: Context, url: String): NewSongs {
        val listed = Search.entries(context, url).map {
            val link = it.getString("url")
            Listed("${it.optString("ie_key").lowercase()} ${it.optString("id")}", link, it.optString("title", link))
        }
        // Songs the user deleted stay deleted.
        val have = Library.tracks.map { Library.sourceOf(it) }.toSet() + Prefs.deletedSongs
        return compare(listed, have, Prefs.unavailableSongs)
    }

    fun compare(listed: List<Listed>, have: Set<String>, gone: Set<String>): NewSongs {
        val (lost, others) = listed.partition { it.source in gone || it.title in GONE_TITLES }
        return NewSongs(others.filter { it.source !in have }, lost.size)
    }
}

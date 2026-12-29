package app.pocketune.ui

import android.content.Context
import android.util.Patterns
import android.widget.Toast
import app.pocketune.download.Link

/** The first web link in some text, or null. */
fun findLink(text: String): String? {
    val matcher = Patterns.WEB_URL.matcher(text)
    var url: String? = null
    while (url == null && matcher.find()) matcher.group().takeIf { it.startsWith("http") }?.let { url = it }
    return url
}

/**
 * The link in some text: shared text often has a title around it. Null, after saying why,
 * if there is none, or if only a [part] is wanted and the link is a whole playlist.
 */
fun linkIn(context: Context, text: String, part: Boolean): String? {
    fun refuse(why: String): String? {
        Toast.makeText(context, why, Toast.LENGTH_SHORT).show()
        return null
    }
    val found = findLink(text) ?: return refuse("Paste a link first")
    return if (part && Link.isPlaylist(found)) refuse("Times only work with a single video") else found
}

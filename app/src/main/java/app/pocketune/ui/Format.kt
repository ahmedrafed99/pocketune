package app.pocketune.ui

import app.pocketune.library.Library
import app.pocketune.library.Track
import java.util.Locale

fun time(ms: Long): String {
    val seconds = ms / 1000
    return String.format(Locale.US, "%d:%02d", seconds / 60, seconds % 60)
}

fun songCount(count: Int) = "$count ${if (count == 1) "song" else "songs"}"

fun details(track: Track): String {
    val file = Library.fileOf(track)
    val size = String.format(Locale.US, "%.1f MB", file.length() / 1_000_000.0)
    return listOf(track.artist, file.extension.uppercase(Locale.US), size).filter { it.isNotEmpty() }.joinToString(" · ")
}

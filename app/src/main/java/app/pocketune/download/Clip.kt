package app.pocketune.download

/** The part of a video to keep. An [endMs] of 0 means "to the end". */
data class Clip(val startMs: Long, val endMs: Long)

/**
 * A link to download: whole, one [clip] of a video, or the [picked] songs of a playlist. The download
 * queue knows it by its [key], one piece of text, so the choice is remembered across restarts.
 */
data class Link(val url: String, val clip: Clip? = null, val picked: List<String> = emptyList()) {
    val key get() = when {
        picked.isNotEmpty() -> "$url$ONLY${picked.joinToString(" ")}"
        clip != null -> "$url$MARK${clip.startMs}-${clip.endMs}"
        else -> url
    }

    companion object {
        private const val MARK = "#clip="
        private const val ONLY = "#only="
        private val TIMES = Regex("(\\d+)-(\\d+)")

        fun isPlaylist(url: String) = "/playlist" in url || "/sets/" in url

        fun parse(key: String): Link {
            if (ONLY in key) return Link(key.substringBefore(ONLY), picked = key.substringAfter(ONLY).split(' '))
            val times = TIMES.matchEntire(key.substringAfterLast(MARK, "")) ?: return Link(key)
            val (start, end) = times.destructured
            return Link(key.substringBeforeLast(MARK), Clip(start.toLong(), end.toLong()))
        }
    }
}

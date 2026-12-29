package app.pocketune.download

/** The part of a video to keep. An [endMs] of 0 means "to the end". */
data class Clip(val startMs: Long, val endMs: Long) {
    companion object {
        /** From what was typed in the two time boxes, either of which may be empty. Null if that makes no sense. */
        fun of(from: String, to: String): Clip? {
            val start = if (from.isBlank()) 0 else millis(from) ?: return null
            val end = if (to.isBlank()) 0 else millis(to)?.takeIf { it > start } ?: return null
            return Clip(start, end)
        }

        /** "90", "1:30" or "1:02:03" in milliseconds. */
        private fun millis(text: String): Long? {
            val parts = text.trim().split(':').map { it.toLongOrNull()?.takeIf { part -> part >= 0 } ?: return null }
            if (parts.size > 3 || parts.drop(1).any { it >= 60 }) return null
            return parts.fold(0L) { total, part -> total * 60 + part } * 1000
        }
    }
}

/**
 * A link to download, whole or in part. The download queue knows it by its [key], one piece
 * of text, so a clip is remembered across restarts and two clips of one video don't collide.
 */
data class Link(val url: String, val clip: Clip? = null) {
    val key get() = if (clip == null) url else "$url$MARK${clip.startMs}-${clip.endMs}"

    companion object {
        private const val MARK = "#clip="
        private val TIMES = Regex("(\\d+)-(\\d+)")

        fun parse(key: String): Link {
            val times = TIMES.matchEntire(key.substringAfterLast(MARK, "")) ?: return Link(key)
            val (start, end) = times.destructured
            return Link(key.substringBeforeLast(MARK), Clip(start.toLong(), end.toLong()))
        }
    }
}

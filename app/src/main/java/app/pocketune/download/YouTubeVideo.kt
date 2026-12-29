package app.pocketune.download

/** Which YouTube video a link is, if it is one. */
object YouTubeVideo {
    private val LINK = Regex(
        """^https?://(?:www\.|m\.|music\.)?(?:youtu\.be/|youtube\.com/(?:shorts/|live/|embed/|watch\?(?:[^#]*&)?v=))""" +
            """([\w-]{11})(?![\w-])""",
    )

    fun idOf(url: String): String? = LINK.find(url)?.groupValues?.get(1)

    private val TIME = Regex("""[?&#](?:t|start)=(?:(\d+)h)?(?:(\d+)m)?(?:(\d+)s?)?(?=$|[&#])""")

    /** The time a link points at, such as "t=90" or "t=1m30s"; 0 if it names none. */
    fun startMs(url: String): Long {
        val parts = TIME.find(url)?.groupValues?.drop(1) ?: return 0
        return parts.fold(0L) { total, part -> total * 60 + (part.toLongOrNull() ?: 0) } * 1000
    }
}

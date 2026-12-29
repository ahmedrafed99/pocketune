package app.pocketune.download

import app.pocketune.library.Library

/** Songs that are gone for good, which trying again cannot fetch. */
object Unavailable {
    private val REASONS = listOf(
        "Video unavailable", "This video is not available", "Private video", "This video is private",
        "has been removed", "available in your country", "members-only", "Join this channel", "confirm your age",
    )

    private val SOURCE = Regex("""^ERROR: \[([\w:]+)] ([^:\s]+):""")

    /** The songs [output] names, written as [Library.sourceOf] writes them. */
    fun sources(output: String): List<String> = output.lines().mapNotNull { line ->
        SOURCE.find(line)?.destructured?.let { (site, id) -> "$site $id" }
    }

    /** How many songs [output] reports as gone, or null if anything else went wrong too. */
    fun count(output: String): Int? {
        val errors = output.lines().filter { it.startsWith("ERROR:") }
        val gone = errors.all { error -> REASONS.any { error.contains(it, ignoreCase = true) } }
        return errors.size.takeIf { it > 0 && gone }
    }
}

package app.pocketune.remote

/** Sent to Claude when it connects. */
const val INSTRUCTIONS =
    "This is the user's music player on their phone, and they may be watching it. While you work, call say " +
        "with one short plain sentence about what you are doing or why, before each step and when you finish."

/** Lets Claude show the user what it is thinking. */
fun sayTools() = listOf(
    Tool(
        "say", "Show the user a short note on the phone about what you are doing.",
        listOf(Param("message", "One short sentence in plain words")),
    ) {
        val note = it.getString("message").trim()
        require(note.isNotEmpty()) { "The note is empty" }
        onMain { Presence.say(note) }
        "Shown."
    },
)

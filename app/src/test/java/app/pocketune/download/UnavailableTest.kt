package app.pocketune.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UnavailableTest {
    private val gone = "ERROR: [youtube] abc: Video unavailable. This video is not available"
    private val private = "ERROR: [youtube] def: Private video. Sign in if you've been granted access"

    @Test
    fun countsSongsThatAreGone() {
        assertEquals(2, Unavailable.count("WARNING: something\n$gone\n$private"))
    }

    @Test
    fun namesTheSongsThatAreGone() {
        assertEquals(listOf("youtube abc", "youtube def"), Unavailable.sources("$gone\n$private"))
    }

    @Test
    fun otherErrorsAreStillFailures() {
        assertNull(Unavailable.count("$gone\nERROR: Unable to download webpage: timed out"))
        assertNull(Unavailable.count("ERROR: [youtube] abc: Sign in to confirm you're not a bot"))
        assertNull(Unavailable.count("something broke"))
    }
}

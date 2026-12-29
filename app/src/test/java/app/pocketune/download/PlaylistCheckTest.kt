package app.pocketune.download

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistCheckTest {
    private fun song(id: String, title: String = id) = Listed("youtube $id", "https://youtu.be/$id", title)

    @Test
    fun offersOnlyWhatIsMissingAndCountsWhatIsGone() {
        val listed = listOf(song("have"), song("new"), song("dead"), song("hidden", "[Private video]"))
        val found = PlaylistCheck.compare(listed, have = setOf("youtube have"), gone = setOf("youtube dead"))
        assertEquals(NewSongs(listOf(song("new")), unavailable = 2), found)
    }

    @Test
    fun pickedSongsSurviveTheQueue() {
        val link = Link("https://youtube.com/playlist?list=a&si=b", picked = listOf("https://youtu.be/1", "https://youtu.be/2"))
        assertEquals(link, Link.parse(link.key))
    }
}

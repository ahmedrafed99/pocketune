package app.pocketune.library

import org.junit.Assert.assertEquals
import org.junit.Test

class ArtistsTest {
    private fun song(file: String, artist: String) = Track(file, file, artist, 1000)

    @Test
    fun groupsByNameIgnoringCapitalsWithUnknownLast() {
        val artists = byArtist(listOf(song("a", ""), song("b", "Zed"), song("c", "adele"), song("d", "Adele ")))

        assertEquals(listOf("adele", "Zed", UNKNOWN_ARTIST), artists.map { it.name })
        assertEquals(listOf("c", "d"), artists.first().tracks.map { it.file })
    }
}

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

    @Test
    fun listsASharedSongUnderEachOfItsArtists() {
        val artists = byArtist(listOf(song("a", "Ana، Bo, Cy"), song("b", "bo")))

        assertEquals(listOf("Ana", "Bo", "Cy"), artists.map { it.name })
        assertEquals(listOf("a", "b"), artists[1].tracks.map { it.file })
        assertEquals("Ana، Cy", withoutArtist("Ana، Bo، Cy", "bo"))
    }
}

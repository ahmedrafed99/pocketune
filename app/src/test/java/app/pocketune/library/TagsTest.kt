package app.pocketune.library

import org.junit.Assert.assertEquals
import org.junit.Test

class TagsTest {
    private fun song(file: String, vararg tags: Pair<Tag, String>) =
        Track(file, file, "", 1000).tagged(mapOf(*tags))

    @Test
    fun groupsEachTagIgnoringCapitalsAndSkippingUntaggedSongs() {
        val groups = byTag(
            listOf(
                song("a", Tag.GENRE to "Pop", Tag.LANGUAGE to "French"),
                song("b", Tag.GENRE to "pop "),
                song("c"),
            )
        )

        assertEquals(listOf("French", "Pop"), groups.map { it.name })
        assertEquals(listOf("a", "b"), groups.last().tracks.map { it.file })
    }

    @Test
    fun aBlankValueRemovesATagAndKeepsTheOthers() {
        val tagged = song("a", Tag.GENRE to "Pop", Tag.LANGUAGE to "French").tagged(mapOf(Tag.GENRE to " "))

        assertEquals(mapOf(Tag.LANGUAGE to "French"), tagged.tags)
    }
}

package app.pocketune.ui.stage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChangesTest {
    private val songs = mapOf("a" to "Alpha", "b" to "Beta")

    @Test
    fun seesARenameAndAMove() {
        val before = Shelf(songs, mapOf("1" to Box("Gym", listOf("a"))))
        val after = Shelf(songs + ("a" to "Aleph"), mapOf("1" to Box("Gym", listOf("b"))))
        assertEquals(
            listOf(Act.Renamed("a", "Alpha", "Aleph"), Act.Removed("1", listOf("a")), Act.Added("1", listOf("b"))),
            changes(before, after),
        )
    }

    @Test
    fun seesPlaylistsComeAndGo() {
        val before = Shelf(songs, mapOf("1" to Box("Old", emptyList())))
        val after = Shelf(songs, mapOf("2" to Box("New", listOf("a"))))
        assertEquals(listOf(Act.Opened("2"), Act.Added("2", listOf("a")), Act.Closed("1", "Old")), changes(before, after))
    }

    @Test
    fun seesNothingWhenNothingChanged() = assertTrue(changes(Shelf(songs), Shelf(songs)).isEmpty())

    @Test
    fun timelinePlaysBeatsInOrder() {
        val order = mutableListOf<Int>()
        val timeline = Timeline()
        timeline.then(100) { order += 1 }
        timeline.run { order += 2 }
        timeline.advance(60f)
        assertEquals(listOf(1), order)
        timeline.advance(60f)
        assertEquals(listOf(1, 2), order)
    }
}

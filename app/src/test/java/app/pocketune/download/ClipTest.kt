package app.pocketune.download

import org.junit.Assert.assertEquals
import org.junit.Test

class ClipTest {
    @Test
    fun linkSurvivesItsKey() {
        val link = Link("https://youtu.be/abc?t=5", Clip(1000, 0))
        assertEquals(link, Link.parse(link.key))
        assertEquals(Link("https://example.com/a#clip=x"), Link.parse("https://example.com/a#clip=x"))
    }
}

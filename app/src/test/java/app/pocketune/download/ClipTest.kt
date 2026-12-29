package app.pocketune.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClipTest {
    @Test
    fun readsTypedTimes() {
        assertEquals(Clip(750_000, 870_000), Clip.of("12:30", " 14:30 "))
        assertEquals(Clip(3_723_000, 0), Clip.of("1:02:03", ""))
        assertEquals(Clip(0, 90_000), Clip.of("", "90"))
    }

    @Test
    fun refusesTimesThatMakeNoSense() {
        assertNull(Clip.of("2:00", "1:00"))
        assertNull(Clip.of("1:75", ""))
        assertNull(Clip.of("abc", ""))
        assertNull(Clip.of("-5", ""))
        assertNull(Clip.of("1:2:3:4", ""))
    }

    @Test
    fun linkSurvivesItsKey() {
        val link = Link("https://youtu.be/abc?t=5", Clip(1000, 0))
        assertEquals(link, Link.parse(link.key))
        assertEquals(Link("https://example.com/a#clip=x"), Link.parse("https://example.com/a#clip=x"))
    }
}

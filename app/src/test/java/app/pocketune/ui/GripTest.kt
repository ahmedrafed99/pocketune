package app.pocketune.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class GripTest {
    @Test
    fun takesTheNearerHandleOrThePosition() {
        assertEquals(Grip.START, Grip.at(12f, true, 10f, 200f, 22f))
        assertEquals(Grip.END, Grip.at(190f, true, 10f, 200f, 22f))
        assertEquals(Grip.POSITION, Grip.at(100f, true, 10f, 200f, 22f))
        assertEquals(Grip.END, Grip.at(108f, true, 100f, 110f, 22f))
        assertEquals(Grip.START, Grip.at(45f, true, 50f, 50f, 22f))
        assertEquals(Grip.END, Grip.at(55f, true, 50f, 50f, 22f))
        assertEquals(Grip.POSITION, Grip.at(10f, false, 10f, 200f, 22f))
    }
}

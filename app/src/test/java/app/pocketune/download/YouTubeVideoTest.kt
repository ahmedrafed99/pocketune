package app.pocketune.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YouTubeVideoTest {
    @Test
    fun findsTheVideoInEveryKindOfLink() {
        listOf(
            "https://youtu.be/Mp4mrUoPdyg?si=abc",
            "https://www.youtube.com/watch?v=Mp4mrUoPdyg&t=10",
            "https://m.youtube.com/watch?list=x&v=Mp4mrUoPdyg",
            "https://music.youtube.com/watch?v=Mp4mrUoPdyg",
            "https://youtube.com/shorts/Mp4mrUoPdyg",
        ).forEach { assertEquals(it, "Mp4mrUoPdyg", YouTubeVideo.idOf(it)) }
    }

    @Test
    fun readsTheTimeInALink() {
        val video = "https://youtu.be/Mp4mrUoPdyg"
        mapOf("?t=90" to 90L, "?si=a&t=90s" to 90L, "?t=1m30s" to 90L, "?t=1h2m" to 3720L, "#t=5" to 5L)
            .forEach { (query, seconds) -> assertEquals(query, seconds * 1000, YouTubeVideo.startMs(video + query)) }
        listOf("", "?si=t90", "?t=abc", "?list=x").forEach { assertEquals(it, 0L, YouTubeVideo.startMs(video + it)) }
    }

    @Test
    fun otherLinksAreNotVideos() {
        assertNull(YouTubeVideo.idOf("https://youtube.com/playlist?list=PLSmf8CsHhzeU"))
        assertNull(YouTubeVideo.idOf("https://soundcloud.com/someone/song"))
        assertNull(YouTubeVideo.idOf("https://example.com/?u=https://youtu.be/Mp4mrUoPdyg"))
    }
}

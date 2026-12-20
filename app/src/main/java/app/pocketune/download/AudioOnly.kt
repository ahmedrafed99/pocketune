package app.pocketune.download

import app.pocketune.media.Remux
import java.io.File

/**
 * For sites that only offer video: keeps just the audio track.
 * Returns the original file if it is already audio only, or can't be rewrapped.
 */
object AudioOnly {
    fun from(source: File): File = runCatching {
        if (!Remux.hasVideo(source)) return source
        val audio = Remux.audio(source, "${source.nameWithoutExtension}.audio")
        source.delete()
        val named = File(source.parentFile, "${source.nameWithoutExtension}.${audio.extension}")
        if (audio.renameTo(named)) named else audio
    }.getOrDefault(source)
}

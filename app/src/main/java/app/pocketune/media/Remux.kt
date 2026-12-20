package app.pocketune.media

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

/** Copies (part of) a file's audio track into a new file, without re-encoding. */
object Remux {
    /** Whether the file has a picture track that could be dropped. */
    fun hasVideo(source: File): Boolean = open(source) { extractor ->
        mimes(extractor).any { it.startsWith("video/") }
    }

    /**
     * Writes the audio between [startUs] and [endUs] next to [source] as [name] plus
     * a fitting extension. Throws if this kind of audio can't be rewrapped.
     */
    fun audio(source: File, name: String, startUs: Long = 0, endUs: Long = Long.MAX_VALUE): File =
        open(source) { extractor ->
            val mimes = mimes(extractor)
            val index = mimes.indexOfFirst { it.startsWith("audio/") }
            require(index >= 0) { "no audio" }
            val extension = when (mimes[index]) {
                MediaFormat.MIMETYPE_AUDIO_AAC -> "m4a"
                MediaFormat.MIMETYPE_AUDIO_OPUS, MediaFormat.MIMETYPE_AUDIO_VORBIS -> "webm"
                MediaFormat.MIMETYPE_AUDIO_MPEG -> "mp3"
                else -> error("unsupported audio: ${mimes[index]}")
            }
            val target = File(source.parentFile, "$name.$extension")
            val temp = File(source.parentFile, "$name.part")
            try {
                extractor.selectTrack(index)
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                if (extension == "mp3") writeFrames(extractor, temp, startUs, endUs)
                else mux(extractor, extractor.getTrackFormat(index), temp, extension, startUs, endUs)
                check(temp.renameTo(target)) { "couldn't save" }
                target
            } finally {
                temp.delete()
            }
        }

    private fun <T> open(source: File, use: (MediaExtractor) -> T): T {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(source.path)
            use(extractor)
        } finally {
            extractor.release()
        }
    }

    private fun mimes(extractor: MediaExtractor) = (0 until extractor.trackCount).map {
        extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty()
    }

    private fun samples(
        extractor: MediaExtractor,
        startUs: Long,
        endUs: Long,
        write: (ByteBuffer, size: Int, timeUs: Long) -> Unit,
    ) {
        val buffer = ByteBuffer.allocate(1 shl 20)
        var first = -1L
        while (true) {
            val size = extractor.readSampleData(buffer, 0)
            val time = extractor.sampleTime
            if (size < 0 || time > endUs) break
            if (time >= startUs) {
                if (first < 0) first = time
                write(buffer, size, time - first)
            }
            extractor.advance()
        }
        check(first >= 0) { "nothing to save" }
    }

    private fun mux(
        extractor: MediaExtractor,
        format: MediaFormat,
        target: File,
        extension: String,
        startUs: Long,
        endUs: Long,
    ) {
        val container = if (extension == "m4a") MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
        else MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
        val muxer = MediaMuxer(target.path, container)
        try {
            val track = muxer.addTrack(format)
            muxer.start()
            val info = MediaCodec.BufferInfo()
            samples(extractor, startUs, endUs) { buffer, size, time ->
                info.set(0, size, time, MediaCodec.BUFFER_FLAG_KEY_FRAME)
                muxer.writeSampleData(track, buffer, info)
            }
            muxer.stop()
        } finally {
            muxer.release()
        }
    }

    /** MP3 needs no container: its frames are written one after another. */
    private fun writeFrames(extractor: MediaExtractor, target: File, startUs: Long, endUs: Long) {
        target.outputStream().use { out ->
            samples(extractor, startUs, endUs) { buffer, size, _ ->
                val bytes = ByteArray(size)
                buffer.position(0)
                buffer.get(bytes)
                out.write(bytes)
                buffer.clear()
            }
        }
    }
}

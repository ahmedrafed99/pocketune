package io.github.ahmedrafed99.pocketune.download

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

/**
 * For sites that only offer video: copies the audio track out without re-encoding.
 * Returns the original file if it is already audio only, or can't be rewrapped.
 */
object AudioOnly {
    fun from(source: File): File {
        val extractor = MediaExtractor()
        var target: File? = null
        return try {
            extractor.setDataSource(source.path)
            val formats = (0 until extractor.trackCount).map { extractor.getTrackFormat(it) }
            val mimes = formats.map { it.getString(MediaFormat.KEY_MIME).orEmpty() }
            val audio = mimes.indexOfFirst { it.startsWith("audio/") }
            if (audio < 0 || mimes.none { it.startsWith("video/") }) return source
            val (container, extension) = when (mimes[audio]) {
                MediaFormat.MIMETYPE_AUDIO_AAC -> MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4 to "m4a"
                MediaFormat.MIMETYPE_AUDIO_OPUS, MediaFormat.MIMETYPE_AUDIO_VORBIS ->
                    MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM to "webm"
                else -> return source
            }
            val output = File(source.parentFile, "${source.nameWithoutExtension}.audio.$extension")
            target = output
            copy(extractor, audio, formats[audio], MediaMuxer(output.path, container))
            val named = File(source.parentFile, "${source.nameWithoutExtension}.$extension")
            source.delete()
            if (output.renameTo(named)) named else output
        } catch (e: Exception) {
            target?.delete()
            source
        } finally {
            extractor.release()
        }
    }

    private fun copy(extractor: MediaExtractor, index: Int, format: MediaFormat, muxer: MediaMuxer) {
        try {
            extractor.selectTrack(index)
            val track = muxer.addTrack(format)
            muxer.start()
            val buffer = ByteBuffer.allocate(1 shl 20)
            val info = MediaCodec.BufferInfo()
            while (true) {
                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) break
                val flags = if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else 0
                info.set(0, size, extractor.sampleTime, flags)
                muxer.writeSampleData(track, buffer, info)
                extractor.advance()
            }
            muxer.stop()
        } finally {
            muxer.release()
        }
    }
}

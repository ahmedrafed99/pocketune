@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package app.pocketune.player

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import app.pocketune.download.Stream
import androidx.media3.common.Player as Media3

/**
 * Listening to a stream before downloading it, apart from [Player] and its queue.
 * Main thread only; [release] it when done.
 */
class Audition(context: Context, stream: Stream, onError: () -> Unit) {
    private var stopAt = Long.MAX_VALUE

    private val media: ExoPlayer = ExoPlayer.Builder(context.applicationContext)
        .setMediaSourceFactory(
            DefaultMediaSourceFactory(DefaultHttpDataSource.Factory().setDefaultRequestProperties(stream.headers))
        )
        // Taking the audio focus also pauses the song that was playing.
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true,
        )
        .build()

    init {
        media.addListener(object : Media3.Listener {
            override fun onPlayerError(error: PlaybackException) = onError()
        })
        media.setMediaItem(MediaItem.fromUri(stream.url))
        media.prepare()
    }

    val positionMs get() = media.currentPosition

    /** Null until the stream has said how long it is. */
    val lengthMs get() = media.duration.takeIf { it != C.TIME_UNSET && it > 0 }

    val playing get() = media.playWhenReady && media.playbackState != Media3.STATE_ENDED

    /** Plays from [fromMs], pausing at [toMs]. */
    fun play(fromMs: Long = positionMs, toMs: Long = Long.MAX_VALUE) {
        stopAt = toMs
        media.seekTo(fromMs)
        media.play()
    }

    fun seek(ms: Long) {
        stopAt = Long.MAX_VALUE
        media.seekTo(ms)
    }

    fun pause() = media.pause()

    /** Call often while playing. */
    fun tick() {
        if (positionMs < stopAt) return
        stopAt = Long.MAX_VALUE
        media.pause()
    }

    fun release() = media.release()
}

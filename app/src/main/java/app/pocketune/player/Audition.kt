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

/** Listening to a stream before downloading it, apart from [Player] and its queue. */
class Audition(context: Context, stream: Stream, onError: () -> Unit) : PreviewPlayer {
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

    override val positionMs get() = media.currentPosition

    override val lengthMs get() = media.duration.takeIf { it != C.TIME_UNSET && it > 0 }

    override val playing get() = media.playWhenReady && media.playbackState != Media3.STATE_ENDED

    override fun play(fromMs: Long, toMs: Long) {
        stopAt = toMs
        media.seekTo(fromMs)
        media.play()
    }

    override fun seek(ms: Long) {
        stopAt = Long.MAX_VALUE
        media.seekTo(ms)
    }

    override fun pause() = media.pause()

    override fun tick() {
        if (positionMs < stopAt) return
        stopAt = Long.MAX_VALUE
        media.pause()
    }

    override fun release() = media.release()
}

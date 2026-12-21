package app.pocketune.player

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.IBinder
import app.pocketune.R
import app.pocketune.library.CoverImages
import app.pocketune.library.Covers
import app.pocketune.library.Library
import app.pocketune.util.Notifications
import app.pocketune.util.Prefs

/** Keeps music playing in the background and provides lock screen and headset controls. */
class PlayerService : Service() {
    private lateinit var session: MediaSession
    private val refresh: () -> Unit = { publish() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        session = MediaSession(this, "pocketune")
        session.setCallback(object : MediaSession.Callback() {
            override fun onPlay() = Player.play()
            override fun onPause() = Player.pause()
            override fun onSkipToNext() = Player.next()
            override fun onSkipToPrevious() = Player.previous()
            override fun onSeekTo(pos: Long) = Player.seek(pos.toInt())
            override fun onCustomAction(action: String, extras: Bundle?) {
                if (action == EFFECT) Player.toggleEffect()
            }
        })
        session.isActive = true
        Player.changed.add(refresh)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(Notifications.PLAYER_ID, notification())
        when (intent?.action) {
            OPEN -> intent.getStringExtra(FILE)?.let { Library.find(it) }?.let {
                Prefs.queue = intent.getStringExtra(QUEUE).orEmpty()
                Player.open(it)
            }
            PLAY_ALL -> Player.playAll(intent.getStringExtra(QUEUE).orEmpty(), intent.getBooleanExtra(SHUFFLE, false))
            TOGGLE -> Player.toggle()
            NEXT -> Player.next()
            PREVIOUS -> Player.previous()
            SEEK -> Player.seek(intent.getIntExtra(POSITION, 0))
            EFFECT -> Player.toggleEffect()
        }
        publish()
        return START_NOT_STICKY
    }

    private fun publish() {
        val track = Player.current
        if (track == null) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, track.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, track.artist)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, Player.durationMs.toLong())
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, CoverImages.load(Covers.fileOf(track), Covers.SIZE))
                .build()
        )
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                        PlaybackState.ACTION_SEEK_TO
                )
                // Android 13 and up takes the media controls' extra buttons from here, not the notification.
                .addCustomAction(PlaybackState.CustomAction.Builder(EFFECT, Player.effectLabel, effectIcon()).build())
                .setState(
                    if (Player.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    Player.positionMs.toLong(),
                    if (Player.playing) Player.speed else 0f,
                )
                .build()
        )
        // While paused the notification can be swiped away and the phone may reclaim the app.
        if (Player.playing) {
            runCatching { startForeground(Notifications.PLAYER_ID, notification()) }
        } else {
            stopForeground(STOP_FOREGROUND_DETACH)
            Notifications.show(this, Notifications.PLAYER_ID, notification())
        }
    }

    private fun effectIcon() =
        if (Player.current?.effectOn == true) R.drawable.ic_wave else R.drawable.ic_wave_off

    private fun notification(): Notification {
        fun button(icon: Int, label: String, action: String) = Notification.Action.Builder(
            Icon.createWithResource(this, icon),
            label,
            PendingIntent.getForegroundService(
                this, action.hashCode(), intent(this, action), PendingIntent.FLAG_IMMUTABLE,
            ),
        ).build()

        return Notifications.builder(this, Notifications.PLAYER)
            .setContentTitle(Player.current?.title)
            .setContentText(Player.current?.artist)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(Player.playing)
            .addAction(button(R.drawable.ic_previous, "Previous", PREVIOUS))
            .addAction(
                if (Player.playing) button(R.drawable.ic_pause, "Pause", TOGGLE)
                else button(R.drawable.ic_play, "Play", TOGGLE)
            )
            .addAction(button(R.drawable.ic_next, "Next", NEXT))
            .addAction(button(effectIcon(), Player.effectLabel, EFFECT))
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0, 1, 2))
            .build()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!Player.playing) stopSelf()
    }

    override fun onDestroy() {
        Player.changed.remove(refresh)
        Player.stop()
        session.release()
    }

    companion object {
        const val OPEN = "open"
        const val TOGGLE = "toggle"
        const val NEXT = "next"
        const val PREVIOUS = "previous"
        const val SEEK = "seek"
        const val EFFECT = "effect"
        const val FILE = "file"
        const val POSITION = "position"
        const val PLAY_ALL = "playAll"
        const val QUEUE = "queue"
        const val SHUFFLE = "shuffle"

        private fun intent(context: Context, action: String) =
            Intent(context, PlayerService::class.java).setAction(action)

        fun send(context: Context, action: String, configure: Intent.() -> Unit = {}) {
            context.startForegroundService(intent(context, action).apply(configure))
        }
    }
}

package io.github.ahmedrafed99.pocketune.player

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.IBinder
import io.github.ahmedrafed99.pocketune.R
import io.github.ahmedrafed99.pocketune.library.Library
import io.github.ahmedrafed99.pocketune.util.Notifications

/** Keeps music playing in the background and provides lock screen and headset controls. */
class PlayerService : Service() {
    private lateinit var session: MediaSession
    private val refresh: () -> Unit = { publish() }

    private val unplugged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = Player.pause()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        session = MediaSession(this, "pocketune")
        session.setCallback(object : MediaSession.Callback() {
            override fun onPlay() = Player.play()
            override fun onPause() = Player.pause()
            override fun onSkipToNext() = Player.next()
            override fun onSkipToPrevious() = Player.previous()
            override fun onSeekTo(pos: Long) = Player.seek(pos.toInt())
        })
        session.isActive = true
        registerReceiver(unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        Player.changed.add(refresh)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(Notifications.PLAYER_ID, notification())
        when (intent?.action) {
            OPEN -> intent.getStringExtra(FILE)?.let { Library.find(it) }?.let { Player.open(it) }
            TOGGLE -> Player.toggle()
            NEXT -> Player.next()
            PREVIOUS -> Player.previous()
            SEEK -> Player.seek(intent.getIntExtra(POSITION, 0))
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
                .build()
        )
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                        PlaybackState.ACTION_SEEK_TO
                )
                .setState(
                    if (Player.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    Player.positionMs.toLong(),
                    if (Player.playing) 1f else 0f,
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
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0, 1, 2))
            .build()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!Player.playing) stopSelf()
    }

    override fun onDestroy() {
        Player.changed.remove(refresh)
        unregisterReceiver(unplugged)
        Player.stop()
        session.release()
    }

    companion object {
        const val OPEN = "open"
        const val TOGGLE = "toggle"
        const val NEXT = "next"
        const val PREVIOUS = "previous"
        const val SEEK = "seek"
        const val FILE = "file"
        const val POSITION = "position"

        private fun intent(context: Context, action: String) =
            Intent(context, PlayerService::class.java).setAction(action)

        fun send(context: Context, action: String, configure: Intent.() -> Unit = {}) {
            context.startForegroundService(intent(context, action).apply(configure))
        }
    }
}

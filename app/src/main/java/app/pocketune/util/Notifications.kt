package app.pocketune.util

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import app.pocketune.R
import app.pocketune.ui.MainActivity

object Notifications {
    const val PLAYER_ID = 1
    const val DOWNLOAD_ID = 2
    const val REMOTE_ID = 3
    const val CONFIRM_ID = 4
    const val UPDATE_ID = 5
    const val PLAYER = "player"
    const val DOWNLOADS = "downloads"
    const val REMOTE = "remote"
    const val REQUESTS = "requests"
    const val UPDATES = "updates"

    fun init(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        fun channel(id: String, name: String, importance: Int = NotificationManager.IMPORTANCE_LOW) =
            manager.createNotificationChannel(NotificationChannel(id, name, importance))
        channel(PLAYER, "Playback")
        channel(DOWNLOADS, "Downloads")
        channel(REMOTE, "PC control")
        channel(UPDATES, "App updates")
        channel(REQUESTS, "Requests from your PC", NotificationManager.IMPORTANCE_HIGH)
    }

    fun builder(context: Context, channel: String): Notification.Builder =
        Notification.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_note)
            .setOnlyAlertOnce(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
                )
            )

    fun show(context: Context, id: Int, notification: Notification) =
        context.getSystemService(NotificationManager::class.java).notify(id, notification)
}

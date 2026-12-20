package io.github.ahmedrafed99.pocketune.util

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import io.github.ahmedrafed99.pocketune.R
import io.github.ahmedrafed99.pocketune.ui.MainActivity

object Notifications {
    const val PLAYER_ID = 1
    const val DOWNLOAD_ID = 2
    const val PLAYER = "player"
    const val DOWNLOADS = "downloads"

    fun init(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        listOf(PLAYER to "Playback", DOWNLOADS to "Downloads").forEach { (id, name) ->
            manager.createNotificationChannel(NotificationChannel(id, name, NotificationManager.IMPORTANCE_LOW))
        }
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

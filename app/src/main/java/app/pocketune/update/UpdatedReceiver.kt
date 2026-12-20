package app.pocketune.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.pocketune.BuildConfig
import app.pocketune.util.Notifications

/** Installing closes the app, so say when the new version is in place. */
class UpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        AppUpdater.clear(context)
        Notifications.show(
            context, Notifications.UPDATE_ID,
            Notifications.builder(context, Notifications.UPDATES)
                .setContentTitle("Pocketune is updated")
                .setContentText("Version ${BuildConfig.VERSION_NAME}. Tap to open.")
                .setAutoCancel(true)
                .build(),
        )
    }
}

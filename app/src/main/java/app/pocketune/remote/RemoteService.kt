package app.pocketune.remote

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.util.Log
import app.pocketune.BuildConfig
import app.pocketune.util.Notifications
import app.pocketune.util.Prefs

/** Keeps the PC control server reachable while it is switched on. */
class RemoteService : Service() {
    private var server: HttpServer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(Notifications.REMOTE_ID, notification())
        if (server == null) runCatching { start() }.onFailure {
            Log.e("RemoteService", "couldn't start", it)
            stopSelf()
        }
        return START_STICKY
    }

    private fun start() {
        val mcp = Mcp(downloadTools(applicationContext) + libraryTools(applicationContext), BuildConfig.VERSION_NAME)
        // The last port used comes first, so the address on the PC keeps working.
        val preferred = Prefs.remotePort.takeIf { it != 0 } ?: RemoteAccess.DEFAULT_PORT
        server = HttpServer(preferred, { RemoteAccess.token }, mcp::handle).also {
            Prefs.remotePort = it.port
            RemoteAccess.port = it.port
        }
        Notifications.show(this, Notifications.REMOTE_ID, notification())
    }

    private fun notification() = Notifications.builder(this, Notifications.REMOTE)
        .setContentTitle("PC control is on")
        .setContentText(RemoteAccess.url ?: "Connect to Wi-Fi to use it")
        .setOngoing(true)
        .build()

    override fun onDestroy() {
        server?.close()
        server = null
        RemoteAccess.port = 0
    }
}

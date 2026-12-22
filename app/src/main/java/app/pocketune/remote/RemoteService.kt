package app.pocketune.remote

import android.app.Service
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.IBinder
import android.util.Log
import app.pocketune.BuildConfig
import app.pocketune.util.Network
import app.pocketune.util.Notifications
import app.pocketune.util.Prefs
import app.pocketune.util.mainThread
import java.net.Inet4Address
import java.net.InetAddress

/** Keeps the PC control server reachable while it is switched on. */
class RemoteService : Service() {
    private var server: HttpServer? = null
    private val update: () -> Unit = { Notifications.show(this, Notifications.REMOTE_ID, notification()) }
    private var name: MdnsResponder? = null
    private var stopWatching: (() -> Unit)? = null
    // Without it Wi-Fi may drop the PC's questions about our name.
    private val multicast by lazy {
        applicationContext.getSystemService(WifiManager::class.java).createMulticastLock("pocketune")
            .apply { setReferenceCounted(false) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() = Presence.changed.add(update)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(Notifications.REMOTE_ID, notification())
        if (server == null) runCatching { start() }.onFailure {
            Log.e("RemoteService", "couldn't start", it)
            stopSelf()
        }
        return START_STICKY
    }

    private fun start() {
        val tools = downloadTools(applicationContext) + libraryTools(applicationContext) + sayTools() + screenTools()
        val mcp = Mcp(tools, BuildConfig.VERSION_NAME, INSTRUCTIONS) { tool ->
            mainThread.post { Presence.seen(tool.mood) }
        }
        // The last port used comes first, so the address on the PC keeps working.
        val preferred = Prefs.remotePort.takeIf { it != 0 } ?: RemoteAccess.DEFAULT_PORT
        server = HttpServer(preferred, { RemoteAccess.token }, mcp::handle).also {
            Prefs.remotePort = it.port
            RemoteAccess.port = it.port
        }
        multicast.acquire()
        answerToName()
        stopWatching = Network.watchLocal {
            answerToName()
            RemoteAccess.changed.emit()
            update()
        }
        update()
    }

    /** (Re)starts the responder for the address the phone has now. */
    private fun answerToName() {
        name?.close()
        name = Network.localAddress()?.let { address ->
            runCatching { MdnsResponder(InetAddress.getByName(address) as Inet4Address) }
                .onFailure { Log.e("RemoteService", "couldn't answer to $MDNS_NAME", it) }
                .getOrNull()
        }
    }

    private fun notification() = Notifications.builder(this, Notifications.REMOTE)
        .setContentTitle(if (Presence.active) "Claude is here" else "PC control is on")
        .setContentText(
            Presence.notes.lastOrNull()?.takeIf { Presence.active } ?: RemoteAccess.url ?: "Connect to Wi-Fi to use it",
        )
        .setOngoing(true)
        .build()

    override fun onDestroy() {
        Presence.changed.remove(update)
        Presence.clear()
        stopWatching?.invoke()
        stopWatching = null
        name?.close()
        name = null
        if (multicast.isHeld) multicast.release()
        server?.close()
        server = null
        RemoteAccess.port = 0
    }
}

package app.pocketune.remote

import android.content.Context
import android.content.Intent
import app.pocketune.util.Network
import app.pocketune.util.Prefs
import app.pocketune.util.Signal
import java.security.SecureRandom

/** The "PC control" setting: whether it is on, and how the PC connects. */
object RemoteAccess {
    const val DEFAULT_PORT = 8765
    val changed = Signal()

    var enabled
        get() = Prefs.remoteOn
        private set(value) { Prefs.remoteOn = value }

    /** The port being listened on, or 0 while the server is not running. */
    @Volatile
    var port = 0
        set(value) {
            field = value
            changed.emit()
        }

    val token: String get() = Prefs.remoteToken.ifEmpty { newToken() }

    fun newToken(): String {
        val bytes = ByteArray(24).also { SecureRandom().nextBytes(it) }
        return bytes.joinToString("") { "%02x".format(it) }.also {
            Prefs.remoteToken = it
            changed.emit()
        }
    }

    /** Null without a local network or a running server. */
    val url: String? get() = "http://$MDNS_NAME:$port/mcp".takeIf { port != 0 && Network.localAddress() != null }

    /** The text to paste into Claude Code on the PC. */
    fun setupText(): String? = url?.let {
        "Connect to my Pocketune app:\n" +
            "claude mcp add --transport http --scope user pocketune $it --header \"Authorization: Bearer $token\"\n" +
            "If $MDNS_NAME can't be found on this network, use ${Network.localAddress()} in its place."
    }

    fun set(context: Context, on: Boolean) {
        enabled = on
        if (on) resume(context) else context.stopService(Intent(context, RemoteService::class.java))
        changed.emit()
    }

    /** Starts the server again after the app was closed. Call while the app is on screen. */
    fun resume(context: Context) {
        if (enabled) context.startForegroundService(Intent(context, RemoteService::class.java))
    }
}

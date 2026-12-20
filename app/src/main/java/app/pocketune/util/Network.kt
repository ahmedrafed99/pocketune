package app.pocketune.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network as AndroidNetwork
import android.net.NetworkCapabilities
import java.net.Inet4Address

/** Whether downloading is allowed on the current connection. */
object Network {
    private lateinit var manager: ConnectivityManager

    fun init(context: Context, onConnected: () -> Unit) {
        manager = context.getSystemService(ConnectivityManager::class.java)
        manager.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: AndroidNetwork) {
                mainThread.postDelayed(onConnected, 2000) // give Android a moment to mark it metered or not
            }
        })
    }

    /** The phone's address on the Wi-Fi or wired network, or null. */
    @Suppress("DEPRECATION")
    fun localAddress(): String? = manager.allNetworks.firstNotNullOfOrNull { network ->
        val kind = manager.getNetworkCapabilities(network) ?: return@firstNotNullOfOrNull null
        // A VPN over Wi-Fi counts as Wi-Fi too, but the PC can't reach its address.
        val local = !kind.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
            (kind.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                kind.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
        if (!local) return@firstNotNullOfOrNull null
        manager.getLinkProperties(network)?.linkAddresses?.map { it.address }
            ?.firstOrNull { it is Inet4Address }?.hostAddress
    }

    /** False on mobile data (or any metered connection) while "Wi-Fi only" is on. */
    fun mayDownload() = !Prefs.wifiOnly || !manager.isActiveNetworkMetered
}

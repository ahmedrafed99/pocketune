package app.pocketune.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network as AndroidNetwork
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.LinkProperties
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

    /** Calls [onChange] on the main thread when a Wi-Fi or wired network comes, goes or changes. */
    fun watchLocal(onChange: () -> Unit): () -> Unit {
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
            .build()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onLinkPropertiesChanged(network: AndroidNetwork, properties: LinkProperties) = onChange()
            override fun onLost(network: AndroidNetwork) {
                mainThread.post(onChange) // once Android has dropped it from its list
            }
        }
        manager.registerNetworkCallback(request, callback, mainThread)
        return { manager.unregisterNetworkCallback(callback) }
    }

    /** False on mobile data (or any metered connection) while "Wi-Fi only" is on. */
    fun mayDownload() = !Prefs.wifiOnly || !manager.isActiveNetworkMetered
}

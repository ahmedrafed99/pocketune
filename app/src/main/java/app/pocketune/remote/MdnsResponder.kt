package app.pocketune.remote

import java.io.Closeable
import java.net.DatagramPacket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import kotlin.concurrent.thread

/** Answers for [MDNS_NAME] on the network [address] belongs to, until closed. */
class MdnsResponder(private val address: Inet4Address) : Closeable {
    private val group = InetSocketAddress(InetAddress.getByName("224.0.0.251"), MDNS_PORT)
    // Shares the port with Android's own mDNS service.
    private val socket = MulticastSocket(MDNS_PORT)

    init {
        try {
            val network = NetworkInterface.getByInetAddress(address)
            socket.networkInterface = network
            socket.timeToLive = 255
            socket.joinGroup(group, network)
        } catch (e: Exception) {
            socket.close()
            throw e
        }
        thread(name = "pocketune-mdns", isDaemon = true) { run() }
    }

    override fun close() = socket.close()

    private fun run() {
        // Tells the network straight away, replacing an address it may still remember.
        send(mdnsAnswer(address.address), group)
        val packet = DatagramPacket(ByteArray(1500), 1500)
        while (!socket.isClosed) {
            packet.length = packet.data.size
            if (runCatching { socket.receive(packet) }.isFailure) continue
            val legacy = packet.port != MDNS_PORT
            val reply = mdnsReply(packet.data.copyOf(packet.length), address.address, legacy) ?: continue
            send(reply, if (legacy) packet.socketAddress as InetSocketAddress else group)
        }
    }

    private fun send(data: ByteArray, to: InetSocketAddress) {
        runCatching { socket.send(DatagramPacket(data, data.size, to)) }
    }
}

package app.pocketune.remote

import app.pocketune.util.openServerSocket
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.concurrent.Executors
import kotlin.concurrent.thread

private const val MAX_LINE = 8 * 1024
private const val MAX_BODY = 1024 * 1024

/** A reply: a status, and JSON unless [body] is empty. */
data class Reply(val status: Int, val body: String = "")

/**
 * Just enough HTTP for one JSON endpoint, open to the local network only.
 * [handle] gets the body of each POST that carries the right token.
 */
class HttpServer(
    preferredPort: Int,
    private val token: () -> String,
    private val handle: (String) -> Reply,
) {
    private val socket: ServerSocket = openServerSocket(preferredPort)
    private val workers = Executors.newFixedThreadPool(4)
    val port: Int get() = socket.localPort

    init {
        thread(name = "pocketune-http", isDaemon = true) {
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: continue
                runCatching { workers.execute { serve(client) } }.onFailure { client.close() }
            }
        }
    }

    fun close() {
        socket.close()
        workers.shutdownNow()
    }

    private fun serve(client: Socket) {
        runCatching {
            client.use {
                it.soTimeout = 15_000
                val reply = if (isLocal(it.inetAddress)) answer(it.getInputStream().buffered()) else Reply(403)
                val body = reply.body.toByteArray()
                val head = "HTTP/1.1 ${reply.status} ${reason(reply.status)}\r\n" +
                    (if (body.isEmpty()) "" else "Content-Type: application/json\r\n") +
                    "Content-Length: ${body.size}\r\nConnection: close\r\n\r\n"
                it.getOutputStream().apply {
                    write(head.toByteArray())
                    write(body)
                    flush()
                }
            }
        }
    }

    private fun isLocal(address: InetAddress) =
        address.isLoopbackAddress || address.isSiteLocalAddress || address.isLinkLocalAddress

    private fun answer(input: InputStream): Reply {
        val method = (readLine(input) ?: return Reply(400)).substringBefore(' ')
        val headers = mutableMapOf<String, String>()
        while (true) {
            val line = readLine(input) ?: return Reply(400)
            if (line.isEmpty()) break
            headers[line.substringBefore(':').trim().lowercase()] = line.substringAfter(':').trim()
            if (headers.size > 50) return Reply(400)
        }
        // Web pages send an Origin. No website has any business here.
        if ("origin" in headers) return Reply(403)
        val given = headers["authorization"].orEmpty().toByteArray()
        if (!MessageDigest.isEqual(given, "Bearer ${token()}".toByteArray())) return Reply(401)
        if (method != "POST") return Reply(405)
        val length = headers["content-length"]?.toIntOrNull() ?: return Reply(411)
        if (length !in 0..MAX_BODY) return Reply(413)
        val body = ByteArray(length)
        var read = 0
        while (read < length) {
            val count = input.read(body, read, length - read)
            if (count < 0) return Reply(400)
            read += count
        }
        return handle(String(body))
    }

    /** One header line without its line break, or null if the request is cut off or too long. */
    private fun readLine(input: InputStream): String? {
        val line = StringBuilder()
        while (line.length <= MAX_LINE) {
            val byte = input.read()
            if (byte < 0) return null
            if (byte == '\n'.code) return line.toString().removeSuffix("\r")
            line.append(byte.toChar())
        }
        return null
    }

    private fun reason(status: Int) = when (status) {
        200 -> "OK"
        202 -> "Accepted"
        401 -> "Unauthorized"
        403 -> "Forbidden"
        405 -> "Method Not Allowed"
        else -> "Error"
    }
}

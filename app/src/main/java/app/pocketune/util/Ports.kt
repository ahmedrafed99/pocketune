package app.pocketune.util

import java.io.IOException
import java.net.ServerSocket

/** Listens on [preferred], or on one of the ports after it, or on any free one. */
fun openServerSocket(preferred: Int, tries: Int = 10): ServerSocket {
    for (port in preferred until preferred + tries) {
        if (port !in 1..65535) continue
        try {
            return ServerSocket(port)
        } catch (e: IOException) {
            // Taken: try the next one.
        }
    }
    return ServerSocket(0)
}

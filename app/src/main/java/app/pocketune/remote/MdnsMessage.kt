package app.pocketune.remote

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

/** The name the phone answers to on any network, so the PC's setup survives a change of address. */
const val MDNS_NAME = "pocketune.local"
const val MDNS_PORT = 5353

private const val TYPE_A = 1
private const val TYPE_AAAA = 28
private const val TYPE_NSEC = 47
private const val TYPE_ANY = 255
private const val CLASS_IN = 1
private const val CACHE_FLUSH = 0x8000

/**
 * The reply to an mDNS [query] about [MDNS_NAME], or null if it asks about something else.
 * [address] is the phone's IPv4 address. A [legacy] query came from a port other than
 * [MDNS_PORT], and gets an ordinary DNS reply.
 */
fun mdnsReply(query: ByteArray, address: ByteArray, legacy: Boolean = false): ByteArray? {
    return runCatching {
        fun byte(at: Int) = query[at].toInt() and 0xff
        fun short(at: Int) = (byte(at) shl 8) or byte(at + 1)

        if (byte(2) and 0xf8 != 0) return null // a reply, or not an ordinary query
        var at = 12
        repeat(short(4)) {
            val labels = mutableListOf<String>()
            var next = at
            var end = 0 // where the question goes on, once the name has jumped elsewhere
            var jumps = 0
            while (byte(next) != 0) {
                if (byte(next) >= 0xc0) {
                    if (end == 0) end = next + 2
                    if (++jumps > 10) return null
                    next = short(next) and 0x3fff
                } else {
                    labels += String(query, next + 1, byte(next))
                    next += byte(next) + 1
                }
            }
            at = if (end == 0) next + 1 else end
            val type = short(at)
            at += 4
            if (labels.joinToString(".").equals(MDNS_NAME, ignoreCase = true) &&
                (type == TYPE_A || type == TYPE_AAAA || type == TYPE_ANY)
            ) {
                return mdnsAnswer(address, type, if (legacy) short(0) else null)
            }
        }
        null
    }.getOrNull() // cut off or malformed
}

/** The record for [MDNS_NAME]. [legacyId] is set when replying to a legacy query. */
fun mdnsAnswer(address: ByteArray, type: Int = TYPE_A, legacyId: Int? = null): ByteArray {
    val name = ByteArrayOutputStream().apply {
        MDNS_NAME.split('.').forEach {
            write(it.length)
            write(it.toByteArray())
        }
        write(0)
    }.toByteArray()
    // There is no IPv6 address to give. Saying so stops the PC waiting for one.
    val data = if (type == TYPE_AAAA) name + byteArrayOf(0, 1, 0x40) else address
    val bytes = ByteArrayOutputStream()
    DataOutputStream(bytes).run {
        writeShort(legacyId ?: 0)
        writeShort(0x8400) // an authoritative reply
        writeShort(if (legacyId == null) 0 else 1)
        writeShort(1)
        writeInt(0)
        if (legacyId != null) {
            write(name)
            writeShort(type)
            writeShort(CLASS_IN)
        }
        write(name)
        writeShort(if (type == TYPE_AAAA) TYPE_NSEC else TYPE_A)
        writeShort(if (legacyId == null) CLASS_IN or CACHE_FLUSH else CLASS_IN)
        writeInt(if (legacyId == null) 120 else 10) // seconds to remember it
        writeShort(data.size)
        write(data)
    }
    return bytes.toByteArray()
}

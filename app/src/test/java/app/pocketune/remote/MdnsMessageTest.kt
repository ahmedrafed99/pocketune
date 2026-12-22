package app.pocketune.remote

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MdnsMessageTest {
    private val address = byteArrayOf(192.toByte(), 168.toByte(), 1, 8)

    private fun query(name: String, type: Int = 1, id: Int = 0): ByteArray {
        val labels = name.split('.').flatMap { listOf(it.length.toByte()) + it.toByteArray().toList() }
        return byteArrayOf(0, id.toByte(), 0, 0, 0, 1, 0, 0, 0, 0, 0, 0) +
            labels.toByteArray() + byteArrayOf(0, 0, type.toByte(), 0, 1)
    }

    @Test
    fun givesTheAddress() {
        val reply = mdnsReply(query("Pocketune.LOCAL"), address)!!
        assertArrayEquals(address, reply.takeLast(4).toByteArray())
        assertEquals(0x84, reply[2].toInt() and 0xff)
    }

    @Test
    fun saysThereIsNoIpv6Address() {
        val reply = mdnsReply(query(MDNS_NAME, type = 28), address)!!
        assertArrayEquals(byteArrayOf(0, 1, 0x40), reply.takeLast(3).toByteArray())
    }

    @Test
    fun repeatsTheQuestionToAnOrdinaryDnsClient() {
        val question = query(MDNS_NAME, id = 7)
        val reply = mdnsReply(question, address, legacy = true)!!
        assertEquals(7, reply[1].toInt())
        val asked = question.drop(12)
        assertEquals(asked, reply.drop(12).take(asked.size))
    }

    @Test
    fun ignoresOtherNames() = assertNull(mdnsReply(query("printer.local"), address))

    @Test
    fun ignoresReplies() = assertNull(mdnsReply(mdnsAnswer(address), address))

    @Test
    fun ignoresCutOffPackets() = assertNull(mdnsReply(query(MDNS_NAME).copyOf(20), address))
}

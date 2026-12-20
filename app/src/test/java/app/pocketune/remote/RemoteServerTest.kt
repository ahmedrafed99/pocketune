package app.pocketune.remote

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL

class RemoteServerTest {
    private val echo = Tool("echo", "Repeats", listOf(Param("text", "What"))) { it.getString("text") }
    private val mcp = Mcp(listOf(echo), "1.0")
    private val server = HttpServer(0, { "secret" }, mcp::handle)

    @After
    fun close() = server.close()

    private fun post(body: String, token: String = "secret", origin: String? = null): Pair<Int, String> {
        val connection = URL("http://127.0.0.1:${server.port}/mcp").openConnection() as HttpURLConnection
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setRequestProperty("Authorization", "Bearer $token")
        // HttpURLConnection drops an Origin header unless told otherwise.
        System.setProperty("sun.net.http.allowRestrictedHeaders", "true")
        origin?.let { connection.setRequestProperty("Origin", it) }
        connection.outputStream.use { it.write(body.toByteArray()) }
        val status = connection.responseCode
        return status to if (status == 200) connection.inputStream.reader().readText() else ""
    }

    private fun call(arguments: String) = JSONObject(
        post("""{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"echo","arguments":$arguments}}""").second,
    ).getJSONObject("result")

    @Test
    fun callsATool() {
        val result = call("""{"text":"héllo"}""")
        assertEquals("héllo", result.getJSONArray("content").getJSONObject(0).getString("text"))
        assertEquals(false, result.getBoolean("isError"))
    }

    @Test
    fun reportsAMissingArgument() = assertTrue(call("{}").getBoolean("isError"))

    @Test
    fun listsTools() {
        val reply = post("""{"jsonrpc":"2.0","id":2,"method":"tools/list"}""").second
        val tools = JSONObject(reply).getJSONObject("result").getJSONArray("tools")
        assertEquals("echo", tools.getJSONObject(0).getString("name"))
    }

    @Test
    fun acceptsNotifications() =
        assertEquals(202, post("""{"jsonrpc":"2.0","method":"notifications/initialized"}""").first)

    @Test
    fun tellsWhichToolIsCalled() {
        val called = mutableListOf<String>()
        Mcp(listOf(echo), "1.0") { called += it.name }.run {
            handle("""{"id":1,"method":"tools/call","params":{"name":"echo","arguments":{"text":"a"}}}""")
        }
        assertEquals(listOf("echo"), called)
    }

    @Test
    fun returnsPictures() {
        val camera = Tool("shot", "Looks") { Picture("abc", "image/jpeg") }
        val reply = Mcp(listOf(camera), "1.0").handle("""{"id":1,"method":"tools/call","params":{"name":"shot"}}""")
        val item = JSONObject(reply.body).getJSONObject("result").getJSONArray("content").getJSONObject(0)
        assertEquals("image", item.getString("type"))
        assertEquals("abc", item.getString("data"))
    }

    @Test
    fun refusesAWrongToken() = assertEquals(401, post("{}", token = "guess").first)

    @Test
    fun movesOnWhenThePortIsTaken() {
        ServerSocket(0).use { taken ->
            val other = HttpServer(taken.localPort, { "secret" }, mcp::handle)
            assertNotEquals(taken.localPort, other.port)
            other.close()
        }
    }
}

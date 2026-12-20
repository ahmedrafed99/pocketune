package app.pocketune.remote

import org.json.JSONArray
import org.json.JSONObject

/** What Claude is up to, as shown on the phone. */
enum class Mood { THINKING, SEARCHING, DOWNLOADING, TIDYING, DONE }

/** One thing the PC can ask for. [run] returns text or JSON, and throws to report a problem. */
class Tool(
    val name: String,
    val description: String,
    val params: List<Param> = emptyList(),
    /** The mood calling it puts Claude in; null keeps the current one. */
    val mood: Mood? = null,
    val run: (JSONObject) -> Any,
)

/** A tool result that is looked at rather than read. */
class Picture(val base64: String, val mimeType: String)

/** An argument of a [Tool]: a string, or a list of strings. */
class Param(val name: String, val description: String, val list: Boolean = false, val required: Boolean = true)

/** The Model Context Protocol, as far as a tool server needs it (JSON-RPC over HTTP). */
class Mcp(
    private val tools: List<Tool>,
    private val version: String,
    private val instructions: String = "",
    private val onCall: (Tool) -> Unit = {},
) {
    fun handle(body: String): Reply {
        val request = runCatching { JSONObject(body) }.getOrNull()
            ?: return error(JSONObject.NULL, -32700, "Not JSON")
        // Notifications have no id and get no answer.
        val id = request.opt("id") ?: return Reply(202)
        val params = request.optJSONObject("params") ?: JSONObject()
        return when (request.optString("method")) {
            "initialize" -> result(
                id,
                JSONObject()
                    .put("protocolVersion", params.optString("protocolVersion", "2025-06-18"))
                    .put("capabilities", JSONObject().put("tools", JSONObject()))
                    .put("serverInfo", JSONObject().put("name", "pocketune").put("version", version))
                    .put("instructions", instructions),
            )
            "ping" -> result(id, JSONObject())
            "tools/list" -> result(id, JSONObject().put("tools", JSONArray(tools.map { describe(it) })))
            "tools/call" -> call(id, params)
            else -> error(id, -32601, "Unknown method")
        }
    }

    private fun call(id: Any, params: JSONObject): Reply {
        val tool = tools.firstOrNull { it.name == params.optString("name") }
            ?: return error(id, -32602, "Unknown tool")
        onCall(tool)
        val arguments = params.optJSONObject("arguments") ?: JSONObject()
        val outcome = runCatching {
            val missing = tool.params.filter { it.required && !arguments.has(it.name) }
            require(missing.isEmpty()) { "Missing: ${missing.joinToString { it.name }}" }
            tool.run(arguments)
        }
        // A tool that fails is a normal answer, so the model can read why and try something else.
        val value = outcome.getOrElse { it.message ?: it.javaClass.simpleName }
        val item = if (value is Picture) {
            JSONObject().put("type", "image").put("data", value.base64).put("mimeType", value.mimeType)
        } else {
            JSONObject().put("type", "text").put("text", value.toString())
        }
        val content = JSONArray().put(item)
        return result(id, JSONObject().put("content", content).put("isError", outcome.isFailure))
    }

    private fun describe(tool: Tool): JSONObject {
        val properties = JSONObject()
        tool.params.forEach {
            val schema = JSONObject().put("description", it.description)
            if (it.list) schema.put("type", "array").put("items", JSONObject().put("type", "string"))
            else schema.put("type", "string")
            properties.put(it.name, schema)
        }
        val input = JSONObject().put("type", "object").put("properties", properties)
            .put("required", JSONArray(tool.params.filter { it.required }.map { it.name }))
        return JSONObject().put("name", tool.name).put("description", tool.description).put("inputSchema", input)
    }

    private fun result(id: Any, result: JSONObject) = reply(id, "result", result)

    private fun error(id: Any, code: Int, message: String) =
        reply(id, "error", JSONObject().put("code", code).put("message", message))

    private fun reply(id: Any, key: String, value: JSONObject) =
        Reply(200, JSONObject().put("jsonrpc", "2.0").put("id", id).put(key, value).toString())
}

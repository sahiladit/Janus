package com.janus.mobile.network

import com.janus.mobile.agent.*
import com.janus.mobile.dynamicui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class ApiException(val code: Int, message: String) : Exception("HTTP $code: $message")

/** Local debug client. Key is held in memory only; never logged or persisted. */
class JanusApi(private val key: String, private val base: String = "http://10.0.2.2:8000") {
    init { require(base in setOf("http://10.0.2.2:8000", "http://127.0.0.1:8000")) }
    private suspend fun request(path: String, method: String = "GET", body: JSONObject? = null): String = withContext(Dispatchers.IO) {
        val connection = URL(base + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 5000
            connection.readTimeout = if (path in setOf("/intelligence/plan", "/intelligence/chat")) 60000 else 10000
            connection.setRequestProperty("Authorization", "Bearer $key")
            connection.setRequestProperty("Accept", "application/json")
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                val bytes = body.toString().toByteArray(Charsets.UTF_8)
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
            }
            val code = connection.responseCode
            val response = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val detail = runCatching { JSONObject(response).optString("detail", "Request rejected") }.getOrDefault("Request rejected")
                throw ApiException(code, detail.take(250))
            }
            response
        } finally { connection.disconnect() }
    }
    suspend fun devices(): List<Device> = JSONArray(request("/devices")).objects().map {
        Device(it.getString("device_id"), it.getString("name"), it.getString("platform"), it.getBoolean("online"))
    }
    suspend fun discover(id: String): Discovery {
        val response = JSONObject(request("/devices/${safeId(id)}/capabilities"))
        return Discovery(response.getBoolean("online"), response.getJSONArray("capabilities").objects().map { c ->
            val action = c.getString("action")
            val schema = c.getJSONObject("parameters_schema")
            val properties = schema.optJSONObject("properties") ?: JSONObject()
            val application = properties.optJSONObject("application")
            val choices = application?.optJSONArray("enum")?.let { arr -> List(arr.length()) { arr.getString(it) } }
                ?: application?.optString("const")?.takeIf { it.isNotBlank() }?.let { listOf(it) }.orEmpty()
            val supported = c.optInt("version") == 1 && when (action) {
                "open_application" -> properties.length() == 1 && choices.isNotEmpty()
                in parameterlessActions -> properties.length() == 0
                in parameterKeys -> properties.keys().asSequence().toSet() == parameterKeys[action]
                else -> false
            }
            Capability(action, c.getString("label"), c.getString("description"), c.getBoolean("allowed"), c.getBoolean("simulated"), choices, supported)
        })
    }
    suspend fun workspace(id: String, mode: WorkspaceMode): InterfaceSpec =
        InterfaceDecoder.decode(request("/devices/${safeId(id)}/interface?mode=${mode.wire}"), id)
    suspend fun plan(deviceId: String, prompt: String): PlannedWorkspace {
        val body = JSONObject().put("device_id", deviceId).put("prompt", prompt)
        val response = JSONObject(request("/intelligence/plan", "POST", body))
        val message = response.getString("message").take(250)
        return when (response.getString("kind")) {
            "workspace" -> PlannedWorkspace(InterfaceDecoder.decode(response.getJSONObject("interface").toString(), deviceId), message)
            "unsupported" -> { require(response.isNull("interface")); PlannedWorkspace(null, message) }
            else -> error("Unknown plan type")
        }
    }
    suspend fun chat(deviceId: String, turns: List<ChatTurn>): ChatReply {
        val messages = JSONArray()
        turns.takeLast(12).forEach { messages.put(JSONObject().put("role", it.role).put("content", it.content.take(1000))) }
        val body = JSONObject().put("device_id", deviceId).put("messages", messages)
        val response = JSONObject(request("/intelligence/chat", "POST", body))
        return ChatReply(response.getString("message").take(1000),
            if (response.isNull("interface")) null else InterfaceDecoder.decode(response.getJSONObject("interface").toString(), deviceId))
    }
    suspend fun submit(deviceId: String, action: ActionRequest): Task {
        val params = JSONObject().apply { action.application?.let { put("application", it) }; action.arguments.forEach { (k, v) -> put(k, v) } }
        val body = JSONObject().put("device_id", deviceId).put("action", action.action).put("parameters", params)
        return parseTask(JSONObject(request("/tasks", "POST", body)))
    }
    suspend fun task(id: String): Task = parseTask(JSONObject(request("/tasks/${safeId(id)}")))
    private fun parseTask(o: JSONObject) = Task(o.getString("task_id"), o.getString("device_id"), o.getString("action"), o.getString("status"), if (o.isNull("result")) null else o.getString("result"))
    private fun safeId(id: String): String { require(id.matches(Regex("[A-Za-z0-9_-]{1,100}"))); return id }
    private fun JSONArray.objects() = List(length()) { getJSONObject(it) }
}

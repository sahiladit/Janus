package com.janus.mobile.agent

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Private local storage. No API keys or active action cards are persisted. */
class HistoryStore(context: Context) {
    private val prefs = context.getSharedPreferences("janus_chat_history_v1", Context.MODE_PRIVATE)

    fun read(): ScreenState = runCatching {
        val root = JSONObject(prefs.getString("history", "{}").orEmpty())
        val threads = root.optJSONObject("threads") ?: JSONObject()
        val archives = root.optJSONObject("archives") ?: JSONObject()
        val tasks = root.optJSONArray("tasks") ?: JSONArray()
        ScreenState(
            conversations = threads.keys().asSequence().associateWith { decodeEntries(threads.getJSONArray(it)) },
            archives = archives.keys().asSequence().associateWith { id ->
                val a = archives.getJSONArray(id)
                List(a.length()) { i -> a.getJSONObject(i).let { SavedChat(it.getString("id"), it.getString("title"), decodeEntries(it.getJSONArray("entries"))) } }
            },
            tasks = List(tasks.length()) { i -> tasks.getJSONObject(i).let { t ->
                Task(t.getString("id"), t.getString("device"), t.getString("action"), t.getString("status"), if (t.isNull("result")) null else t.getString("result"))
            } }
        )
    }.getOrDefault(ScreenState())

    fun save(state: ScreenState) {
        val threads = JSONObject()
        state.conversations.forEach { (id, entries) -> threads.put(id, encodeEntries(entries)) }
        val archives = JSONObject()
        state.archives.forEach { (id, sessions) ->
            val a = JSONArray()
            sessions.take(20).forEach { a.put(JSONObject().put("id", it.id).put("title", it.title).put("entries", encodeEntries(it.entries))) }
            archives.put(id, a)
        }
        val tasks = JSONArray()
        state.tasks.take(300).forEach { t -> tasks.put(JSONObject().put("id", t.id).put("device", t.deviceId).put("action", t.action).put("status", t.status).put("result", t.result ?: JSONObject.NULL)) }
        prefs.edit().putString("history", JSONObject().put("threads", threads).put("archives", archives).put("tasks", tasks).toString()).apply()
    }
    private fun encodeEntries(entries: List<ChatEntry>): JSONArray = JSONArray().also { a ->
        entries.takeLast(100).forEach { e ->
            a.put(when(e) {
                is ChatEntry.Message -> JSONObject().put("kind", "message").put("role", e.role).put("text", e.transcriptText()).put("context", e.forContext)
                is ChatEntry.Execution -> JSONObject().put("kind", "execution").put("task", e.taskId).put("title", e.title)
            })
        }
    }
    private fun decodeEntries(a: JSONArray): List<ChatEntry> = List(a.length()) { i ->
        val e = a.getJSONObject(i)
        if (e.getString("kind") == "message") ChatEntry.Message(e.getString("role"), e.getString("text"), forContext = e.optBoolean("context", true))
        else ChatEntry.Execution(e.getString("task"), e.getString("title"))
    }.takeLast(100)
}

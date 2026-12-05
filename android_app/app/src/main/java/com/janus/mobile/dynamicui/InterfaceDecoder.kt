package com.janus.mobile.dynamicui

import com.janus.mobile.agent.ActionRequest
import com.janus.mobile.agent.parameterlessActions
import com.janus.mobile.agent.parameterKeys
import com.janus.mobile.agent.validArguments
import org.json.JSONObject

/** Strict v1 parser: no URLs, scripts, embedded device IDs, arbitrary parameters or code. */
object InterfaceDecoder {
    fun decode(raw: String, target: String): InterfaceSpec {
        require(raw.length <= 65_536)
        val root = JSONObject(raw)
        root.exact("version", "device_id", "title", "components")
        require(root.get("version") == 1)
        require(root.string("device_id", 100) == target)
        val items = root.getJSONArray("components")
        require(items.length() <= 24)
        val ids = mutableSetOf<String>()
        val nodes = List(items.length()) { i ->
            val n = items.getJSONObject(i)
            val id = n.string("id", 64)
            require(id.matches(Regex("[A-Za-z0-9_-]+")) && ids.add(id))
            when (n.string("type", 20)) {
                "text" -> { n.exact("id", "type", "text"); Node.Copy(id, n.string("text", 400)) }
                "status" -> { n.exact("id", "type", "label"); Node.Status(id, n.string("label", 100)) }
                "activity" -> { n.exact("id", "type", "label"); Node.Activity(id, n.string("label", 100)) }
                "button" -> {
                    n.exact("id", "type", "label", "action")
                    val a = n.getJSONObject("action")
                    a.exact("capability", "parameters")
                    val p = a.getJSONObject("parameters")
                    val capability = a.string("capability", 50)
                    val request = when (capability) {
                        "open_application" -> { p.exact("application"); val app = p.string("application", 40); require(app in setOf("textedit", "notepad")); ActionRequest("open_application", app) }
                        in parameterlessActions -> { p.exact(); ActionRequest(capability) }
                        in parameterKeys -> {
                            val keys = parameterKeys.getValue(capability)
                            p.exact(*keys.toTypedArray())
                            ActionRequest(capability, arguments = keys.associateWith { p.string(it, 5000) }).also { require(validArguments(it)) }
                        }
                        else -> error("Unknown capability")
                    }
                    Node.Action(id, n.string("label", 100), request)
                }
                else -> error("Unknown component")
            }
        }
        return InterfaceSpec(target, root.string("title", 100), nodes)
    }
    private fun JSONObject.exact(vararg names: String) { require(keys().asSequence().toSet() == names.toSet()) }
    private fun JSONObject.string(name: String, max: Int): String = (get(name) as? String ?: error("Expected string")).also { require(it.isNotBlank() && it.length <= max) }
}

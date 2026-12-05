package com.janus.mobile.agent

data class Device(val id: String, val name: String, val platform: String, val online: Boolean)
data class Capability(val action: String, val label: String, val description: String,
                      val allowed: Boolean, val simulated: Boolean, val applications: List<String>,
                      val supported: Boolean)
data class Discovery(val online: Boolean, val capabilities: List<Capability>)
data class Task(val id: String, val deviceId: String, val action: String, val status: String, val result: String?) {
    val terminal get() = status == "completed" || status == "failed"
}
data class ActionRequest(val action: String, val application: String? = null, val arguments: Map<String, String> = emptyMap())

fun normalizeCommand(text: String): String = text.trim().lowercase().replace(Regex("\\s+"), " ")
    .trimEnd('.', '?', '!').replace(Regex("^(?:(?:janus,? |please |can you |could you ))+"), "")
    .removeSuffix(" please")

/** Intent shortcuts only. No AI, shell, arbitrary parameters or permission changes. */
object CommandRouter {
    fun resolve(text: String, capabilities: List<Capability>): ActionRequest? {
        val normalized = normalizeCommand(text)
        val command = normalized.removeSuffix(" on my computer").removeSuffix(" on my laptop").removeSuffix(" on my mac")
        if (normalized.endsWith(" on my mac") && capabilities.none { "textedit" in it.applications }) return null
        val request = when (command) {
            "open notepad", "launch notepad", "start notepad" -> ActionRequest("open_application", "notepad")
            "open textedit", "open text edit", "launch textedit", "launch text edit", "start textedit", "start text edit" -> ActionRequest("open_application", "textedit")
            "device status", "check device status", "get device status", "check my device status", "show device status", "is my computer online", "check computer status" -> ActionRequest("get_device_status")
            "open calculator", "launch calculator", "start calculator" -> ActionRequest("open_calculator")
            "open calendar", "launch calendar", "start calendar" -> ActionRequest("open_calendar")
            "open vs code", "open vscode", "open visual studio code" -> ActionRequest("open_vscode")
            "check storage", "check disk space", "how much storage is free", "get storage status" -> ActionRequest("get_storage_status")
            "system information", "get system info", "show system information" -> ActionRequest("get_system_info")
            else -> return null
        }
        return request.takeIf { r -> capabilities.any { it.supported && it.action == r.action &&
            (r.application == null || r.application in it.applications) } }
    }
}

val extraActions = setOf("open_calculator", "open_calendar", "get_storage_status", "get_system_info", "open_vscode")
val parameterlessActions = extraActions + "get_device_status"
val parameterKeys = mapOf("write_document" to setOf("text"), "create_calendar_event" to setOf("title", "date"),
    "open_project" to setOf("path"), "create_project_folder" to setOf("path"), "write_project_file" to setOf("path", "text"), "run_python_project" to setOf("path"))
fun validArguments(action: ActionRequest): Boolean {
    val keys = parameterKeys[action.action] ?: return false
    if (action.application != null || action.arguments.keys != keys) return false
    return action.arguments.all { (key, value) ->
        value.isNotBlank() && when (key) {
            "text" -> value.length <= 5000
            "title" -> value.length <= 120
            "date" -> runCatching { java.time.LocalDate.parse(value).year in 2000..2100 && value.length == 10 }.getOrDefault(false)
            "path" -> value.length <= 200 && (value == "." || (value.matches(Regex("[A-Za-z0-9_ ./-]+")) && value.split('/').all { it.isNotBlank() && !it.startsWith('.') && it == it.trim() }))
            else -> false
        }
    }
}
fun actionTitle(action: ActionRequest): String = when (action.action) {
    "open_application" -> when (action.application) { "textedit" -> "Open TextEdit"; "notepad" -> "Open Notepad"; else -> "Unsupported application" }
    "open_calculator" -> "Open Calculator"
    "open_calendar" -> "Open Calendar"
    "get_storage_status" -> "Check storage"
    "get_system_info" -> "System information"
    "get_device_status" -> "Check device status"
    "open_vscode" -> "Open VS Code"
    "write_document" -> "Write in TextEdit"
    "create_calendar_event" -> "Create calendar event"
    "open_project" -> "Open project folder"
    "create_project_folder" -> "Create project folder"
    "write_project_file" -> "Create project file"
    "run_python_project" -> "Run approved Python file"
    else -> "Unsupported action"
}
fun Capability.requests(): List<ActionRequest> = when {
    !supported -> emptyList()
    action == "open_application" -> applications.map { ActionRequest(action, it) }
    action in parameterlessActions -> listOf(ActionRequest(action))
    else -> emptyList()
}
data class ChatTurn(val role: String, val content: String)

package com.janus.mobile.agent

data class Device(val id: String, val name: String, val platform: String, val online: Boolean)
data class Capability(val action: String, val label: String, val description: String,
                      val allowed: Boolean, val simulated: Boolean, val applications: List<String>,
                      val supported: Boolean)
data class Discovery(val online: Boolean, val capabilities: List<Capability>)
data class Task(val id: String, val deviceId: String, val action: String, val status: String, val result: String?) {
    val terminal get() = status == "completed" || status == "failed"
}
data class ActionRequest(val action: String, val application: String? = null)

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
            "check storage", "check disk space", "how much storage is free", "get storage status" -> ActionRequest("get_storage_status")
            "system information", "get system info", "show system information" -> ActionRequest("get_system_info")
            else -> return null
        }
        return request.takeIf { r -> capabilities.any { it.supported && it.action == r.action &&
            (r.application == null || r.application in it.applications) } }
    }
}

val extraActions = setOf("open_calculator", "open_calendar", "get_storage_status", "get_system_info")
val parameterlessActions = extraActions + "get_device_status"
fun actionTitle(action: ActionRequest): String = when (action.action) {
    "open_application" -> when (action.application) { "textedit" -> "Open TextEdit"; "notepad" -> "Open Notepad"; else -> "Unsupported application" }
    "open_calculator" -> "Open Calculator"
    "open_calendar" -> "Open Calendar"
    "get_storage_status" -> "Check storage"
    "get_system_info" -> "System information"
    "get_device_status" -> "Check device status"
    else -> "Unsupported action"
}
fun Capability.requests(): List<ActionRequest> = when {
    !supported -> emptyList()
    action == "open_application" -> applications.map { ActionRequest(action, it) }
    action in parameterlessActions -> listOf(ActionRequest(action))
    else -> emptyList()
}
data class ChatTurn(val role: String, val content: String)

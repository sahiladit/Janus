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

/** Intent shortcuts only. No AI, shell, arbitrary parameters or permission changes. */
object CommandRouter {
    fun resolve(text: String, capabilities: List<Capability>): ActionRequest? {
        val command = text.trim().lowercase().replace(Regex("\\s+"), " ")
        val request = when (command) {
            "open notepad" -> ActionRequest("open_application", "notepad")
            "open textedit", "open text edit" -> ActionRequest("open_application", "textedit")
            "device status", "check device status", "get device status" -> ActionRequest("get_device_status")
            else -> return null
        }
        return request.takeIf { r -> capabilities.any { it.supported && it.action == r.action &&
            (r.application == null || r.application in it.applications) } }
    }
}

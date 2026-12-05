package com.janus.mobile.agent

import com.janus.mobile.dynamicui.InterfaceSpec

sealed interface ChatEntry {
    data class Message(val role: String, val text: String, val spec: InterfaceSpec? = null, val forContext: Boolean = true) : ChatEntry
    data class Execution(val taskId: String, val title: String) : ChatEntry
}
data class ScreenState(val connected: Boolean = false, val busy: Boolean = false,
    val devices: List<Device> = emptyList(), val selected: Device? = null,
    val capabilities: List<Capability> = emptyList(), val tasks: List<Task> = emptyList(),
    val message: String = "Connect to Janus.",
    val conversations: Map<String, List<ChatEntry>> = emptyMap()) {
    val conversation: List<ChatEntry> get() = conversations[selected?.id].orEmpty()
}


/** Build a bounded context for exactly one selected device; errors are excluded. */
fun ScreenState.turnsFor(deviceId: String): List<ChatTurn> = conversations[deviceId].orEmpty().mapNotNull { entry ->
    when (entry) {
        is ChatEntry.Message -> if (entry.forContext) ChatTurn(entry.role, entry.text.take(1000)) else null
        is ChatEntry.Execution -> tasks.find { it.id == entry.taskId && it.deviceId == deviceId }?.let {
            ChatTurn("assistant", "Device task ${entry.title}: ${it.status}. ${it.result.orEmpty()}".take(1000))
        }
    }
}.takeLast(12)

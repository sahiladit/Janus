package com.janus.mobile.agent

import com.janus.mobile.dynamicui.InterfaceSpec
import com.janus.mobile.dynamicui.Node

sealed interface ChatEntry {
    data class Message(val role: String, val text: String, val spec: InterfaceSpec? = null, val forContext: Boolean = true) : ChatEntry
    data class Execution(val taskId: String, val title: String) : ChatEntry
}
data class SavedChat(val id: String, val title: String, val entries: List<ChatEntry>)
data class ScreenState(val connected: Boolean = false, val busy: Boolean = false,
    val devices: List<Device> = emptyList(), val selected: Device? = null,
    val capabilities: List<Capability> = emptyList(), val tasks: List<Task> = emptyList(),
    val message: String = "Connect to Janus.",
    val conversations: Map<String, List<ChatEntry>> = emptyMap(),
    val archives: Map<String, List<SavedChat>> = emptyMap()) {
    val conversation: List<ChatEntry> get() = conversations[selected?.id].orEmpty()
}


/** Build a bounded context for exactly one selected device; errors are excluded. */
fun ScreenState.turnsFor(deviceId: String): List<ChatTurn> = conversations[deviceId].orEmpty().mapNotNull { entry ->
    when (entry) {
        is ChatEntry.Message -> if (entry.forContext) ChatTurn(entry.role, entry.transcriptText().take(1000)) else null
        is ChatEntry.Execution -> tasks.find { it.id == entry.taskId && it.deviceId == deviceId }?.let {
            ChatTurn("assistant", "Device task ${entry.title}: ${it.status}. ${it.result.orEmpty()}".take(1000))
        }
    }
}.takeLast(12)

/** Save a snapshot without executable cards; reopening starts a safe continuation. */
fun ScreenState.switchChat(deviceId: String, sessionId: String? = null): ScreenState {
    val previous = archives[deviceId].orEmpty()
    val chosen = previous.firstOrNull { it.id == sessionId }
    if (sessionId != null && chosen == null) return this
    val current = conversations[deviceId].orEmpty()
    val saved = if (current.isEmpty()) emptyList() else listOf(SavedChat(
        java.util.UUID.randomUUID().toString(),
        current.filterIsInstance<ChatEntry.Message>().firstOrNull { it.role == "user" }?.text?.take(70) ?: "Device chat",
        current.map { if (it is ChatEntry.Message) it.copy(text = it.transcriptText(), spec = null) else it }))
    return copy(conversations = conversations + (deviceId to chosen?.entries.orEmpty()),
        archives = archives + (deviceId to (saved + previous.filterNot { it.id == sessionId }).take(20)))
}

fun ChatEntry.Message.transcriptText(): String {
    val proposed = spec?.nodes?.filterIsInstance<Node.Action>()?.joinToString("\n") { node ->
        val args = node.request.arguments.entries.joinToString("\n") { (k, v) -> "$k: $v" }
        "Proposed (not executed): ${actionTitle(node.request)}" + if (args.isEmpty()) "" else "\n$args"
    }.orEmpty()
    return if (proposed.isEmpty()) text else "$text\n\n$proposed"
}

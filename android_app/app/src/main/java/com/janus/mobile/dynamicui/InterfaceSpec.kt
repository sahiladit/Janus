package com.janus.mobile.dynamicui

import com.janus.mobile.agent.*

enum class WorkspaceMode(val wire: String, val label: String) {
    OVERVIEW("overview", "Workspace"), LAUNCH("launch", "Apps"), STATUS("status", "Status");
    companion object {
        fun resolve(text: String): WorkspaceMode? = when (normalizeCommand(text)) {
            "open my development workspace", "open development workspace", "show my workspace", "show workspace", "development workspace", "create development workspace" -> OVERVIEW
            "show apps", "show application launcher", "open application launcher" -> LAUNCH
            "show device overview", "show status workspace", "open status workspace" -> STATUS
            else -> null
        }
    }
}
sealed interface Node {
    val id: String
    data class Copy(override val id: String, val text: String) : Node
    data class Status(override val id: String, val label: String) : Node
    data class Activity(override val id: String, val label: String) : Node
    data class Action(override val id: String, val label: String, val request: ActionRequest) : Node
}
data class InterfaceSpec(val deviceId: String, val title: String, val nodes: List<Node>)

data class PlannedWorkspace(val spec: InterfaceSpec?, val message: String)

/** UI is never a source of permission or a target device. */
fun compatible(action: ActionRequest, capability: Capability): Boolean =
    capability.supported && capability.action == action.action && when (action.action) {
        "open_application" -> action.arguments.isEmpty() && action.application != null && action.application in capability.applications
        in parameterlessActions -> action.application == null && action.arguments.isEmpty()
        in parameterKeys -> validArguments(action)
        else -> false
    }

data class ChatReply(val message: String, val spec: InterfaceSpec?)

package com.janus.mobile.dynamicui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.janus.mobile.agent.*
import com.janus.mobile.ui.JanusPanel
import com.janus.mobile.ui.TaskRow

@Composable
fun DynamicRenderer(spec: InterfaceSpec, state: ScreenState, onAction: (ActionRequest) -> Unit, onCheck: (Task) -> Unit) {
    val device = state.selected ?: return
    if (spec.deviceId != device.id) return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(spec.title, style = MaterialTheme.typography.headlineSmall)
        spec.nodes.forEach { node -> key(node.id) {
            when (node) {
                is Node.Copy -> Text(node.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                is Node.Status -> JanusPanel {
                    Text(node.label, style = MaterialTheme.typography.labelMedium)
                    Text(if (device.online) "Online" else "Offline", style = MaterialTheme.typography.titleLarge)
                    Text(device.platform, style = MaterialTheme.typography.bodySmall)
                }
                is Node.Activity -> JanusPanel {
                    Text(node.label, style = MaterialTheme.typography.titleMedium)
                    val task = state.tasks.firstOrNull { it.deviceId == device.id }
                    if (task == null) Text("No task in this session.", style = MaterialTheme.typography.bodyMedium)
                    else TaskRow(task, state.busy, onCheck)
                }
                is Node.Action -> {
                    val cap = state.capabilities.firstOrNull { compatible(node.request, it) }
                    val permitted = cap?.allowed == true
                    JanusPanel {
                        // Derive execution labels from trusted action, not arbitrary interface copy.
                        val title = when (node.request.application) { "notepad" -> "Open Notepad"; "textedit" -> "Open TextEdit"; else -> "Check device status" }
                        Text(title, style = MaterialTheme.typography.titleLarge)
                        cap?.let { Text(it.description, style = MaterialTheme.typography.bodySmall) }
                        Text(when { cap == null -> "Unsupported action"; !permitted -> "Permission denied"; !device.online -> "Device offline"; cap.simulated -> "Simulation only"; else -> "Available" },
                            color = if (!permitted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium)
                        Button(onClick = { onAction(node.request) }, enabled = !state.busy && device.online && permitted,
                            modifier = Modifier.fillMaxWidth()) { Text(title) }
                    }
                }
            }
        } }
    }
}
